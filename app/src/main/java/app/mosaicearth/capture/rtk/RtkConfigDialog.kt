package app.mosaicearth.capture.rtk

import androidx.compose.ui.res.stringResource
import app.mosaicearth.capture.R
import app.mosaicearth.capture.i18n.Report
import app.mosaicearth.capture.i18n.reportText
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SatelliteAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SettingsInputAntenna
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mosaicearth.capture.ui.MosaicBadge
import app.mosaicearth.capture.ui.MosaicCard
import app.mosaicearth.capture.ui.MosaicColors
import app.mosaicearth.capture.ui.MosaicMetricPill
import app.mosaicearth.capture.ui.MosaicSectionTitle
import app.mosaicearth.capture.ui.MosaicSegmentedBar
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun RtkStatusCard(
    rtk: RtkManager,
    onOpenConfig: () -> Unit,
) {
    val state by rtk.state.collectAsStateWithLifecycle()
    val fix = state.latestFix
    val fixColor = rtkFixColor(state)

    val subtitle = if (fix != null) {
        val base = stringResource(R.string.receiver_accuracy,
            fix.horizontalAccuracyM * 100.0,
            fix.verticalAccuracyM * 100.0,
            fix.satellites,
            state.updateRateHz,
        )
        if (state.settings.ntrip.enabled && state.ntripState != NtripConnectionState.OFF) {
            stringResource(R.string.ntrip_state, base, stringResource(state.ntripState.label))
        } else {
            base
        }
    } else {
        val target = when (state.settings.transportMode) {
            RtkTransportMode.OFF -> stringResource(R.string.rtk_configure)
            RtkTransportMode.BLUETOOTH_SPP -> state.settings.bluetoothName.ifBlank { stringResource(R.string.spp) }
            RtkTransportMode.BLUETOOTH_BLE -> state.settings.bleName.ifBlank { state.settings.bleAddress }.ifBlank { stringResource(R.string.ble) }
            RtkTransportMode.USB_SERIAL -> stringResource(R.string.otg_baud, state.settings.usbBaudRate)
            RtkTransportMode.TCP_LAN -> state.settings.tcpHost.ifBlank { stringResource(R.string.tcp) }
            RtkTransportMode.MOCK_LOCATION -> stringResource(R.string.mock)
        }
        "$target · ${reportText(state.statusMessage)}"
    }

    MosaicCard(highlighted = fix?.fixQuality == RtkFixQuality.RTK_FIX, padding = 14.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(fixColor.copy(alpha = 0.16f))
                        .border(1.dp, fixColor.copy(alpha = 0.45f), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.SettingsInputAntenna,
                        contentDescription = null,
                        tint = fixColor,
                        modifier = Modifier.size(21.dp),
                    )
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.receiver),
                            style = MaterialTheme.typography.titleSmall,
                            color = MosaicColors.TextPrimary,
                        )
                        MosaicBadge(
                            text = stringResource(fix?.fixQuality?.shortLabel ?: state.connectionState.label).uppercase(),
                            color = fixColor,
                            containerColor = fixColor.copy(alpha = 0.14f),
                        )
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MosaicColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(Modifier.width(8.dp))
            OutlinedButton(
                onClick = onOpenConfig,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier.height(34.dp),
                shape = RoundedCornerShape(8.dp),
            ) {
                Text(stringResource(R.string.configure), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RtkConfigDialog(
    rtk: RtkManager,
    onDismiss: () -> Unit,
) {
    val state by rtk.state.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    val settings = state.settings
    val scope = rememberCoroutineScope()

    var activeTab by rememberSaveable { mutableIntStateOf(0) }
    var btGranted by remember { mutableStateOf(rtk.hasBluetoothPermission()) }
    var bleScanGranted by remember { mutableStateOf(rtk.hasBleScanPermission()) }
    var locGranted by remember { mutableStateOf(rtk.hasLocationPermission()) }
    var pairedDevices by remember { mutableStateOf(if (btGranted) rtk.pairedDevices() else emptyList()) }

    val btPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        btGranted = ok || rtk.hasBluetoothPermission()
        if (btGranted) pairedDevices = rtk.pairedDevices()
    }
    val blePermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        btGranted = rtk.hasBluetoothPermission()
        bleScanGranted = rtk.hasBleScanPermission()
        if (bleScanGranted) rtk.startBleScan()
    }
    val locPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        locGranted = ok || rtk.hasLocationPermission()
    }

    var tcpHost by remember(settings.tcpHost) { mutableStateOf(settings.tcpHost) }
    var tcpPortText by remember(settings.tcpPort) { mutableStateOf(settings.tcpPort.toString()) }

    var ntripEnabled by remember(settings.ntrip.enabled) { mutableStateOf(settings.ntrip.enabled) }
    var ntripHost by remember(settings.ntrip.host) { mutableStateOf(settings.ntrip.host) }
    var ntripPortText by remember(settings.ntrip.port) { mutableStateOf(settings.ntrip.port.toString()) }
    var ntripMount by remember(settings.ntrip.mountpoint) { mutableStateOf(settings.ntrip.mountpoint) }
    var ntripUser by remember(settings.ntrip.username) { mutableStateOf(settings.ntrip.username) }
    var ntripPass by remember(settings.ntrip.password) { mutableStateOf(settings.ntrip.password) }
    var ntripUseTls by remember(settings.ntrip.useTls) { mutableStateOf(settings.ntrip.useTls) }
    var ntripSendGga by remember(settings.ntrip.sendGga) { mutableStateOf(settings.ntrip.sendGga) }

    var mountpoints by remember { mutableStateOf<List<NtripMountpoint>>(emptyList()) }
    var loadingMountpoints by remember { mutableStateOf(false) }
    var mountpointsError by remember { mutableStateOf<String?>(null) }

    var upMmText by remember(settings.profile.antennaAboveLensMm) {
        mutableStateOf(settings.profile.antennaAboveLensMm.toInt().toString())
    }
    var rightMmText by remember(settings.profile.lensRightOfAntennaMm) {
        mutableStateOf(settings.profile.lensRightOfAntennaMm.toInt().toString())
    }
    var fwdMmText by remember(settings.profile.lensForwardOfAntennaMm) {
        mutableStateOf(settings.profile.lensForwardOfAntennaMm.toInt().toString())
    }
    var latencyMsText by remember(settings.profile.latencyCompensationMs) {
        mutableStateOf(settings.profile.latencyCompensationMs.toString())
    }
    var customProfileName by remember { mutableStateOf("") }
    var distStepText by remember(settings.distanceStepM) {
        mutableStateOf(String.format(Locale.US, "%.2f", settings.distanceStepM))
    }

    LaunchedEffect(settings.transportMode) {
        if (settings.transportMode == RtkTransportMode.USB_SERIAL) {
            rtk.refreshUsbDevices()
        }
    }

    DisposableEffect(Unit) {
        onDispose { rtk.stopBleScan() }
    }

    fun applyEdits(profileId: String = settings.profile.id, profileName: String = settings.profile.name) {
        val up = upMmText.replace(',', '.').toDoubleOrNull()?.coerceIn(-500.0, 2500.0)
            ?: settings.profile.antennaAboveLensMm
        val right = rightMmText.replace(',', '.').toDoubleOrNull()?.coerceIn(-500.0, 500.0)
            ?: settings.profile.lensRightOfAntennaMm
        val fwd = fwdMmText.replace(',', '.').toDoubleOrNull()?.coerceIn(-500.0, 500.0)
            ?: settings.profile.lensForwardOfAntennaMm
        val latency = latencyMsText.toLongOrNull()?.coerceIn(0L, 1000L)
            ?: settings.profile.latencyCompensationMs
        val step = distStepText.replace(',', '.').toDoubleOrNull()?.coerceIn(0.10, 10.0)
            ?: settings.distanceStepM
        val tcpPort = tcpPortText.toIntOrNull()?.coerceIn(1, 65535) ?: settings.tcpPort
        val nPort = ntripPortText.toIntOrNull()?.coerceIn(1, 65535) ?: settings.ntrip.port
        rtk.updateSettings {
            it.copy(
                tcpHost = tcpHost.trim(),
                tcpPort = tcpPort,
                distanceStepM = step,
                profile = it.profile.copy(
                    id = profileId,
                    name = profileName,
                    antennaAboveLensMm = up,
                    lensRightOfAntennaMm = right,
                    lensForwardOfAntennaMm = fwd,
                    latencyCompensationMs = latency,
                ),
                ntrip = NtripSettings(
                    enabled = ntripEnabled,
                    host = ntripHost.trim(),
                    port = nPort,
                    mountpoint = ntripMount.trim(),
                    username = ntripUser.trim(),
                    password = ntripPass,
                    useTls = ntripUseTls,
                    sendGga = ntripSendGga,
                ),
            )
        }
    }

    val fix = state.latestFix
    val fixColor = rtkFixColor(state)

    AlertDialog(
        onDismissRequest = {
            rtk.stopBleScan()
            applyEdits()
            onDismiss()
        },
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.SatelliteAlt, contentDescription = null, tint = MosaicColors.Lime, modifier = Modifier.size(20.dp))
                    Text(stringResource(R.string.external_receiver), fontSize = 17.sp)
                }
                IconButton(
                    onClick = {
                        rtk.stopBleScan()
                        applyEdits()
                        onDismiss()
                    },
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.close), tint = MosaicColors.TextSecondary)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 500.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MosaicMetricPill(
                        label = stringResource(R.string.fix_status),
                        value = stringResource(fix?.fixQuality?.shortLabel ?: state.connectionState.label),
                        accent = fixColor,
                        modifier = Modifier.weight(1f),
                    )
                    MosaicMetricPill(
                        label = stringResource(R.string.fix_accuracy),
                        value = if (fix != null) {
                            String.format(Locale.US, "%.1f / %.1f cm", fix.horizontalAccuracyM * 100.0, fix.verticalAccuracyM * 100.0)
                        } else "—",
                        accent = if (fix?.fixQuality == RtkFixQuality.RTK_FIX) MosaicColors.Emerald else MosaicColors.TextSecondary,
                        modifier = Modifier.weight(1f),
                    )
                }

                Text(
                    text = reportText(state.statusMessage) + if (fix != null) {
                        stringResource(R.string.satellite_count, fix.satellites, String.format(Locale.US, "%.1f Hz", state.updateRateHz))
                    } else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MosaicColors.TextSecondary,
                )

                MosaicSegmentedBar(
                    options = listOf(
                        stringResource(R.string.connection) to Icons.Default.SettingsInputAntenna,
                        stringResource(R.string.ntrip) to Icons.Default.Wifi,
                        stringResource(R.string.lever_arm) to Icons.Default.Tune,
                    ),
                    selectedIndex = activeTab,
                    onSelect = { activeTab = it },
                )

                when (activeTab) {
                    0 -> {
                        MosaicSectionTitle(stringResource(R.string.connection_type))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (mode in listOf(
                                RtkTransportMode.BLUETOOTH_SPP,
                                RtkTransportMode.BLUETOOTH_BLE,
                                RtkTransportMode.USB_SERIAL,
                                RtkTransportMode.TCP_LAN,
                                RtkTransportMode.MOCK_LOCATION,
                            )) {
                                val icon = when (mode) {
                                    RtkTransportMode.BLUETOOTH_SPP, RtkTransportMode.BLUETOOTH_BLE -> Icons.Default.Bluetooth
                                    RtkTransportMode.USB_SERIAL -> Icons.Default.Usb
                                    RtkTransportMode.TCP_LAN -> Icons.Default.Wifi
                                    RtkTransportMode.MOCK_LOCATION -> Icons.Default.MyLocation
                                    else -> null
                                }
                                FilterChip(
                                    selected = settings.transportMode == mode,
                                    onClick = {
                                        applyEdits()
                                        rtk.updateSettings { it.copy(transportMode = mode) }
                                        if (mode == RtkTransportMode.USB_SERIAL) rtk.refreshUsbDevices()
                                    },
                                    leadingIcon = icon?.let { ic ->
                                        { Icon(ic, contentDescription = null, modifier = Modifier.size(15.dp)) }
                                    },
                                    label = { Text(stringResource(mode.shortLabel), fontSize = 11.5.sp) },
                                )
                            }
                        }

                        when (settings.transportMode) {
                            RtkTransportMode.BLUETOOTH_SPP -> {
                                if (!btGranted && Build.VERSION.SDK_INT >= 31) {
                                    OutlinedButton(
                                        onClick = { btPermLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT) },
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Icon(Icons.Default.Bluetooth, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(stringResource(R.string.allow_bt))
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(stringResource(R.string.paired), style = MaterialTheme.typography.labelMedium, color = MosaicColors.TextSecondary)
                                        TextButton(
                                            onClick = { pairedDevices = rtk.pairedDevices() },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        ) {
                                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(stringResource(R.string.refresh), fontSize = 12.sp)
                                        }
                                    }
                                    if (pairedDevices.isEmpty()) {
                                        Text(
                                            text = stringResource(R.string.no_paired),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MosaicColors.Amber,
                                        )
                                    } else {
                                        for ((name, addr) in pairedDevices) {
                                            val selected = settings.bluetoothAddress.equals(addr, ignoreCase = true) ||
                                                (settings.bluetoothAddress.isBlank() && GnssDeviceHeuristics.isLikelyGnssName(name))
                                            DeviceChoiceRow(
                                                title = name,
                                                subtitle = addr,
                                                selected = selected,
                                                onClick = {
                                                    rtk.updateSettings { it.copy(bluetoothAddress = addr, bluetoothName = name) }
                                                },
                                            )
                                        }
                                    }
                                }
                            }

                            RtkTransportMode.BLUETOOTH_BLE -> {
                                if (!bleScanGranted) {
                                    OutlinedButton(
                                        onClick = {
                                            val perms = if (Build.VERSION.SDK_INT >= 31) {
                                                arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
                                            } else {
                                                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
                                            }
                                            blePermLauncher.launch(perms)
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Icon(Icons.Default.Bluetooth, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(stringResource(R.string.allow_scan))
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = { if (state.bleScanning) rtk.stopBleScan() else rtk.startBleScan() },
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(if (state.bleScanning) stringResource(R.string.scanning) else stringResource(R.string.scan))
                                    }
                                    if (state.bleDevices.isEmpty()) {
                                        Text(
                                            text = if (settings.bleAddress.isNotBlank()) {
                                                stringResource(R.string.ble_selected, settings.bleName.ifBlank { settings.bleAddress }, settings.bleAddress)
                                            } else {
                                                stringResource(R.string.ble_hint)
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MosaicColors.TextSecondary,
                                        )
                                    } else {
                                        for (dev in state.bleDevices.take(8)) {
                                            val selected = settings.bleAddress.equals(dev.address, ignoreCase = true)
                                            DeviceChoiceRow(
                                                title = dev.name,
                                                subtitle = "${dev.address} · ${dev.rssi} dBm",
                                                selected = selected,
                                                onClick = {
                                                    rtk.stopBleScan()
                                                    rtk.updateSettings { it.copy(bleAddress = dev.address, bleName = dev.name) }
                                                },
                                            )
                                        }
                                    }
                                }
                            }

                            RtkTransportMode.USB_SERIAL -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(stringResource(R.string.usb_receivers), style = MaterialTheme.typography.labelMedium, color = MosaicColors.TextSecondary)
                                    TextButton(
                                        onClick = { rtk.refreshUsbDevices() },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(stringResource(R.string.usb_detect), fontSize = 12.sp)
                                    }
                                }
                                if (state.usbDevices.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.usb_hint),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MosaicColors.Amber,
                                    )
                                } else {
                                    for (usb in state.usbDevices) {
                                        val selected = settings.usbDeviceName == usb.deviceName ||
                                            (settings.usbDeviceName.isBlank() && state.usbDevices.firstOrNull()?.deviceName == usb.deviceName)
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            DeviceChoiceRow(
                                                title = usb.displayName,
                                                subtitle = "${reportText(usb.driverName)} · VID ${String.format("%04X", usb.vendorId)} PID ${String.format("%04X", usb.productId)}",
                                                selected = selected,
                                                onClick = { rtk.updateSettings { it.copy(usbDeviceName = usb.deviceName) } },
                                            )
                                            if (selected && !usb.hasPermission) {
                                                OutlinedButton(
                                                    onClick = { rtk.requestUsbPermission(usb.deviceName) {} },
                                                    modifier = Modifier.fillMaxWidth(),
                                                ) {
                                                    Text(stringResource(R.string.usb_authorize, usb.displayName))
                                                }
                                            }
                                        }
                                    }
                                }
                                Text(stringResource(R.string.baud), style = MaterialTheme.typography.labelSmall, color = MosaicColors.TextSecondary)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    for (baud in UsbSerialProtocol.SUPPORTED_BAUD_RATES) {
                                        FilterChip(
                                            selected = settings.usbBaudRate == baud,
                                            onClick = { rtk.updateSettings { it.copy(usbBaudRate = baud) } },
                                            label = { Text("$baud", fontSize = 11.sp) },
                                        )
                                    }
                                }
                            }

                            RtkTransportMode.TCP_LAN -> {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = tcpHost,
                                        onValueChange = { tcpHost = it },
                                        label = { Text(stringResource(R.string.host)) },
                                        placeholder = { Text("192.168.4.1") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1.7f),
                                    )
                                    OutlinedTextField(
                                        value = tcpPortText,
                                        onValueChange = { tcpPortText = it.filter(Char::isDigit).take(5) },
                                        label = { Text(stringResource(R.string.port)) },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }

                            RtkTransportMode.MOCK_LOCATION -> {
                                if (!locGranted) {
                                    OutlinedButton(
                                        onClick = { locPermLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION) },
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(stringResource(R.string.allow_location))
                                    }
                                }
                                Text(
                                    text = stringResource(R.string.mock_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MosaicColors.TextSecondary,
                                )
                            }

                            RtkTransportMode.OFF -> Unit
                        }

                        val active = state.connectionState == RtkConnectionState.CONNECTED ||
                            state.connectionState == RtkConnectionState.CONNECTING
                        Button(
                            onClick = {
                                applyEdits()
                                if (active) rtk.disconnect() else rtk.connect()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (active) MosaicColors.Danger else MosaicColors.Lime,
                                contentColor = if (active) Color.White else MosaicColors.OnLime,
                            ),
                        ) {
                            Text(
                                text = if (active) stringResource(R.string.disconnect) else stringResource(R.string.connect),
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }

                    1 -> {
                        Text(
                            text = stringResource(R.string.rtcm_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MosaicColors.TextSecondary,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.ntrip_client), style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = reportText(state.ntripStatus),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = when (state.ntripState) {
                                        NtripConnectionState.CONNECTED -> MosaicColors.Emerald
                                        NtripConnectionState.ERROR -> MosaicColors.Danger
                                        NtripConnectionState.CONNECTING -> MosaicColors.Amber
                                        NtripConnectionState.OFF -> MosaicColors.TextMuted
                                    },
                                )
                            }
                            Switch(
                                checked = ntripEnabled,
                                onCheckedChange = { v ->
                                    ntripEnabled = v
                                    applyEdits()
                                },
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = ntripHost,
                                onValueChange = { ntripHost = it },
                                label = { Text(stringResource(R.string.caster)) },
                                placeholder = { Text("ntrip.icgc.cat") },
                                singleLine = true,
                                modifier = Modifier.weight(1.8f),
                            )
                            OutlinedTextField(
                                value = ntripPortText,
                                onValueChange = { ntripPortText = it.filter(Char::isDigit).take(5) },
                                label = { Text(stringResource(R.string.port)) },
                                singleLine = true,
                                modifier = Modifier.weight(0.9f),
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedButton(
                                enabled = !loadingMountpoints && ntripHost.isNotBlank(),
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    loadingMountpoints = true
                                    mountpointsError = null
                                    val port = ntripPortText.toIntOrNull()?.coerceIn(1, 65535) ?: 2101
                                    scope.launch {
                                        try {
                                            mountpoints = rtk.fetchNtripMountpoints(ntripHost, port, ntripUseTls)
                                            if (mountpoints.isEmpty()) mountpointsError = Report.NO_MOUNTPOINTS.wire
                                        } catch (e: Exception) {
                                            mountpointsError = e.message ?: Report.TABLE_FAILED.wire
                                        } finally {
                                            loadingMountpoints = false
                                        }
                                    }
                                },
                            ) {
                                Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (loadingMountpoints) stringResource(R.string.loading) else stringResource(R.string.search_mountpoints))
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("TLS", style = MaterialTheme.typography.bodySmall)
                                Spacer(Modifier.width(4.dp))
                                Switch(checked = ntripUseTls, onCheckedChange = { ntripUseTls = it })
                            }
                        }

                        if (mountpointsError != null) {
                            Text(reportText(mountpointsError!!), style = MaterialTheme.typography.bodySmall, color = MosaicColors.Amber)
                        }

                        if (mountpoints.isNotEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 150.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .border(1.dp, MosaicColors.BorderSubtle, RoundedCornerShape(8.dp))
                                    .verticalScroll(rememberScrollState())
                                    .padding(4.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                for (mp in mountpoints.take(25)) {
                                    val distStr = mp.distanceKm?.let { String.format(Locale.US, " · %.1f km", it) }.orEmpty()
                                    val vrsTag = if (mp.nmeaRequired) " · VRS" else ""
                                    DeviceChoiceRow(
                                        title = mp.name,
                                        subtitle = "${mp.format.ifBlank { "RTCM" }} · ${mp.navSystem}$vrsTag$distStr",
                                        selected = ntripMount.equals(mp.name, ignoreCase = true),
                                        onClick = {
                                            ntripMount = mp.name
                                            if (mp.nmeaRequired) ntripSendGga = true
                                        },
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = ntripMount,
                            onValueChange = { ntripMount = it },
                            label = { Text(stringResource(R.string.mountpoint)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = ntripUser,
                                onValueChange = { ntripUser = it },
                                label = { Text(stringResource(R.string.username)) },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = ntripPass,
                                onValueChange = { ntripPass = it },
                                label = { Text(stringResource(R.string.password)) },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(stringResource(R.string.send_gga), style = MaterialTheme.typography.bodySmall)
                            Switch(checked = ntripSendGga, onCheckedChange = { ntripSendGga = it })
                        }
                    }

                    2 -> {
                        MosaicSectionTitle(stringResource(R.string.lever_profile))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (preset in LeverArmProfile.PRESETS) {
                                FilterChip(
                                    selected = settings.profile.id == preset.id,
                                    onClick = {
                                        upMmText = preset.antennaAboveLensMm.toInt().toString()
                                        rightMmText = preset.lensRightOfAntennaMm.toInt().toString()
                                        fwdMmText = preset.lensForwardOfAntennaMm.toInt().toString()
                                        latencyMsText = preset.latencyCompensationMs.toString()
                                        applyEdits(preset.id, preset.name)
                                    },
                                    label = { Text(reportText(preset.name), fontSize = 11.5.sp) },
                                )
                            }
                            for (custom in settings.savedProfiles) {
                                FilterChip(
                                    selected = settings.profile.id == custom.id,
                                    onClick = {
                                        upMmText = custom.antennaAboveLensMm.toInt().toString()
                                        rightMmText = custom.lensRightOfAntennaMm.toInt().toString()
                                        fwdMmText = custom.lensForwardOfAntennaMm.toInt().toString()
                                        latencyMsText = custom.latencyCompensationMs.toString()
                                        applyEdits(custom.id, custom.name)
                                    },
                                    label = { Text(custom.name, fontSize = 11.5.sp) },
                                    trailingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = stringResource(R.string.delete_profile),
                                            modifier = Modifier
                                                .size(15.dp)
                                                .clickable { rtk.deleteCustomProfile(custom.id) },
                                        )
                                    },
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(
                                value = upMmText,
                                onValueChange = { upMmText = it },
                                label = { Text(stringResource(R.string.up_mm)) },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = rightMmText,
                                onValueChange = { rightMmText = it },
                                label = { Text(stringResource(R.string.right_mm)) },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = fwdMmText,
                                onValueChange = { fwdMmText = it },
                                label = { Text(stringResource(R.string.forward_mm)) },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = latencyMsText,
                                onValueChange = { latencyMsText = it.filter(Char::isDigit).take(4) },
                                label = { Text(stringResource(R.string.latency)) },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = customProfileName,
                                onValueChange = { customProfileName = it.take(40) },
                                label = { Text(stringResource(R.string.profile_name)) },
                                placeholder = { Text(stringResource(R.string.my_phone)) },
                                singleLine = true,
                                modifier = Modifier.weight(1.6f),
                            )
                            IconButton(
                                onClick = {
                                    val up = upMmText.replace(',', '.').toDoubleOrNull()?.coerceIn(-500.0, 2500.0) ?: 0.0
                                    val right = rightMmText.replace(',', '.').toDoubleOrNull()?.coerceIn(-500.0, 500.0) ?: 0.0
                                    val fwd = fwdMmText.replace(',', '.').toDoubleOrNull()?.coerceIn(-500.0, 500.0) ?: 0.0
                                    val lat = latencyMsText.toLongOrNull()?.coerceIn(0L, 1000L) ?: 80L
                                    val label = customProfileName.trim().ifBlank { context.getString(R.string.profile_auto, up.toInt(), fwd.toInt()) }
                                    rtk.saveCustomProfile(
                                        LeverArmProfile(
                                            id = "custom_${System.currentTimeMillis()}",
                                            name = label,
                                            antennaAboveLensMm = up,
                                            lensRightOfAntennaMm = right,
                                            lensForwardOfAntennaMm = fwd,
                                            latencyCompensationMs = lat,
                                        )
                                    )
                                    customProfileName = ""
                                },
                            ) {
                                Icon(Icons.Default.Save, contentDescription = stringResource(R.string.save_profile), tint = MosaicColors.Lime)
                            }
                        }

                        MosaicSectionTitle(stringResource(R.string.height_shutter))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (mode in RtkAltitudeMode.entries) {
                                FilterChip(
                                    selected = settings.altitudeMode == mode,
                                    onClick = { rtk.updateSettings { it.copy(altitudeMode = mode) } },
                                    label = { Text(stringResource(mode.label), fontSize = 11.5.sp) },
                                )
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = distStepText,
                                onValueChange = { distStepText = it },
                                label = { Text(stringResource(R.string.auto_step)) },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            Row(
                                modifier = Modifier.weight(1.4f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(stringResource(R.string.fixed_required), style = MaterialTheme.typography.bodySmall)
                                Switch(
                                    checked = settings.requireFixForAuto,
                                    onCheckedChange = { v -> rtk.updateSettings { it.copy(requireFixForAuto = v) } },
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    rtk.stopBleScan()
                    applyEdits()
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MosaicColors.Lime,
                    contentColor = MosaicColors.OnLime,
                ),
            ) { Text(stringResource(R.string.save_close), fontWeight = FontWeight.Bold) }
        },
    )
}

@Composable
private fun DeviceChoiceRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) MosaicColors.LimeContainer else MosaicColors.InputBg)
            .border(1.dp, if (selected) MosaicColors.Lime else MosaicColors.BorderSubtle, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MosaicColors.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (selected) {
            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MosaicColors.Lime, modifier = Modifier.size(18.dp))
        }
    }
}

fun rtkFixColor(state: RtkUiState): Color {
    val fix = state.latestFix
    if (state.connectionState == RtkConnectionState.ERROR) return MosaicColors.Danger
    if (state.connectionState != RtkConnectionState.CONNECTED || fix == null) return MosaicColors.TextMuted
    return when (fix.fixQuality) {
        RtkFixQuality.RTK_FIX -> MosaicColors.Emerald
        RtkFixQuality.RTK_FLOAT -> MosaicColors.Amber
        RtkFixQuality.DGPS, RtkFixQuality.PPS -> MosaicColors.Sky
        RtkFixQuality.SINGLE, RtkFixQuality.ESTIMATED -> MosaicColors.Amber
        RtkFixQuality.NO_FIX -> MosaicColors.Danger
    }
}
