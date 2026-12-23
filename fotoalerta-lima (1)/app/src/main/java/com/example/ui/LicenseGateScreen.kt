package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.model.AdminAccessConfig
import com.example.model.AppConfig
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.OperativeOrange
import com.example.ui.theme.RadarBlue
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.SlateCard
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.launch

@Composable
fun LicenseGateScreen(
    userEmail: String,
    config: AppConfig,
    onReportYapePayment: suspend (String) -> Result<Unit>,
    onRefreshAccess: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var noticeMessage by remember { mutableStateOf<String?>(null) }
    var operationCode by remember { mutableStateOf("") }
    var isSendingNotice by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 540.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = OperativeOrange.copy(alpha = 0.16f),
                modifier = Modifier.size(84.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = OperativeOrange,
                        modifier = Modifier.size(42.dp)
                    )
                }
            }

            Text(
                text = "Activa tu licencia de conductor",
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary,
                textAlign = TextAlign.Center
            )
            Text(
                text = "Tu periodo de prueba terminó. Realiza tu pago por Yape y envía tu constancia por WhatsApp o correo para activar tu acceso al instante.",
                style = MaterialTheme.typography.bodyLarge,
                color = TextSecondary,
                textAlign = TextAlign.Center
            )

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
                        text = "Tu cuenta registrada",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextMuted
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = userEmail.ifBlank { "Sin correo visible" },
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("CorreoFotoAlerta", userEmail))
                                noticeMessage = "Correo copiado. Indícalo al enviar tu Yape para activarte rápido."
                            },
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = "Copiar correo", tint = RadarBlue)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Copiar", color = RadarBlue)
                        }
                    }

                    if (config.yapePhone.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = SlateElevated,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Número Yape oficial",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = TextMuted
                                    )
                                    Text(
                                        text = config.yapePhone,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = SafeEmerald,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("YapeFotoAlerta", config.yapePhone))
                                        noticeMessage = "Número Yape copiado: ${config.yapePhone}"
                                    },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Icon(Icons.Filled.ContentCopy, contentDescription = "Copiar Yape", tint = SafeEmerald)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Copiar Yape", color = SafeEmerald)
                                }
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SlateElevated,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = config.promoPriceLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            color = SafeEmerald,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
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
                    Text(
                        text = "Confirmar tu pago Yape",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    OutlinedTextField(
                        value = operationCode,
                        onValueChange = { if (it.length <= 60) operationCode = it },
                        label = { Text("N° de operación Yape o nombre (opcional)") },
                        placeholder = { Text("Ej. Op 458912 - Juan Pérez") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("yape_operation_input")
                    )

                    Button(
                        enabled = !isSendingNotice,
                        onClick = {
                            isSendingNotice = true
                            scope.launch {
                                onReportYapePayment(operationCode)
                                isSendingNotice = false
                                val prefilledText = buildYapeWhatsAppMessage(
                                    userEmail = userEmail,
                                    promoLabel = config.promoPriceLabel,
                                    operationCode = operationCode
                                )
                                openWhatsAppOrMail(
                                    context = context,
                                    whatsAppUrl = config.supportWhatsAppUrl,
                                    yapePhone = config.yapePhone,
                                    message = prefilledText,
                                    mailSubject = "Pago Yape FotoAlerta Lima - $userEmail",
                                    onOpenedWhatsApp = {
                                        noticeMessage = "Aviso registrado y enviado al correo del administrador. Envía tu captura en WhatsApp."
                                    },
                                    onOpenedMail = {
                                        noticeMessage = "Aviso registrado. Completa el envío de tu constancia por correo."
                                    },
                                    onError = {
                                        noticeMessage = "Aviso registrado en la nube. Toca verificar después de coordinar tu activación."
                                    }
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                            .testTag("license_yape_whatsapp_button"),
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SafeEmerald,
                            contentColor = Color.Black
                        )
                    ) {
                        Icon(Icons.Filled.Payments, contentDescription = null)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Pagar por Yape y avisar por WhatsApp",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedButton(
                        enabled = !isSendingNotice,
                        onClick = {
                            isSendingNotice = true
                            scope.launch {
                                onReportYapePayment(operationCode)
                                isSendingNotice = false
                                val body = buildYapeWhatsAppMessage(
                                    userEmail = userEmail,
                                    promoLabel = config.promoPriceLabel,
                                    operationCode = operationCode
                                )
                                openEmailCompose(
                                    context = context,
                                    toEmail = AdminAccessConfig.ADMIN_EMAIL,
                                    subject = "Pago Yape FotoAlerta Lima - $userEmail",
                                    body = body
                                ) {
                                    noticeMessage = "No se encontró una app de correo abierta; tu aviso igual quedó guardado en la nube."
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("license_email_receipt_button"),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Filled.Email, contentDescription = null, tint = RadarBlue)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Enviar constancia por correo",
                            style = MaterialTheme.typography.titleMedium,
                            color = RadarBlue,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            noticeMessage?.let { msg ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SafeEmerald.copy(alpha = 0.16f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = SafeEmerald)
                        Text(text = msg, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                    }
                }
            }

            OutlinedButton(
                onClick = {
                    onRefreshAccess()
                    noticeMessage = "Verificando licencia en tiempo real..."
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag("license_refresh_button"),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, tint = TextPrimary)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Ya pagué, verificar activación",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
            }

            TextButton(
                onClick = onSignOut,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("license_sign_out_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = AlertCrimson)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Cambiar de cuenta Google", color = AlertCrimson)
            }
        }
    }
}

fun buildYapeWhatsAppMessage(
    userEmail: String,
    promoLabel: String,
    operationCode: String = ""
): String {
    return buildString {
        append("Hola, quiero activar mi licencia de FotoAlerta Lima por Yape")
        if (promoLabel.isNotBlank()) append(" ($promoLabel)")
        append(". Mi correo Google es: ${userEmail.ifBlank { "sin correo" }}.")
        val cleanOp = operationCode.trim()
        if (cleanOp.isNotBlank()) {
            append(" Operación/referencia: $cleanOp.")
        }
    }
}

fun openWhatsAppOrMail(
    context: Context,
    whatsAppUrl: String,
    yapePhone: String,
    message: String,
    mailSubject: String,
    onOpenedWhatsApp: () -> Unit = {},
    onOpenedMail: () -> Unit = {},
    onError: () -> Unit = {}
) {
    val cleanWa = whatsAppUrl.trim()
    val digitsPhone = yapePhone.filter { it.isDigit() }
    val baseWa = when {
        cleanWa.isNotBlank() -> cleanWa
        digitsPhone.length == 9 -> "https://wa.me/51$digitsPhone"
        digitsPhone.length >= 11 -> "https://wa.me/$digitsPhone"
        else -> ""
    }
    if (baseWa.isNotBlank()) {
        val normalized = if (baseWa.startsWith("http://") || baseWa.startsWith("https://")) {
            baseWa
        } else {
            "https://$baseWa"
        }
        val sep = if (normalized.contains("?")) "&" else "?"
        val finalUrl = "$normalized${sep}text=${Uri.encode(message)}"
        openExternalLink(
            context = context,
            rawUrl = finalUrl,
            onError = {
                openEmailCompose(context, AdminAccessConfig.ADMIN_EMAIL, mailSubject, message, onError)
                onOpenedMail()
            }
        )
        onOpenedWhatsApp()
    } else {
        openEmailCompose(context, AdminAccessConfig.ADMIN_EMAIL, mailSubject, message, onError)
        onOpenedMail()
    }
}

fun openEmailCompose(
    context: Context,
    toEmail: String,
    subject: String,
    body: String,
    onError: () -> Unit = {}
) {
    val mailUri = Uri.parse(
        "mailto:${Uri.encode(toEmail)}?subject=${Uri.encode(subject)}&body=${Uri.encode(body)}"
    )
    try {
        context.startActivity(
            Intent(Intent.ACTION_SENDTO, mailUri).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
        )
    } catch (_: Exception) {
        onError()
    }
}

fun openExternalLink(context: Context, rawUrl: String, onError: () -> Unit = {}) {
    val clean = rawUrl.trim()
    if (clean.isBlank()) {
        onError()
        return
    }
    val url = if (clean.startsWith("http://") || clean.startsWith("https://")) {
        clean
    } else {
        "https://$clean"
    }
    try {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
        )
    } catch (_: Exception) {
        onError()
    }
}
