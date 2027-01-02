package app.mosaicearth.capture.depth

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import app.mosaicearth.capture.R
import app.mosaicearth.capture.ui.MosaicBadge
import app.mosaicearth.capture.ui.MosaicCard
import app.mosaicearth.capture.ui.MosaicColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Device card that probes for LiDAR-class depth cameras (Camera2 DEPTH_OUTPUT)
 * and optionally captures one DEPTH16 frame to prove that the sensor streams.
 */
@Composable
fun DepthSensorCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var scan by remember { mutableStateOf<DepthScan?>(null) }
    var scanning by remember { mutableStateOf(true) }
    var scanError by remember { mutableStateOf<String?>(null) }
    var scanTick by remember { mutableIntStateOf(0) }
    var captureBusy by remember { mutableStateOf(false) }
    var captureError by remember { mutableStateOf<String?>(null) }
    var stats by remember { mutableStateOf<DepthFrameStats?>(null) }
    var captureTick by remember { mutableIntStateOf(0) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) captureTick += 1
        else captureError = context.getString(R.string.depth_sensor_permission)
    }

    LaunchedEffect(scanTick) {
        scanning = true
        scanError = null
        val result = withContext(Dispatchers.IO) {
            runCatching { DepthProbe.scan(context) }
        }
        result.onSuccess { scan = it }
            .onFailure { scanError = it.message ?: it.javaClass.simpleName }
        scanning = false
    }

    LaunchedEffect(captureTick) {
        if (captureTick == 0) return@LaunchedEffect
        val camera = scan?.depthCameras?.firstOrNull() ?: return@LaunchedEffect
        captureBusy = true
        captureError = null
        stats = null
        val result = withContext(Dispatchers.IO) {
            runCatching { DepthProbe.capture(context, camera.id) }
        }
        result.onSuccess { stats = it }
            .onFailure { captureError = it.message ?: it.javaClass.simpleName }
        captureBusy = false
    }

    val current = scan
    val status = when {
        scanning -> stringResource(R.string.depth_sensor_scanning)
        current != null && current.hasDepthSensor ->
            stringResource(R.string.depth_sensor_found, current.depthCameras.size.toString())
        else -> stringResource(R.string.depth_sensor_none)
    }

    MosaicCard(modifier = modifier, padding = 14.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MosaicColors.Sky.copy(alpha = 0.16f))
                        .border(1.dp, MosaicColors.Sky.copy(alpha = 0.45f), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Default.Sensors,
                        contentDescription = null,
                        tint = MosaicColors.Sky,
                        modifier = Modifier.size(21.dp),
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        stringResource(R.string.depth_sensor_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MosaicColors.TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        status,
                        style = MaterialTheme.typography.bodySmall,
                        color = MosaicColors.TextSecondary,
                    )
                }
                if (current?.hasDepthSensor == true) {
                    MosaicBadge(
                        text = "ToF",
                        color = MosaicColors.Sky,
                        containerColor = MosaicColors.Sky.copy(alpha = 0.14f),
                    )
                }
            }

            scanError?.let { error ->
                Text(
                    stringResource(R.string.depth_sensor_scan_failed, error),
                    style = MaterialTheme.typography.bodySmall,
                    color = MosaicColors.Danger,
                )
            }

            current?.depthCameras?.forEach { camera ->
                val facing = stringResource(
                    when (camera.facing) {
                        DepthProbe.FACING_BACK -> R.string.depth_sensor_facing_back
                        DepthProbe.FACING_FRONT -> R.string.depth_sensor_facing_front
                        else -> R.string.depth_sensor_facing_other
                    }
                )
                val sizes = camera.depth16Sizes.joinToString(" / ").ifEmpty { "-" }
                val details = if (camera.supportsPointCloud) {
                    stringResource(R.string.depth_sensor_details, camera.id, facing, sizes) +
                        " · " + stringResource(R.string.depth_sensor_point_cloud)
                } else {
                    stringResource(R.string.depth_sensor_details, camera.id, facing, sizes)
                }
                Text(
                    details,
                    style = MaterialTheme.typography.bodySmall,
                    color = MosaicColors.TextSecondary,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        stats = null
                        captureError = null
                        scanTick += 1
                    },
                    enabled = !scanning && !captureBusy,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text(
                        stringResource(R.string.depth_sensor_rescan),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Button(
                    onClick = {
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA)
                            != PackageManager.PERMISSION_GRANTED
                        ) {
                            permissionLauncher.launch(Manifest.permission.CAMERA)
                        } else {
                            captureTick += 1
                        }
                    },
                    enabled = current?.hasDepthSensor == true && !captureBusy,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text(
                        stringResource(
                            if (captureBusy) R.string.depth_sensor_capturing
                            else R.string.depth_sensor_capture
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            stats?.let { frame ->
                val ratio = String.format(Locale.US, "%.0f%%", frame.validRatio * 100f)
                Text(
                    stringResource(
                        R.string.depth_sensor_result,
                        frame.width.toString(),
                        frame.height.toString(),
                        ratio,
                        frame.medianMm.toString(),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MosaicColors.TextPrimary,
                )
            }

            captureError?.let { error ->
                Text(
                    stringResource(R.string.depth_sensor_failed, error),
                    style = MaterialTheme.typography.bodySmall,
                    color = MosaicColors.Danger,
                )
            }
        }
    }
}
