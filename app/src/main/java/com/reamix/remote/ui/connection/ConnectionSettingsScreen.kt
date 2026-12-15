package com.reamix.remote.ui.connection

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.ui.platform.LocalContext
import com.reamix.remote.data.model.ConnectionMode
import com.reamix.remote.data.network.UsbTetherScanResult
import com.reamix.remote.ui.mixer.BridgeScriptHelper
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.painterResource
import com.reamix.remote.BuildConfig
import com.reamix.remote.R
import com.reamix.remote.data.model.AppSettings
import com.reamix.remote.data.model.ConnectionProfile
import com.reamix.remote.data.model.ConnectionTestResult
import com.reamix.remote.data.model.RecordingStopBehavior
import com.reamix.remote.ui.theme.RackHexScrew
import com.reamix.remote.ui.theme.StudioColors
import com.reamix.remote.ui.theme.brushedAluminumSurface
import com.reamix.remote.ui.theme.consoleEdgePadding
import com.reamix.remote.viewmodel.MixerUiState
import com.reamix.remote.viewmodel.MixerViewModel
import java.util.UUID

@Composable
fun ConnectionSettingsScreen(
    uiState: MixerUiState,
    viewModel: MixerViewModel,
    modifier: Modifier = Modifier
) {
    val configuration = LocalConfiguration.current
    val isWideLayout = configuration.screenWidthDp >= 720
    val context = LocalContext.current

    var label by rememberSaveable(uiState.activeProfile.id) { mutableStateOf(uiState.activeProfile.label) }
    var host by rememberSaveable(uiState.activeProfile.id) { mutableStateOf(uiState.activeProfile.host) }
    var portText by rememberSaveable(uiState.activeProfile.id) { mutableStateOf(uiState.activeProfile.port.toString()) }
    var username by rememberSaveable(uiState.activeProfile.id) { mutableStateOf(uiState.activeProfile.username) }
    var password by rememberSaveable(uiState.activeProfile.id) { mutableStateOf(uiState.activeProfile.password) }
    var showPassword by rememberSaveable { mutableStateOf(false) }
    var editingProfileId by rememberSaveable(uiState.activeProfile.id) { mutableStateOf(uiState.activeProfile.id) }
    var showQrScanner by rememberSaveable { mutableStateOf(false) }
    var cameraPermissionMessage by remember { mutableStateOf<String?>(null) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            cameraPermissionMessage = null
            showQrScanner = true
        } else {
            cameraPermissionMessage = "Camera permission is required to scan the ReaMix PC Companion QR code."
        }
    }

    fun requestOpenQrScanner() {
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPermission) {
            cameraPermissionMessage = null
            showQrScanner = true
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    fun buildFormProfile(): ConnectionProfile = ConnectionProfile(
        id = editingProfileId.ifBlank { UUID.randomUUID().toString() },
        label = label.trim().ifEmpty { host.trim().ifEmpty { "Studio PC" } },
        host = host.trim(),
        port = portText.trim().toIntOrNull()?.coerceIn(1, 65535) ?: 8080,
        username = username.trim(),
        password = password
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(StudioColors.Background)
            .consoleEdgePadding(includeIme = true)
    ) {
        // Top Brushed-Aluminum Rack Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .brushedAluminumSurface(cornerRadius = 0.dp)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RackHexScrew(size = 7.dp)
            IconButton(onClick = viewModel::openMixerScreen) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back to Mixer",
                    tint = StudioColors.TextPrimary
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Image(
                painter = painterResource(id = R.drawable.reamix_logo),
                contentDescription = "ReaMix Logo",
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(8.dp))
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Connection & Console Settings",
                    color = StudioColors.TextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "ReaMix Remote  •  Analog Console & REAPER WebRC",
                    color = StudioColors.LedAmber,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
            RackHexScrew(size = 7.dp)
        }

        // Scrollable Content (2 columns on Landscape/Tablet, 1 column on Portrait)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (isWideLayout) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier.weight(1.1f),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        ConnectionModeCard(
                            uiState = uiState,
                            portText = portText,
                            onSelectMode = viewModel::setConnectionMode,
                            onUsbTurboPollingChange = viewModel::updateUsbTurboPollingMs,
                            onAutoFallbackChange = viewModel::updateAutoFallbackToWifi,
                            onUsbTetherHostChange = viewModel::updateUsbTetherHost,
                            onScanUsbTether = viewModel::scanUsbTetherNetwork,
                            onTestUsbConnection = { viewModel.testActiveModeConnection(buildFormProfile()) },
                            onConnectNow = { viewModel.connectWithProfile(buildFormProfile(), saveToList = false) }
                        )

                        ConnectionFormCard(
                            label = label,
                            onLabelChange = { label = it },
                            host = host,
                            onHostChange = { host = it },
                            portText = portText,
                            onPortChange = { portText = it.filter { ch -> ch.isDigit() }.take(5) },
                            username = username,
                            onUsernameChange = { username = it },
                            password = password,
                            onPasswordChange = { password = it },
                            showPassword = showPassword,
                            onToggleShowPassword = { showPassword = !showPassword },
                            isTesting = uiState.isTestingConnection,
                            testResult = uiState.connectionTestResult,
                            cameraPermissionMessage = cameraPermissionMessage,
                            onScanQrClick = { requestOpenQrScanner() },
                            onTestConnection = { viewModel.testActiveModeConnection(buildFormProfile()) },
                            onSaveProfile = {
                                val newProfile = buildFormProfile().copy(id = UUID.randomUUID().toString())
                                viewModel.saveProfileOnly(newProfile)
                            },
                            onConnect = { viewModel.connectWithProfile(buildFormProfile(), saveToList = true) }
                        )

                        SavedProfilesCard(
                            profiles = uiState.savedProfiles,
                            activeHost = uiState.activeProfile.cleanHost,
                            activePort = uiState.activeProfile.port,
                            onSelectProfile = { profile ->
                                editingProfileId = profile.id
                                label = profile.label
                                host = profile.host
                                portText = profile.port.toString()
                                username = profile.username
                                password = profile.password
                            },
                            onConnectProfile = { profile ->
                                viewModel.connectWithProfile(profile, saveToList = false)
                            },
                            onDeleteProfile = { profile ->
                                viewModel.deleteSavedProfile(profile.id)
                            }
                        )
                    }

                    Column(
                        modifier = Modifier.weight(0.9f),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        ConsolePreferencesCard(
                            settings = uiState.settings,
                            onKeepScreenOnChange = viewModel::updateKeepScreenOn,
                            onFullscreenImmersiveChange = viewModel::updateFullscreenImmersive,
                            onPollingIntervalChange = viewModel::updatePollingIntervalMs,
                            onPinMasterChange = viewModel::updatePinMasterFader,
                            onShowDbScaleChange = viewModel::updateShowDbScale,
                            onHapticFeedbackChange = viewModel::updateHapticFeedback,
                            onRecordingStopBehaviorChange = viewModel::updateRecordingStopBehavior
                        )

                        ReaperSetupGuideCard(
                            isBridgeOnline = uiState.bridgeState.isOnline
                        )

                        AboutAndLegalCard()
                    }
                }
            } else {
                ConnectionModeCard(
                    uiState = uiState,
                    portText = portText,
                    onSelectMode = viewModel::setConnectionMode,
                    onUsbTurboPollingChange = viewModel::updateUsbTurboPollingMs,
                    onAutoFallbackChange = viewModel::updateAutoFallbackToWifi,
                    onUsbTetherHostChange = viewModel::updateUsbTetherHost,
                    onScanUsbTether = viewModel::scanUsbTetherNetwork,
                    onTestUsbConnection = { viewModel.testActiveModeConnection(buildFormProfile()) },
                    onConnectNow = { viewModel.connectWithProfile(buildFormProfile(), saveToList = false) }
                )

                ConnectionFormCard(
                    label = label,
                    onLabelChange = { label = it },
                    host = host,
                    onHostChange = { host = it },
                    portText = portText,
                    onPortChange = { portText = it.filter { ch -> ch.isDigit() }.take(5) },
                    username = username,
                    onUsernameChange = { username = it },
                    password = password,
                    onPasswordChange = { password = it },
                    showPassword = showPassword,
                    onToggleShowPassword = { showPassword = !showPassword },
                    isTesting = uiState.isTestingConnection,
                    testResult = uiState.connectionTestResult,
                    cameraPermissionMessage = cameraPermissionMessage,
                    onScanQrClick = { requestOpenQrScanner() },
                    onTestConnection = { viewModel.testActiveModeConnection(buildFormProfile()) },
                    onSaveProfile = {
                        val newProfile = buildFormProfile().copy(id = UUID.randomUUID().toString())
                        viewModel.saveProfileOnly(newProfile)
                    },
                    onConnect = { viewModel.connectWithProfile(buildFormProfile(), saveToList = true) }
                )

                SavedProfilesCard(
                    profiles = uiState.savedProfiles,
                    activeHost = uiState.activeProfile.cleanHost,
                    activePort = uiState.activeProfile.port,
                    onSelectProfile = { profile ->
                        editingProfileId = profile.id
                        label = profile.label
                        host = profile.host
                        portText = profile.port.toString()
                        username = profile.username
                        password = profile.password
                    },
                    onConnectProfile = { profile ->
                        viewModel.connectWithProfile(profile, saveToList = false)
                    },
                    onDeleteProfile = { profile ->
                        viewModel.deleteSavedProfile(profile.id)
                    }
                )

                ConsolePreferencesCard(
                    settings = uiState.settings,
                    onKeepScreenOnChange = viewModel::updateKeepScreenOn,
                    onFullscreenImmersiveChange = viewModel::updateFullscreenImmersive,
                    onPollingIntervalChange = viewModel::updatePollingIntervalMs,
                    onPinMasterChange = viewModel::updatePinMasterFader,
                    onShowDbScaleChange = viewModel::updateShowDbScale,
                    onHapticFeedbackChange = viewModel::updateHapticFeedback,
                    onRecordingStopBehaviorChange = viewModel::updateRecordingStopBehavior
                )

                ReaperSetupGuideCard(
                    isBridgeOnline = uiState.bridgeState.isOnline
                )

                AboutAndLegalCard()
            }
        }
    }

    if (showQrScanner) {
        QrScannerOverlay(
            onQrConfigScanned = { config ->
                showQrScanner = false
                cameraPermissionMessage = null
                label = "PC (${config.host})"
                host = config.host
                portText = config.port.toString()
                username = config.username
                password = config.password
                viewModel.connectFromQrScan(config)
            },
            onDismiss = { showQrScanner = false }
        )
    }
}

