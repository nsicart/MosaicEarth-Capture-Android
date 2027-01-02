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
                finish(projectId, runId, Report.CANCELLED.wire)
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
        try {
            val folder = runs.directory(projectId, runId)
            val dataset = File(folder, "dataset.zip")
            val cfg = runs.readConfig(projectId, runId)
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
            withContext(Dispatchers.IO) {
                val app = application as CaptureApp
                val ply = File(folder, "brush-result.ply")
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
                dataset.delete()
            }
            finish(projectId, runId, Report.TRAINING_DONE.encode(totalIterations))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            finish(projectId, runId, error.message?.take(150) ?: Report.TRAINING_INTERRUPTED.wire)
        } catch (_: LinkageError) {
            finish(projectId, runId, Report.BRUSH_MISSING.wire)
        }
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
        configType.getMethod("setShDegree", Integer.TYPE).invoke(config, shDegree)
        configType.getMethod("setMaxSceneBatchCacheSize", String::class.java).invoke(config, "256MiB")
        runCatching {
            configType.getMethod("setGrowthStopIter", Integer.TYPE)
                .invoke(config, BrushSchedule.growthStopIter(iterations))
            configType.getMethod("setRefineEvery", Integer.TYPE)
                .invoke(config, BrushSchedule.refineEvery(iterations))
        }.onFailure {
            android.util.Log.w("BrushTraining", "schedule setters unavailable, keeping Brush defaults", it)
        }
        configType.getMethod("setExportEvery", Integer.TYPE).invoke(config, iterations)
        configType.getMethod("setExportPath", String::class.java).invoke(config, folder.absolutePath)
        configType.getMethod("setExportName", String::class.java).invoke(config, "brush-result.ply")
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
                    if (step > 0) runs.saveEval(projectId, runId, step, psnr, ssim)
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
