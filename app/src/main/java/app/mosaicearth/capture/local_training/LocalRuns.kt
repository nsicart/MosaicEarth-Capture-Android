package app.mosaicearth.capture.local_training

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.AtomicFile
import androidx.core.content.ContextCompat
import app.mosaicearth.capture.BuildConfig
import app.mosaicearth.capture.R
import app.mosaicearth.capture.localization.isMessage
import app.mosaicearth.capture.localization.message
import app.mosaicearth.capture.localization.tr
import app.mosaicearth.capture.viewer.copyBoundedTo
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.zip.ZipFile

private const val MIB = 1024L * 1024L
private const val ARCHIVE_LIMIT = 256 * MIB
private const val UNPACKED_LIMIT = 768 * MIB

// Runs saved before messages became language-neutral contain the Catalan text.
data class LocalRun(
    val id: String,
    val stage: String,
    val iteration: Int,
    val totalIterations: Int = BRUSH_ITERATIONS,
    val updated: Long
) {
    val active: Boolean
        get() = stage.isMessage(R.string.training_prepared) ||
            stage.isMessage(R.string.training_loading) ||
            stage.isMessage(R.string.training_running) ||
            stage in listOf("Preparat", "Carregant el conjunt", "Entrenant")

    val saved: Boolean
        get() = stage.isMessage(R.string.training_done) || stage.contains("desat", ignoreCase = true)
}

class LocalRuns(private val context: Context) {
    fun latest(project: String): LocalRun? {
        val id = read(File(root(project), "latest.json"))?.optString("id") ?: return null
        return status(project, id)
    }

    fun status(project: String, id: String): LocalRun? {
        val record = read(File(directory(project, id), "status.json")) ?: return null
        val cfg = read(File(directory(project, id), "config.json"))
        val total = cfg?.optInt("iterations", BRUSH_ITERATIONS) ?: BRUSH_ITERATIONS
        return LocalRun(id, record.getString("stage"), record.getInt("iteration"), total, record.getLong("updated"))
    }

    fun update(project: String, id: String, stage: String, iteration: Int) {
        val record = JSONObject()
            .put("stage", stage)
            .put("iteration", iteration)
            .put("updated", System.currentTimeMillis())
        write(File(directory(project, id), "status.json"), record)
    }

    fun directory(project: String, id: String): File = File(root(project), UUID.fromString(id).toString())
    fun lockFile() = File(context.filesDir, "brush-process.lock")

    fun prepare(
        project: String,
        source: Uri,
        iterations: Int = BRUSH_ITERATIONS,
        maxSplats: Int = 100_000,
        maxResolution: Int = 960
    ): String {
        verifyBudget(context, initial = true)
        val id = UUID.randomUUID().toString()
        val folder = directory(project, id).apply { mkdirs() }
        val dataset = File(folder, "dataset.zip")
        try {
            checkNotNull(context.contentResolver.openInputStream(source)).use { it.copyBoundedTo(dataset, ARCHIVE_LIMIT) }
            validateArchive(dataset)
            write(
                File(folder, "config.json"),
                JSONObject()
                    .put("iterations", iterations)
                    .put("maxSplats", maxSplats)
                    .put("maxResolution", maxResolution)
            )
            update(project, id, message(R.string.training_prepared), 0)
            write(File(root(project), "latest.json"), JSONObject().put("id", id))
            return id
        } catch (error: Exception) {
            folder.deleteRecursively()
            throw error
        }
    }

    fun prepareGeneratedDataset(
        project: String,
        sourceZip: File,
        iterations: Int,
        maxSplats: Int,
        maxResolution: Int,
        latitude: Double? = null,
        longitude: Double? = null,
        altitude: Double? = null,
    ): String {
        verifyBudget(context, initial = true)
        val id = UUID.randomUUID().toString()
        val folder = directory(project, id).apply { mkdirs() }
        val dataset = File(folder, "dataset.zip")
        try {
            sourceZip.copyTo(dataset, overwrite = true)
            validateArchive(dataset)
            val cfg = JSONObject()
                .put("iterations", iterations)
                .put("maxSplats", maxSplats)
                .put("maxResolution", maxResolution)
            if (latitude != null && longitude != null) {
                cfg.put("latitude", latitude).put("longitude", longitude)
                if (altitude != null) cfg.put("altitude", altitude)
            }
            write(File(folder, "config.json"), cfg)
            update(project, id, message(R.string.training_prepared), 0)
            write(File(root(project), "latest.json"), JSONObject().put("id", id))
            return id
        } catch (error: Exception) {
            folder.deleteRecursively()
            throw error
        }
    }

