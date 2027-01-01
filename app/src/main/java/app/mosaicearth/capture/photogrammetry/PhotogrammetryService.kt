package app.mosaicearth.capture.photogrammetry

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import app.mosaicearth.capture.BuildConfig
import app.mosaicearth.capture.CaptureApp
import app.mosaicearth.capture.R
import app.mosaicearth.capture.local_training.LocalRuns
import app.mosaicearth.capture.local_training.canStartBrushVulkan
import app.mosaicearth.capture.localization.localized
import app.mosaicearth.capture.localization.message
import app.mosaicearth.capture.localization.tr
import app.mosaicearth.capture.projects.CaptureMedia
import app.mosaicearth.capture.projects.Model
import app.mosaicearth.capture.projects.Project
import app.mosaicearth.capture.viewer.ModelFiles
import kotlinx.coroutines.*
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class PhotogrammetryService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var runs: PhotogrammetryRuns
    private var activeProject: String? = null
    private var activeRun: String? = null
    private var activeMode: String = "photogrammetry"
    private val cancelled = AtomicBoolean(false)

    override fun onCreate() {
        super.onCreate()
        runs = PhotogrammetryRuns(this)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val projectId = intent?.getStringExtra("project")
        val runId = intent?.getStringExtra("run")
        val mode = intent?.getStringExtra("mode") ?: "photogrammetry"
        if (intent?.action == "cancel") {
            if (projectId == activeProject && runId == activeRun) {
                cancelled.set(true)
            } else if (activeRun == null) {
                stopSelf()
            }
            return START_NOT_STICKY
        }
        if (projectId == null || runId == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (activeRun != null) {
            if (runId != activeRun) {
                runs.update(projectId, runId, mode, message(R.string.error_reconstruction_running), 0, false)
            }
            return START_NOT_STICKY
        }
        activeProject = projectId
        activeRun = runId
        activeMode = mode
        cancelled.set(false)
        startForeground(612, buildNotification(projectId, runId, message(R.string.photogrammetry_preparing), 1))
        scope.launch {
            executeRun(projectId, runId, mode)
        }
        return START_NOT_STICKY
    }

    private suspend fun executeRun(projectId: String, runId: String, mode: String) {
        val app = application as CaptureApp
        val workDir = runs.workDir(projectId, runId)
        try {
            check(NativePhotogrammetry.isAvailable()) {
                tr(R.string.error_native_engine)
            }
            val dao = app.database.projects()
            val project = checkNotNull(dao.projectById(projectId)) { tr(R.string.error_project_not_found) }
            val selected = dao.selectedPhotos(projectId).filter { app.storage.file(it).isFile }
            require(selected.size >= 3) { tr(R.string.error_min_photos_reconstruction) }

            if (mode == "gaussian") {
                runGaussianFromCaptures(app, project, selected, runId, workDir)
            } else {
                val options = runs.readOptions(projectId, runId)
                runPhotogrammetryPipeline(app, project, selected, runId, workDir, options)
            }
        } catch (error: CancellationException) {
            runs.update(projectId, runId, mode, message(R.string.photogrammetry_cancelled), 0, false)
            throw error
        } catch (error: Exception) {
            val msg = if (cancelled.get()) message(R.string.photogrammetry_cancelled)
            else (error.message?.take(180) ?: message(R.string.error_reconstruction))
            runs.update(projectId, runId, mode, msg, 0, false)
        } finally {
            runCatching { workDir.deleteRecursively() }
            activeProject = null
            activeRun = null
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private suspend fun runPhotogrammetryPipeline(
        app: CaptureApp,
        project: Project,
        photos: List<CaptureMedia>,
        runId: String,
        workDir: File,
        options: PhotogrammetryOptions,
    ) {
        val inputs = prepareCameraInputs(app, photos)
        val denseMaxSide = (options.quality.denseMaxSide * options.pointDensity.denseScale).toInt().coerceIn(480, 1600)
        val maxSide = minOf(options.maxImageSize, options.quality.featureMaxSide).coerceIn(720, 2400)
        val gsdMetres = if (options.orthophotoGsdCm > 0) options.orthophotoGsdCm / 100.0 else 0.0
        val hasFallbackGps = project.latitude != null && project.longitude != null

        val rawJson = NativePhotogrammetry.reconstruct(
            outputDir = workDir.absolutePath,
            imageRoot = workDir.absolutePath,
            imagePaths = inputs.paths,
            imageWidths = inputs.widths,
            imageHeights = inputs.heights,
            focalPx = inputs.focals,
            latitudes = inputs.lats,
            longitudes = inputs.lons,
            altitudes = inputs.alts,
            hasGps = inputs.hasGps,
            featureMaxSide = maxSide,
            maxFeatures = options.quality.maxFeatures,
            matchWindow = if (options.aerialScene) 16 else 12,
            dense = true,
            denseMaxSide = denseMaxSide,
            maxDenseImages = options.quality.maxDenseImages,
            exportPointCloud = options.exportPointCloud,
            exportMesh = options.exportMesh,
            exportOrthophoto = options.exportOrthophoto,
            exportDsm = options.exportDsm,
            exportUndistortedColmap = false,
            exportGaussianSplatFallback = false,
            aerialScene = options.aerialScene,
            meshTextureSize = options.meshTextureSize,
            orthophotoGsdMetres = gsdMetres,
            hasFallbackGps = hasFallbackGps,
            fallbackLat = project.latitude ?: 0.0,
            fallbackLon = project.longitude ?: 0.0,
            fallbackAlt = 0.0,
            progressListener = object : NativePhotogrammetry.ProgressListener {
                override fun onProgress(stage: String, fraction: Float): Boolean {
                    if (cancelled.get()) return false
                    val status = nativeStage(stage)
                    val pct = (fraction * 95f).toInt().coerceIn(1, 95)
                    runs.update(project.id, runId, "photogrammetry", status, pct, true)
                    notifyProgress(project.id, runId, status, pct)
                    return true
                }
            }
        )
        check(!cancelled.get()) { tr(R.string.photogrammetry_cancelled) }
        val res = NativePhotogrammetry.parseResult(rawJson)
        check(res.ok) { nativeError(res.message).ifBlank { tr(R.string.error_orient_images) } }

        val refLat = res.refLat.takeIf { res.georeferenced } ?: project.latitude
        val refLon = res.refLon.takeIf { res.georeferenced } ?: project.longitude
        val refAlt = res.refAlt.takeIf { res.georeferenced }

        if (res.georeferenced && project.latitude == null && project.longitude == null) {
            app.database.projects().details(
                project.id,
                project.description,
                "EXIF_GPS",
                res.refLat,
                res.refLon,
                3.0f,
                System.currentTimeMillis()
            )
        }

        val savedLabels = mutableListOf<String>()
        val now = System.currentTimeMillis()

        if (res.hasPointCloud) {
            val ply = File(workDir, "point_cloud.ply")
            if (ply.isFile && ModelFiles.verifyAsset(ply, "ply", "pointcloud") > 0) {
                saveGeneratedModel(
                    app = app,
                    projectId = project.id,
                    source = ply,
                    preview = null,
                    name = tr(R.string.model_name_cloud, project.title, res.densePoints),
                    extension = "ply",
                    role = "pointcloud",
                    lat = refLat,
                    lon = refLon,
                    alt = refAlt,
                    createdAt = now
                )
                savedLabels += message(R.string.product_cloud)
            }
        }

        if (res.hasMeshGlb) {
            val glb = File(workDir, "textured_mesh.glb")
            if (glb.isFile && ModelFiles.verifyAsset(glb, "glb", "mesh") > 0) {
                saveGeneratedModel(
                    app = app,
                    projectId = project.id,
                    source = glb,
                    preview = null,
                    name = tr(R.string.model_name_mesh, project.title, res.meshTriangles),
                    extension = "glb",
                    role = "mesh",
                    lat = refLat,
                    lon = refLon,
                    alt = refAlt,
                    createdAt = now + 1
                )
                savedLabels += message(R.string.product_label_mesh)
            }
        }

        if (res.hasOrthophoto) {
            val tif = File(workDir, "orthophoto.tif")
            val preview = File(workDir, "orthophoto.preview.png").takeIf { it.isFile }
            if (tif.isFile && ModelFiles.verifyAsset(tif, "tif", "orthophoto") > 0) {
                val gsdCmStr = if (res.orthoGsdMetres > 0) "%.1f cm/px".format(res.orthoGsdMetres * 100.0) else "GeoTIFF"
                saveGeneratedModel(
                    app = app,
                    projectId = project.id,
                    source = tif,
                    preview = preview,
                    name = tr(R.string.model_name_ortho, project.title, gsdCmStr),
                    extension = "tif",
                    role = "orthophoto",
                    lat = refLat,
                    lon = refLon,
                    alt = refAlt,
                    createdAt = now + 2
                )
                savedLabels += message(R.string.product_label_ortho)
            }
        }

        if (res.hasDsm) {
            val tif = File(workDir, "dsm.tif")
            val preview = File(workDir, "dsm.preview.png").takeIf { it.isFile }
            if (tif.isFile && ModelFiles.verifyAsset(tif, "tif", "dsm") > 0) {
                saveGeneratedModel(
                    app = app,
                    projectId = project.id,
                    source = tif,
                    preview = preview,
                    name = tr(R.string.model_name_dsm, project.title),
                    extension = "tif",
                    role = "dsm",
                    lat = refLat,
                    lon = refLon,
                    alt = refAlt,
                    createdAt = now + 3
                )
                savedLabels += message(R.string.product_label_dsm)
            }
        }

        check(savedLabels.isNotEmpty()) { tr(R.string.error_no_products) }
        runs.update(
            project.id,
            runId,
            "photogrammetry",
            message(R.string.photogrammetry_done, res.imagesRegistered, res.imagesTotal, savedLabels),
            100,
            false
        )
    }

    private suspend fun runGaussianFromCaptures(
        app: CaptureApp,
        project: Project,
        photos: List<CaptureMedia>,
        runId: String,
        workDir: File,
    ) {
        val gsOpts = runs.readGaussianOptions(project.id, runId)
        val useVulkanBrush = gsOpts.preferVulkanTrainer && BuildConfig.BRUSH_ENABLED && canStartBrushVulkan(this)
        val inputs = prepareCameraInputs(app, photos)
        val hasFallbackGps = project.latitude != null && project.longitude != null

        val rawJson = NativePhotogrammetry.reconstruct(
            outputDir = workDir.absolutePath,
            imageRoot = workDir.absolutePath,
            imagePaths = inputs.paths,
            imageWidths = inputs.widths,
            imageHeights = inputs.heights,
            focalPx = inputs.focals,
            latitudes = inputs.lats,
            longitudes = inputs.lons,
            altitudes = inputs.alts,
            hasGps = inputs.hasGps,
            featureMaxSide = maxOf(1024, gsOpts.maxResolution),
            maxFeatures = 4000,
            matchWindow = if (project.scene.isAerialDefault) 16 else 12,
            dense = !useVulkanBrush,
            denseMaxSide = gsOpts.maxResolution.coerceIn(640, 1280),
            maxDenseImages = 48,
            exportPointCloud = false,
            exportMesh = false,
            exportOrthophoto = false,
            exportDsm = false,
            exportUndistortedColmap = useVulkanBrush,
            exportGaussianSplatFallback = !useVulkanBrush,
            aerialScene = project.scene.isAerialDefault,
            meshTextureSize = 1024,
            orthophotoGsdMetres = 0.0,
            hasFallbackGps = hasFallbackGps,
            fallbackLat = project.latitude ?: 0.0,
            fallbackLon = project.longitude ?: 0.0,
            fallbackAlt = 0.0,
            progressListener = object : NativePhotogrammetry.ProgressListener {
                override fun onProgress(stage: String, fraction: Float): Boolean {
                    if (cancelled.get()) return false
                    val status = nativeStage(stage)
                    val pct = (fraction * 90f).toInt().coerceIn(1, 90)
                    runs.update(project.id, runId, "gaussian", status, pct, true)
                    notifyProgress(project.id, runId, status, pct)
                    return true
                }
            }
        )
        check(!cancelled.get()) { tr(R.string.photogrammetry_cancelled) }
        val res = NativePhotogrammetry.parseResult(rawJson)
        check(res.ok) { nativeError(res.message).ifBlank { tr(R.string.error_calibrate_gs) } }

        val refLat = res.refLat.takeIf { res.georeferenced } ?: project.latitude
        val refLon = res.refLon.takeIf { res.georeferenced } ?: project.longitude
        val refAlt = res.refAlt.takeIf { res.georeferenced }

        if (useVulkanBrush && res.hasColmapDataset) {
            val colmapDir = File(workDir, "colmap_undistorted")
            val zipFile = File(workDir, "colmap_posed.zip")
            zipDirectory(colmapDir, zipFile)
            val localRuns = LocalRuns(this)
            val brushRunId = localRuns.prepareGeneratedDataset(
                project = project.id,
                sourceZip = zipFile,
                iterations = gsOpts.iterations,
                maxSplats = gsOpts.maxSplats,
                maxResolution = gsOpts.maxResolution,
                latitude = refLat,
                longitude = refLon,
                altitude = refAlt
            )
            withContext(Dispatchers.Main) {
                localRuns.start(project.id, brushRunId)
            }
            runs.update(
                project.id,
                runId,
                "gaussian",
                message(R.string.photogrammetry_training_gpu, res.imagesRegistered, res.imagesTotal),
                100,
                false
            )
            return
        }

        val splatPly = File(workDir, "gaussian_splat.ply")
        check(res.hasGaussianSplat && splatPly.isFile) { tr(R.string.error_generate_gs) }
        val splatCount = ModelFiles.verify(splatPly, "ply")
        saveGeneratedModel(
            app = app,
            projectId = project.id,
            source = splatPly,
            preview = null,
            name = "${project.title} · Gaussian Splat ($splatCount splats)",
            extension = "ply",
            role = "gaussian",
            lat = refLat,
            lon = refLon,
            alt = refAlt,
            createdAt = System.currentTimeMillis()
        )
        runs.update(
            project.id,
            runId,
            "gaussian",
            message(R.string.photogrammetry_gs_done, splatCount),
            100,
            false
        )
    }

    private suspend fun saveGeneratedModel(
        app: CaptureApp,
        projectId: String,
        source: File,
        preview: File?,
        name: String,
        extension: String,
        role: String,
        lat: Double?,
        lon: Double?,
        alt: Double?,
        createdAt: Long,
    ) {
        val model = Model(
            id = UUID.randomUUID().toString(),
            projectId = projectId,
            name = name,
            extension = extension,
            owner = null,
            bytes = source.length(),
            createdAt = createdAt,
            role = role,
            latitude = lat,
            longitude = lon,
            altitude = alt
        )
        val dest = app.storage.file(model)
        if (!source.renameTo(dest)) {
            source.copyTo(dest, overwrite = true)
            source.delete()
        }
        if (preview != null && preview.isFile) {
            val prevDest = app.storage.previewFile(model)
            if (!preview.renameTo(prevDest)) {
                preview.copyTo(prevDest, overwrite = true)
            }
        }
        app.database.projects().insert(model)
    }

    private class CameraInputs(
        val paths: Array<String>,
        val widths: IntArray,
        val heights: IntArray,
        val focals: DoubleArray,
        val lats: DoubleArray,
        val lons: DoubleArray,
        val alts: DoubleArray,
        val hasGps: BooleanArray,
    )

    private fun prepareCameraInputs(app: CaptureApp, photos: List<CaptureMedia>): CameraInputs {
        val n = photos.size
        val paths = Array(n) { "" }
        val widths = IntArray(n)
        val heights = IntArray(n)
        val focals = DoubleArray(n)
        val lats = DoubleArray(n)
        val lons = DoubleArray(n)
        val alts = DoubleArray(n)
        val hasGps = BooleanArray(n)

        for ((i, p) in photos.withIndex()) {
            val f = app.storage.file(p)
            paths[i] = f.absolutePath
            val w = p.width ?: 1920
            val h = p.height ?: 1080
            widths[i] = w
            heights[i] = h
            val maxDim = maxOf(w, h).toDouble()
            focals[i] = when {
                p.focalLength35mm != null && p.focalLength35mm > 0 -> maxDim * (p.focalLength35mm.toDouble() / 36.0)
                p.focalLengthMm != null && p.focalLengthMm > 0.5 -> {
                    // Typical smartphone/drone 1/1.3" - 1/2.3" sensor width ~6.4 mm when 35mm equiv is absent
                    (maxDim * (p.focalLengthMm / 6.4)).coerceIn(0.45 * maxDim, 2.5 * maxDim)
                }
                else -> 0.82 * maxDim
            }
            val lat = p.gpsLatitude
            val lon = p.gpsLongitude
            if (lat != null && lon != null) {
                hasGps[i] = true
                lats[i] = lat
                lons[i] = lon
                alts[i] = p.gpsAltitude ?: 0.0
            }
        }
        return CameraInputs(paths, widths, heights, focals, lats, lons, alts, hasGps)
    }

    private fun zipDirectory(root: File, outZip: File) {
        ZipOutputStream(outZip.outputStream().buffered()).use { zos ->
            root.walkTopDown().filter { it.isFile }.forEach { file ->
                val rel = file.relativeTo(root).invariantSeparatorsPath
                zos.putNextEntry(ZipEntry(rel))
                file.inputStream().buffered().use { it.copyTo(zos) }
                zos.closeEntry()
            }
        }
    }

    private fun notifyProgress(projectId: String, runId: String, stage: String, percent: Int) {
        if (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(
                this,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            getSystemService(NotificationManager::class.java)
                .notify(612, buildNotification(projectId, runId, stage, percent))
        }
    }

    private fun buildNotification(projectId: String, runId: String, stage: String, percent: Int): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(
                "photogrammetry",
                tr(R.string.photogrammetry_channel),
                NotificationManager.IMPORTANCE_LOW
            )
        )
        val cancelIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, javaClass)
                .setAction("cancel")
                .putExtra("project", projectId)
                .putExtra("run", runId),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val title = if (activeMode == "gaussian") tr(R.string.photogrammetry_notification_gs) else tr(R.string.photogrammetry_notification)
        return Notification.Builder(this, "photogrammetry")
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle(title)
            .setContentText("${stage.localized()} ($percent%)")
            .setProgress(100, percent, percent <= 1)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, tr(R.string.action_cancel), cancelIntent).build())
            .build()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
