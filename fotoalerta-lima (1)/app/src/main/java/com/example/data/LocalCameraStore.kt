package com.example.data

import android.content.Context
import android.content.SharedPreferences
import com.example.model.ActiveAlert
import com.example.model.CameraItem
import com.example.model.CameraType
import com.example.model.DriverLocation
import com.example.model.DriverSettings
import com.example.model.GpsStatus
import com.example.model.LimaBounds
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Singleton state & offline cache shared safely between MainActivity/ViewModel,
 * DrivingAlertService, and ReportActionReceiver (notification action buttons).
 */
object AppRuntimeBus {
    private val _isDriving = MutableStateFlow(false)
    val isDriving: StateFlow<Boolean> = _isDriving.asStateFlow()

    private val _gpsStatus = MutableStateFlow(GpsStatus.INACTIVE)
    val gpsStatus: StateFlow<GpsStatus> = _gpsStatus.asStateFlow()

    private val _driverLocation = MutableStateFlow<DriverLocation?>(null)
    val driverLocation: StateFlow<DriverLocation?> = _driverLocation.asStateFlow()

    private val _activeAlert = MutableStateFlow<ActiveAlert?>(null)
    val activeAlert: StateFlow<ActiveAlert?> = _activeAlert.asStateFlow()

    private val _cachedCameras = MutableStateFlow<List<CameraItem>>(emptyList())
    val cachedCameras: StateFlow<List<CameraItem>> = _cachedCameras.asStateFlow()

    private val _statusBannerMessage = MutableStateFlow<String?>(null)
    val statusBannerMessage: StateFlow<String?> = _statusBannerMessage.asStateFlow()

    fun setDriving(active: Boolean) {
        _isDriving.value = active
        if (!active) {
            _activeAlert.value = null
            _gpsStatus.value = GpsStatus.INACTIVE
        }
    }

    fun setGpsStatus(status: GpsStatus) {
        _gpsStatus.value = status
    }

    fun updateLocation(location: DriverLocation) {
        _driverLocation.value = location
        _gpsStatus.value = GpsStatus.ACTIVE
    }

    fun setActiveAlert(alert: ActiveAlert?) {
        _activeAlert.value = alert
    }

    fun setCachedCameras(cameras: List<CameraItem>) {
        _cachedCameras.value = cameras
    }

    fun postBannerMessage(msg: String?) {
        _statusBannerMessage.value = msg
    }
}

class LocalCameraStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences("fotoalerta_lima_prefs", Context.MODE_PRIVATE)
    private val cacheFile = File(appContext.filesDir, "cameras_cache_lima.json")
    private val adminFile = File(appContext.filesDir, "admin_cameras_lima.json")

    fun loadSettings(): DriverSettings {
        return DriverSettings(
            voiceEnabled = prefs.getBoolean("voice_enabled", true),
            voiceVolume = prefs.getFloat("voice_volume", 1.0f).coerceIn(0.1f, 1.0f),
            alertDistanceMeters = prefs.getInt("alert_distance_m", 500).let {
                if (it in listOf(300, 500, 800)) it else 500
            },
            mobileAlertsEnabled = prefs.getBoolean("mobile_alerts_enabled", true),
            hazardAlertsEnabled = prefs.getBoolean("hazard_alerts_enabled", true),
            speedLimitAlertKmh = prefs.getInt("speed_limit_alert_kmh", 0).let {
                if (it in listOf(0, 40, 50, 60, 80)) it else 0
            },
            safetyAccepted = prefs.getBoolean("safety_accepted", false),
            stepLocationDone = prefs.getBoolean("step_location_done", false),
            stepNotificationsDone = prefs.getBoolean("step_notifications_done", false),
            stepBatteryDone = prefs.getBoolean("step_battery_done", false),
            stepVolumeDone = prefs.getBoolean("step_volume_done", false),
            stepTestDone = prefs.getBoolean("step_test_done", false)
        )
    }

    fun saveSettings(settings: DriverSettings) {
        prefs.edit()
            .putBoolean("voice_enabled", settings.voiceEnabled)
            .putFloat("voice_volume", settings.voiceVolume)
            .putInt("alert_distance_m", settings.alertDistanceMeters)
            .putBoolean("mobile_alerts_enabled", settings.mobileAlertsEnabled)
            .putBoolean("hazard_alerts_enabled", settings.hazardAlertsEnabled)
            .putInt("speed_limit_alert_kmh", settings.speedLimitAlertKmh)
            .putBoolean("safety_accepted", settings.safetyAccepted)
            .putBoolean("step_location_done", settings.stepLocationDone)
            .putBoolean("step_notifications_done", settings.stepNotificationsDone)
            .putBoolean("step_battery_done", settings.stepBatteryDone)
            .putBoolean("step_volume_done", settings.stepVolumeDone)
            .putBoolean("step_test_done", settings.stepTestDone)
            .apply()
    }

    fun isExampleSeedsHidden(): Boolean = prefs.getBoolean("hide_example_seeds", false)

    fun setExampleSeedsHidden(hidden: Boolean) {
        prefs.edit().putBoolean("hide_example_seeds", hidden).apply()
    }

    fun loadSeedCameras(): List<CameraItem> {
        if (isExampleSeedsHidden()) return emptyList()
        return try {
            val rawJson = appContext.assets.open("cameras-seed.json").bufferedReader().use { it.readText() }
            parseCameraArray(rawJson)
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun loadAdminCameras(): List<CameraItem> {
        if (!adminFile.exists()) return emptyList()
        return try {
            val now = System.currentTimeMillis()
            parseCameraArray(adminFile.readText())
                .filter { LimaBounds.isInside(it.lat, it.lng) && !it.isExpired(now) }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveAdminCameras(cameras: List<CameraItem>) {
        val jsonArray = encodeCameraArray(cameras)
        try {
            adminFile.writeText(jsonArray.toString(2))
        } catch (_: Exception) {
        }
    }

    fun addAdminCamera(
        lat: Double,
        lng: Double,
        type: CameraType,
        reference: String
    ): CameraItem {
        val now = System.currentTimeMillis()
        val item = CameraItem(
            id = "admin_${UUID.randomUUID().toString().replace("-", "").take(12)}",
            userId = "admin_local",
            lat = lat,
            lng = lng,
            type = type,
            reference = reference.trim().take(120).ifBlank { type.displayLabel },
            confirmations = 1,
            denials = 0,
            createdAtMillis = now,
            updatedAtMillis = now,
            isExample = false
        )
        val updated = listOf(item) + loadAdminCameras()
        saveAdminCameras(updated)
        upsertLocalCamera(item)
        return item
    }

    fun deleteAdminCamera(cameraId: String): List<CameraItem> {
        val updatedAdmin = loadAdminCameras().filterNot { it.id == cameraId }
        saveAdminCameras(updatedAdmin)
        val updatedCache = loadCachedCameras().filterNot { it.id == cameraId }
        saveCachedCameras(updatedCache)
        return updatedAdmin
    }

    fun exportAdminCamerasJson(): String {
        return encodeCameraArray(loadAdminCameras()).toString(2)
    }

    fun importAdminCamerasJson(rawJson: String): Result<Int> {
        return try {
            val parsed = parseCameraArray(rawJson)
                .filter { LimaBounds.isInside(it.lat, it.lng) }
                .map { cam ->
                    val safeId = if (cam.id.startsWith("admin_")) {
                        cam.id
                    } else {
                        "admin_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                    }
                    cam.copy(id = safeId, userId = "admin_local", isExample = false)
                }
            if (parsed.isEmpty()) {
                return Result.failure(
                    IllegalArgumentException("No se encontraron cámaras válidas dentro de Lima y Callao.")
                )
            }
            val current = loadAdminCameras()
            val existingIds = current.map { it.id }.toSet()
            val merged = current + parsed.filter { it.id !in existingIds }
            saveAdminCameras(merged)
            loadCachedCameras()
            Result.success(parsed.size)
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException("JSON inválido: ${e.message}"))
        }
    }

    fun loadCachedCameras(): List<CameraItem> {
        val now = System.currentTimeMillis()
        val cached = if (cacheFile.exists()) {
            try {
                parseCameraArray(cacheFile.readText())
            } catch (_: Exception) {
                emptyList()
            }
        } else {
            emptyList()
        }
        val adminCams = loadAdminCameras()
        val seeds = loadSeedCameras()
        val combined = LinkedHashMap<String, CameraItem>()
        adminCams.forEach { combined[it.id] = it }
        cached.filter { !it.isExample && !it.id.startsWith("seed_") }.forEach {
            if (!combined.containsKey(it.id)) combined[it.id] = it
        }
        seeds.forEach {
            if (!combined.containsKey(it.id)) combined[it.id] = it
        }
        val filtered = combined.values.filter {
            LimaBounds.isInside(it.lat, it.lng) && !it.isExpired(now)
        }
        AppRuntimeBus.setCachedCameras(filtered)
        return filtered
    }

    fun saveCachedCameras(cameras: List<CameraItem>) {
        val now = System.currentTimeMillis()
        val adminCams = loadAdminCameras()
        val byId = LinkedHashMap<String, CameraItem>()
        cameras.forEach { byId[it.id] = it }
        adminCams.forEach { byId[it.id] = it }
        val valid = byId.values.filter { LimaBounds.isInside(it.lat, it.lng) && !it.isExpired(now) }
        try {
            cacheFile.writeText(encodeCameraArray(valid).toString())
        } catch (_: Exception) {
        }
        AppRuntimeBus.setCachedCameras(valid)
    }

    fun upsertLocalCamera(camera: CameraItem): List<CameraItem> {
        val current = loadCachedCameras().toMutableList()
        val idx = current.indexOfFirst { it.id == camera.id }
        if (idx >= 0) {
            current[idx] = camera
        } else {
            current.add(0, camera)
        }
        saveCachedCameras(current)
        return current
    }

    fun removeLocalCamera(cameraId: String): List<CameraItem> {
        val updatedCache = loadCachedCameras().filterNot { it.id == cameraId }
        saveCachedCameras(updatedCache)
        return updatedCache
    }

    fun getPendingLocalReports(): List<CameraItem> {
        val now = System.currentTimeMillis()
        return loadCachedCameras().filter {
            it.id.startsWith("local_") && !it.isExample && !it.isExpired(now)
        }
    }

    fun saveLastKnownAccess(uid: String, hasAccess: Boolean, trialStartMs: Long?) {
        prefs.edit()
            .putBoolean("access_ok_$uid", hasAccess)
            .apply {
                if (trialStartMs != null) putLong("trial_start_$uid", trialStartMs)
            }
            .apply()
    }

    fun getLastKnownAccess(uid: String): Boolean {
        return prefs.getBoolean("access_ok_$uid", true)
    }

    fun getCachedTrialStart(uid: String): Long? {
        val v = prefs.getLong("trial_start_$uid", -1L)
        return if (v > 0L) v else null
    }

    fun shouldNotifyLogin(uid: String, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val last = prefs.getLong("last_login_notify_$uid", 0L)
        // Notify once per 4 hours per driver so quick screen rotations/reopens don't spam owner email
        return (nowMillis - last) >= 4L * 60L * 60L * 1000L
    }

    fun markLoginNotified(uid: String, nowMillis: Long = System.currentTimeMillis()) {
        prefs.edit().putLong("last_login_notify_$uid", nowMillis).apply()
    }

    fun saveCachedAppConfig(config: com.example.model.AppConfig) {
        prefs.edit()
            .putBoolean("cfg_paywall", config.paywallEnabled)
            .putInt("cfg_trial_days", config.trialDays)
            .putBoolean("cfg_hide_seeds", config.hideExampleSeeds)
            .putInt("cfg_ver_code", config.latestVersionCode)
            .putString("cfg_ver_name", config.latestVersionName)
            .putString("cfg_update_url", config.updateUrl)
            .putString("cfg_yape_phone", config.yapePhone)
            .putString("cfg_support_url", config.supportWhatsAppUrl)
            .putString("cfg_email_webhook_url", config.emailWebhookUrl)
            .putString("cfg_promo_label", config.promoPriceLabel)
            .apply()
    }

    fun loadCachedAppConfig(): com.example.model.AppConfig {
        return com.example.model.AppConfig(
            paywallEnabled = prefs.getBoolean("cfg_paywall", true),
            trialDays = prefs.getInt("cfg_trial_days", com.example.model.AdminAccessConfig.DEFAULT_TRIAL_DAYS),
            hideExampleSeeds = prefs.getBoolean("cfg_hide_seeds", false),
            latestVersionCode = prefs.getInt("cfg_ver_code", 1),
            latestVersionName = prefs.getString("cfg_ver_name", "1.0") ?: "1.0",
            updateUrl = prefs.getString("cfg_update_url", "") ?: "",
            yapePhone = prefs.getString("cfg_yape_phone", "") ?: "",
            supportWhatsAppUrl = prefs.getString("cfg_support_url", "") ?: "",
            emailWebhookUrl = prefs.getString("cfg_email_webhook_url", "") ?: "",
            promoPriceLabel = prefs.getString(
                "cfg_promo_label",
                "Acceso completo · Pago mensual por Yape / WhatsApp"
            ) ?: "Acceso completo · Pago mensual por Yape / WhatsApp"
        )
    }

    fun applyLocalVote(cameraId: String, isConfirm: Boolean): List<CameraItem> {
        val now = System.currentTimeMillis()
        val current = loadCachedCameras().map { cam ->
            if (cam.id == cameraId) {
                if (isConfirm) {
                    cam.copy(confirmations = cam.confirmations + 1, updatedAtMillis = now)
                } else {
                    cam.copy(denials = cam.denials + 1, updatedAtMillis = now)
                }
            } else {
                cam
            }
        }
        // Also persist vote onto admin_cameras_lima.json if it is an admin camera
        val adminUpdated = loadAdminCameras().map { cam ->
            if (cam.id == cameraId) {
                if (isConfirm) {
                    cam.copy(confirmations = cam.confirmations + 1, updatedAtMillis = now)
                } else {
                    cam.copy(denials = cam.denials + 1, updatedAtMillis = now)
                }
            } else {
                cam
            }
        }
        saveAdminCameras(adminUpdated)
        saveCachedCameras(current)
        markVotedLocally(cameraId, if (isConfirm) "confirm" else "deny")
        return current
    }

    fun hasVotedLocally(cameraId: String): Boolean {
        return prefs.contains("vote_$cameraId")
    }

    fun markVotedLocally(cameraId: String, voteType: String) {
        prefs.edit().putString("vote_$cameraId", voteType).apply()
    }

    fun todayDateKey(): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    }

    fun getTodayReportCount(): Int {
        val key = "reports_${todayDateKey()}"
        return prefs.getInt(key, 0)
    }

    fun incrementTodayReportCount() {
        val key = "reports_${todayDateKey()}"
        val current = prefs.getInt(key, 0)
        prefs.edit().putInt(key, current + 1).apply()
    }

    private fun encodeCameraArray(cameras: List<CameraItem>): JSONArray {
        val jsonArray = JSONArray()
        cameras.forEach { cam ->
            jsonArray.put(
                JSONObject().apply {
                    put("id", cam.id)
                    put("userId", cam.userId)
                    put("lat", cam.lat)
                    put("lng", cam.lng)
                    put("type", cam.type.name)
                    put("reference", cam.reference)
                    put("confirmations", cam.confirmations)
                    put("denials", cam.denials)
                    put("createdAtMillis", cam.createdAtMillis)
                    put("updatedAtMillis", cam.updatedAtMillis)
                    put("isExample", cam.isExample)
                }
            )
        }
        return jsonArray
    }

    private fun parseCameraArray(rawJson: String): List<CameraItem> {
        val arr = JSONArray(rawJson)
        val now = System.currentTimeMillis()
        val result = mutableListOf<CameraItem>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val lat = obj.optDouble("lat", Double.NaN)
            val lng = obj.optDouble("lng", Double.NaN)
            if (lat.isNaN() || lng.isNaN() || !LimaBounds.isInside(lat, lng)) continue
            val created = obj.optLong("createdAtMillis", now)
            val updated = obj.optLong("updatedAtMillis", created)
            result.add(
                CameraItem(
                    id = obj.optString("id", "local_$i"),
                    userId = obj.optString("userId", "seed"),
                    lat = lat,
                    lng = lng,
                    type = CameraType.fromRaw(obj.optString("type", "FIXED")),
                    reference = obj.optString("reference", "Punto reportado"),
                    confirmations = obj.optInt("confirmations", 1),
                    denials = obj.optInt("denials", 0),
                    createdAtMillis = created,
                    updatedAtMillis = updated,
                    isExample = obj.optBoolean("isExample", false)
                )
            )
        }
        return result
    }
}
