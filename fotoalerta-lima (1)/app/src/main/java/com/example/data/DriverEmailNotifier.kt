package com.example.data

import android.util.Log
import com.example.model.AdminAccessConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object DriverEmailNotifier {
    private const val TAG = "DriverEmailNotifier"
    private const val FORMSUBMIT_ENDPOINT = "https://formsubmit.co/ajax/${AdminAccessConfig.ADMIN_EMAIL}"

    /**
     * Best-effort zero-cost email dispatch to the owner email (`negociolisto.click@gmail.com`).
     * Uses the admin-configured free Google Apps Script / Webhook URL if provided,
     * and falls back to FormSubmit AJAX when no custom webhook URL is configured.
     */
    suspend fun sendOwnerNotification(
        webhookUrl: String,
        eventType: String,
        driverEmail: String,
        driverName: String,
        details: String
    ): Boolean = withContext(Dispatchers.IO) {
        val target = webhookUrl.trim().takeIf {
            it.startsWith("https://") || it.startsWith("http://")
        } ?: FORMSUBMIT_ENDPOINT

        val subject = when (eventType) {
            "YAPE_PAYMENT_REPORTED" -> "[FotoAlerta Lima] Pago Yape reportado: $driverEmail"
            else -> "[FotoAlerta Lima] Nuevo ingreso de conductor: $driverEmail"
        }

        val payload = JSONObject().apply {
            put("to", AdminAccessConfig.ADMIN_EMAIL)
            put("_subject", subject)
            put("eventType", eventType)
            put("driverEmail", driverEmail.ifBlank { "Sin correo visible" })
            put("driverName", driverName.ifBlank { "Conductor" })
            put("details", details)
            put(
                "message",
                "Evento: $eventType\nConductor: $driverName ($driverEmail)\nDetalle: $details"
            )
            put("_template", "table")
            put("_captcha", "false")
        }.toString()

        var conn: HttpURLConnection? = null
        try {
            conn = (URL(target).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                instanceFollowRedirects = true
                connectTimeout = 7000
                readTimeout = 7000
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Origin", "https://fotoalerta.lima.app")
                setRequestProperty("Referer", "https://fotoalerta.lima.app/")
            }
            conn.outputStream.use { os ->
                os.write(payload.toByteArray(Charsets.UTF_8))
            }
            val code = conn.responseCode
            code in 200..299
        } catch (e: Exception) {
            Log.w(TAG, "Email webhook skipped/failed: ${e.message}")
            false
        } finally {
            conn?.disconnect()
        }
    }
}
