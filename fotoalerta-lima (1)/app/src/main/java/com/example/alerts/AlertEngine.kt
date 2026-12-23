package com.example.alerts

import com.example.location.GeoMath
import com.example.model.ActiveAlert
import com.example.model.CameraItem
import com.example.model.CameraType
import com.example.model.DriverLocation
import com.example.model.DriverSettings
import com.example.model.LimaBounds
import java.util.concurrent.ConcurrentHashMap

data class AlertTrigger(
    val camera: CameraItem,
    val distanceMeters: Int,
    val stageMeters: Int
)

data class AlertEvaluationResult(
    val bannerAlert: ActiveAlert?,
    val voiceTrigger: AlertTrigger?,
    val speedWarningLimitKmh: Int? = null
)

class AlertEngine {
    private val lastAlertedTimes = ConcurrentHashMap<String, Long>()
    private val lastKnownDistances = ConcurrentHashMap<String, Double>()
    private var lastSpeedWarningMillis = 0L

    companion object {
        private const val MIN_SPEED_KMH = 5.0f
        private const val CONE_HALF_ANGLE_DEG = 60.0f
        private const val COOLDOWN_MILLIS = 10L * 60L * 1000L // 10 minutos
        private const val SPEED_WARNING_COOLDOWN_MS = 60L * 1000L // 60 segundos
        private const val RESET_DISTANCE_METERS = 1000.0      // 1 km
        private const val NEAR_STAGE_METERS = 200
    }

    fun reset() {
        lastAlertedTimes.clear()
        lastKnownDistances.clear()
        lastSpeedWarningMillis = 0L
    }

    fun evaluate(
        location: DriverLocation,
        cameras: List<CameraItem>,
        settings: DriverSettings,
        nowMillis: Long = System.currentTimeMillis()
    ): AlertEvaluationResult {
        // Check speed limit warning (optional safety feature)
        val speedWarning: Int? = if (
            settings.voiceEnabled &&
            settings.speedLimitAlertKmh > 0 &&
            location.speedKmh > settings.speedLimitAlertKmh + 2f &&
            (nowMillis - lastSpeedWarningMillis) >= SPEED_WARNING_COOLDOWN_MS
        ) {
            lastSpeedWarningMillis = nowMillis
            settings.speedLimitAlertKmh
        } else {
            null
        }

        // Clear cooldowns if driver moved > 1 km away from previously alerted points
        val iter = lastKnownDistances.entries.iterator()
        while (iter.hasNext()) {
            val entry = iter.next()
            val cam = cameras.firstOrNull { it.id == entry.key }
            if (cam != null) {
                val dist = GeoMath.haversineMeters(location.lat, location.lng, cam.lat, cam.lng)
                if (dist > RESET_DISTANCE_METERS) {
                    lastAlertedTimes.remove("${cam.id}_far")
                    lastAlertedTimes.remove("${cam.id}_near")
                    iter.remove()
                }
            }
        }

        if (location.speedKmh <= MIN_SPEED_KMH) {
            return AlertEvaluationResult(bannerAlert = null, voiceTrigger = null, speedWarningLimitKmh = null)
        }

        val farStageMeters = settings.alertDistanceMeters.coerceIn(300, 800)

        val candidates = cameras.mapNotNull { cam ->
            if (!LimaBounds.isInside(cam.lat, cam.lng)) return@mapNotNull null
            if (cam.isDoubtful) return@mapNotNull null
            if (cam.isExpired(nowMillis)) return@mapNotNull null

            val isMobileOrAtu = cam.type == CameraType.MOBILE || cam.type == CameraType.OPERATIVE
            if (isMobileOrAtu && !settings.mobileAlertsEnabled) return@mapNotNull null
            if (cam.type.isRoadHazard && !settings.hazardAlertsEnabled) return@mapNotNull null

            val dist = GeoMath.haversineMeters(location.lat, location.lng, cam.lat, cam.lng)
            if (dist > farStageMeters + 40.0) return@mapNotNull null

            // Only alert points ahead within ±60° of current bearing
            val bearing = location.bearingDeg
            if (bearing != null) {
                val targetBearing = GeoMath.bearingDegrees(location.lat, location.lng, cam.lat, cam.lng)
                if (GeoMath.angleDifferenceDegrees(bearing, targetBearing) > CONE_HALF_ANGLE_DEG) {
                    return@mapNotNull null
                }
            }
            cam to dist
        }.sortedBy { it.second }

        val closest = candidates.firstOrNull()
            ?: return AlertEvaluationResult(bannerAlert = null, voiceTrigger = null, speedWarningLimitKmh = speedWarning)
        val closestCam = closest.first
        val closestDistMeters = closest.second.toInt().coerceAtLeast(1)

        val banner = ActiveAlert(
            camera = closestCam,
            distanceMeters = closestDistMeters,
            isCritical200m = closestDistMeters <= NEAR_STAGE_METERS + 20
        )

        if (!settings.voiceEnabled) {
            return AlertEvaluationResult(bannerAlert = banner, voiceTrigger = null, speedWarningLimitKmh = null)
        }

        val stageKey: String
        val stageTargetMeters: Int
        if (closestDistMeters <= NEAR_STAGE_METERS + 20) {
            stageKey = "${closestCam.id}_near"
            stageTargetMeters = NEAR_STAGE_METERS
        } else {
            stageKey = "${closestCam.id}_far"
            stageTargetMeters = farStageMeters
        }

        val lastTime = lastAlertedTimes[stageKey]
        val shouldSpeak = lastTime == null || (nowMillis - lastTime) >= COOLDOWN_MILLIS

        val trigger = if (shouldSpeak) {
            lastAlertedTimes[stageKey] = nowMillis
            lastKnownDistances[closestCam.id] = closest.second
            AlertTrigger(
                camera = closestCam,
                distanceMeters = closestDistMeters,
                stageMeters = stageTargetMeters
            )
        } else {
            null
        }

        return AlertEvaluationResult(
            bannerAlert = banner,
            voiceTrigger = trigger,
            speedWarningLimitKmh = if (trigger == null) speedWarning else null
        )
    }
}
