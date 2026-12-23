package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.AppRuntimeBus
import com.example.data.CameraRepository
import com.example.data.LocalCameraStore
import com.example.location.GeoMath
import com.example.model.CameraType
import com.example.voice.VoiceAlertManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ReportActionReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_REPORT_CAMERA_HERE = "com.example.fotoalerta.ACTION_REPORT_CAMERA_HERE"
        const val ACTION_REPORT_OPERATIVE_HERE = "com.example.fotoalerta.ACTION_REPORT_OPERATIVE_HERE"
        const val ACTION_REPORT_CAMERA_200M = "com.example.fotoalerta.ACTION_REPORT_CAMERA_200M"
        const val ACTION_REPORT_POTHOLE_HERE = "com.example.fotoalerta.ACTION_REPORT_POTHOLE_HERE"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val pendingResult = goAsync()
        val appContext = context.applicationContext

        CoroutineScope(Dispatchers.IO).launch {
            var voice: VoiceAlertManager? = null
            try {
                val localStore = LocalCameraStore(appContext)
                val settings = localStore.loadSettings()
                val currentLoc = AppRuntimeBus.driverLocation.value
                voice = VoiceAlertManager(appContext)

                if (currentLoc == null) {
                    if (settings.voiceEnabled) {
                        voice.speakCustom(
                            "Aún buscando señal GPS para guardar tu reporte.",
                            settings.voiceVolume
                        )
                    }
                    AppRuntimeBus.postBannerMessage("Esperando GPS para guardar el reporte.")
                    return@launch
                }

                val (type, latLng, reference) = when (action) {
                    ACTION_REPORT_OPERATIVE_HERE -> Triple(
                        CameraType.OPERATIVE,
                        currentLoc.lat to currentLoc.lng,
                        "Operativo ATU reportado desde ruta"
                    )
                    ACTION_REPORT_POTHOLE_HERE -> Triple(
                        CameraType.POTHOLE,
                        currentLoc.lat to currentLoc.lng,
                        "Bache peligroso reportado en ruta"
                    )
                    ACTION_REPORT_CAMERA_200M -> {
                        val bearing = currentLoc.bearingDeg ?: 0f
                        val projected = GeoMath.projectPointAhead(
                            currentLoc.lat,
                            currentLoc.lng,
                            bearing,
                            200.0
                        )
                        Triple(
                            CameraType.MOBILE,
                            projected,
                            "Cámara a 200 m adelante (reporte rápido)"
                        )
                    }
                    else -> Triple(
                        CameraType.MOBILE,
                        currentLoc.lat to currentLoc.lng,
                        "Cámara reportada aquí en ruta"
                    )
                }

                val repo = CameraRepository(appContext)
                val result = repo.reportCamera(
                    lat = latLng.first,
                    lng = latLng.second,
                    type = type,
                    reference = reference
                )

                if (result.isSuccess) {
                    if (settings.voiceEnabled) {
                        voice.speakReportConfirmation(settings.voiceVolume)
                    }
                    AppRuntimeBus.postBannerMessage("Reporte enviado a la comunidad.")
                } else {
                    val errMsg = result.exceptionOrNull()?.message ?: "No se pudo enviar el reporte."
                    if (settings.voiceEnabled) {
                        voice.speakCustom(errMsg, settings.voiceVolume)
                    }
                    AppRuntimeBus.postBannerMessage(errMsg)
                }
            } finally {
                // Keep VoiceAlertManager alive briefly so TTS finishes speaking before shutdown
                kotlinx.coroutines.delay(4500L)
                voice?.shutdown()
                pendingResult.finish()
            }
        }
    }
}