@Composable
private fun ConnectionModeCard(
    uiState: MixerUiState,
    portText: String,
    onSelectMode: (ConnectionMode) -> Unit,
    onUsbTurboPollingChange: (Long) -> Unit,
    onAutoFallbackChange: (Boolean) -> Unit,
    onUsbTetherHostChange: (String) -> Unit,
    onScanUsbTether: () -> Unit,
    onTestUsbConnection: () -> Unit,
    onConnectNow: () -> Unit
) {
    val context = LocalContext.current
    val selectedMode = uiState.settings.connectionMode
    val portDisplay = portText.trim().toIntOrNull()?.coerceIn(1, 65535) ?: 8080
    var showUsbGuide by remember { mutableStateOf(false) }

    StudioCard(title = "CONNECTION MODE (WI-FI OR OPTIONAL USB)") {
        // 3-way Mode Selector
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ModeChoiceChip(
                label = "Wi-Fi LAN",
                icon = Icons.Default.Wifi,
                selected = selectedMode == ConnectionMode.WIFI,
                onClick = { onSelectMode(ConnectionMode.WIFI) },
                modifier = Modifier.weight(1f)
            )
            ModeChoiceChip(
                label = "USB (ADB)",
                icon = Icons.Default.Usb,
                selected = selectedMode == ConnectionMode.USB_ADB,
                onClick = { onSelectMode(ConnectionMode.USB_ADB) },
                modifier = Modifier.weight(1f)
            )
            ModeChoiceChip(
                label = "USB Tether",
                icon = Icons.Default.Usb,
                selected = selectedMode == ConnectionMode.USB_TETHER,
                onClick = { onSelectMode(ConnectionMode.USB_TETHER) },
                modifier = Modifier.weight(1f)
            )
        }

        if (uiState.isFallbackToWifiActive && selectedMode.isUsb) {
            Text(
                text = "Auto-Fallback Active: USB disconnected, currently using Wi-Fi (${uiState.activeProfile.displayEndpoint}). Reconnect USB cable and tap Connect to resume USB.",
                color = StudioColors.SoloActive,
                fontSize = 11.sp
            )
        }

        if (selectedMode == ConnectionMode.USB_ADB) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(StudioColors.ElevatedSurface)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "ADB Reverse Tunnel Target: 127.0.0.1:$portDisplay",
                    color = StudioColors.SelectedAccent,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Fastest wired mode (~2–5 ms RTT, zero Wi-Fi jitter, works even in Airplane Mode). Run pc_tools/Start_ReaMix_USB.bat (Windows) or Start_ReaMix_USB.sh (macOS/Linux) on your PC.",
                    color = StudioColors.TextSecondary,
                    fontSize = 11.5.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onTestUsbConnection,
                        enabled = !uiState.isTestingConnection,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Test USB", color = StudioColors.TextPrimary, fontSize = 12.sp)
                    }
                    Button(
                        onClick = onConnectNow,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = StudioColors.SelectedAccent,
                            contentColor = Color(0xFF001F24)
                        ),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Connect USB", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }

        if (selectedMode == ConnectionMode.USB_TETHER) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(StudioColors.ElevatedSurface)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Direct USB Tethering LAN (No ADB Needed)",
                    color = StudioColors.SelectedAccent,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )

                OutlinedTextField(
                    value = uiState.settings.usbTetherHost,
                    onValueChange = onUsbTetherHostChange,
                    label = { Text("USB Peer PC IP (Auto-discovered or Manual)") },
                    placeholder = { Text("e.g., 192.168.42.100") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = StudioColors.SelectedAccent,
                        unfocusedBorderColor = StudioColors.Border,
                        focusedTextColor = StudioColors.TextPrimary,
                        unfocusedTextColor = StudioColors.TextPrimary,
                        focusedLabelColor = StudioColors.SelectedAccent,
                        unfocusedLabelColor = StudioColors.TextSecondary,
                        cursorColor = StudioColors.SelectedAccent
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val opened = runCatching {
                                val tetherIntent = Intent().apply {
                                    setClassName("com.android.settings", "com.android.settings.TetherSettings")
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(tetherIntent)
                                true
                            }.getOrElse {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_WIRELESS_SETTINGS).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                    )
                                    true
                                }.getOrDefault(false)
                            }
                            if (!opened) {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_SETTINGS).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                    )
                                }
                            }
                        },
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = null, tint = StudioColors.TextSecondary, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("USB Tether Settings", color = StudioColors.TextPrimary, fontSize = 11.sp, maxLines = 1)
                    }

                    Button(
                        onClick = onScanUsbTether,
                        enabled = !uiState.isScanningUsbTether,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = StudioColors.SelectedAccent,
                            contentColor = Color(0xFF001F24)
                        ),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (uiState.isScanningUsbTether) {
                            CircularProgressIndicator(
                                color = Color(0xFF001F24),
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(15.dp)
                            )
                        } else {
                            Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(15.dp))
                        }
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (uiState.isScanningUsbTether) "Scanning..." else "Scan USB PC",
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.5.sp
                        )
                    }
                }

                uiState.usbTetherScanResult?.let { scan ->
                    val (scanColor, scanMsg) = when (scan) {
                        is UsbTetherScanResult.Found -> StudioColors.Connected to
                            "Found REAPER on ${scan.pcHostIp} via ${scan.interfaceName} (${scan.latencyMs} ms, ${scan.trackCount} tracks)."
                        is UsbTetherScanResult.NoUsbInterface -> StudioColors.SoloActive to scan.message
                        is UsbTetherScanResult.NoReaperFound -> StudioColors.Disconnected to scan.message
                    }
                    Text(
                        text = scanMsg,
                        color = scanColor,
                        fontSize = 11.5.sp
                    )
                }
            }
        }

        // USB Turbo Polling & Auto-Fallback (shown when any USB Mode is selected)
        if (selectedMode.isUsb) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "USB Turbo Polling (20ms Drag Throttle)",
                        color = StudioColors.TextPrimary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "${uiState.settings.usbTurboPollingMs} ms",
                        color = StudioColors.SelectedAccent,
                        fontSize = 11.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(30L, 40L, 50L, 75L).forEach { ms ->
                        val active = uiState.settings.usbTurboPollingMs == ms
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    if (active) StudioColors.SelectedAccent.copy(alpha = 0.22f)
                                    else StudioColors.ElevatedSurface
                                )
                                .border(
                                    1.dp,
                                    if (active) StudioColors.SelectedAccent else StudioColors.Border,
                                    RoundedCornerShape(6.dp)
                                )
                                .clickable { onUsbTurboPollingChange(ms) }
                                .padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${ms}ms",
                                color = if (active) StudioColors.SelectedAccent else StudioColors.TextSecondary,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            SettingsSwitchRow(
                title = "Auto-Fallback to Wi-Fi if USB Disconnected",
                subtitle = "Automatically switch to your saved Wi-Fi IP if the USB cable is unplugged.",
                checked = uiState.settings.autoFallbackToWifi,
                onCheckedChange = onAutoFallbackChange
            )

            // Expandable USB Mode Setup Guide
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(StudioColors.RecessedSlot)
                    .clickable { showUsbGuide = !showUsbGuide }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "USB Mode Setup Guide (ADB & Tethering)",
                    color = StudioColors.SelectedAccent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Icon(
                    imageVector = if (showUsbGuide) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = StudioColors.SelectedAccent,
                    modifier = Modifier.size(18.dp)
                )
            }

            AnimatedVisibility(visible = showUsbGuide) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(StudioColors.RecessedSlot)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Option A — ADB Reverse (Fastest, Recommended):",
                        color = StudioColors.TextPrimary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "1. Enable USB Debugging on Android and plug in your USB cable.\n2. On your PC, run pc_tools/Start_ReaMix_USB.bat (Windows) or pc_tools/Start_ReaMix_USB.sh (macOS/Linux), or run:\n   adb reverse tcp:$portDisplay tcp:$portDisplay\n3. Select USB (ADB) above and tap Connect USB.",
                        color = StudioColors.TextSecondary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = "Option B — USB Tethering (No ADB Needed):",
                        color = StudioColors.TextPrimary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "1. Connect USB cable and tap \"USB Tether Settings\" to enable USB Tethering.\n2. Tap \"Scan USB PC\" to auto-discover REAPER over the USB interface.",
                        color = StudioColors.TextSecondary,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun ModeChoiceChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(7.dp))
            .background(
                if (selected) StudioColors.SelectedAccent.copy(alpha = 0.22f)
                else StudioColors.ElevatedSurface
            )
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) StudioColors.SelectedAccent else StudioColors.Border,
                shape = RoundedCornerShape(7.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) StudioColors.SelectedAccent else StudioColors.TextSecondary,
            modifier = Modifier.size(14.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            color = if (selected) StudioColors.SelectedAccent else StudioColors.TextSecondary,
            fontSize = 10.5.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
private fun ConnectionFormCard(
    label: String,
    onLabelChange: (String) -> Unit,
    host: String,
    onHostChange: (String) -> Unit,
    portText: String,
    onPortChange: (String) -> Unit,
    username: String,
    onUsernameChange: (String) -> Unit,
    password: String,
    onPasswordChange: (String) -> Unit,
    showPassword: Boolean,
    onToggleShowPassword: () -> Unit,
    isTesting: Boolean,
    testResult: ConnectionTestResult?,
    cameraPermissionMessage: String?,
    onScanQrClick: () -> Unit,
    onTestConnection: () -> Unit,
    onSaveProfile: () -> Unit,
    onConnect: () -> Unit
) {
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = StudioColors.SelectedAccent,
        unfocusedBorderColor = StudioColors.Border,
        focusedTextColor = StudioColors.TextPrimary,
        unfocusedTextColor = StudioColors.TextPrimary,
        focusedLabelColor = StudioColors.SelectedAccent,
        unfocusedLabelColor = StudioColors.TextSecondary,
        cursorColor = StudioColors.SelectedAccent
    )

    StudioCard(title = "REAPER HOST CONNECTION") {
        // Prominent 1-Second PC Companion QR Quick-Connect Button
        Button(
            onClick = onScanQrClick,
            colors = ButtonDefaults.buttonColors(
                containerColor = StudioColors.SelectedAccent.copy(alpha = 0.18f),
                contentColor = StudioColors.SelectedAccent
            ),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, StudioColors.SelectedAccent.copy(alpha = 0.72f), RoundedCornerShape(8.dp))
        ) {
            Icon(
                imageVector = Icons.Default.QrCodeScanner,
                contentDescription = "Scan PC QR Code",
                tint = StudioColors.SelectedAccent,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Scan PC QR Code",
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )
        }

        if (cameraPermissionMessage != null) {
            Text(
                text = cameraPermissionMessage,
                color = StudioColors.SoloActive,
                fontSize = 11.5.sp
            )
        }

        OutlinedTextField(
            value = label,
            onValueChange = onLabelChange,
            label = { Text("Profile Name") },
            placeholder = { Text("e.g., Studio PC") },
            singleLine = true,
            colors = fieldColors,
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = host,
                onValueChange = onHostChange,
                label = { Text("Host IP Address") },
                placeholder = { Text("192.168.1.100") },
                singleLine = true,
                colors = fieldColors,
                modifier = Modifier.weight(2.2f)
            )
            OutlinedTextField(
                value = portText,
                onValueChange = onPortChange,
                label = { Text("Port") },
                placeholder = { Text("8080") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = fieldColors,
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = username,
                onValueChange = onUsernameChange,
                label = { Text("Username (Optional)") },
                singleLine = true,
                colors = fieldColors,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = password,
                onValueChange = onPasswordChange,
                label = { Text("Password (Optional)") },
                singleLine = true,
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = onToggleShowPassword) {
                        Icon(
                            imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = if (showPassword) "Hide password" else "Show password",
                            tint = StudioColors.TextSecondary
                        )
                    }
                },
                colors = fieldColors,
                modifier = Modifier.weight(1f)
            )
        }

        // Diagnostic Feedback Banner
        if (testResult != null) {
            TestResultBanner(result = testResult)
        }

        // Action Buttons Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onTestConnection,
                enabled = !isTesting,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                if (isTesting) {
                    CircularProgressIndicator(
                        color = StudioColors.SelectedAccent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.NetworkCheck,
                        contentDescription = null,
                        tint = StudioColors.SelectedAccent,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isTesting) "Testing..." else "Test Connection",
                    color = StudioColors.TextPrimary,
                    fontSize = 12.sp
                )
            }

            OutlinedButton(
                onClick = onSaveProfile,
                shape = RoundedCornerShape(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.BookmarkAdd,
                    contentDescription = "Save Profile",
                    tint = StudioColors.TextSecondary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Save",
                    color = StudioColors.TextPrimary,
                    fontSize = 12.sp
                )
            }
        }

        Button(
            onClick = onConnect,
            colors = ButtonDefaults.buttonColors(
                containerColor = StudioColors.SelectedAccent,
                contentColor = Color(0xFF001F24)
            ),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
        ) {
            Text(
                text = "Connect to Mixer",
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
        }
    }
}

