package com.example.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.location.GeoMath
import com.example.model.CameraType
import java.util.Locale
import java.util.UUID

class VoiceAlertManager(context: Context) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var tts: TextToSpeech? = null
    @Volatile private var isReady = false
    private var focusRequest: AudioFocusRequest? = null
    private var pendingUtterance: Pair<String, Float>? = null

    init {
        initTts()
    }

    private fun initTts() {
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val engine = tts ?: return@TextToSpeech
                val locales = listOf(
                    Locale.forLanguageTag("es-PE"),
                    Locale.forLanguageTag("es-MX"),
                    Locale.forLanguageTag("es-ES"),
                    Locale.forLanguageTag("es")
                )
                for (locale in locales) {
                    val res = engine.setLanguage(locale)
                    if (res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED) {
                        break
                    }
                }
                engine.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                engine.setSpeechRate(1.02f)
                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) {
                        abandonDuckFocus()
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        abandonDuckFocus()
                    }
                    override fun onStop(utteranceId: String?, interrupted: Boolean) {
                        if (!interrupted) abandonDuckFocus()
                    }
                })
                isReady = true
                pendingUtterance?.let { (text, vol) ->
                    pendingUtterance = null
                    speakInternal(text, vol, withBeep = true)
                }
            } else {
                Log.w("VoiceAlertManager", "TTS init failed with status $status")
            }
        }
    }

    fun speakApproachAlert(type: CameraType, stageMeters: Int, volume: Float) {
        val distText = GeoMath.distanceWordSpanish(stageMeters)
        val isCritical = stageMeters <= 200
        val message = when (type) {
            CameraType.FIXED -> if (isCritical) {
                "Cuidado, cámara de fotopapeleta a doscientos metros. Reduce la velocidad."
            } else {
                "Atención, cámara de fotopapeleta a $distText."
            }
            CameraType.MOBILE -> if (isCritical) {
                "Cuidado, cámara móvil a doscientos metros. Reduce la velocidad."
            } else {
                "Atención, cámara móvil reportada a $distText."
            }
            CameraType.OPERATIVE -> if (isCritical) {
                "Cuidado, operativo de la ATU a doscientos metros. Reduce la velocidad."
            } else {
                "Atención, operativo de la ATU reportado a $distText."
            }
            CameraType.POTHOLE -> if (isCritical) {
                "Cuidado, bache peligroso en la pista a doscientos metros. Baja la velocidad."
            } else {
                "Atención, bache peligroso reportado a $distText."
            }
            CameraType.ACCIDENT -> if (isCritical) {
                "Alerta, accidente de tránsito a doscientos metros. Precaución."
            } else {
                "Atención, accidente de tránsito reportado a $distText."
            }
            CameraType.POLICE_CHECK -> if (isCritical) {
                "Cuidado, control policial a doscientos metros."
            } else {
                "Atención, control policial reportado a $distText."
            }
            CameraType.ROAD_CLOSURE -> if (isCritical) {
                "Cuidado, vía cerrada u obra a doscientos metros. Busca desvío."
            } else {
                "Atención, vía cerrada u obra reportada a $distText."
            }
            CameraType.TRAFFIC_JAM -> if (isCritical) {
                "Tráfico pesado detenido a doscientos metros."
            } else {
                "Atención, congestión vehicular a $distText."
            }
        }
        speak(message, volume, withBeep = true, urgentTone = isCritical || type == CameraType.ACCIDENT)
    }

    fun speakSpeedLimitWarning(limitKmh: Int, volume: Float) {
        speak(
            "Precaución, superaste los $limitKmh kilómetros por hora.",
            volume,
            withBeep = true,
            urgentTone = true
        )
    }

    fun speakReportConfirmation(volume: Float = 1.0f) {
        speak("Gracias, reporte enviado a la comunidad.", volume, withBeep = true)
    }

    fun speakCustom(message: String, volume: Float = 1.0f, withBeep: Boolean = false) {
        speak(message, volume, withBeep = withBeep)
    }

    fun speakTestVoice(volume: Float) {
        speak(
            "FotoAlerta Lima activa. Así sonarán los avisos de cámaras, operativos ATU, baches y accidentes mientras manejas con inDrive.",
            volume,
            withBeep = true
        )
    }

    fun speak(text: String, volume: Float = 1.0f, withBeep: Boolean = true, urgentTone: Boolean = false) {
        if (!isReady) {
            pendingUtterance = text to volume
            return
        }
        speakInternal(text, volume, withBeep, urgentTone)
    }

    private fun speakInternal(text: String, volume: Float, withBeep: Boolean, urgentTone: Boolean = false) {
        val engine = tts ?: return
        // Cancel previous speech immediately before speaking a new alert
        engine.stop()
        requestDuckFocus()

        if (withBeep) {
            playShortBeep(urgentTone)
            mainHandler.postDelayed({
                dispatchUtterance(engine, text, volume)
            }, if (urgentTone) 240L else 160L)
        } else {
            dispatchUtterance(engine, text, volume)
        }
    }

    private fun dispatchUtterance(engine: TextToSpeech, text: String, volume: Float) {
        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume.coerceIn(0.1f, 1.0f))
        }
        val utteranceId = UUID.randomUUID().toString()
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
    }

    private fun playShortBeep(urgent: Boolean = false) {
        try {
            val tone = ToneGenerator(AudioManager.STREAM_MUSIC, 90)
            val toneType = if (urgent) ToneGenerator.TONE_PROP_BEEP2 else ToneGenerator.TONE_PROP_BEEP
            val durationMs = if (urgent) 210 else 130
            tone.startTone(toneType, durationMs)
            mainHandler.postDelayed({
                try {
                    tone.release()
                } catch (_: Exception) {
                }
            }, (durationMs + 90).toLong())
        } catch (_: Exception) {
        }
    }

    private fun requestDuckFocus() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = focusRequest ?: AudioFocusRequest.Builder(
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                )
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setAcceptsDelayedFocusGain(false)
                    .build()
                    .also { focusRequest = it }
                audioManager.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                audioManager.requestAudioFocus(
                    null,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                )
            }
        } catch (_: Exception) {
        }
    }

    private fun abandonDuckFocus() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
            } else {
                @Suppress("DEPRECATION")
                audioManager.abandonAudioFocus(null)
            }
        } catch (_: Exception) {
        }
    }

    fun stop() {
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
        abandonDuckFocus()
    }

    fun shutdown() {
        stop()
        try {
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
        isReady = false
    }
}
