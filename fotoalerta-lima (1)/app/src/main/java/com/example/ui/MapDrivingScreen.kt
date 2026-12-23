package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.CarCrash
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Construction
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.LocalPolice
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Traffic
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.model.ActiveAlert
import com.example.model.CameraItem
import com.example.model.CameraType
import com.example.model.GpsStatus
import com.example.model.MarkerColorStatus
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.AlertCrimsonDark
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.DoubtfulGray
import com.example.ui.theme.HazardPurple
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.OperativeAmber
import com.example.ui.theme.OperativeOrange
import com.example.ui.theme.RadarBlue
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.SlateCard
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.CameraStreamState
import com.example.viewmodel.FotoAlertaViewModel
import com.example.voice.VoiceAlertManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class MapFilterMode(val label: String) {
    ALL("Todos"),
    CAMERAS_ATU("Cámaras y ATU"),
    HAZARDS("Baches y vía")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapDrivingScreen(
    viewModel: FotoAlertaViewModel,
    voiceManager: VoiceAlertManager,
    hasLocationPermission: Boolean,
    onRequestLocationPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    onAdminLocationPicked: (Double, Double) -> Unit,
    onOpenSystemAppSettings: () -> Unit
) {
    val context = LocalContext.current
    val camerasState by viewModel.camerasState.collectAsStateWithLifecycle()
    val userVotes by viewModel.userVotes.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val isDriving by viewModel.isDriving.collectAsStateWithLifecycle()
    val gpsStatus by viewModel.gpsStatus.collectAsStateWithLifecycle()
    val driverLocation by viewModel.driverLocation.collectAsStateWithLifecycle()
    val activeAlert by viewModel.activeAlert.collectAsStateWithLifecycle()
    val simulatedAlert by viewModel.simulatedAlert.collectAsStateWithLifecycle()
    val selectedCameraId by viewModel.selectedCameraId.collectAsStateWithLifecycle()
    val manualReportMode by viewModel.manualReportMode.collectAsStateWithLifecycle()
    val adminMapPickMode by viewModel.adminMapPickMode.collectAsStateWithLifecycle()
    val followUser by viewModel.followUser.collectAsStateWithLifecycle()
    val centerTrigger by viewModel.centerTrigger.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBannerMessage.collectAsStateWithLifecycle()
    val appConfig by viewModel.appConfig.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var showReportSheet by remember { mutableStateOf(false) }
    var pendingManualLatLng by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var updateBannerDismissed by remember { mutableStateOf(false) }
    var mapFilter by remember { mutableStateOf(MapFilterMode.ALL) }

    LaunchedEffect(statusBanner) {
        if (statusBanner != null) {
            delay(4000L)
            viewModel.clearBannerMessage()
        }
    }

    val readyState = camerasState as? CameraStreamState.Ready
    val cameras = readyState?.cameras ?: emptyList()
    val displayedCameras = remember(cameras, mapFilter) {
        when (mapFilter) {
            MapFilterMode.ALL -> cameras
            MapFilterMode.CAMERAS_ATU -> cameras.filter { !it.type.isRoadHazard }
            MapFilterMode.HAZARDS -> cameras.filter { it.type.isRoadHazard }
        }
    }
    val selectedCamera = remember(cameras, selectedCameraId) {
        cameras.firstOrNull { it.id == selectedCameraId }
    }
    val bannerAlert: ActiveAlert? = simulatedAlert ?: activeAlert

    Box(modifier = Modifier.fillMaxSize().background(ObsidianBg)) {
        // 1. Fullscreen Native OpenStreetMap / ArcGIS Map with yellow car icon and all hazard pins
        OsmMapView(
            cameras = displayedCameras,
            driverLocation = driverLocation,
            followUser = followUser,
            manualReportMode = manualReportMode || adminMapPickMode,
            centerTrigger = centerTrigger,
            onMarkerClick = { camId -> viewModel.selectCamera(camId) },
            onMapTap = { lat, lng ->
                if (adminMapPickMode) {
                    onAdminLocationPicked(lat, lng)
                } else {
                    pendingManualLatLng = lat to lng
                }
            },
            onUserPan = { viewModel.onUserPannedMap() },
            modifier = Modifier.fillMaxSize()
        )

        // 2. Top status bar + Quick map filter + Active Alert Banner + GPS / Offline banners
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TopControlBar(
                gpsStatus = if (!hasLocationPermission) GpsStatus.PERMISSION_DENIED else gpsStatus,
                voiceEnabled = settings.voiceEnabled,
                onToggleVoice = { viewModel.toggleVoice() },
                onOpenSettings = onOpenSettings
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MapFilterMode.entries.forEach { mode ->
                    FilterChip(
                        selected = mapFilter == mode,
                        onClick = { mapFilter = mode },
                        label = { Text(mode.label, fontWeight = FontWeight.SemiBold) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = CharcoalSurface.copy(alpha = 0.92f),
                            labelColor = TextSecondary,
                            selectedContainerColor = RadarBlue,
                            selectedLabelColor = Color.Black
                        )
                    )
                }
            }

            // Big Alert Banner when approaching a camera, ATU operative, or road hazard
            AnimatedVisibility(visible = bannerAlert != null) {
                bannerAlert?.let { alert ->
                    BigRedAlertBanner(alert = alert)
                }
            }

            // GPS denied instructions
            if (!hasLocationPermission) {
                GpsDeniedBanner(
                    onRequestPermission = onRequestLocationPermission,
                    onOpenAppSettings = onOpenSystemAppSettings
                )
            }

            // OTA APK update banner configured from Owner panel
            val hasOtaUpdate = !updateBannerDismissed &&
                appConfig.latestVersionCode > BuildConfig.VERSION_CODE &&
                appConfig.updateUrl.isNotBlank()
            AnimatedVisibility(visible = hasOtaUpdate) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = SlateElevated),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ota_update_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SystemUpdate,
                            contentDescription = null,
                            tint = RadarBlue,
                            modifier = Modifier.size(28.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Nueva versión ${appConfig.latestVersionName} disponible",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Descarga la actualización del APK",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Button(
                            onClick = { openExternalLink(context, appConfig.updateUrl) },
                            modifier = Modifier.height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RadarBlue,
                                contentColor = Color.Black
                            )
                        ) {
                            Text("Actualizar", fontWeight = FontWeight.Bold)
                        }
                        IconButton(onClick = { updateBannerDismissed = true }) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Ocultar aviso de actualización",
                                tint = TextMuted
                            )
                        }
                    }
                }
            }

            // Offline / local fallback notice
            if (readyState?.isOfflineFallback == true && !readyState.notice.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CharcoalSurface.copy(alpha = 0.94f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = readyState.notice,
                        style = MaterialTheme.typography.bodyMedium,
                        color = OperativeOrange,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }

            // Manual tap mode or Admin pick mode instruction
            AnimatedVisibility(visible = manualReportMode || adminMapPickMode) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (adminMapPickMode) RadarBlue else OperativeOrange,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (adminMapPickMode) {
                                "Modo Admin: toca la calle del punto"
                            } else {
                                "Toca el mapa donde está la cámara, operativo ATU o bache"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.Black,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                if (adminMapPickMode) {
                                    viewModel.setAdminMapPickMode(false)
                                } else {
                                    viewModel.setManualReportMode(false)
                                }
                            }
                        ) {
                            Text("Cancelar", color = Color.Black, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Transient toast/feedback banner
            AnimatedVisibility(visible = statusBanner != null) {
                statusBanner?.let { msg ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = SlateElevated.copy(alpha = 0.96f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = SafeEmerald)
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodyLarge,
                                color = TextPrimary
                            )
                        }
                    }
                }
            }
        }

        // 3. Bottom controls: Center button, Report FAB, Marker detail card, Start/Stop driving
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Marker details card (when user taps a pin)
            selectedCamera?.let { cam ->
                val isCloudDeleteAllowed = viewModel.isAdmin &&
                    !cam.isExample &&
                    !cam.id.startsWith("admin_") &&
                    !cam.id.startsWith("local_")
                CameraDetailCard(
                    camera = cam,
                    userVote = userVotes[cam.id],
                    canAdminDelete = isCloudDeleteAllowed,
                    onConfirm = { viewModel.voteCamera(cam, isConfirm = true) },
                    onDeny = { viewModel.voteCamera(cam, isConfirm = false) },
                    onAdminDelete = {
                        scope.launch {
                            viewModel.deleteCloudCamera(cam.id)
                        }
                    },
                    onClose = { viewModel.selectCamera(null) }
                )
            }

            // Floating actions: Report + Center
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Button(
                    onClick = { showReportSheet = true },
                    modifier = Modifier
                        .height(64.dp)
                        .testTag("report_camera_fab"),
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AlertCrimson,
                        contentColor = Color.White
                    )
                ) {
                    Icon(
                        imageVector = Icons.Filled.ReportProblem,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Reportar alerta",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                Button(
                    onClick = { viewModel.centerMapOnUser() },
                    modifier = Modifier
                        .height(64.dp)
                        .testTag("center_map_button"),
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (followUser) RadarBlue else SlateElevated,
                        contentColor = if (followUser) Color.Black else TextPrimary
                    )
                ) {
                    Icon(
                        imageVector = Icons.Filled.MyLocation,
                        contentDescription = "Centrar mapa en mi auto"
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Centrar",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            // Big Start / Stop driving bar
            if (!isDriving) {
                Button(
                    onClick = {
                        if (!hasLocationPermission) {
                            onRequestLocationPermission()
                        } else {
                            viewModel.startDriving(context)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(72.dp)
                        .testTag("start_driving_button"),
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SafeEmerald,
                        contentColor = Color.Black
                    )
                ) {
                    Icon(
                        imageVector = Icons.Filled.DirectionsCar,
                        contentDescription = null,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Iniciar conducción",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = CharcoalSurface.copy(alpha = 0.96f),
                        modifier = Modifier
                            .weight(1f)
                            .height(72.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.Center
                        ) {
                            val kmh = driverLocation?.speedKmh?.toInt() ?: 0
                            Text(
                                text = "$kmh km/h",
                                style = MaterialTheme.typography.headlineMedium,
                                color = RadarBlue
                            )
                            Text(
                                text = "Modo conducción activo",
                                style = MaterialTheme.typography.bodyMedium,
                                color = SafeEmerald,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Button(
                        onClick = { viewModel.stopDriving(context) },
                        modifier = Modifier
                            .height(72.dp)
                            .width(148.dp)
                            .testTag("stop_driving_button"),
                        shape = RoundedCornerShape(20.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AlertCrimson,
                            contentColor = Color.White
                        )
                    ) {
                        Icon(Icons.Filled.Stop, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Detener",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }

    if (showReportSheet) {
        ModalBottomSheet(
            onDismissRequest = { showReportSheet = false },
            containerColor = CharcoalSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Reportar punto a la comunidad",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
                Text(
                    text = "Todos estos reportes avisan con el audio de alerta cuando otro conductor se acerque.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextMuted
                )

                Text(
                    text = "Cámaras y Operativos",
                    style = MaterialTheme.typography.labelLarge,
                    color = RadarBlue
                )

                ReportOptionButton(
                    label = "Cámara aquí",
                    icon = Icons.Filled.NearMe,
                    containerColor = AlertCrimson,
                    contentColor = Color.White,
                    testTag = "report_here_button"
                ) {
                    showReportSheet = false
                    viewModel.reportQuick(CameraType.MOBILE, ahead200m = false, voiceManager = voiceManager)
                }

                ReportOptionButton(
                    label = "Operativo ATU aquí",
                    icon = Icons.Filled.Warning,
                    containerColor = OperativeOrange,
                    contentColor = Color.Black,
                    testTag = "report_operative_button"
                ) {
                    showReportSheet = false
                    viewModel.reportQuick(CameraType.OPERATIVE, ahead200m = false, voiceManager = voiceManager)
                }

                ReportOptionButton(
                    label = "Cámara a 200 m adelante",
                    icon = Icons.Filled.NearMe,
                    containerColor = SlateElevated,
                    contentColor = TextPrimary,
                    testTag = "report_200m_button"
                ) {
                    showReportSheet = false
                    viewModel.reportQuick(CameraType.MOBILE, ahead200m = true, voiceManager = voiceManager)
                }

                ReportOptionButton(
                    label = "Control policial aquí",
                    icon = Icons.Filled.LocalPolice,
                    containerColor = RadarBlue,
                    contentColor = Color.Black,
                    testTag = "report_police_button"
                ) {
                    showReportSheet = false
                    viewModel.reportQuick(CameraType.POLICE_CHECK, ahead200m = false, voiceManager = voiceManager)
                }

                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Peligros en la vía (avisan por voz)",
                    style = MaterialTheme.typography.labelLarge,
                    color = OperativeAmber
                )

                ReportOptionButton(
                    label = "Bache peligroso aquí",
                    icon = Icons.Filled.ReportProblem,
                    containerColor = OperativeAmber,
                    contentColor = Color.Black,
                    testTag = "report_pothole_button"
                ) {
                    showReportSheet = false
                    viewModel.reportQuick(CameraType.POTHOLE, ahead200m = false, voiceManager = voiceManager)
                }

                ReportOptionButton(
                    label = "Accidente de tránsito aquí",
                    icon = Icons.Filled.CarCrash,
                    containerColor = AlertCrimsonDark,
                    contentColor = Color.White,
                    testTag = "report_accident_button"
                ) {
                    showReportSheet = false
                    viewModel.reportQuick(CameraType.ACCIDENT, ahead200m = false, voiceManager = voiceManager)
                }

                ReportOptionButton(
                    label = "Vía cerrada / Obra aquí",
                    icon = Icons.Filled.Construction,
                    containerColor = HazardPurple,
                    contentColor = Color.White,
                    testTag = "report_road_closure_button"
                ) {
                    showReportSheet = false
                    viewModel.reportQuick(CameraType.ROAD_CLOSURE, ahead200m = false, voiceManager = voiceManager)
                }

                ReportOptionButton(
                    label = "Tráfico pesado aquí",
                    icon = Icons.Filled.Traffic,
                    containerColor = SlateElevated,
                    contentColor = OperativeAmber,
                    testTag = "report_traffic_jam_button"
                ) {
                    showReportSheet = false
                    viewModel.reportQuick(CameraType.TRAFFIC_JAM, ahead200m = false, voiceManager = voiceManager)
                }

                OutlinedButton(
                    onClick = {
                        showReportSheet = false
                        viewModel.setManualReportMode(true)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(60.dp)
                        .testTag("report_manual_button"),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Filled.AddLocationAlt, contentDescription = null, tint = RadarBlue)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Marcar en el mapa (detenido)",
                        style = MaterialTheme.typography.titleMedium,
                        color = RadarBlue
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    pendingManualLatLng?.let { latLng ->
        ManualReportDialog(
            latLng = latLng,
            onDismiss = { pendingManualLatLng = null },
            onSubmit = { type, ref ->
                pendingManualLatLng = null
                viewModel.reportQuick(
                    type = type,
                    ahead200m = false,
                    voiceManager = voiceManager,
                    manualLatLng = latLng,
                    customReference = ref
                )
            }
        )
    }
}

@Composable
private fun TopControlBar(
    gpsStatus: GpsStatus,
    voiceEnabled: Boolean,
    onToggleVoice: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = CharcoalSurface.copy(alpha = 0.94f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                val dotColor = when (gpsStatus) {
                    GpsStatus.ACTIVE -> SafeEmerald
                    GpsStatus.SEARCHING -> OperativeOrange
                    GpsStatus.PERMISSION_DENIED -> AlertCrimson
                    GpsStatus.INACTIVE -> RadarBlue
                }
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
                Icon(
                    imageVector = Icons.Filled.GpsFixed,
                    contentDescription = null,
                    tint = dotColor,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = gpsStatus.label,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (voiceEnabled) SafeEmerald.copy(alpha = 0.2f) else SlateElevated,
                    modifier = Modifier
                        .height(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onToggleVoice() }
                        .testTag("voice_toggle_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (voiceEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                            contentDescription = "Interruptor de voz",
                            tint = if (voiceEnabled) SafeEmerald else TextMuted
                        )
                        Text(
                            text = if (voiceEnabled) "Voz" else "Mudo",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (voiceEnabled) SafeEmerald else TextMuted
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SlateElevated,
                    modifier = Modifier
                        .height(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onOpenSettings() }
                        .testTag("settings_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = "Ajustes",
                            tint = TextPrimary
                        )
                        Text(
                            text = "Ajustes",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BigRedAlertBanner(alert: ActiveAlert) {
    val bgColor = when {
        alert.isCritical200m || alert.camera.type == CameraType.FIXED || alert.camera.type == CameraType.ACCIDENT -> AlertCrimson
        alert.camera.type == CameraType.OPERATIVE || alert.camera.type == CameraType.MOBILE -> OperativeOrange
        alert.camera.type == CameraType.POTHOLE || alert.camera.type == CameraType.TRAFFIC_JAM -> OperativeAmber
        alert.camera.type == CameraType.POLICE_CHECK -> RadarBlue
        alert.camera.type == CameraType.ROAD_CLOSURE -> HazardPurple
        else -> AlertCrimson
    }
    val fgColor = if (
        bgColor == OperativeOrange || bgColor == OperativeAmber || bgColor == RadarBlue
    ) {
        Color.Black
    } else {
        Color.White
    }
    val headline = when (alert.camera.type) {
        CameraType.OPERATIVE -> "OPERATIVO ATU A ${alert.distanceMeters} m"
        CameraType.MOBILE -> "CÁMARA MÓVIL A ${alert.distanceMeters} m"
        CameraType.FIXED -> "FOTOPAPELETA A ${alert.distanceMeters} m"
        CameraType.POTHOLE -> "BACHE PELIGROSO A ${alert.distanceMeters} m"
        CameraType.ACCIDENT -> "ACCIDENTE A ${alert.distanceMeters} m"
        CameraType.POLICE_CHECK -> "CONTROL POLICIAL A ${alert.distanceMeters} m"
        CameraType.ROAD_CLOSURE -> "VÍA CERRADA A ${alert.distanceMeters} m"
        CameraType.TRAFFIC_JAM -> "TRÁFICO PESADO A ${alert.distanceMeters} m"
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = bgColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("active_alert_banner")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = null,
                tint = fgColor,
                modifier = Modifier.size(36.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = headline,
                    style = MaterialTheme.typography.headlineMedium,
                    color = fgColor,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = alert.camera.reference,
                    style = MaterialTheme.typography.bodyMedium,
                    color = fgColor.copy(alpha = 0.9f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun GpsDeniedBanner(
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = AlertCrimson.copy(alpha = 0.95f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "GPS sin permiso: activa Ubicación para recibir alertas en Lima y Callao.",
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onRequestPermission,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color.Black
                    ),
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Permitir GPS", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onOpenAppSettings,
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Abrir ajustes", color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun CameraDetailCard(
    camera: CameraItem,
    userVote: String?,
    canAdminDelete: Boolean,
    onConfirm: () -> Unit,
    onDeny: () -> Unit,
    onAdminDelete: () -> Unit,
    onClose: () -> Unit
) {
    val badgeColor = when (camera.markerStatus) {
        MarkerColorStatus.RED, MarkerColorStatus.CRIMSON -> AlertCrimson
        MarkerColorStatus.ORANGE -> OperativeOrange
        MarkerColorStatus.AMBER -> OperativeAmber
        MarkerColorStatus.BLUE -> RadarBlue
        MarkerColorStatus.PURPLE -> HazardPurple
        MarkerColorStatus.GRAY -> DoubtfulGray
    }
    val statusLabel = when {
        camera.isDoubtful -> "${camera.type.displayLabel} · Dudosa (silenciada)"
        else -> camera.type.displayLabel
    }
    val timeText = remember(camera.updatedAtMillis) {
        SimpleDateFormat("HH:mm · dd/MM", Locale.forLanguageTag("es-PE")).format(Date(camera.updatedAtMillis))
    }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = SlateCard),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("camera_detail_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = badgeColor.copy(alpha = 0.2f)
                ) {
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Cerrar detalle",
                        tint = TextMuted
                    )
                }
            }

            Text(
                text = camera.reference,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Último reporte: $timeText",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextMuted
                )
                Text(
                    text = "${camera.confirmations} sí · ${camera.denials} no",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
            }

            if (userVote != null) {
                Text(
                    text = if (userVote == "confirm") {
                        "Ya votaste: Sigue ahí"
                    } else {
                        "Ya votaste: Ya no está"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = RadarBlue
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onConfirm,
                        modifier = Modifier
                            .weight(1f)
                            .height(64.dp)
                            .testTag("vote_confirm_button"),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SafeEmerald,
                            contentColor = Color.Black
                        )
                    ) {
                        Icon(Icons.Filled.ThumbUp, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Sigue ahí", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = onDeny,
                        modifier = Modifier
                            .weight(1f)
                            .height(64.dp)
                            .testTag("vote_deny_button"),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SlateElevated,
                            contentColor = TextPrimary
                        )
                    ) {
                        Icon(Icons.Filled.ThumbDown, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Ya no está", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (canAdminDelete) {
                OutlinedButton(
                    onClick = onAdminDelete,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("admin_delete_cloud_camera_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = null, tint = AlertCrimson)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Eliminar punto de la nube (Admin)",
                        color = AlertCrimson,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun ReportOptionButton(
    label: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(58.dp)
            .testTag(testTag),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor
        )
    ) {
        Icon(icon, contentDescription = null)
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ManualReportDialog(
    latLng: Pair<Double, Double>,
    onDismiss: () -> Unit,
    onSubmit: (CameraType, String) -> Unit
) {
    var selectedType by remember { mutableStateOf(CameraType.FIXED) }
    var reference by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CharcoalSurface,
        title = {
            Text(
                text = "Nuevo reporte en el mapa",
                color = TextPrimary,
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Punto: ${String.format(Locale.US, "%.4f, %.4f", latLng.first, latLng.second)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = RadarBlue
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CameraType.entries.forEach { type ->
                        FilterChip(
                            selected = selectedType == type,
                            onClick = { selectedType = type },
                            label = { Text(type.displayLabel) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AlertCrimson,
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                }
                OutlinedTextField(
                    value = reference,
                    onValueChange = { if (it.length <= 100) reference = it },
                    label = { Text("Referencia (ej. Av. Javier Prado)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(selectedType, reference) },
                modifier = Modifier.height(52.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AlertCrimson,
                    contentColor = Color.White
                )
            ) {
                Text("Guardar reporte", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar", color = TextSecondary)
            }
        }
    )
}
