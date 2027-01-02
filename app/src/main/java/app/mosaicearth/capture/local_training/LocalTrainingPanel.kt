package app.mosaicearth.capture.local_training

import androidx.compose.ui.res.stringResource
import app.mosaicearth.capture.R
import app.mosaicearth.capture.i18n.Report
import app.mosaicearth.capture.i18n.reportText
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mosaicearth.capture.BuildConfig
import app.mosaicearth.capture.CaptureApp
import app.mosaicearth.capture.CaptureState
import app.mosaicearth.capture.photogrammetry.*
import app.mosaicearth.capture.projects.CaptureMedia
import app.mosaicearth.capture.projects.MediaKind
import app.mosaicearth.capture.projects.Project
import app.mosaicearth.capture.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LocalTrainingPanel(
    app: CaptureApp,
    state: CaptureState,
    project: Project,
    captures: List<CaptureMedia>,
    busy: Boolean,
    onNavigateToModels: () -> Unit = {},
) {
    val device = remember { inspectDevice(app) }
    val selectedPhotos = remember(captures) { captures.filter { it.kind == MediaKind.PHOTO && it.selected } }
    val gpsPhotos = remember(selectedPhotos) { selectedPhotos.count { it.gpsLatitude != null && it.gpsLongitude != null } }

    var pipelineTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Fotogrametria, 1 = Gaussian Splatting

    // Photogrammetry options state
    var outPoints by rememberSaveable { mutableStateOf(true) }
    var outMesh by rememberSaveable { mutableStateOf(true) }
    var outOrtho by rememberSaveable(project.id) { mutableStateOf(project.scene.isAerialDefault) }
    var outDsm by rememberSaveable(project.id) { mutableStateOf(project.scene.isAerialDefault) }
    var aerialScene by rememberSaveable(project.id) { mutableStateOf(project.scene.isAerialDefault) }
    var qualityName by rememberSaveable { mutableStateOf(PhotogrammetryQuality.BALANCED.name) }
    var maxImageSize by rememberSaveable { mutableIntStateOf(1600) }
    var densityName by rememberSaveable { mutableStateOf(PointDensity.MEDIUM.name) }
    var meshTexSize by rememberSaveable { mutableIntStateOf(2048) }
    var orthoGsdCm by rememberSaveable { mutableIntStateOf(0) }
    var showAdvanced by rememberSaveable { mutableStateOf(false) }

    // Gaussian Splatting local options state
    var gsIterations by rememberSaveable { mutableIntStateOf(1500) }
    var gsMaxSplats by rememberSaveable { mutableIntStateOf(100_000) }
    var gsMaxRes by rememberSaveable { mutableIntStateOf(960) }
    var gsPreferVulkan by rememberSaveable { mutableStateOf(true) }

    val photoRuns = remember(app) { PhotogrammetryRuns(app) }
    val brushRuns = remember(app) { LocalRuns(app) }
    var photoRun by remember(project.id) { mutableStateOf<PhotogrammetryRunStatus?>(null) }
    var brushRun by remember(project.id) { mutableStateOf<LocalRun?>(null) }

    LaunchedEffect(project.id) {
        while (true) {
            photoRun = withContext(Dispatchers.IO) { photoRuns.latest(project.id) }
            brushRun = withContext(Dispatchers.IO) { brushRuns.latest(project.id) }
            delay(1_000)
        }
    }

    val photoActive = photoRun?.let { it.active && System.currentTimeMillis() - it.updated < 120_000 } == true
    val brushActive = brushRun?.let { it.active && System.currentTimeMillis() - it.updated < 30_000 } == true
    val anyLocalActive = photoActive || brushActive

    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val importZipLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            state.run(app) {
                val id = brushRuns.prepare(project.id, uri, gsIterations, gsMaxSplats, gsMaxRes)
                try {
                    withContext(Dispatchers.Main) { brushRuns.start(project.id, id) }
                } catch (error: Exception) {
                    brushRuns.update(project.id, id, Report.SERVICE_FAILED.wire, 0)
                    throw error
                }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        MosaicCard(highlighted = true) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.local_engine),
                            style = MaterialTheme.typography.titleLarge,
                            color = MosaicColors.TextPrimary,
                        )
                        Text(
                            text = stringResource(R.string.local_cost),
                            style = MaterialTheme.typography.bodySmall,
                            color = MosaicColors.TextSecondary,
                        )
                    }
                    MosaicBadge(
                        text = stringResource(R.string.local_free),
                        color = MosaicColors.Lime,
                        containerColor = MosaicColors.LimeContainer,
                        icon = Icons.Default.Memory,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MosaicMetricPill(
                        label = stringResource(R.string.selected_count),
                        value = "${selectedPhotos.size}",
                        accent = if (selectedPhotos.size >= 3) MosaicColors.Lime else MosaicColors.Amber,
                        modifier = Modifier.weight(1f),
                    )
                    MosaicMetricPill(
                        label = stringResource(R.string.gps_exif),
                        value = "$gpsPhotos",
                        accent = if (gpsPhotos > 0) MosaicColors.Emerald else MosaicColors.TextSecondary,
                        modifier = Modifier.weight(1f),
                    )
                    MosaicMetricPill(
                        label = stringResource(R.string.free_ram),
                        value = stringResource(R.string.memory_mib, device.availableMemory / (1024 * 1024)),
                        accent = MosaicColors.Sky,
                        modifier = Modifier.weight(1f),
                    )
                    MosaicMetricPill(
                        label = stringResource(R.string.engine),
                        value = if (device.vulkanReported) stringResource(R.string.vulkan) else stringResource(R.string.cpu_engine),
                        accent = if (device.vulkanReported) MosaicColors.Lime else MosaicColors.Amber,
                        modifier = Modifier.weight(1f),
                    )
                }

                Text(
                    stringResource(R.string.device_info, device.abi, device.availableStorage / 1073741824.0),
                    style = MaterialTheme.typography.bodySmall,
                    color = MosaicColors.TextSecondary,
                )
                Text(
                    stringResource(if (device.vulkanReported) R.string.vulkan_reported else R.string.vulkan_unavailable),
                    style = MaterialTheme.typography.bodySmall,
                    color = MosaicColors.TextSecondary,
                )

                if (android.os.Build.VERSION.SDK_INT >= 33 &&
                    androidx.core.content.ContextCompat.checkSelfPermission(
                        app,
                        android.Manifest.permission.POST_NOTIFICATIONS
                    ) != android.content.pm.PackageManager.PERMISSION_GRANTED
                ) {
                    OutlinedButton(
                        onClick = { notificationLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Icon(Icons.Default.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.background_notifications))
                    }
                }
            }
        }

        MosaicSegmentedBar(
            options = listOf(
                stringResource(R.string.photo_ortho) to Icons.Default.Terrain,
                stringResource(R.string.gs) to Icons.Default.AutoAwesome,
            ),
            selectedIndex = pipelineTab,
            onSelect = { pipelineTab = it },
        )

        if (pipelineTab == 0) {
            val quality = runCatching { PhotogrammetryQuality.valueOf(qualityName) }
                .getOrDefault(PhotogrammetryQuality.BALANCED)
            val density = runCatching { PointDensity.valueOf(densityName) }
                .getOrDefault(PointDensity.MEDIUM)

            MosaicCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    MosaicSectionTitle(stringResource(R.string.outputs), stringResource(R.string.choose_outputs))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ProductToggleCard(
                            title = stringResource(R.string.ply_cloud),
                            subtitle = stringResource(R.string.colored_points),
                            icon = Icons.Default.Grain,
                            selected = outPoints,
                            onClick = { outPoints = !outPoints },
                            modifier = Modifier.weight(1f),
                        )
                        ProductToggleCard(
                            title = stringResource(R.string.glb_mesh),
                            subtitle = stringResource(R.string.texture),
                            icon = Icons.Default.ViewInAr,
                            selected = outMesh,
                            onClick = { outMesh = !outMesh },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ProductToggleCard(
                            title = stringResource(R.string.ortho_tif),
                            subtitle = stringResource(R.string.geo_wgs),
                            icon = Icons.Default.Map,
                            selected = outOrtho,
                            onClick = {
                                outOrtho = !outOrtho
                                if (outOrtho) aerialScene = true
                            },
                            modifier = Modifier.weight(1f),
                        )
                        ProductToggleCard(
                            title = stringResource(R.string.dsm_elevation),
                            subtitle = stringResource(R.string.surface),
                            icon = Icons.Default.Landscape,
                            selected = outDsm,
                            onClick = {
                                outDsm = !outDsm
                                if (outDsm) aerialScene = true
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    HorizontalDivider(color = MosaicColors.BorderSubtle)

                    MosaicSectionTitle(stringResource(R.string.geometry))
                    MosaicSegmentedBar(
                        options = listOf(
                            stringResource(R.string.aerial) to Icons.Default.FlightTakeoff,
                            stringResource(R.string.object_facade) to Icons.Default.ViewInAr,
                        ),
                        selectedIndex = if (aerialScene) 0 else 1,
                        onSelect = { aerialScene = (it == 0) },
                    )

                    MosaicSectionTitle(stringResource(R.string.quality), stringResource(quality.label))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (q in PhotogrammetryQuality.entries) {
                            MosaicOptionChip(
                                label = stringResource(q.label),
                                selected = quality == q,
                                onClick = {
                                    qualityName = q.name
                                    maxImageSize = q.featureMaxSide
                                }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(MosaicColors.InputBg)
                            .border(1.dp, MosaicColors.BorderSubtle, RoundedCornerShape(8.dp))
                            .clickable { showAdvanced = !showAdvanced }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Tune, contentDescription = null, tint = MosaicColors.Lime, modifier = Modifier.size(16.dp))
                            Text(
                                text = stringResource(R.string.advanced),
                                style = MaterialTheme.typography.labelMedium,
                                color = MosaicColors.TextPrimary,
                            )
                        }
                        Icon(
                            imageVector = if (showAdvanced) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            tint = MosaicColors.TextSecondary,
                        )
                    }

                    if (showAdvanced) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MosaicColors.InputBg)
                                .border(1.dp, MosaicColors.BorderSubtle, RoundedCornerShape(10.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            MosaicSectionTitle(stringResource(R.string.max_image_size), stringResource(R.string.pixels, maxImageSize))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                for (sz in listOf(1024, 1600, 2048)) {
                                    MosaicOptionChip(stringResource(R.string.pixels, sz), maxImageSize == sz) { maxImageSize = sz }
                                }
                            }

                            MosaicSectionTitle(stringResource(R.string.mvs_density), stringResource(density.label))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                for (d in PointDensity.entries) {
                                    MosaicOptionChip(stringResource(d.label), density == d) { densityName = d.name }
                                }
                            }

                            if (outMesh) {
                                MosaicSectionTitle(stringResource(R.string.atlas), stringResource(R.string.pixels, meshTexSize))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    for (tex in listOf(1024, 2048, 4096)) {
                                        MosaicOptionChip(stringResource(R.string.pixels, tex), meshTexSize == tex) { meshTexSize = tex }
                                    }
                                }
                            }

                            if (outOrtho || outDsm) {
                                val gsdLabel = if (orthoGsdCm == 0) stringResource(R.string.automatic) else stringResource(R.string.gsd_value, orthoGsdCm)
                                MosaicSectionTitle(stringResource(R.string.ortho_gsd), gsdLabel)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    for (cm in listOf(0, 2, 5, 10)) {
                                        val lbl = if (cm == 0) stringResource(R.string.automatic) else stringResource(R.string.gsd_value, cm)
                                        MosaicOptionChip(lbl, orthoGsdCm == cm) { orthoGsdCm = cm }
                                    }
                                }
                            }
                        }
                    }

                    if (selectedPhotos.size < 3) {
                        Text(
                            text = stringResource(R.string.photo_minimum),
                            style = MaterialTheme.typography.bodySmall,
                            color = MosaicColors.Amber,
                        )
                    }

                    val anyOutputSelected = outPoints || outMesh || outOrtho || outDsm
                    Button(
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        enabled = !anyLocalActive && !busy && selectedPhotos.size >= 3 && anyOutputSelected,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MosaicColors.Lime,
                            contentColor = MosaicColors.OnLime,
                        ),
                        shape = RoundedCornerShape(10.dp),
                        onClick = {
                            val opts = PhotogrammetryOptions(
                                exportPointCloud = outPoints,
                                exportMesh = outMesh,
                                exportOrthophoto = outOrtho,
                                exportDsm = outDsm,
                                aerialScene = aerialScene,
                                quality = quality,
                                maxImageSize = maxImageSize,
                                pointDensity = density,
                                meshTextureSize = meshTexSize,
                                orthophotoGsdCm = orthoGsdCm,
                            )
                            state.run(app, show = false) {
                                photoRuns.startPhotogrammetry(project.id, opts)
                            }
                        }
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(7.dp))
                        Text(stringResource(R.string.start_photo), fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else {
            MosaicCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    MosaicSectionTitle(
                        stringResource(R.string.train_gs),
                        if (BuildConfig.BRUSH_ENABLED && device.vulkanReported && gsPreferVulkan) stringResource(R.string.gpu) else stringResource(R.string.surfel)
                    )
                    Text(
                        text = stringResource(R.string.calibration),
                        style = MaterialTheme.typography.bodySmall,
                        color = MosaicColors.TextSecondary,
                    )

                    if (BuildConfig.BRUSH_ENABLED && device.vulkanReported) {
                        MosaicSegmentedBar(
                            options = listOf(
                                stringResource(R.string.brush_gpu) to Icons.Default.Bolt,
                                stringResource(R.string.surfel_fast) to Icons.Default.Speed,
                            ),
                            selectedIndex = if (gsPreferVulkan) 0 else 1,
                            onSelect = { gsPreferVulkan = (it == 0) },
                        )
                    }

                    if (BuildConfig.BRUSH_ENABLED && device.vulkanReported && gsPreferVulkan) {
                        Text(
                            stringResource(R.string.brush_settings, 1),
                            style = MaterialTheme.typography.bodySmall,
                            color = MosaicColors.TextSecondary,
                        )
                    }
                    MosaicSectionTitle(stringResource(R.string.iterations), "$gsIterations")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (itCount in listOf(750, 1500, 3000)) {
                            MosaicOptionChip(stringResource(R.string.iteration_count, itCount), gsIterations == itCount) { gsIterations = itCount }
                        }
                    }

                    MosaicSectionTitle(stringResource(R.string.max_splats), stringResource(R.string.splats_short, gsMaxSplats / 1000))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (sp in listOf(50_000, 100_000, 200_000)) {
                            MosaicOptionChip(stringResource(R.string.splats_limit, sp / 1000), gsMaxSplats == sp) { gsMaxSplats = sp }
                        }
                    }

                    MosaicSectionTitle(stringResource(R.string.training_resolution), stringResource(R.string.pixels, gsMaxRes))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (res in listOf(720, 960, 1280)) {
                            MosaicOptionChip(stringResource(R.string.pixels, res), gsMaxRes == res) { gsMaxRes = res }
                        }
                    }

                    if (selectedPhotos.size < 3) {
                        Text(
                            text = stringResource(R.string.gs_minimum),
                            style = MaterialTheme.typography.bodySmall,
                            color = MosaicColors.Amber,
                        )
                    }

                    Button(
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        enabled = !anyLocalActive && !busy && selectedPhotos.size >= 3,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MosaicColors.Lime,
                            contentColor = MosaicColors.OnLime,
                        ),
                        shape = RoundedCornerShape(10.dp),
                        onClick = {
                            val opts = GaussianLocalOptions(
                                iterations = gsIterations,
                                maxSplats = gsMaxSplats,
                                maxResolution = gsMaxRes,
                                preferVulkanTrainer = gsPreferVulkan,
                            )
                            state.run(app, show = false) {
                                photoRuns.startLocalGaussianFromCaptures(project.id, opts)
                            }
                        }
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(19.dp))
                        Spacer(Modifier.width(7.dp))
                        Text(stringResource(R.string.generate_gs), fontWeight = FontWeight.Bold)
                    }

                    if (BuildConfig.BRUSH_ENABLED && device.vulkanReported) {
                        OutlinedButton(
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !anyLocalActive && !busy,
                            shape = RoundedCornerShape(10.dp),
                            onClick = { importZipLauncher.launch(arrayOf("*/*")) }
                        ) {
                            Icon(Icons.Default.FolderZip, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.train_zip))
                        }
                    }
                }
            }
        }

        // Active or completed Photogrammetry / SfM status card
        photoRun?.let { current ->
            MosaicCard(highlighted = photoActive || current.percent == 100) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MosaicBadge(
                            text = if (photoActive) stringResource(R.string.running, current.percent) else if (current.percent == 100) stringResource(R.string.completed) else stringResource(R.string.status),
                            color = if (current.percent == 100) MosaicColors.Emerald else MosaicColors.Lime,
                            containerColor = if (current.percent == 100) MosaicColors.EmeraldContainer else MosaicColors.LimeContainer,
                        )
                        if (photoActive) {
                            TextButton(onClick = { photoRuns.cancel(project.id, current.id) }) {
                                Text(stringResource(R.string.cancel), color = MosaicColors.Danger)
                            }
                        }
                    }
                    Text(reportText(current.stage), style = MaterialTheme.typography.bodyMedium, color = MosaicColors.TextPrimary)
                    if (photoActive) {
                        LinearProgressIndicator(
                            progress = { (current.percent / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)),
                            color = MosaicColors.Lime,
                            trackColor = MosaicColors.InputBg,
                        )
                    } else if (current.percent == 100) {
                        Button(
                            onClick = onNavigateToModels,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MosaicColors.Lime,
                                contentColor = MosaicColors.OnLime,
                            ),
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Icon(Icons.Default.ViewInAr, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.open_models), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Active or completed Brush GPU trainer status
        brushRun?.let { current ->
            val finishedOk = Report.TRAINING_DONE.matches(current.stage)
            MosaicCard(highlighted = brushActive || finishedOk) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MosaicBadge(
                            text = if (brushActive) stringResource(R.string.brush_vulkan) else if (finishedOk) stringResource(R.string.gs_saved) else stringResource(R.string.brush),
                            color = if (finishedOk) MosaicColors.Emerald else MosaicColors.Lime,
                            containerColor = if (finishedOk) MosaicColors.EmeraldContainer else MosaicColors.LimeContainer,
                        )
                        if (brushActive) {
                            TextButton(onClick = {
                                runCatching { brushRuns.cancel(project.id, current.id) }
                                    .onFailure { state.message.value = Report.CANCEL_FAILED.wire }
                            }) {
                                Text(stringResource(R.string.cancel), color = MosaicColors.Danger)
                            }
                        }
                    }
                    Text(reportText(current.stage), style = MaterialTheme.typography.bodyMedium, color = MosaicColors.TextPrimary)
                    current.psnr?.let { p ->
                        Text(
                            text = stringResource(R.string.gpu_psnr, String.format(java.util.Locale.US, "%.2f", p)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MosaicColors.TextSecondary,
                        )
                    }
                    if (brushActive) {
                        val frac = (current.iteration.toFloat() / current.totalIterations.coerceAtLeast(1)).coerceIn(0f, 1f)
                        LinearProgressIndicator(
                            progress = { frac },
                            modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)),
                            color = MosaicColors.Lime,
                            trackColor = MosaicColors.InputBg,
                        )
                        Text(
                            text = stringResource(R.string.gpu_iterations, current.iteration, current.totalIterations),
                            style = MaterialTheme.typography.bodySmall,
                            color = MosaicColors.TextSecondary,
                        )
                    } else if (finishedOk) {
                        Button(
                            onClick = onNavigateToModels,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MosaicColors.Lime,
                                contentColor = MosaicColors.OnLime,
                            ),
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.view_gs), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProductToggleCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = modifier
            .clip(shape)
            .background(if (selected) MosaicColors.LimeContainer else MosaicColors.InputBg)
            .border(
                width = 1.dp,
                color = if (selected) MosaicColors.Lime else MosaicColors.BorderSubtle,
                shape = shape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) MosaicColors.Lime else MosaicColors.TextMuted,
            modifier = Modifier.size(20.dp),
        )
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                color = if (selected) MosaicColors.TextPrimary else MosaicColors.TextSecondary,
                maxLines = 1,
            )
            Text(
                text = subtitle,
                fontSize = 10.5.sp,
                color = MosaicColors.TextMuted,
                maxLines = 1,
            )
        }
        Icon(
            imageVector = if (selected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (selected) MosaicColors.Lime else MosaicColors.BorderStrong,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
internal fun MosaicOptionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(if (selected) MosaicColors.Lime else MosaicColors.InputBg)
            .border(1.dp, if (selected) MosaicColors.Lime else MosaicColors.BorderSubtle, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) MosaicColors.OnLime else MosaicColors.TextPrimary,
        )
    }
}
