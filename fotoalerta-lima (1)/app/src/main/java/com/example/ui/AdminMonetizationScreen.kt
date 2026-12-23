package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Storefront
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.AdminAccessConfig
import com.example.model.AppConfig
import com.example.model.DriverEvent
import com.example.model.DriverLicense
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
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class LicensePlanPreset(val label: String, val days: Int, val lifetime: Boolean) {
    TRIAL_7("Prueba 7 días", 7, false),
    MONTHLY("Mensual (30 d)", 30, false),
    ANNUAL("Anual (365 d)", 365, false),
    LIFETIME("Permanente", 0, true)
}

private const val APPS_SCRIPT_TEMPLATE =
    "function doPost(e) {\n" +
        "  var d = JSON.parse(e.postData.contents);\n" +
        "  MailApp.sendEmail(\"${AdminAccessConfig.ADMIN_EMAIL}\", d._subject || \"FotoAlerta\", d.message || \"\");\n" +
        "  return ContentService.createTextOutput(\"OK\");\n" +
        "}"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminMonetizationScreen(
    viewModel: FotoAlertaViewModel,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val licenses by viewModel.allLicenses.collectAsStateWithLifecycle()
    val driverEvents by viewModel.driverEvents.collectAsStateWithLifecycle()
    val cloudConfig by viewModel.appConfig.collectAsStateWithLifecycle()

    var buyerEmail by remember { mutableStateOf("") }
    var selectedPreset by remember { mutableStateOf(LicensePlanPreset.MONTHLY) }
    var licenseNotes by remember { mutableStateOf("") }

    var paywallEnabled by remember { mutableStateOf(cloudConfig.paywallEnabled) }
    var trialDays by remember { mutableIntStateOf(cloudConfig.trialDays) }
    var hideSeeds by remember { mutableStateOf(cloudConfig.hideExampleSeeds) }
    var promoLabel by remember { mutableStateOf(cloudConfig.promoPriceLabel) }
    var yapePhone by remember { mutableStateOf(cloudConfig.yapePhone) }
    var supportUrl by remember { mutableStateOf(cloudConfig.supportWhatsAppUrl) }
    var emailWebhookUrl by remember { mutableStateOf(cloudConfig.emailWebhookUrl) }
    var versionCodeText by remember { mutableStateOf(cloudConfig.latestVersionCode.toString()) }
    var versionNameText by remember { mutableStateOf(cloudConfig.latestVersionName) }
    var updateUrl by remember { mutableStateOf(cloudConfig.updateUrl) }

    var configInitialized by remember { mutableStateOf(false) }
    LaunchedEffect(cloudConfig) {
        if (!configInitialized) {
            paywallEnabled = cloudConfig.paywallEnabled
            trialDays = cloudConfig.trialDays
            hideSeeds = cloudConfig.hideExampleSeeds
            promoLabel = cloudConfig.promoPriceLabel
            yapePhone = cloudConfig.yapePhone
            supportUrl = cloudConfig.supportWhatsAppUrl
            emailWebhookUrl = cloudConfig.emailWebhookUrl
            versionCodeText = cloudConfig.latestVersionCode.toString()
            versionNameText = cloudConfig.latestVersionName
            updateUrl = cloudConfig.updateUrl
            configInitialized = true
        }
    }

    var feedbackMessage by remember { mutableStateOf<String?>(null) }
    var isErrorFeedback by remember { mutableStateOf(false) }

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
                        modifier = Modifier.testTag("admin_monetization_back")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Volver a ajustes",
                            tint = TextPrimary
                        )
                    }
                },
                title = {
                    Column {
                        Text("Licencias, Yape y Avisos", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "Ingresos, pagos Yape WhatsApp y correo Gmail",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SafeEmerald
                        )
                    }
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
            feedbackMessage?.let { msg ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isErrorFeedback) {
                        AlertCrimson.copy(alpha = 0.22f)
                    } else {
                        SafeEmerald.copy(alpha = 0.18f)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = if (isErrorFeedback) AlertCrimson else SafeEmerald
                        )
                        Text(text = msg, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                    }
                }
            }

            // Card 1: Driver Logins & Yape Payment Events
            val pendingCount = driverEvents.count { !it.handled }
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
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.MarkEmailUnread, contentDescription = null, tint = RadarBlue)
                        Text(
                            text = "Ingresos y Pagos Yape ($pendingCount nuevos)",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }
                    Text(
                        text = "Cada vez que un conductor ingresa o reporta pago Yape, queda registrado aquí y se envía aviso a ${AdminAccessConfig.ADMIN_EMAIL}.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted
                    )

                    if (driverEvents.isEmpty()) {
                        Text(
                            text = "Aún no hay registros recientes de ingresos o pagos Yape.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    } else {
                        driverEvents.take(25).forEach { ev ->
                            DriverEventRowItem(
                                event = ev,
                                onActivate30Days = {
                                    scope.launch {
                                        val res = viewModel.upsertLicense(
                                            email = ev.email,
                                            active = true,
                                            planName = "Mensual Yape (30 d)",
                                            lifetime = false,
                                            daysValid = 30,
                                            notes = ev.details
                                        )
                                        if (res.isSuccess) {
                                            viewModel.markDriverEventHandled(ev.id, true)
                                            feedbackMessage = "Licencia 30 días activada para ${ev.email}."
                                            isErrorFeedback = false
                                        } else {
                                            feedbackMessage = res.exceptionOrNull()?.message
                                                ?: "No se pudo activar la licencia."
                                            isErrorFeedback = true
                                        }
                                    }
                                },
                                onToggleHandled = {
                                    scope.launch {
                                        viewModel.markDriverEventHandled(ev.id, !ev.handled)
                                    }
                                },
                                onDelete = {
                                    scope.launch {
                                        viewModel.deleteDriverEvent(ev.id)
                                    }
                                }
                            )
                        }
                    }
                }
            }

            // Card 2: Activate buyer license manually
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = SlateCard),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Key, contentDescription = null, tint = SafeEmerald)
                        Text(
                            text = "Activar conductor (Yape / WhatsApp)",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }
                    Text(
                        text = "Ingresa el correo Google del conductor que yapeó. Su celular se desbloqueará al instante.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted
                    )
                    OutlinedTextField(
                        value = buyerEmail,
                        onValueChange = { buyerEmail = it },
                        label = { Text("Correo Google del conductor") },
                        placeholder = { Text("conductor@gmail.com") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_license_email_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LicensePlanPreset.entries.take(2).forEach { preset ->
                            FilterChip(
                                selected = selectedPreset == preset,
                                onClick = { selectedPreset = preset },
                                label = { Text(preset.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = RadarBlue,
                                    selectedLabelColor = Color.Black
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LicensePlanPreset.entries.drop(2).forEach { preset ->
                            FilterChip(
                                selected = selectedPreset == preset,
                                onClick = { selectedPreset = preset },
                                label = { Text(preset.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = RadarBlue,
                                    selectedLabelColor = Color.Black
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = licenseNotes,
                        onValueChange = { if (it.length <= 200) licenseNotes = it },
                        label = { Text("Nota (ej. Yape Op #12345 / WhatsApp)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = {
                            scope.launch {
                                val res = viewModel.upsertLicense(
                                    email = buyerEmail,
                                    active = true,
                                    planName = selectedPreset.label,
                                    lifetime = selectedPreset.lifetime,
                                    daysValid = selectedPreset.days,
                                    notes = licenseNotes
                                )
                                if (res.isSuccess) {
                                    feedbackMessage = "Licencia activada para ${buyerEmail.trim().lowercase()}."
                                    isErrorFeedback = false
                                    buyerEmail = ""
                                    licenseNotes = ""
                                } else {
                                    feedbackMessage = res.exceptionOrNull()?.message
                                        ?: "No se pudo activar la licencia."
                                    isErrorFeedback = true
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(60.dp)
                            .testTag("admin_activate_license_button"),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SafeEmerald,
                            contentColor = Color.Black
                        )
                    ) {
                        Text("Activar acceso en la nube", fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Card 3: Registered licenses list
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = SlateCard),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Licencias registradas (${licenses.size})",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
                    if (licenses.isEmpty()) {
                        Text(
                            text = "Aún no activaste licencias manuales.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextMuted
                        )
                    } else {
                        licenses.forEach { lic ->
                            LicenseRowItem(
                                license = lic,
                                onToggleActive = { newActive ->
                                    scope.launch {
                                        viewModel.upsertLicense(
                                            email = lic.email,
                                            active = newActive,
                                            planName = lic.planName,
                                            lifetime = lic.lifetime,
                                            daysValid = 30,
                                            notes = lic.notes
                                        )
                                    }
                                },
                                onDelete = {
                                    scope.launch {
                                        viewModel.deleteLicense(lic.id)
                                        feedbackMessage = "Licencia eliminada (${lic.email})."
                                        isErrorFeedback = false
                                    }
                                }
                            )
                        }
                    }
                }
            }

            // Card 4: Yape, Email notifications & OTA updates
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = SlateCard),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Storefront, contentDescription = null, tint = OperativeOrange)
                        Text(
                            text = "Reglas de Yape, Correo y APK",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Exigir prueba / licencia", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text(
                                text = "Si lo apagas, todos entran gratis durante tu prueba de mercado.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextMuted
                            )
                        }
                        Switch(
                            checked = paywallEnabled,
                            onCheckedChange = { paywallEnabled = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = SafeEmerald)
                        )
                    }

                    Text("Días de prueba gratis para cuentas nuevas", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(0, 3, 5, 7, 14).forEach { days ->
                            FilterChip(
                                selected = trialDays == days,
                                onClick = { trialDays = days },
                                label = { Text("${days}d") },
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
                            Text("Ocultar 5 ejemplos a todos", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text(
                                text = "Actívalo cuando ya hayas subido cámaras reales a la nube.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextMuted
                            )
                        }
                        Switch(
                            checked = hideSeeds,
                            onCheckedChange = { hideSeeds = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = SafeEmerald)
                        )
                    }

                    OutlinedTextField(
                        value = promoLabel,
                        onValueChange = { if (it.length <= 80) promoLabel = it },
                        label = { Text("Precio mensual mostrado (ej. S/ 15 al mes por Yape)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = yapePhone,
                        onValueChange = { if (it.length <= 30) yapePhone = it },
                        label = { Text("Número Yape para cobrar (ej. 999888777)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = supportUrl,
                        onValueChange = { if (it.length <= 400) supportUrl = it },
                        label = { Text("Enlace WhatsApp (wa.me/51999888777)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = emailWebhookUrl,
                        onValueChange = { if (it.length <= 400) emailWebhookUrl = it },
                        label = { Text("Webhook Gmail gratis (Google Apps Script URL)") },
                        placeholder = { Text("Opcional: https://script.google.com/macros/s/.../exec") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("FotoAlertaGmailScript", APPS_SCRIPT_TEMPLATE))
                            feedbackMessage = "Código Apps Script copiado. Pégalo en script.google.com (Implementar -> Aplicación web -> Cualquier usuario)."
                            isErrorFeedback = false
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null, tint = RadarBlue)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Copiar código gratis Apps Script para Gmail", color = RadarBlue)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = versionCodeText,
                            onValueChange = { versionCodeText = it.filter { ch -> ch.isDigit() } },
                            label = { Text("VersionCode APK") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = versionNameText,
                            onValueChange = { if (it.length <= 30) versionNameText = it },
                            label = { Text("Versión (ej. 1.1)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedTextField(
                        value = updateUrl,
                        onValueChange = { if (it.length <= 400) updateUrl = it },
                        label = { Text("Link descarga de nueva versión APK (Drive/Web)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = {
                            scope.launch {
                                val verCode = versionCodeText.toIntOrNull()?.coerceAtLeast(1) ?: 1
                                val cfg = AppConfig(
                                    paywallEnabled = paywallEnabled,
                                    trialDays = trialDays,
                                    hideExampleSeeds = hideSeeds,
                                    latestVersionCode = verCode,
                                    latestVersionName = versionNameText.ifBlank { "1.0" },
                                    updateUrl = updateUrl,
                                    yapePhone = yapePhone,
                                    supportWhatsAppUrl = supportUrl,
                                    emailWebhookUrl = emailWebhookUrl,
                                    promoPriceLabel = promoLabel.ifBlank {
                                        "Acceso completo · Pago mensual por Yape / WhatsApp"
                                    }
                                )
                                val res = viewModel.saveAppConfig(cfg)
                                if (res.isSuccess) {
                                    feedbackMessage = "Configuración guardada y aplicada a todos los conductores."
                                    isErrorFeedback = false
                                } else {
                                    feedbackMessage = res.exceptionOrNull()?.message
                                        ?: "Error al guardar la configuración."
                                    isErrorFeedback = true
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(60.dp)
                            .testTag("admin_save_config_button"),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = RadarBlue,
                            contentColor = Color.Black
                        )
                    ) {
                        Text("Guardar configuración en la nube", fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun DriverEventRowItem(
    event: DriverEvent,
    onActivate30Days: () -> Unit,
    onToggleHandled: () -> Unit,
    onDelete: () -> Unit
) {
    val isYapePayment = event.eventType == "YAPE_PAYMENT_REPORTED"
    val timeText = remember(event.createdAtMillis) {
        SimpleDateFormat("dd/MM HH:mm", Locale.forLanguageTag("es-PE"))
            .format(Date(event.createdAtMillis))
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = SlateElevated,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (isYapePayment) Icons.Filled.Payments else Icons.Filled.Email,
                        contentDescription = null,
                        tint = if (isYapePayment) SafeEmerald else RadarBlue,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (isYapePayment) "PAGO YAPE" else "INGRESO",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isYapePayment) SafeEmerald else RadarBlue,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = if (event.handled) "Atendido · $timeText" else "Nuevo · $timeText",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (event.handled) TextMuted else OperativeOrange
                )
            }

            Text(
                text = event.email.ifBlank { "Usuario (${event.userId.take(8)})" },
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val subtitle = buildString {
                if (event.displayName.isNotBlank()) append("${event.displayName} · ")
                append(event.details)
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (event.email.isNotBlank()) {
                    Button(
                        onClick = onActivate30Days,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SafeEmerald,
                            contentColor = Color.Black
                        )
                    ) {
                        Text("Activar 30 días", fontWeight = FontWeight.Bold)
                    }
                }
                IconButton(onClick = onToggleHandled) {
                    Icon(
                        imageVector = Icons.Filled.Done,
                        contentDescription = "Marcar atendido",
                        tint = if (event.handled) SafeEmerald else TextMuted
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = "Borrar evento",
                        tint = AlertCrimson
                    )
                }
            }
        }
    }
}

@Composable
private fun LicenseRowItem(
    license: DriverLicense,
    onToggleActive: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    val valid = license.isCurrentlyValid()
    val expiryText = remember(license.lifetime, license.expiresAtMillis) {
        if (license.lifetime || license.expiresAtMillis == 0L) {
            "Permanente"
        } else {
            val fmt = SimpleDateFormat("dd/MM/yyyy", Locale.forLanguageTag("es-PE"))
            "Vence: ${fmt.format(Date(license.expiresAtMillis))}"
        }
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = SlateElevated,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(if (valid) SafeEmerald else AlertCrimson)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = license.email,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${license.planName} · $expiryText" +
                        if (license.notes.isNotBlank()) " · ${license.notes}" else "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Switch(
                checked = license.active,
                onCheckedChange = onToggleActive,
                colors = SwitchDefaults.colors(checkedThumbColor = SafeEmerald)
            )
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = "Eliminar licencia",
                    tint = AlertCrimson
                )
            }
        }
    }
}
