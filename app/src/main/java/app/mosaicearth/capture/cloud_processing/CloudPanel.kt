package app.mosaicearth.capture.cloud_processing

import androidx.compose.ui.res.stringResource
import app.mosaicearth.capture.R
import app.mosaicearth.capture.i18n.Report
import app.mosaicearth.capture.i18n.reportText
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.work.ExistingWorkPolicy
import app.mosaicearth.capture.CaptureApp
import app.mosaicearth.capture.CaptureState
import app.mosaicearth.capture.authentication.Session
import app.mosaicearth.capture.local_training.MosaicOptionChip
import app.mosaicearth.capture.projects.CaptureMedia
import app.mosaicearth.capture.projects.MediaKind
import app.mosaicearth.capture.projects.Project
import app.mosaicearth.capture.quality.Quality
import app.mosaicearth.capture.rtk.RtkAltitudeMode
import app.mosaicearth.capture.rtk.RtkCameraPose
import app.mosaicearth.capture.rtk.RtkFixQuality
import app.mosaicearth.capture.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

internal data class CloudRtkPayload(
    val rtkGeo: JSONArray,
    val verticalCrs: String?,
    val rtkFixCount: Int,
    val rtkAnyCount: Int,
)

internal fun buildCloudRtkPayload(
    photos: List<CaptureMedia>,
    readSidecar: (CaptureMedia) -> RtkCameraPose? = { null },
): CloudRtkPayload? {
    val entries = JSONArray()
    var hasAnyRtk = false
    var rtkFixCount = 0
    var rtkAnyCount = 0
    var allEllipsoidal: Boolean? = null

    for (media in photos) {
        val pose = readSidecar(media)
        val lat = pose?.cameraLatitude ?: media.gpsLatitude
        val lon = pose?.cameraLongitude ?: media.gpsLongitude
        val alt = pose?.cameraAltitudeM ?: media.gpsAltitude
        if (lat == null || lon == null || alt == null) continue
        if (!lat.isFinite() || !lon.isFinite() || !alt.isFinite()) continue
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0 || alt !in -500.0..12000.0) continue

        val fixCode = pose?.fixQuality?.nmeaCode ?: media.rtkFixQuality
        if (pose != null || media.rtkFixQuality != null) {
            hasAnyRtk = true
        }
        if (fixCode == RtkFixQuality.RTK_FIX.nmeaCode) rtkFixCount++
        if (fixCode == RtkFixQuality.RTK_FIX.nmeaCode || fixCode == RtkFixQuality.RTK_FLOAT.nmeaCode) {
            rtkAnyCount++
        }

        allEllipsoidal = when {
            pose == null -> false
            allEllipsoidal == false -> false
            else -> pose.altitudeMode == RtkAltitudeMode.ELLIPSOIDAL
        }

        val effectiveFix = fixCode ?: RtkFixQuality.SINGLE.nmeaCode
        val horzAcc = (pose?.horzAccuracyM ?: media.gpsHorizontalAccuracy)
            ?.takeIf { it.isFinite() && it > 0.0 && it <= 500.0 }
            ?: when (effectiveFix) {
                RtkFixQuality.RTK_FIX.nmeaCode -> 0.02
                RtkFixQuality.RTK_FLOAT.nmeaCode -> 0.25
                else -> 2.5
            }
        val vertAcc = (pose?.vertAccuracyM ?: media.gpsVerticalAccuracy)
            ?.takeIf { it.isFinite() && it > 0.0 && it <= 500.0 }
            ?: when (effectiveFix) {
                RtkFixQuality.RTK_FIX.nmeaCode -> 0.04
                RtkFixQuality.RTK_FLOAT.nmeaCode -> 0.40
                else -> 4.0
            }

        entries.put(
            JSONObject()
                .put("id", media.id)
                .put("lat", lat)
                .put("lon", lon)
                .put("alt", alt)
                .put("horzAcc", horzAcc)
                .put("vertAcc", vertAcc)
                .put("fixQuality", effectiveFix)
        )
    }

    if (!hasAnyRtk || entries.length() < 3) return null
    return CloudRtkPayload(
        rtkGeo = entries,
        verticalCrs = if (allEllipsoidal == true) RtkAltitudeMode.ELLIPSOIDAL.crsTag else null,
        rtkFixCount = rtkFixCount,
        rtkAnyCount = rtkAnyCount,
    )
}