    internal fun readConfig(project: String, id: String): JSONObject? =
        read(File(directory(project, id), "config.json"))

    fun start(project: String, run: String) = ContextCompat.startForegroundService(
        context,
        Intent(context, BrushTrainingService::class.java).putExtra("project", project).putExtra("run", run)
    )

    fun cancel(project: String, run: String) {
        context.startService(
            Intent(context, BrushTrainingService::class.java)
                .setAction("cancel")
                .putExtra("project", project)
                .putExtra("run", run)
        )
    }

    private fun root(project: String) = File(context.filesDir, "brush/${UUID.fromString(project)}")

    private fun read(file: File): JSONObject? = runCatching {
        JSONObject(AtomicFile(file).readFully().toString(Charsets.UTF_8))
    }.getOrNull()

    private fun write(file: File, json: JSONObject) {
        file.parentFile?.mkdirs()
        val atomic = AtomicFile(file)
        val stream = atomic.startWrite()
        try {
            stream.write(json.toString().toByteArray(Charsets.UTF_8))
            atomic.finishWrite(stream)
        } catch (error: Exception) {
            atomic.failWrite(stream)
            throw error
        }
    }
}

internal fun canStartBrushVulkan(context: Context): Boolean {
    val device = inspectDevice(context)
    return BuildConfig.BRUSH_ENABLED &&
        Build.VERSION.SDK_INT >= 31 &&
        device.abi == "arm64-v8a" &&
        device.vulkanReported &&
        device.availableMemory >= 1536 * MIB &&
        device.availableStorage >= 512 * MIB &&
        (device.battery ?: 100) >= 15 &&
        (device.thermal ?: 0) < 3
}

internal fun verifyBudget(context: Context, initial: Boolean) {
    val device = inspectDevice(context)
    check(BuildConfig.BRUSH_ENABLED && Build.VERSION.SDK_INT >= 31 && device.abi == "arm64-v8a" && device.vulkanReported) {
        tr(R.string.readiness_gpu)
    }
    check(device.availableMemory >= (if (initial) 1536 else 256) * MIB) { tr(R.string.readiness_ram) }
    check(device.availableStorage >= (if (initial) 512 else 128) * MIB) { tr(R.string.readiness_storage) }
    check((device.battery ?: 100) >= if (initial) 15 else 10) { tr(R.string.readiness_battery) }
    check((device.thermal ?: 0) < 3) { tr(R.string.readiness_thermal) }
}

internal fun validateArchive(file: File) {
    require(file.length() in 1..ARCHIVE_LIMIT) { tr(R.string.error_zip_budget) }
    ZipFile(file).use { zip ->
        var total = 0L
        var images = 0
        val names = mutableSetOf<String>()
        for (entry in zip.entries()) {
            if (entry.isDirectory) continue
            val name = entry.name.trimEnd('/')
            require(name.isNotBlank() && name.split('/').none { it in listOf("", ".", "..") } && '\\' !in name) {
                tr(R.string.error_zip_path)
            }
            require(names.add(name) && names.size <= 1024 && entry.size in 0..UNPACKED_LIMIT) { tr(R.string.error_zip_index) }
            total += entry.size
            require(total <= UNPACKED_LIMIT) { tr(R.string.error_zip_size) }
            if (name.endsWith(".jpg", true) || name.endsWith(".jpeg", true) || name.endsWith(".png", true)) images++
        }
        val basenames = names.map { it.substringAfterLast('/') }.toSet()
        val posed = "transforms.json" in basenames || "transforms_train.json" in basenames ||
            listOf("bin", "txt").any { "cameras.$it" in basenames && "images.$it" in basenames }
        require(posed && images in 2..250) { tr(R.string.error_zip_dataset) }
    }
}