@Composable
private fun TestResultBanner(result: ConnectionTestResult) {
    val (bg, border, icon, title, detail) = when (result) {
        is ConnectionTestResult.Success -> Quintuple(
            StudioColors.Connected.copy(alpha = 0.14f),
            StudioColors.Connected,
            Icons.Default.CheckCircle,
            "REAPER WebRC Reachable (${result.latencyMs} ms)",
            "Connected to ${result.endpoint} — ${result.trackCount} project track(s) detected."
        )
        is ConnectionTestResult.AuthError -> Quintuple(
            StudioColors.Reconnecting.copy(alpha = 0.14f),
            StudioColors.Reconnecting,
            Icons.Default.Error,
            "Authentication Error (HTTP ${result.httpCode})",
            result.message
        )
        is ConnectionTestResult.Timeout -> Quintuple(
            StudioColors.Disconnected.copy(alpha = 0.14f),
            StudioColors.Disconnected,
            Icons.Default.Error,
            "Connection Timed Out",
            result.message
        )
        is ConnectionTestResult.NetworkError -> Quintuple(
            StudioColors.Disconnected.copy(alpha = 0.14f),
            StudioColors.Disconnected,
            Icons.Default.Error,
            "Connection Failed",
            result.message
        )
        is ConnectionTestResult.InvalidResponse -> Quintuple(
            StudioColors.Reconnecting.copy(alpha = 0.14f),
            StudioColors.Reconnecting,
            Icons.Default.Error,
            "Unexpected Server Response",
            result.message
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(1.dp, border.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
            .padding(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = border,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column {
            Text(
                text = title,
                color = border,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = detail,
                color = StudioColors.TextPrimary,
                fontSize = 11.5.sp
            )
        }
    }
}

private data class Quintuple<A, B, C, D, E>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
    val fifth: E
)

@Composable
private fun SavedProfilesCard(
    profiles: List<ConnectionProfile>,
    activeHost: String,
    activePort: Int,
    onSelectProfile: (ConnectionProfile) -> Unit,
    onConnectProfile: (ConnectionProfile) -> Unit,
    onDeleteProfile: (ConnectionProfile) -> Unit
) {
    StudioCard(title = "SAVED CONNECTION PROFILES") {
        if (profiles.isEmpty()) {
            Text(
                text = "No saved profiles yet. Connect or tap Save above to store a REAPER host for quick switching.",
                color = StudioColors.TextMuted,
                fontSize = 12.sp
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                profiles.forEach { profile ->
                    val isCurrent = profile.cleanHost == activeHost && profile.port == activePort
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(StudioColors.ElevatedSurface)
                            .border(
                                1.dp,
                                if (isCurrent) StudioColors.SelectedAccent.copy(alpha = 0.65f) else StudioColors.Border,
                                RoundedCornerShape(8.dp)
                            )
                            .clickable { onSelectProfile(profile) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Router,
                            contentDescription = null,
                            tint = if (isCurrent) StudioColors.SelectedAccent else StudioColors.TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = profile.label,
                                color = StudioColors.TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = buildString {
                                    append(profile.displayEndpoint)
                                    if (profile.hasCredentials) append("  •  Auth")
                                },
                                color = StudioColors.TextSecondary,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        IconButton(onClick = { onConnectProfile(profile) }) {
                            Icon(
                                imageVector = Icons.Default.PlayCircle,
                                contentDescription = "Connect Profile",
                                tint = StudioColors.PlayActive
                            )
                        }
                        IconButton(onClick = { onDeleteProfile(profile) }) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Delete Profile",
                                tint = StudioColors.TextMuted
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConsolePreferencesCard(
    settings: AppSettings,
    onKeepScreenOnChange: (Boolean) -> Unit,
    onFullscreenImmersiveChange: (Boolean) -> Unit,
    onPollingIntervalChange: (Long) -> Unit,
    onPinMasterChange: (Boolean) -> Unit,
    onShowDbScaleChange: (Boolean) -> Unit,
    onHapticFeedbackChange: (Boolean) -> Unit,
    onRecordingStopBehaviorChange: (RecordingStopBehavior) -> Unit
) {
    StudioCard(title = "CONSOLE PREFERENCES") {
        // Polling Rate Selector (50ms - 250ms)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Polling Rate",
                    color = StudioColors.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "${settings.pollingIntervalMs} ms",
                    color = StudioColors.SelectedAccent,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = "Lower values provide faster VU meter refresh on strong Wi-Fi LAN.",
                color = StudioColors.TextMuted,
                fontSize = 11.sp
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(50L, 100L, 150L, 200L, 250L).forEach { interval ->
                    val selected = settings.pollingIntervalMs == interval
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(
                                if (selected) StudioColors.SelectedAccent.copy(alpha = 0.22f)
                                else StudioColors.ElevatedSurface
                            )
                            .border(
                                1.dp,
                                if (selected) StudioColors.SelectedAccent else StudioColors.Border,
                                RoundedCornerShape(6.dp)
                            )
                            .clickable { onPollingIntervalChange(interval) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${interval}ms",
                            color = if (selected) StudioColors.SelectedAccent else StudioColors.TextSecondary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = StudioColors.Border)

        SettingsSwitchRow(
            title = "Keep Screen On",
            subtitle = "Prevent device display from dimming during mixing sessions.",
            checked = settings.keepScreenOn,
            onCheckedChange = onKeepScreenOnChange
        )

        SettingsSwitchRow(
            title = "Fullscreen Immersive Mode",
            subtitle = "Hide Android status & navigation bars for maximum console workspace (swipe edges to reveal temporarily).",
            checked = settings.fullscreenImmersive,
            onCheckedChange = onFullscreenImmersiveChange
        )

        SettingsSwitchRow(
            title = "Pin Master Fader",
            subtitle = "Dock Track 0 (MASTER) permanently on the right edge of the mixer.",
            checked = settings.pinMasterFader,
            onCheckedChange = onPinMasterChange
        )

        SettingsSwitchRow(
            title = "Show dB Scale Markings",
            subtitle = "Display calibrated +12 to -\u221E dB tick labels beside each fader.",
            checked = settings.showDbScale,
            onCheckedChange = onShowDbScaleChange
        )

        SettingsSwitchRow(
            title = "Haptic Feedback",
            subtitle = "Tactile vibration on transport/strip buttons and 0.0 dB zero-crossing.",
            checked = settings.hapticFeedback,
            onCheckedChange = onHapticFeedbackChange
        )

        HorizontalDivider(color = StudioColors.Border)

        // Recording Stop Behavior (Bypasses REAPER's PC Save/Delete Popup)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Recording Stop Behavior",
                color = StudioColors.TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Control whether stopping a recording saves or discards directly on your phone without triggering REAPER's PC popup.",
                color = StudioColors.TextMuted,
                fontSize = 11.sp
            )
            RecordingStopBehavior.entries.forEach { behavior ->
                val selected = settings.recordingStopBehavior == behavior
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(7.dp))
                        .background(
                            if (selected) StudioColors.SelectedAccent.copy(alpha = 0.14f)
                            else StudioColors.ElevatedSurface
                        )
                        .border(
                            1.dp,
                            if (selected) StudioColors.SelectedAccent else StudioColors.Border,
                            RoundedCornerShape(7.dp)
                        )
                        .clickable { onRecordingStopBehaviorChange(behavior) }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .background(if (selected) StudioColors.SelectedAccent else StudioColors.RecessedSlot)
                            .border(
                                1.5.dp,
                                if (selected) StudioColors.SelectedAccent else StudioColors.TextMuted,
                                androidx.compose.foundation.shape.CircleShape
                            )
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = behavior.displayName,
                            color = if (selected) StudioColors.SelectedAccent else StudioColors.TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = behavior.description,
                            color = StudioColors.TextMuted,
                            fontSize = 10.5.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = StudioColors.TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                color = StudioColors.TextMuted,
                fontSize = 11.sp
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF001F24),
                checkedTrackColor = StudioColors.SelectedAccent,
                uncheckedThumbColor = StudioColors.TextSecondary,
                uncheckedTrackColor = StudioColors.ElevatedSurface
            )
        )
    }
}

@Composable
private fun ReaperSetupGuideCard(
    isBridgeOnline: Boolean
) {
    var expanded by remember { mutableStateOf(false) }
    var copiedNotice by remember { mutableStateOf(false) }
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(StudioColors.ChannelStrip)
            .border(1.dp, StudioColors.Border, RoundedCornerShape(10.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                contentDescription = null,
                tint = StudioColors.SoloActive,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "REAPER Setup Guide",
                    color = StudioColors.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Web Control Interface & optional ReaMix_Bridge.lua",
                    color = StudioColors.TextSecondary,
                    fontSize = 11.sp
                )
            }
            Icon(
                imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = if (expanded) "Collapse" else "Expand",
                tint = StudioColors.TextSecondary
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StudioColors.ElevatedSurface.copy(alpha = 0.55f))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "PART 1 — ENABLE WEBRC (REQUIRED)",
                    color = StudioColors.SelectedAccent,
                    fontSize = 10.5.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
                GuideStep(
                    step = "1",
                    text = "Connect your studio computer (running Cockos REAPER) and this Android device to the same local Wi-Fi network (LAN)."
                )
                GuideStep(
                    step = "2",
                    text = "In REAPER, open Options > Preferences > Control/OSC/web."
                )
                GuideStep(
                    step = "3",
                    text = "Click Add, then choose Control surface mode: Web browser interface."
                )
                GuideStep(
                    step = "4",
                    text = "Set Port (default 8080). Optionally set a Username and Password for HTTP Basic Authentication."
                )
                GuideStep(
                    step = "5",
                    text = "Note the Access URL IP address shown in the REAPER dialog (for example, 192.168.1.100), allow REAPER through your OS firewall, and click OK."
                )

                HorizontalDivider(color = StudioColors.Border)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "PART 2 — REAMIX_BRIDGE.LUA (OPTIONAL)",
                        color = StudioColors.SoloActive,
                        fontSize = 10.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isBridgeOnline) "BRIDGE ACTIVE" else "NOT RUNNING",
                        color = if (isBridgeOnline) StudioColors.Connected else StudioColors.TextMuted,
                        fontSize = 9.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }

                Text(
                    text = "Unlocks Universal Parametric EQ (ReaEQ + Pro-Q 4/3, Kirchhoff, Nova), Automatic Installed Plugin Browser, Track & Global Automation Modes, Audio/MIDI Track Input Selection, Arrangement Timeline, track renaming, exact OS-independent RGB track colors, and exact live BPM over the same WebRC port. Note: If upgrading, replace and restart ReaMix_Bridge.lua (v2.8) in REAPER.",
                    color = StudioColors.TextSecondary,
                    fontSize = 11.5.sp
                )
                GuideStep(
                    step = "A",
                    text = "Copy or export the updated ReaMix_Bridge.lua below and save it in your computer's REAPER Scripts folder (replacing any older version)."
                )
                GuideStep(
                    step = "B",
                    text = "In REAPER, open Actions > Show action list... > New action... > Load ReaScript... and select ReaMix_Bridge.lua."
                )
                GuideStep(
                    step = "C",
                    text = "Run \"Script: ReaMix_Bridge.lua\" (or restart it if already running) so it runs silently in the background."
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            if (BridgeScriptHelper.copyBridgeScriptToClipboard(context)) {
                                copiedNotice = true
                            }
                        },
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = null,
                            tint = StudioColors.SelectedAccent,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (copiedNotice) "Copied!" else "Copy Bridge Lua",
                            color = if (copiedNotice) StudioColors.Connected else StudioColors.TextPrimary,
                            fontSize = 11.5.sp
                        )
                    }
                    OutlinedButton(
                        onClick = { BridgeScriptHelper.shareBridgeScript(context) },
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = null,
                            tint = StudioColors.SoloActive,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Share / Export", color = StudioColors.TextPrimary, fontSize = 11.5.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun GuideStep(step: String, text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(StudioColors.SelectedAccent.copy(alpha = 0.2f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = step,
                color = StudioColors.SelectedAccent,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = text,
            color = StudioColors.TextPrimary,
            fontSize = 12.sp,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun StudioCard(
    title: String,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .brushedAluminumSurface(cornerRadius = 8.dp)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title,
                color = StudioColors.LedAmber,
                fontSize = 10.5.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.7.sp
            )
            RackHexScrew(size = 6.dp)
        }
        HorizontalDivider(color = StudioColors.OuterShadow.copy(alpha = 0.8f))
        content()
    }
}

