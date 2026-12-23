package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

object LimaBounds {
    const val MIN_LAT = -12.30
    const val MAX_LAT = -11.75
    const val MIN_LNG = -77.20
    const val MAX_LNG = -76.80
    const val LIMA_CENTER_LAT = -12.0464
    const val LIMA_CENTER_LNG = -77.0428
    const val REGION_LIMA_CALLAO = "lima_callao"
    const val MOBILE_EXPIRY_MS = 2L * 60L * 60L * 1000L // 2 horas
    const val MAX_DAILY_REPORTS = 10

    fun isInside(lat: Double, lng: Double): Boolean {
        return lat in MIN_LAT..MAX_LAT && lng in MIN_LNG..MAX_LNG
    }
}

enum class CameraType(
    val displayLabel: String,
    val isRoadHazard: Boolean = false
) {
    FIXED("Cámara fija", false),
    MOBILE("Cámara móvil", false),
    OPERATIVE("Operativo ATU", false),
    POTHOLE("Bache peligroso", true),
    ACCIDENT("Accidente", true),
    POLICE_CHECK("Control policial", true),
    ROAD_CLOSURE("Vía cerrada / Obra", true),
    TRAFFIC_JAM("Tráfico pesado", true);

    companion object {
        fun fromRaw(raw: String?): CameraType {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: FIXED
        }
    }
}

enum class MarkerColorStatus {
    RED,     // Cámara fija activa
    ORANGE,  // Cámara móvil u Operativo ATU
    AMBER,   // Bache peligroso o tráfico pesado
    CRIMSON, // Accidente de tránsito
    BLUE,    // Control policial PNP
    PURPLE,  // Vía cerrada u obra
    GRAY     // Punto dudoso (ya no está)
}

@Keep
@IgnoreExtraProperties
data class CameraReportDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val region: String = LimaBounds.REGION_LIMA_CALLAO,
    val lat: Double = 0.0,
    val lng: Double = 0.0,
    val type: String = CameraType.FIXED.name,
    val reference: String = "",
    val confirmations: Long = 1L,
    val denials: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CameraVoteDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val cameraId: String = "",
    val voteType: String = "confirm",
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class CameraItem(
    val id: String,
    val userId: String,
    val lat: Double,
    val lng: Double,
    val type: CameraType,
    val reference: String,
    val confirmations: Int,
    val denials: Int,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val isExample: Boolean = false
) {
    val isDoubtful: Boolean
        get() = when (type) {
            CameraType.FIXED -> (denials - confirmations) >= 5
            else -> (denials - confirmations) >= 3
        }

    fun isExpired(nowMillis: Long = System.currentTimeMillis()): Boolean {
        val ttlMillis = when (type) {
            CameraType.FIXED -> return false
            CameraType.POTHOLE -> 24L * 60L * 60L * 1000L      // 24 horas
            CameraType.ROAD_CLOSURE -> 6L * 60L * 60L * 1000L  // 6 horas
            CameraType.ACCIDENT -> 3L * 60L * 60L * 1000L      // 3 horas
            CameraType.TRAFFIC_JAM -> 1L * 60L * 60L * 1000L   // 1 hora
            CameraType.MOBILE,
            CameraType.OPERATIVE,
            CameraType.POLICE_CHECK -> LimaBounds.MOBILE_EXPIRY_MS // 2 horas
        }
        return (nowMillis - createdAtMillis) > ttlMillis
    }

    val markerStatus: MarkerColorStatus
        get() = when {
            isDoubtful -> MarkerColorStatus.GRAY
            type == CameraType.FIXED -> MarkerColorStatus.RED
            type == CameraType.ACCIDENT -> MarkerColorStatus.CRIMSON
            type == CameraType.POTHOLE || type == CameraType.TRAFFIC_JAM -> MarkerColorStatus.AMBER
            type == CameraType.POLICE_CHECK -> MarkerColorStatus.BLUE
            type == CameraType.ROAD_CLOSURE -> MarkerColorStatus.PURPLE
            else -> MarkerColorStatus.ORANGE
        }
}

data class DriverLocation(
    val lat: Double,
    val lng: Double,
    val bearingDeg: Float?,
    val speedKmh: Float,
    val accuracyMeters: Float,
    val timestampMillis: Long
)