private data class Prepared(
    val quote: CloudQuote,
    val project: Project,
    val manifest: JSONArray,
    val target: String?,
    val options: JSONObject,
    val bytes: Long,
    val count: Int,
    val rtkFixCount: Int = 0,
    val rtkGeoCount: Int = 0,
    val verticalCrs: String? = null,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CloudPanel(
    app: CaptureApp,
    state: CaptureState,
    project: Project,
    captures: List<CaptureMedia>,
    session: Session?,
    busy: Boolean,
) {
    val context = LocalContext.current
    val api = app.cloud

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        MosaicCard(highlighted = session != null) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.cloud_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MosaicColors.TextPrimary,
                        )
                        Text(
                            text = stringResource(R.string.cloud_description),
                            style = MaterialTheme.typography.bodySmall,
                            color = MosaicColors.TextSecondary,
                        )
                    }
                    MosaicBadge(
                        text = stringResource(R.string.cloud_gpu),
                        color = MosaicColors.Sky,
                        containerColor = MosaicColors.SkyContainer,
                        icon = Icons.Default.CloudQueue,
                    )
                }

                if (api == null) {
                    Text(
                        text = stringResource(R.string.cloud_unconfigured),
                        color = MosaicColors.Amber,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    return@Column
                }

                if (session == null) {
                    var email by remember { mutableStateOf("") }
                    var password by remember { mutableStateOf("") }
                    Text(
                        text = stringResource(R.string.cloud_sign_in, api.origin),
                        style = MaterialTheme.typography.bodySmall,
                        color = MosaicColors.TextSecondary,
                    )
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it.take(254) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text(stringResource(R.string.cloud_email)) }
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it.take(512) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        label = { Text(stringResource(R.string.password)) }
                    )
                    Button(
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        enabled = !busy && email.isNotBlank() && password.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MosaicColors.Lime,
                            contentColor = MosaicColors.OnLime,
                        ),
                        shape = RoundedCornerShape(10.dp),
                        onClick = {
                            val loginEmail = email.trim()
                            val loginPassword = password
                            password = ""
                            state.run(app) {
                                val current = api.signIn(loginEmail, loginPassword)
                                app.sessions.save(current)
                                state.setSession(app, current)
                            }
                        }
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.sign_in_title), fontWeight = FontWeight.Bold)
                    }
                    return@Column
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = MosaicColors.Lime, modifier = Modifier.size(16.dp))
                        Text(
                            text = session.display,
                            style = MaterialTheme.typography.labelLarge,
                            color = MosaicColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    TextButton(
                        enabled = !busy,
                        onClick = {
                            state.run(app) {
                                app.sessions.clear()
                                state.setSession(app, null)
                                runCatching { api.revoke(session) }
                            }
                        }
                    ) {
                        Text(stringResource(R.string.sign_out), color = MosaicColors.TextSecondary)
                    }
                }
            }
        }

        if (api == null || session == null) return@Column

        val jobs by remember(project.id, session.ownerKey) {
            app.database.jobs().observe(project.id, session.ownerKey)
        }.collectAsStateWithLifecycle(emptyList())

        var options by remember { mutableStateOf<List<CloudPreset>>(emptyList()) }
        var targets by remember { mutableStateOf<List<CloudProject>>(emptyList()) }
        var mosaics by remember { mutableStateOf<List<CloudProject>>(emptyList()) }
        var cloudEngineFilter by rememberSaveable { mutableStateOf("photogrammetry") }
        var selectedPreset by remember { mutableStateOf<CloudPreset?>(null) }
        var mosaic by remember { mutableStateOf<CloudProject?>(null) }
        var target by remember { mutableStateOf<CloudProject?>(null) }
        var cloudDsm by rememberSaveable { mutableStateOf(true) }
        var cloudDtm by rememberSaveable { mutableStateOf(false) }
        var cloudGsdCm by rememberSaveable { mutableIntStateOf(0) }
        var prepared by remember { mutableStateOf<Prepared?>(null) }
        var publish by remember { mutableStateOf<CloudJob?>(null) }
        var loadError by remember { mutableStateOf(false) }
        var refresh by remember { mutableIntStateOf(0) }

        LaunchedEffect(session.ownerKey, refresh) {
            loadError = false
            try {
                val result = withContext(Dispatchers.IO) {
                    Triple(api.presets(), api.projects(session), api.mosaics(session))
                }
                options = result.first
                targets = result.second
                mosaics = result.third
                selectedPreset = options.firstOrNull {
                    it.engine.equals(cloudEngineFilter, ignoreCase = true) || it.engine.isBlank()
                } ?: options.firstOrNull()
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                loadError = true
            }
        }

        if (loadError) {
            MosaicCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.cloud_load_failed),
                        color = MosaicColors.Amber,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedButton(onClick = { refresh++ }) { Text(stringResource(R.string.retry)) }
                }
            }
        }

        val filteredPresets = remember(options, cloudEngineFilter) {
            val matching = options.filter { it.engine.equals(cloudEngineFilter, ignoreCase = true) }
            matching.ifEmpty { options }
        }

        MosaicSegmentedBar(
            options = listOf(
                stringResource(R.string.cloud_photo) to Icons.Default.Terrain,
                stringResource(R.string.cloud_gaussian) to Icons.Default.AutoAwesome,
            ),
            selectedIndex = if (cloudEngineFilter == "photogrammetry") 0 else 1,
            onSelect = { idx ->
                val eng = if (idx == 0) "photogrammetry" else "gaussian"
                cloudEngineFilter = eng
                selectedPreset = options.firstOrNull { it.engine.equals(eng, true) } ?: options.firstOrNull()
            },
        )

        MosaicCard {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (options.isNotEmpty()) {
                    MosaicSectionTitle(stringResource(R.string.processing_profile))
                    SelectMenu(
                        selectedPreset?.label ?: stringResource(R.string.choose_quality),
                        filteredPresets,
                        { it.label }
                    ) { selectedPreset = it }

                    selectedPreset?.description?.takeIf { it.isNotBlank() }?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MosaicColors.TextSecondary)
                    }

                    if (cloudEngineFilter == "photogrammetry") {
                        MosaicSectionTitle(stringResource(R.string.odm_products))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            MosaicOptionChip(stringResource(R.string.dsm_file), cloudDsm) { cloudDsm = !cloudDsm }
                            MosaicOptionChip(stringResource(R.string.dtm_file), cloudDtm) { cloudDtm = !cloudDtm }
                            for ((cm, lbl) in listOf(0 to stringResource(R.string.gsd_auto), 2 to stringResource(R.string.gsd_two), 5 to stringResource(R.string.gsd_five))) {
                                MosaicOptionChip(lbl, cloudGsdCm == cm) { cloudGsdCm = cm }
                            }
                        }
                    }

                    MosaicSectionTitle(stringResource(R.string.myearth_target))
                    SelectMenu(
                        target?.name ?: stringResource(R.string.private_project, project.title),
                        listOf(null) + targets,
                        { it?.name ?: stringResource(R.string.private_project, project.title) }
                    ) { target = it }
                }

                val photos = captures.filter { it.kind == MediaKind.PHOTO && it.selected }
                val bytes = photos.sumOf(CaptureMedia::bytes)
                val mibStr = String.format(Locale.US, "%.1f MiB", bytes / (1024.0 * 1024.0))
                val blurred = photos.count { (it.sharpness ?: 0.0) < Quality.LOW_SHARPNESS }
                val rtkFixPhotos = photos.count { it.rtkFixQuality == RtkFixQuality.RTK_FIX.nmeaCode }
                val rtkAnyPhotos = photos.count {
                    it.rtkFixQuality == RtkFixQuality.RTK_FIX.nmeaCode || it.rtkFixQuality == RtkFixQuality.RTK_FLOAT.nmeaCode
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MosaicMetricPill(
                        label = stringResource(R.string.images),
                        value = "${photos.size}",
                        accent = MosaicColors.Lime,
                        modifier = Modifier.weight(1f),
                    )
                    MosaicMetricPill(
                        label = stringResource(R.string.upload_size),
                        value = mibStr,
                        accent = MosaicColors.Sky,
                        modifier = Modifier.weight(1f),
                    )
                    MosaicMetricPill(
                        label = stringResource(R.string.sharpness),
                        value = if (blurred == 0) stringResource(R.string.optimal) else stringResource(R.string.low_sharpness, blurred),
                        accent = if (blurred == 0) MosaicColors.Emerald else MosaicColors.Amber,
                        modifier = Modifier.weight(1f),
                    )
                }

                if (rtkAnyPhotos > 0) {
                    val isFix = rtkFixPhotos > 0
                    MosaicBadge(
                        text = if (photos.size >= 3) {
                            stringResource(R.string.rtk_geo_auto, rtkFixPhotos, photos.size)
                        } else {
                            stringResource(R.string.rtk_geo_count, rtkFixPhotos, photos.size)
                        },
                        color = if (isFix) MosaicColors.Emerald else MosaicColors.Amber,
                        containerColor = if (isFix) MosaicColors.EmeraldContainer else MosaicColors.Amber.copy(alpha = 0.14f),
                        icon = Icons.Default.SatelliteAlt,
                    )
                }

                val minPhotos = if (cloudEngineFilter == "gaussian") 4 else 2
                if (photos.size < minPhotos) {
                    Text(
                        text = stringResource(R.string.cloud_minimum, minPhotos),
                        color = MosaicColors.Amber,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }

                Button(
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    enabled = photos.size >= minPhotos && selectedPreset != null && !busy && !loadError,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MosaicColors.Lime,
                        contentColor = MosaicColors.OnLime,
                    ),
                    shape = RoundedCornerShape(10.dp),
                    onClick = {
                        val preset = selectedPreset ?: return@Button
                        val targetId = target?.id
                        val jobOpts = JSONObject().apply {
                            if (cloudEngineFilter == "photogrammetry") {
                                put("dsm", cloudDsm)
                                put("dtm", cloudDtm)
                                if (cloudGsdCm > 0) put("orthophotoGsdCm", cloudGsdCm)
                            }
                        }
                        state.run(app) {
                            val rtkPayload = buildCloudRtkPayload(photos) { media ->
                                val f = app.storage.rtkSidecarFile(media)
                                if (f.isFile) runCatching { RtkCameraPose.fromJson(JSONObject(f.readText())) }.getOrNull() else null
                            }
                            if (rtkPayload != null) {
                                jobOpts.put("rtkGeo", rtkPayload.rtkGeo)
                                rtkPayload.verticalCrs?.let { jobOpts.put("verticalCrs", it) }
                            }
                            val manifest = makeManifest(photos, app.storage::file)
                            val quote = api.quote(session, preset.id, manifest, targetId)
                            withContext(Dispatchers.Main) {
                                prepared = Prepared(
                                    quote = quote,
                                    project = project,
                                    manifest = manifest,
                                    target = targetId,
                                    options = jobOpts,
                                    bytes = bytes,
                                    count = photos.size,
                                    rtkFixCount = rtkPayload?.rtkFixCount ?: 0,
                                    rtkGeoCount = rtkPayload?.rtkGeo?.length() ?: 0,
                                    verticalCrs = rtkPayload?.verticalCrs,
                                )
                            }
                        }
                    }
                ) {
                    Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(7.dp))
                    Text(stringResource(R.string.quote_action), fontWeight = FontWeight.Bold)
                }
            }
        }

        prepared?.let { request ->
            val q = request.quote
            AlertDialog(
                onDismissRequest = { prepared = null },
                title = { Text(stringResource(R.string.quote_title)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        MosaicBadge(text = q.engine)
                        if (request.rtkGeoCount >= 3) {
                            MosaicBadge(
                                text = if (request.rtkFixCount > 0) {
                                    stringResource(R.string.rtk_geo_included, request.rtkFixCount)
                                } else {
                                    stringResource(R.string.geo_included, request.rtkGeoCount)
                                },
                                color = MosaicColors.Emerald,
                                containerColor = MosaicColors.EmeraldContainer,
                                icon = Icons.Default.SatelliteAlt,
                            )
                            Text(
                                text = if (request.verticalCrs == RtkAltitudeMode.ELLIPSOIDAL.crsTag) {
                                    stringResource(R.string.geo_upload_crs, request.verticalCrs)
                                } else {
                                    stringResource(R.string.geo_upload)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MosaicColors.TextSecondary,
                            )
                        }
                        Text(
                            text = stringResource(R.string.image_summary, request.count, String.format(Locale.US, "%.1f MiB", request.bytes / (1024.0 * 1024.0))),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        when {
                            q.coveredByPlan -> Text(
                                text = stringResource(R.string.plan_included),
                                color = MosaicColors.Lime,
                                fontWeight = FontWeight.Bold,
                            )
                            q.requiresStripeCheckout -> Text(
                                text = stringResource(R.string.quote_stripe,
                                    q.priceEur,
                                    q.walletEur,
                                    q.stripeDueEur
                                ),
                                color = MosaicColors.Amber,
                                fontWeight = FontWeight.SemiBold,
                            )
                            else -> Text(
                                text = stringResource(R.string.quote_wallet,
                                    q.priceEur,
                                    q.walletEur
                                ),
                                color = MosaicColors.Emerald,
                            )
                        }
                        if (q.conditions.isNotBlank()) {
                            Text(q.conditions, style = MaterialTheme.typography.bodySmall, color = MosaicColors.TextSecondary)
                        }
                        if (q.requiresStripeCheckout) {
                            Text(
                                text = stringResource(R.string.checkout_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MosaicColors.TextSecondary,
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(
                        enabled = !busy,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MosaicColors.Lime,
                            contentColor = MosaicColors.OnLime,
                        ),
                        onClick = {
                            prepared = null
                            state.run(app) {
                                require(q.expiresAtMillis > System.currentTimeMillis()) {
                                    Report.QUOTE_EXPIRED.wire
                                }
                                val location = JSONObject().put("mode", request.project.locationMode)
                                request.project.latitude?.let { location.put("latitude", it) }
                                request.project.longitude?.let { location.put("longitude", it) }
                                request.project.horizontalAccuracy?.let { location.put("horizontalAccuracy", it.toDouble()) }
                                request.project.locationTime?.let { location.put("observedAtMillis", it) }
                                val payload = JSONObject()
                                    .put("quoteId", q.id)
                                    .put("files", request.manifest)
                                    .put("projectId", request.target ?: JSONObject.NULL)
                                    .put("title", request.project.title)
                                    .put("description", request.project.description)
                                    .put("scene", request.project.scene.name)
                                    .put("visibility", "private")
                                    .put("location", location)
                                    .put("options", request.options)
                                val job = CloudJob(
                                    id = UUID.randomUUID().toString(),
                                    projectId = request.project.id,
                                    owner = session.ownerKey,
                                    payload = payload.toString(),
                                    totalBytes = request.bytes,
                                    createdAt = System.currentTimeMillis()
                                )
                                app.database.jobs().insert(job)
                                CloudWorker.schedule(app, job.id)
                            }
                        }
                    ) {
                        Text(
                            text = if (q.requiresStripeCheckout) stringResource(R.string.pay_upload) else stringResource(R.string.confirm_process),
                            fontWeight = FontWeight.Bold,
                        )
                    }
                },
                dismissButton = { TextButton(onClick = { prepared = null }) { Text(stringResource(R.string.cancel)) } }
            )
        }

        for (job in jobs) {
            MosaicCard(highlighted = job.control == JobControl.RUN) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MosaicBadge(
                            text = "${job.percent}%",
                            color = if (job.control == JobControl.DONE) MosaicColors.Emerald else MosaicColors.Lime,
                            containerColor = if (job.control == JobControl.DONE) MosaicColors.EmeraldContainer else MosaicColors.LimeContainer,
                        )
                        Text(
                            text = String.format(
                                Locale.US,
                                "%.1f / %.1f MiB",
                                job.uploaded / (1024.0 * 1024.0),
                                job.totalBytes / (1024.0 * 1024.0)
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MosaicColors.TextSecondary,
                        )
                    }
                    Text(reportText(job.status), style = MaterialTheme.typography.titleSmall, color = MosaicColors.TextPrimary)
                    LinearProgressIndicator(
                        progress = { (job.percent / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                        color = MosaicColors.Lime,
                        trackColor = MosaicColors.InputBg,
                    )
                    job.finalCredits?.let { cents ->
                        Text(
                            text = stringResource(R.string.final_price, cents / 100.0),
                            style = MaterialTheme.typography.bodySmall,
                            color = MosaicColors.TextSecondary,
                        )
                    }

                    if (!job.checkoutUrl.isNullOrBlank() && job.control != JobControl.DONE) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MosaicColors.Lime,
                                    contentColor = MosaicColors.OnLime,
                                ),
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(job.checkoutUrl)))
                                    }
                                }
                            ) { Text(stringResource(R.string.pay), fontWeight = FontWeight.Bold) }
                            OutlinedButton(
                                onClick = {
                                    state.run(app) {
                                        app.database.jobs().control(job.id, JobControl.RUN)
                                        CloudWorker.schedule(app, job.id, ExistingWorkPolicy.REPLACE)
                                    }
                                }
                            ) { Text(stringResource(R.string.paid)) }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (job.control == JobControl.RUN) {
                            OutlinedButton(onClick = {
                                state.run(app) { app.database.jobs().control(job.id, JobControl.PAUSE) }
                            }) { Text(stringResource(R.string.pause)) }
                        }
                        if (job.control == JobControl.PAUSE || job.control == JobControl.RUN) {
                            if (job.control == JobControl.PAUSE && job.checkoutUrl.isNullOrBlank()) {
                                Button(
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MosaicColors.Lime,
                                        contentColor = MosaicColors.OnLime,
                                    ),
                                    onClick = {
                                        state.run(app) {
                                            app.database.jobs().control(job.id, JobControl.RUN)
                                            CloudWorker.schedule(app, job.id, ExistingWorkPolicy.REPLACE)
                                        }
                                    }
                                ) { Text(stringResource(R.string.resume), fontWeight = FontWeight.Bold) }
                            }
                            TextButton(onClick = {
                                state.run(app) {
                                    app.database.jobs().control(job.id, JobControl.CANCEL)
                                    CloudWorker.schedule(app, job.id, ExistingWorkPolicy.REPLACE)
                                }
                            }) { Text(stringResource(R.string.cancel), color = MosaicColors.Danger) }
                        }
                        if (job.control == JobControl.DONE && job.status == Report.CLOUD_READY.wire && job.remoteId != null) {
                            Button(
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MosaicColors.Lime,
                                    contentColor = MosaicColors.OnLime,
                                ),
                                onClick = { mosaic = null; publish = job }
                            ) {
                                Text(stringResource(R.string.link_mosaic), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        publish?.let { job ->
            AlertDialog(
                onDismissRequest = { publish = null },
                title = { Text(stringResource(R.string.save_cloud)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.link_hint))
                        if (mosaics.isNotEmpty()) {
                            SelectMenu(
                                mosaic?.name ?: stringResource(R.string.no_mosaic),
                                listOf(null) + mosaics,
                                { it?.name ?: stringResource(R.string.no_mosaic) }
                            ) { mosaic = it }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        enabled = !busy,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MosaicColors.Lime,
                            contentColor = MosaicColors.OnLime,
                        ),
                        onClick = {
                            val mosaicId = mosaic?.id
                            publish = null
                            state.run(app) {
                                api.publish(
                                    session,
                                    checkNotNull(job.remoteId),
                                    "${job.id}-publish-${mosaicId ?: "private"}",
                                    mosaicId
                                )
                                state.message.value = Report.LINKED.wire
                            }
                        }
                    ) { Text(stringResource(R.string.confirm), fontWeight = FontWeight.Bold) }
                },
                dismissButton = { TextButton(onClick = { publish = null }) { Text(stringResource(R.string.close)) } }
            )
        }
    }
}

@Composable
internal fun <T> SelectMenu(label: String, values: List<T>, name: @Composable (T) -> String, select: (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth().height(44.dp),
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, MosaicColors.BorderStrong),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = MosaicColors.InputBg,
                contentColor = MosaicColors.TextPrimary,
            ),
        ) {
            Text(
                text = label,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(Icons.Default.ExpandMore, contentDescription = null, tint = MosaicColors.Lime)
        }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            for (value in values) {
                DropdownMenuItem(
                    text = { Text(name(value)) },
                    onClick = { select(value); expanded = false }
                )
            }
        }
    }
}