private const val PRIVACY_POLICY_URL = "https://www.biberzahi.com/reamix-privacy"

@Composable
private fun AboutAndLegalCard() {
    val context = LocalContext.current

    StudioCard(title = "ABOUT & LEGAL") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.reamix_logo),
                contentDescription = "ReaMix Remote Logo",
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, StudioColors.SelectedAccent.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "ReaMix Remote",
                    color = StudioColors.TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Version ${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})  •  Biberzahi Records",
                    color = StudioColors.TextSecondary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        // Clickable Privacy Policy Link
        OutlinedButton(
            onClick = {
                runCatching {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_POLICY_URL))
                    context.startActivity(intent)
                }
            },
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = Icons.Default.Policy,
                contentDescription = null,
                tint = StudioColors.SelectedAccent,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Privacy Policy",
                color = StudioColors.TextPrimary,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                contentDescription = "Open Privacy Policy in browser",
                tint = StudioColors.SelectedAccent,
                modifier = Modifier.size(15.dp)
            )
        }

        // Camera & Local Network Privacy Disclosure
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(StudioColors.RecessedSlot)
                .border(1.dp, StudioColors.Border, RoundedCornerShape(8.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "CAMERA & LOCAL NETWORK DISCLOSURE",
                color = StudioColors.SelectedAccent,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Camera access is used strictly on-device to scan your local ReaMix PC Companion QR code. No images or camera data are stored or transmitted. All mixer traffic stays on your local Wi-Fi LAN or USB loopback, and zero personal data is collected or sent to external servers.",
                color = StudioColors.TextSecondary,
                fontSize = 11.sp,
                lineHeight = 16.sp
            )
        }

        HorizontalDivider(color = StudioColors.Border)

        // Third-Party Trademark Disclaimer
        Text(
            text = "ReaMix Remote is an independent third-party application and is not affiliated with, endorsed by, or sponsored by Cockos Incorporated. REAPER is a registered trademark of Cockos Incorporated.",
            color = StudioColors.TextMuted,
            fontSize = 10.5.sp,
            lineHeight = 15.sp
        )
    }
}