data class ActiveAlert(
    val camera: CameraItem,
    val distanceMeters: Int,
    val isCritical200m: Boolean
)

data class DriverSettings(
    val voiceEnabled: Boolean = true,
    val voiceVolume: Float = 1.0f,
    val alertDistanceMeters: Int = 500, // 300, 500, or 800
    val mobileAlertsEnabled: Boolean = true,
    val hazardAlertsEnabled: Boolean = true,
    val speedLimitAlertKmh: Int = 0, // 0 = desactivado, o 40, 50, 60, 80 km/h
    val safetyAccepted: Boolean = false,
    val stepLocationDone: Boolean = false,
    val stepNotificationsDone: Boolean = false,
    val stepBatteryDone: Boolean = false,
    val stepVolumeDone: Boolean = false,
    val stepTestDone: Boolean = false
)

enum class GpsStatus(val label: String) {
    ACTIVE("GPS activo"),
    SEARCHING("Buscando GPS..."),
    PERMISSION_DENIED("Sin permiso GPS"),
    INACTIVE("GPS en espera")
}

object AdminAccessConfig {
    const val ADMIN_EMAIL = "negociolisto.click@gmail.com"
    const val DEFAULT_TRIAL_DAYS = 5
    const val DAY_MILLIS = 24L * 60L * 60L * 1000L

    fun isAdminEmail(email: String?): Boolean {
        return email?.trim()?.equals(ADMIN_EMAIL, ignoreCase = true) == true
    }

    fun licenseDocIdForEmail(email: String): String {
        val clean = email.trim().lowercase()
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest(clean.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(it) }
        return "lic_$hex"
    }
}

@Keep
@IgnoreExtraProperties
data class UserTrialDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    @ServerTimestamp val trialStartedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DriverLicenseDoc(
    @DocumentId val id: String = "",
    val email: String = "",
    val active: Boolean = false,
    val planName: String = "Mensual",
    val lifetime: Boolean = false,
    val expiresAtMillis: Long = 0L,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AppConfigDoc(
    @DocumentId val id: String = "",
    val paywallEnabled: Boolean = true,
    val trialDays: Long = AdminAccessConfig.DEFAULT_TRIAL_DAYS.toLong(),
    val hideExampleSeeds: Boolean = false,
    val latestVersionCode: Long = 1L,
    val latestVersionName: String = "1.0",
    val updateUrl: String = "",
    val yapePhone: String = "",
    val supportWhatsAppUrl: String = "",
    val emailWebhookUrl: String = "",
    val promoPriceLabel: String = "Acceso completo · Pago mensual por Yape / WhatsApp",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DriverEventDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val displayName: String = "",
    val eventType: String = "DRIVER_LOGIN",
    val details: String = "",
    val handled: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class DriverEvent(
    val id: String,
    val userId: String,
    val email: String,
    val displayName: String,
    val eventType: String,
    val details: String,
    val handled: Boolean,
    val createdAtMillis: Long
)

data class DriverLicense(
    val id: String,
    val email: String,
    val active: Boolean,
    val planName: String,
    val lifetime: Boolean,
    val expiresAtMillis: Long,
    val notes: String,
    val updatedAtMillis: Long
) {
    fun isCurrentlyValid(nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (!active) return false
        return lifetime || expiresAtMillis == 0L || expiresAtMillis > nowMillis
    }
}

data class AppConfig(
    val paywallEnabled: Boolean = true,
    val trialDays: Int = AdminAccessConfig.DEFAULT_TRIAL_DAYS,
    val hideExampleSeeds: Boolean = false,
    val latestVersionCode: Int = 1,
    val latestVersionName: String = "1.0",
    val updateUrl: String = "",
    val yapePhone: String = "",
    val supportWhatsAppUrl: String = "",
    val emailWebhookUrl: String = "",
    val promoPriceLabel: String = "Acceso completo · Pago mensual por Yape / WhatsApp"
)

sealed interface AccessStatus {
    data object Loading : AccessStatus
    data class Granted(
        val isAdmin: Boolean,
        val accessLabel: String,
        val trialDaysRemaining: Int? = null,
        val licensePlan: String? = null
    ) : AccessStatus

    data class Expired(
        val userEmail: String,
        val config: AppConfig
    ) : AccessStatus
}

