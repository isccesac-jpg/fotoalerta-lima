package com.example.ui

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.AccessStatus
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.OperativeOrange
import com.example.ui.theme.RadarBlue
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.SlateCard
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.FotoAlertaViewModel
import com.example.voice.VoiceAlertManager
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsWorkModeScreen(
    viewModel: FotoAlertaViewModel,
    voiceManager: VoiceAlertManager,
    userEmail: String?,
    onOpenAdmin: () -> Unit,
    onOpenMonetization: () -> Unit,
    onBack: () -> Unit,
    onSignOut: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val adminCameras by viewModel.adminCameras.collectAsStateWithLifecycle()
    val accessStatus by viewModel.accessStatus.collectAsStateWithLifecycle()
    val appConfig by viewModel.appConfig.collectAsStateWithLifecycle()
    val licenses by viewModel.allLicenses.collectAsStateWithLifecycle()
    val driverEvents by viewModel.driverEvents.collectAsStateWithLifecycle()

    Scaffold(
        containerColor = ObsidianBg,
        topBar = {
            TopAppBar(
                modifier = Modifier.statusBarsPadding(),
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = CharcoalSurface,
                    titleContentColor = TextPrimary
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("settings_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Volver al mapa",
                            tint = TextPrimary
                        )
                    }
                },
                title = {
                    Text(
                        text = "Ajustes y Modo Trabajo",
                        style = MaterialTheme.typography.titleLarge
                    )
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Access / License / Yape & WhatsApp status for every user
            val accessLabel = when (val st = accessStatus) {
                is AccessStatus.Granted -> st.accessLabel
                is AccessStatus.Expired -> "Licencia vencida"
                AccessStatus.Loading -> "Verificando acceso..."
            }
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = SlateCard),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = SafeEmerald)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Estado de acceso",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = accessLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                color = SafeEmerald
                            )
                        }
                    }

                    if (!viewModel.isAdmin && (appConfig.yapePhone.isNotBlank() || appConfig.supportWhatsAppUrl.isNotBlank())) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        viewModel.reportYapePayment(
                                            operationCode = "",
                                            planDetails = "Consulta/Renovación desde Ajustes"
                                        )
                                        val msg = buildYapeWhatsAppMessage(
                                            userEmail = userEmail.orEmpty(),
                                            promoLabel = appConfig.promoPriceLabel
                                        )
                                        openWhatsAppOrMail(
                                            context = context,
                                            whatsAppUrl = appConfig.supportWhatsAppUrl,
                                            yapePhone = appConfig.yapePhone,
                                            message = msg,
                                            mailSubject = "Renovación Yape FotoAlerta Lima - ${userEmail.orEmpty()}"
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Filled.Payments, contentDescription = null, tint = SafeEmerald)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Pagar por Yape", color = SafeEmerald, fontWeight = FontWeight.Bold)
                            }
                            if (appConfig.supportWhatsAppUrl.isNotBlank()) {
                                OutlinedButton(
                                    onClick = { openExternalLink(context, appConfig.supportWhatsAppUrl) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(52.dp),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(Icons.Filled.SupportAgent, contentDescription = null, tint = RadarBlue)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Soporte", color = RadarBlue, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            // 2. Owner-only Admin Panel (hidden from buyers/drivers)
            if (viewModel.isAdmin) {
                val pendingEvents = driverEvents.count { !it.handled }
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = SlateCard),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AdminPanelSettings,
                                contentDescription = null,
                                tint = RadarBlue
                            )
                            Text(
                                text = "Panel del Dueño (Admin)",
                                style = MaterialTheme.typography.titleLarge,
                                color = TextPrimary
                            )
                        }
                        Text(
                            text = "Publica puntos de alerta para todos los conductores, revisa ingresos/pagos Yape y activa licencias (${licenses.size} licencias · ${adminCameras.size} locales).",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                        Button(
                            onClick = onOpenAdmin,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(58.dp)
                                .testTag("open_admin_cameras_button"),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RadarBlue,
                                contentColor = Color.Black
                            )
                        ) {
                            Text(
                                text = "Administrar cámaras en la nube",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Button(
                            onClick = onOpenMonetization,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(58.dp)
                                .testTag("open_admin_monetization_button"),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SafeEmerald,
                                contentColor = Color.Black
                            )
                        ) {
                            Icon(Icons.Filled.Key, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (pendingEvents > 0) {
                                    "Licencias, Yape y Avisos ($pendingEvents nuevos)"
                                } else {
                                    "Licencias, Yape y Avisos"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Text(
                text = "MODO TRABAJO (inDrive)",
                style = MaterialTheme.typography.titleLarge,
                color = OperativeOrange
            )
            Text(
                text = "Completa estos 5 pasos para que FotoAlerta siga avisando por voz aunque inDrive esté abierto o la pantalla apagada.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )

            // Paso 1: Ubicación
            WorkModeStepCard(
                stepNumber = 1,
                icon = Icons.Filled.LocationOn,
                title = "Ubicación: \"Permitir todo el tiempo\"",
                description = "Abre permisos de la app y elige Ubicación -> Permitir todo el tiempo.",
                buttonLabel = "Abrir permisos de ubicación",
                checked = settings.stepLocationDone,
                onCheckedChange = { done ->
                    viewModel.updateSettings { it.copy(stepLocationDone = done) }
                },
                onActionClick = { openAppDetailsSettings(context) },
                testTagPrefix = "step1_location"
            )

            // Paso 2: Notificaciones
            WorkModeStepCard(
                stepNumber = 2,
                icon = Icons.Filled.NotificationsActive,
                title = "Notificaciones: permitir",
                description = "Permite la barra fija con los botones rápidos (Cámara, Operativo ATU, Bache) para reportar sin salir de inDrive.",
                buttonLabel = "Abrir ajustes de notificaciones",
                checked = settings.stepNotificationsDone,
                onCheckedChange = { done ->
                    viewModel.updateSettings { it.copy(stepNotificationsDone = done) }
                },
                onActionClick = { openNotificationSettings(context) },
                testTagPrefix = "step2_notifications"
            )

            // Paso 3: Batería
            WorkModeStepCard(
                stepNumber = 3,
                icon = Icons.Filled.BatteryChargingFull,
                title = "Batería: \"Sin restricciones\"",
                description = "Excluye FotoAlerta Lima de la optimización de batería para evitar cortes.",
                buttonLabel = "Abrir batería sin restricciones",
                checked = settings.stepBatteryDone,
                onCheckedChange = { done ->
                    viewModel.updateSettings { it.copy(stepBatteryDone = done) }
                },
                onActionClick = { openBatteryOptimizationSettings(context) },
                testTagPrefix = "step3_battery"
            )

            // Paso 4: Volumen y Probar voz
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = SlateCard),
                modifier = Modifier.fillMaxWidth()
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
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, tint = RadarBlue)
                            Text(
                                text = "4) Volumen multimedia y voz",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Listo", color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
                            Checkbox(
                                checked = settings.stepVolumeDone,
                                onCheckedChange = { done ->
                                    viewModel.updateSettings { it.copy(stepVolumeDone = done) }
                                },
                                colors = CheckboxDefaults.colors(checkedColor = SafeEmerald)
                            )
                        }
                    }
                    Text(
                        text = "Sube el volumen multimedia del celular y comprueba que la voz se escucha clara.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showMediaVolumeControl(context) },
                            modifier = Modifier
                                .weight(1f)
                                .height(64.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("Subir volumen", color = RadarBlue, fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = { viewModel.testVoice(voiceManager) },
                            modifier = Modifier
                                .weight(1f)
                                .height(64.dp)
                                .testTag("test_voice_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RadarBlue,
                                contentColor = Color.Black
                            )
                        ) {
                            Icon(Icons.Filled.RecordVoiceOver, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Probar voz", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Paso 5: Prueba final
            WorkModeStepCard(
                stepNumber = 5,
                icon = Icons.Filled.PlayArrow,
                title = "Prueba final: cámara a 500 m",
                description = "Simula una fotopapeleta a 500 metros para comprobar el bip, la voz y el aviso rojo.",
                buttonLabel = "Simular cámara a 500 m",
                buttonContainerColor = AlertCrimson,
                buttonContentColor = Color.White,
                checked = settings.stepTestDone,
                onCheckedChange = { done ->
                    viewModel.updateSettings { it.copy(stepTestDone = done) }
                },
                onActionClick = { viewModel.simulateCamera500m(voiceManager) },
                testTagPrefix = "step5_test"
            )

            Spacer(modifier = Modifier.height(6.dp))

            // Alert Preferences
            Text(
                text = "Preferencias de alertas y audio",
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary
            )

            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = SlateCard),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "Volumen de voz: ${(settings.voiceVolume * 100).roundToInt()}%",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Slider(
                        value = settings.voiceVolume,
                        onValueChange = { vol ->
                            viewModel.updateSettings { it.copy(voiceVolume = vol) }
                        },
                        valueRange = 0.2f..1.0f,
                        colors = SliderDefaults.colors(
                            thumbColor = RadarBlue,
                            activeTrackColor = RadarBlue
                        )
                    )

                    Text(
                        text = "Distancia del primer aviso",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        listOf(300, 500, 800).forEach { dist ->
                            FilterChip(
                                selected = settings.alertDistanceMeters == dist,
                                onClick = {
                                    viewModel.updateSettings { it.copy(alertDistanceMeters = dist) }
                                },
                                label = {
                                    Text(
                                        text = "$dist m",
                                        style = MaterialTheme.typography.titleMedium,
                                        modifier = Modifier.padding(vertical = 8.dp)
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AlertCrimson,
                                    selectedLabelColor = Color.White
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Avisar cámaras móviles y operativos ATU",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = "Reportes temporales de conductores (caducan en 2 h)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextMuted
                            )
                        }
                        Switch(
                            checked = settings.mobileAlertsEnabled,
                            onCheckedChange = { enabled ->
                                viewModel.updateSettings { it.copy(mobileAlertsEnabled = enabled) }
                            },
                            colors = SwitchDefaults.colors(checkedThumbColor = SafeEmerald)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Avisar baches, accidentes y peligros",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = "Baches, accidentes, control policial, vía cerrada y tráfico pesado",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextMuted
                            )
                        }
                        Switch(
                            checked = settings.hazardAlertsEnabled,
                            onCheckedChange = { enabled ->
                                viewModel.updateSettings { it.copy(hazardAlertsEnabled = enabled) }
                            },
                            colors = SwitchDefaults.colors(checkedThumbColor = SafeEmerald)
                        )
                    }

                    Text(
                        text = "Aviso por voz si supero velocidad",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(0, 40, 50, 60, 80).forEach { limit ->
                            FilterChip(
                                selected = settings.speedLimitAlertKmh == limit,
                                onClick = {
                                    viewModel.updateSettings { it.copy(speedLimitAlertKmh = limit) }
                                },
                                label = {
                                    Text(
                                        text = if (limit == 0) "Apagado" else "$limit km/h",
                                        fontWeight = FontWeight.SemiBold
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = OperativeOrange,
                                    selectedLabelColor = Color.Black
                                )
                            )
                        }
                    }
                }
            }

            // Account section
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = SlateCard),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Cuenta sincronizada",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = userEmail ?: "Conductor conectado",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextMuted
                        )
                    }
                    OutlinedButton(
                        onClick = onSignOut,
                        modifier = Modifier.height(52.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = AlertCrimson)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Salir", color = AlertCrimson, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun WorkModeStepCard(
    stepNumber: Int,
    icon: ImageVector,
    title: String,
    description: String,
    buttonLabel: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onActionClick: () -> Unit,
    testTagPrefix: String,
    buttonContainerColor: Color = SlateElevated,
    buttonContentColor: Color = TextPrimary
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = SlateCard),
        modifier = Modifier.fillMaxWidth()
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
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(icon, contentDescription = null, tint = OperativeOrange)
                    Text(
                        text = "$stepNumber) $title",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Listo", color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
                    Checkbox(
                        checked = checked,
                        onCheckedChange = onCheckedChange,
                        colors = CheckboxDefaults.colors(checkedColor = SafeEmerald),
                        modifier = Modifier.testTag("${testTagPrefix}_checkbox")
                    )
                }
            }
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = TextMuted
            )
            Button(
                onClick = onActionClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .testTag("${testTagPrefix}_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = buttonContainerColor,
                    contentColor = buttonContentColor
                )
            ) {
                Text(
                    text = buttonLabel,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

private fun openAppDetailsSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.fromParts("package", context.packageName, null)
        flags = Intent.FLAG_ACTIVITY_NEW_TASK
    }
    context.startActivity(intent)
}

private fun openNotificationSettings(context: Context) {
    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
    } else {
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
    }
    context.startActivity(intent)
}

private fun openBatteryOptimizationSettings(context: Context) {
    val intent = try {
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
    } catch (_: Exception) {
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
    }
    context.startActivity(intent)
}

private fun showMediaVolumeControl(context: Context) {
    val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    audio.adjustStreamVolume(
        AudioManager.STREAM_MUSIC,
        AudioManager.ADJUST_RAISE,
        AudioManager.FLAG_SHOW_UI
    )
}
