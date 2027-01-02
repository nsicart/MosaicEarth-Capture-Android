package app.mosaicearth.capture.local_training

import app.mosaicearth.capture.R
import app.mosaicearth.capture.i18n.Report
import app.mosaicearth.capture.i18n.uiResources
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.os.Process
import android.os.SystemClock
import app.mosaicearth.capture.CaptureApp
import app.mosaicearth.capture.projects.Model
import app.mosaicearth.capture.viewer.ModelFiles
import app.mosaicearth.capture.viewer.SplatConverter
import kotlinx.coroutines.*
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.lang.reflect.Proxy
import java.nio.channels.FileLock
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

internal const val BRUSH_ITERATIONS = 1500

class BrushTrainingService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var runs: LocalRuns
    private var project: String? = null
    private var run: String? = null
    private var totalIterations: Int = BRUSH_ITERATIONS
    private var lockFile: RandomAccessFile? = null
    private var lock: FileLock? = null
    private val progress = AtomicInteger(0)
    private val heartbeat = AtomicLong(0)
    private val finished = CompletableDeferred<Unit>()
    private val saving = AtomicBoolean(false)
    private var terminal = false

    override fun onCreate() {
        super.onCreate()
        runs = LocalRuns(this)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val projectId = intent?.getStringExtra("project")
        val runId = intent?.getStringExtra("run")
        if (intent?.action == "cancel") {
            if (projectId == project && runId == run && !terminal && projectId != null && runId != null) {
                // Training was interrupted: keep the newest snapshot (if any) before the
                // process is killed, so the user does not lose everything.
                scope.launch {
                    withContext(Dispatchers.IO) {
                        runCatching {
                            saveResult(projectId, runId, runs.readConfig(projectId, runId), runs.directory(projectId, runId))
                        }
                    }
                    finish(projectId, runId, Report.CANCELLED.wire)
                }
            } else if (run == null) stopSelf()
            return START_NOT_STICKY
        }
        if (projectId == null || runId == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (run != null) {
            if (runId != run) runs.update(projectId, runId, Report.TRAINING_ACTIVE.wire, 0)
            return START_NOT_STICKY
        }
        project = projectId
        run = runId
        totalIterations = runs.readConfig(projectId, runId)?.optInt("iterations", BRUSH_ITERATIONS) ?: BRUSH_ITERATIONS
        startForeground(611, notification(projectId, runId, 0))
        scope.launch { train(projectId, runId) }
        return START_NOT_STICKY
    }

    private suspend fun train(projectId: String, runId: String) {
        val folder = runs.directory(projectId, runId)
        val dataset = File(folder, "dataset.zip")
        val cfg = runs.readConfig(projectId, runId)
        try {
            lockFile = RandomAccessFile(runs.lockFile(), "rw")
            lock = lockFile?.channel?.tryLock()
            check(lock != null) { Report.TRAINING_ACTIVE.wire }
            val started = SystemClock.elapsedRealtime()
            heartbeat.set(started)
            runs.update(projectId, runId, Report.LOADING_DATASET.wire, 0)
            withContext(Dispatchers.IO) {
                verifyBudget(this@BrushTrainingService, initial = true)
                validateArchive(dataset)
                startBrush(dataset, folder, cfg, projectId, runId)
            }
            val timeoutMs = maxOf(45 * 60_000L, totalIterations * 1_500L)
            while (!finished.isCompleted) {
                delay(2_000)
                val now = SystemClock.elapsedRealtime()
                check(now - started < timeoutMs && now - heartbeat.get() < 180_000L) { Report.ENGINE_TIMEOUT.wire }
                verifyBudget(this, initial = false)
                val step = progress.get()
                runs.update(projectId, runId, if (step == 0) Report.LOADING_DATASET.wire else Report.TRAINING.wire, step)
                if (android.os.Build.VERSION.SDK_INT < 33 || androidx.core.content.ContextCompat.checkSelfPermission(
                        this, android.Manifest.permission.POST_NOTIFICATIONS
                    ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                ) {
                    getSystemService(NotificationManager::class.java).notify(611, notification(projectId, runId, step))
                }
            }
            val saved = saveResult(projectId, runId, cfg, folder)
            check(saved) { Report.TRAINING_INTERRUPTED.wire }
            finish(projectId, runId, Report.TRAINING_DONE.encode(totalIterations))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            runCatching { saveResult(projectId, runId, cfg, folder) }
            finish(projectId, runId, error.message?.take(150) ?: Report.TRAINING_INTERRUPTED.wire)
        } catch (_: LinkageError) {
            finish(projectId, runId, Report.BRUSH_MISSING.wire)
        }
    }

    /** Newest period export written by Brush (brush-<iter>.ply) in the run folder. */
    private fun latestSnapshot(folder: File): File? {
        val files = folder.listFiles { f -> f.isFile && f.name.startsWith("brush-") && f.name.endsWith(".ply") } ?: return null
        val numbered = files.mapNotNull { f ->
            val m = Regex("""brush-(\d+)\.ply""").matchEntire(f.name) ?: return@mapNotNull null
            m.groupValues[1].toIntOrNull()?.let { it to f }
        }
        if (numbered.isNotEmpty()) return numbered.maxByOrNull { it.first }?.second
        return files.filter { it.name != "brush-result.ply" }.maxByOrNull { it.lastModified() }
    }

    /**
     * Moves the finished (or latest mid-run) PLY into app storage, converts it to .splat
     * and inserts the model rows. Safe to call from completion, timeout and cancel paths.
     */
    private suspend fun saveResult(projectId: String, runId: String, cfg: JSONObject?, folder: File): Boolean {
        if (!saving.compareAndSet(false, true)) return false
        val ok = withContext(Dispatchers.IO) {
            runCatching { saveSnapshot(projectId, runId, cfg, folder) }.getOrDefault(false)
        }
        // A failed attempt must not permanently disable saving: the cancel/timeout
        // path calls saveResult again and should still be able to take a snapshot.
        if (!ok) saving.set(false)
        return ok
    }

    /** Moves the newest PLY into app storage, converts it to .splat and inserts the rows. */
    private suspend fun saveSnapshot(projectId: String, runId: String, cfg: JSONObject?, folder: File): Boolean {
        val app = application as CaptureApp
        val finalPly = File(folder, "brush-result.ply")
        val ply = (if (finalPly.isFile) finalPly else latestSnapshot(folder)) ?: return false
        val splats = ModelFiles.verify(ply, "ply")
        val lat = cfg?.takeIf { it.has("latitude") }?.optDouble("latitude")?.takeIf { it.isFinite() }
        val lon = cfg?.takeIf { it.has("longitude") }?.optDouble("longitude")?.takeIf { it.isFinite() }
        val alt = cfg?.takeIf { it.has("altitude") }?.optDouble("altitude")?.takeIf { it.isFinite() }
        val projTitle = app.database.projects().projectById(projectId)?.title ?: Report.GAUSSIAN_TITLE.wire
        val splatFile = File(folder, "brush-result.splat")
        val converted = SplatConverter.convert(ply, splatFile)
        val model = Model(
            id = runId,
            projectId = projectId,
            name = Report.BRUSH_MODEL.encode(projTitle, splats),
            extension = "ply",
            bytes = ply.length(),
            createdAt = System.currentTimeMillis(),
            role = "gaussian",
            latitude = lat,
            longitude = lon,
            altitude = alt,
        )
        check(ply.renameTo(app.storage.file(model))) { Report.SAVE_PLY_FAILED.wire }
        app.database.projects().insert(model)
        if (converted != null && converted > 0 && splatFile.isFile) {
            val splatModel = Model(
                id = UUID.randomUUID().toString(),
                projectId = projectId,
                name = Report.GS_MODEL_SPLAT.encode(projTitle, converted),
                extension = "splat",
                bytes = splatFile.length(),
                createdAt = System.currentTimeMillis() + 1,
                role = "gaussian",
                latitude = lat,
                longitude = lon,
                altitude = alt,
            )
            if (splatFile.renameTo(app.storage.file(splatModel))) {
                app.database.projects().insert(splatModel)
            }
        }
        folder.listFiles { f -> f.isFile && f.name.startsWith("brush-") && f.name.endsWith(".ply") && f != ply }
            ?.forEach { it.delete() }
        File(folder, "dataset.zip").delete()
        return true
    }

    private fun startBrush(dataset: File, folder: File, cfg: JSONObject?, projectId: String, runId: String) {
        val iterations = (cfg?.optInt("iterations", BRUSH_ITERATIONS) ?: BRUSH_ITERATIONS).coerceIn(300, 6000)
        val maxSplats = (cfg?.optInt("maxSplats", 100_000) ?: 100_000).coerceIn(10_000, 500_000)
        val maxRes = (cfg?.optInt("maxResolution", 960) ?: 960).coerceIn(480, 1600)
        val shDegree = (cfg?.optInt("shDegree", 2) ?: 2).coerceIn(0, 2)
        totalIterations = iterations

        val loader = javaClass.classLoader
        val engine = Class.forName("com.splats.brush.BrushEngine", true, loader)
        val configType = Class.forName("com.splats.brush.BrushConfig", true, loader)
        val listener = Class.forName("com.splats.brush.BrushProgressListener", true, loader)
        val config = configType.getDeclaredConstructor().newInstance()
        configType.getMethod("setTotalTrainIters", Integer.TYPE).invoke(config, iterations)
        configType.getMethod("setMaxSplats", Integer.TYPE).invoke(config, maxSplats)
        configType.getMethod("setMaxResolution", Integer.TYPE).invoke(config, maxRes)
        runCatching { configType.getMethod("setShDegree", Integer.TYPE).invoke(config, shDegree) }
            .onFailure { android.util.Log.w("BrushTraining", "setShDegree unavailable, using default", it) }
        runCatching {
            configType.getMethod("setMaxSceneBatchCacheSize", String::class.java).invoke(config, "256MiB")
        }.onFailure { android.util.Log.w("BrushTraining", "setMaxSceneBatchCacheSize unavailable", it) }
        runCatching {
            configType.getMethod("setGrowthStopIter", Integer.TYPE)
                .invoke(config, BrushSchedule.growthStopIter(iterations))
            configType.getMethod("setRefineEvery", Integer.TYPE)
                .invoke(config, BrushSchedule.refineEvery(iterations))
        }.onFailure {
            android.util.Log.w("BrushTraining", "schedule setters unavailable, keeping Brush defaults", it)
        }
        // Several checkpoints per run (brush-<iter>.ply) instead of one export at the very end:
        // a cancelled or timed-out run still has a usable snapshot to fall back to.
        runCatching {
            configType.getMethod("setExportEvery", Integer.TYPE).invoke(config, BrushSchedule.exportEvery(iterations))
            configType.getMethod("setExportPath", String::class.java).invoke(config, folder.absolutePath)
            configType.getMethod("setExportName", String::class.java).invoke(config, "brush-{iter}.ply")
        }.onFailure { android.util.Log.w("BrushTraining", "export setters unavailable, final export only", it) }
        runCatching {
            configType.getMethod("setEvalEvery", Integer.TYPE).invoke(config, maxOf(100, iterations / 10))
            configType.getMethod("setEvalSplitEvery", Integer::class.java).invoke(config, Integer.valueOf(10))
        }.onFailure {
            android.util.Log.w("BrushTraining", "eval setters unavailable, PSNR disabled", it)
        }
        val callback = Proxy.newProxyInstance(loader, arrayOf(listener)) { _, method, args ->
            when (method.name) {
                "onProgress" -> {
                    progress.set(args[0] as Int)
                    heartbeat.set(SystemClock.elapsedRealtime())
                }
                "onEvalResult" -> {
                    val step = (args?.getOrNull(0) as? Number)?.toInt() ?: 0
                    val psnr = (args?.getOrNull(1) as? Number)?.toFloat() ?: 0f
                    val ssim = (args?.getOrNull(2) as? Number)?.toFloat() ?: Float.NaN
                    heartbeat.set(SystemClock.elapsedRealtime())
                    if (step > 0) runCatching { runs.saveEval(projectId, runId, step, psnr, ssim) }
                }
                "onTrainingComplete" -> finished.complete(Unit)
            }
            null
        }
        engine.getMethod("setProgressListener", listener).invoke(null, callback)
        engine.getMethod("start", android.content.Context::class.java, android.net.Uri::class.java, configType)
            .invoke(null, this, android.net.Uri.fromFile(dataset), config)
    }

    private fun notification(project: String, run: String, step: Int): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("brush", uiResources.getString(R.string.brush_channel), NotificationManager.IMPORTANCE_LOW)
        )
        val cancel = PendingIntent.getService(
            this,
            0,
            Intent(this, javaClass).setAction("cancel").putExtra("project", project).putExtra("run", run),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return Notification.Builder(this, "brush")
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle(uiResources.getString(R.string.brush_title))
            .setContentText(uiResources.getString(R.string.brush_progress, step, totalIterations))
            .setProgress(totalIterations, step, step == 0)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, uiResources.getString(R.string.cancel), cancel).build())
            .build()
    }

    private fun finish(project: String, run: String, status: String) {
        if (terminal) return
        terminal = true
        try {
            runs.update(project, run, status, progress.get())
            File(runs.directory(project, run), "dataset.zip").delete()
        } finally {
            stopForeground(STOP_FOREGROUND_REMOVE)
            Process.killProcess(Process.myPid())
        }
    }

    override fun onDestroy() {
        scope.cancel()
        lock?.close()
        lockFile?.close()
        super.onDestroy()
    }
}
