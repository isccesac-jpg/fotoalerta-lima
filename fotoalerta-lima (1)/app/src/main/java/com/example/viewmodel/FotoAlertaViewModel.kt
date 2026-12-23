package com.example.viewmodel

import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppRuntimeBus
import com.example.data.CameraRepository
import com.example.data.LocalCameraStore
import com.example.location.AddressGeocoder
import com.example.location.AddressSearchResult
import com.example.location.GeoMath
import com.example.model.AccessStatus
import com.example.model.ActiveAlert
import com.example.model.AdminAccessConfig
import com.example.model.AppConfig
import com.example.model.CameraItem
import com.example.model.CameraType
import com.example.model.DriverEvent
import com.example.model.DriverLicense
import com.example.model.DriverLocation
import com.example.model.DriverSettings
import com.example.model.GpsStatus
import com.example.model.LimaBounds
import com.example.service.DrivingAlertService
import com.example.voice.VoiceAlertManager
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.ceil

sealed interface CameraStreamState {
    data object Loading : CameraStreamState
    data class Ready(
        val cameras: List<CameraItem>,
        val isOfflineFallback: Boolean = false,
        val notice: String? = null
    ) : CameraStreamState
}

class FotoAlertaViewModel(
    private val repository: CameraRepository,
    private val localStore: LocalCameraStore,
    private val currentUserId: String,
    private val userEmail: String?,
    private val userDisplayName: String? = null
) : ViewModel() {

    private companion object {
        const val TAG = "FotoAlertaVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }

    val isAdmin: Boolean = AdminAccessConfig.isAdminEmail(userEmail)

    private val _settings = MutableStateFlow(localStore.loadSettings())
    val settings: StateFlow<DriverSettings> = _settings.asStateFlow()

    private val _selectedCameraId = MutableStateFlow<String?>(null)
    val selectedCameraId: StateFlow<String?> = _selectedCameraId.asStateFlow()

    private val _manualReportMode = MutableStateFlow(false)
    val manualReportMode: StateFlow<Boolean> = _manualReportMode.asStateFlow()

    private val _adminMapPickMode = MutableStateFlow(false)
    val adminMapPickMode: StateFlow<Boolean> = _adminMapPickMode.asStateFlow()

    private val _adminPickedLatLng = MutableStateFlow<Pair<Double, Double>?>(null)
    val adminPickedLatLng: StateFlow<Pair<Double, Double>?> = _adminPickedLatLng.asStateFlow()

    private val _followUser = MutableStateFlow(true)
    val followUser: StateFlow<Boolean> = _followUser.asStateFlow()

    private val _centerTrigger = MutableStateFlow(0)
    val centerTrigger: StateFlow<Int> = _centerTrigger.asStateFlow()

    private val _simulatedAlert = MutableStateFlow<ActiveAlert?>(null)
    val simulatedAlert: StateFlow<ActiveAlert?> = _simulatedAlert.asStateFlow()

    private val _localRevision = MutableStateFlow(0)
    private val _accessRefreshTick = MutableStateFlow(0)
    private val _adminCameras = MutableStateFlow(localStore.loadAdminCameras())
    val adminCameras: StateFlow<List<CameraItem>> = _adminCameras.asStateFlow()

    private val _hideExampleSeeds = MutableStateFlow(localStore.isExampleSeedsHidden())
    val hideExampleSeeds: StateFlow<Boolean> = _hideExampleSeeds.asStateFlow()

    val isDriving: StateFlow<Boolean> = AppRuntimeBus.isDriving
    val gpsStatus: StateFlow<GpsStatus> = AppRuntimeBus.gpsStatus
    val driverLocation: StateFlow<DriverLocation?> = AppRuntimeBus.driverLocation
    val activeAlert: StateFlow<ActiveAlert?> = AppRuntimeBus.activeAlert
    val statusBannerMessage: StateFlow<String?> = AppRuntimeBus.statusBannerMessage

    val appConfig: StateFlow<AppConfig> = repository.observeAppConfig()
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Using cached appConfig", firestoreError ?: error)
            emit(localStore.loadCachedAppConfig())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = localStore.loadCachedAppConfig()
        )

    private val trialStartStream: StateFlow<Long?> = if (isAdmin) {
        MutableStateFlow(System.currentTimeMillis()).asStateFlow()
    } else {
        repository.observeAndEnsureUserTrial(currentUserId)
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                Log.w(TAG, "Using cached trial start", firestoreError ?: error)
                emit(localStore.getCachedTrialStart(currentUserId))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = localStore.getCachedTrialStart(currentUserId)
            )
    }

    private val userLicenseStream: StateFlow<DriverLicense?> = if (isAdmin || userEmail.isNullOrBlank()) {
        MutableStateFlow<DriverLicense?>(null).asStateFlow()
    } else {
        repository.observeUserLicense(userEmail)
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                Log.w(TAG, "Error observing user license", firestoreError ?: error)
                emit(null)
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = null
            )
    }

    val allLicenses: StateFlow<List<DriverLicense>> = if (isAdmin) {
        repository.observeAllLicenses()
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                Log.w(TAG, "Error observing all licenses", firestoreError ?: error)
                emit(emptyList())
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList()
            )
    } else {
        flowOf(emptyList<DriverLicense>()).stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList()
        )
    }

    val driverEvents: StateFlow<List<DriverEvent>> = if (isAdmin) {
        repository.observeDriverEvents()
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                Log.w(TAG, "Error observing driver events", firestoreError ?: error)
                emit(emptyList())
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList()
            )
    } else {
        flowOf(emptyList<DriverEvent>()).stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList()
        )
    }

    val accessStatus: StateFlow<AccessStatus> = combine(
        appConfig,
        trialStartStream,
        userLicenseStream,
        _accessRefreshTick
    ) { config, trialStartMs, license, _ ->
        val now = System.currentTimeMillis()
        when {
            isAdmin -> {
                AccessStatus.Granted(
                    isAdmin = true,
                    accessLabel = "Administrador"
                )
            }
            !config.paywallEnabled -> {
                localStore.saveLastKnownAccess(currentUserId, true, trialStartMs)
                AccessStatus.Granted(
                    isAdmin = false,
                    accessLabel = "Acceso libre (lanzamiento)"
                )
            }
            license != null && license.isCurrentlyValid(now) -> {
                localStore.saveLastKnownAccess(currentUserId, true, trialStartMs)
                val label = if (license.lifetime) {
                    "Licencia activa · ${license.planName}"
                } else {
                    val daysLeft = ceil(
                        ((license.expiresAtMillis - now).coerceAtLeast(0L)).toDouble() /
                            AdminAccessConfig.DAY_MILLIS
                    ).toInt().coerceAtLeast(1)
                    "Licencia activa · ${license.planName} ($daysLeft d)"
                }
                AccessStatus.Granted(
                    isAdmin = false,
                    accessLabel = label,
                    licensePlan = license.planName
                )
            }
            config.trialDays > 0 && trialStartMs == null -> {
                if (localStore.getLastKnownAccess(currentUserId)) {
                    AccessStatus.Granted(
                        isAdmin = false,
                        accessLabel = "Prueba gratis (${config.trialDays} días)",
                        trialDaysRemaining = config.trialDays
                    )
                } else {
                    AccessStatus.Expired(
                        userEmail = userEmail ?: "",
                        config = config
                    )
                }
            }
            config.trialDays > 0 && trialStartMs != null -> {
                val trialEndMs = trialStartMs + config.trialDays.toLong() * AdminAccessConfig.DAY_MILLIS
                if (now < trialEndMs) {
                    val daysLeft = ceil(
                        (trialEndMs - now).toDouble() / AdminAccessConfig.DAY_MILLIS
                    ).toInt().coerceAtLeast(1)
                    localStore.saveLastKnownAccess(currentUserId, true, trialStartMs)
                    AccessStatus.Granted(
                        isAdmin = false,
                        accessLabel = "Prueba gratis · quedan $daysLeft días",
                        trialDaysRemaining = daysLeft
                    )
                } else {
                    localStore.saveLastKnownAccess(currentUserId, false, trialStartMs)
                    AccessStatus.Expired(
                        userEmail = userEmail ?: "",
                        config = config
                    )
                }
            }
            else -> {
                localStore.saveLastKnownAccess(currentUserId, false, trialStartMs)
                AccessStatus.Expired(
                    userEmail = userEmail ?: "",
                    config = config
                )
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = if (isAdmin) {
            AccessStatus.Granted(isAdmin = true, accessLabel = "Administrador")
        } else {
            AccessStatus.Loading
        }
    )

    private val remoteStream: StateFlow<Pair<List<CameraItem>?, String?>> = repository.observeCameras()
        .map<List<CameraItem>, Pair<List<CameraItem>?, String?>> { list -> list to null }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing cameras, using local cache", rootError)
            emit(null to "Sin conexión en tiempo real. Usando copia local.")
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = null to null
        )

    val camerasState: StateFlow<CameraStreamState> = combine(
        remoteStream,
        appConfig,
        _localRevision
    ) { (remoteList, offlineNotice), config, _ ->
        val base = remoteList ?: localStore.loadCachedCameras()
        val adminCams = localStore.loadAdminCameras()
        val hideSeeds = config.hideExampleSeeds || localStore.isExampleSeedsHidden()
        val seeds = if (hideSeeds) emptyList() else localStore.loadSeedCameras()
        val byId = LinkedHashMap<String, CameraItem>()
        adminCams.forEach { byId[it.id] = it }
        base.filter { !it.id.startsWith("seed_") && !it.isExample && !it.id.startsWith("admin_") }
            .forEach { byId[it.id] = it }
        seeds.forEach { if (!byId.containsKey(it.id)) byId[it.id] = it }
        val merged = byId.values.toList()
        localStore.saveCachedCameras(merged)
        CameraStreamState.Ready(
            cameras = merged,
            isOfflineFallback = offlineNotice != null,
            notice = offlineNotice?.let { "$it (${merged.size} puntos)" }
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = CameraStreamState.Ready(
            cameras = localStore.loadCachedCameras(),
            isOfflineFallback = false
        )
    )

    val userVotes: StateFlow<Map<String, String>> = repository.observeUserVotes(currentUserId)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing user votes", firestoreError ?: error)
            emit(emptyMap())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyMap()
        )

    init {
        viewModelScope.launch {
            val uploaded = repository.syncPendingOfflineReports()
            if (uploaded > 0) {
                _localRevision.value = _localRevision.value + 1
                AppRuntimeBus.postBannerMessage(
                    "Se sincronizaron $uploaded reporte(s) pendientes a la comunidad."
                )
            }
        }
        if (!isAdmin && localStore.shouldNotifyLogin(currentUserId)) {
            viewModelScope.launch {
                val cfg = withTimeoutOrNull(3000L) {
                    repository.observeAppConfig().firstOrNull()
                } ?: localStore.loadCachedAppConfig()
                val res = repository.logDriverEvent(
                    eventType = "DRIVER_LOGIN",
                    driverEmail = userEmail.orEmpty(),
                    driverName = userDisplayName.orEmpty(),
                    details = "Ingreso de conductor a FotoAlerta Lima",
                    emailWebhookUrl = cfg.emailWebhookUrl
                )
                if (res.isSuccess) {
                    localStore.markLoginNotified(currentUserId)
                }
            }
        }
    }

    fun acceptSafetyDisclaimer() {
        updateSettings { it.copy(safetyAccepted = true) }
    }

    fun toggleVoice() {
        updateSettings { it.copy(voiceEnabled = !it.voiceEnabled) }
    }

    fun updateSettings(transform: (DriverSettings) -> DriverSettings) {
        val updated = transform(_settings.value)
        _settings.value = updated
        localStore.saveSettings(updated)
    }

    fun selectCamera(cameraId: String?) {
        _selectedCameraId.value = cameraId
    }

    fun setManualReportMode(enabled: Boolean) {
        _manualReportMode.value = enabled
        if (enabled) {
            _selectedCameraId.value = null
            _adminMapPickMode.value = false
        }
    }

    fun setAdminMapPickMode(enabled: Boolean) {
        _adminMapPickMode.value = enabled
        if (enabled) {
            _manualReportMode.value = false
            _selectedCameraId.value = null
        }
    }

    fun onAdminPickedOnMap(lat: Double, lng: Double) {
        _adminPickedLatLng.value = lat to lng
        _adminMapPickMode.value = false
    }

    fun clearAdminPickedLatLng() {
        _adminPickedLatLng.value = null
    }

    fun onUserPannedMap() {
        _followUser.value = false
    }

    fun centerMapOnUser() {
        _followUser.value = true
        _centerTrigger.value = _centerTrigger.value + 1
    }

    fun updateForegroundPreviewLocation(location: DriverLocation) {
        if (!AppRuntimeBus.isDriving.value) {
            AppRuntimeBus.updateLocation(location)
        }
    }

    fun setGpsStatus(status: GpsStatus) {
        if (!AppRuntimeBus.isDriving.value) {
            AppRuntimeBus.setGpsStatus(status)
        }
    }

    fun clearBannerMessage() {
        AppRuntimeBus.postBannerMessage(null)
    }

    fun refreshAccessAndSync() {
        _accessRefreshTick.value = _accessRefreshTick.value + 1
        viewModelScope.launch {
            val uploaded = repository.syncPendingOfflineReports()
            if (uploaded > 0) {
                _localRevision.value = _localRevision.value + 1
            }
        }
    }

    fun startDriving(context: Context) {
        val intent = Intent(context, DrivingAlertService::class.java).apply {
            action = DrivingAlertService.ACTION_START
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent)
        } else {
            context.startService(intent)
        }
    }

    fun stopDriving(context: Context) {
        val intent = Intent(context, DrivingAlertService::class.java).apply {
            action = DrivingAlertService.ACTION_STOP
        }
        context.startService(intent)
    }

    suspend fun searchAddressInLima(context: Context, query: String): Result<List<AddressSearchResult>> {
        return AddressGeocoder.searchInLima(context, query)
    }

    suspend fun addAdminCamera(
        lat: Double,
        lng: Double,
        type: CameraType,
        reference: String,
        publishToCloud: Boolean
    ): Result<CameraItem> {
        if (!LimaBounds.isInside(lat, lng)) {
            return Result.failure(
                IllegalArgumentException(
                    "Las coordenadas deben estar dentro de Lima y Callao (lat -12.30 a -11.75, lng -77.20 a -76.80)."
                )
            )
        }
        if (publishToCloud && isAdmin) {
            val cloudRes = repository.publishAdminCameraToCloud(lat, lng, type, reference)
            if (cloudRes.isSuccess) {
                _localRevision.value = _localRevision.value + 1
                AppRuntimeBus.postBannerMessage("Cámara publicada en la nube para todos los conductores.")
                return cloudRes
            }
            // Fallback to local memory so admin never loses work offline
        }
        val item = localStore.addAdminCamera(lat, lng, type, reference)
        _adminCameras.value = localStore.loadAdminCameras()
        _localRevision.value = _localRevision.value + 1
        AppRuntimeBus.postBannerMessage("Cámara guardada en la memoria del celular.")
        return Result.success(item)
    }

    suspend fun syncLocalAdminCamerasToCloud(): Result<Int> {
        val res = repository.syncAdminLocalCamerasToCloud()
        _adminCameras.value = localStore.loadAdminCameras()
        _localRevision.value = _localRevision.value + 1
        return res
    }

    suspend fun deleteCloudCamera(cameraId: String): Result<Unit> {
        val res = repository.deleteCloudCamera(cameraId)
        if (res.isSuccess) {
            if (_selectedCameraId.value == cameraId) _selectedCameraId.value = null
            _localRevision.value = _localRevision.value + 1
        }
        return res
    }

    fun deleteAdminCameraFromMemory(cameraId: String) {
        _adminCameras.value = localStore.deleteAdminCamera(cameraId)
        if (_selectedCameraId.value == cameraId) {
            _selectedCameraId.value = null
        }
        _localRevision.value = _localRevision.value + 1
    }

    fun setHideExampleSeeds(hidden: Boolean) {
        localStore.setExampleSeedsHidden(hidden)
        _hideExampleSeeds.value = hidden
        _localRevision.value = _localRevision.value + 1
        if (isAdmin) {
            viewModelScope.launch {
                val current = appConfig.value
                if (current.hideExampleSeeds != hidden) {
                    repository.saveAppConfig(current.copy(hideExampleSeeds = hidden))
                }
            }
        }
    }

    suspend fun saveAppConfig(config: AppConfig): Result<Unit> {
        localStore.setExampleSeedsHidden(config.hideExampleSeeds)
        _hideExampleSeeds.value = config.hideExampleSeeds
        val res = repository.saveAppConfig(config)
        _localRevision.value = _localRevision.value + 1
        return res
    }

    suspend fun upsertLicense(
        email: String,
        active: Boolean,
        planName: String,
        lifetime: Boolean,
        daysValid: Int,
        notes: String
    ): Result<Unit> {
        return repository.upsertLicense(
            email = email,
            active = active,
            planName = planName,
            lifetime = lifetime,
            daysValid = daysValid,
            notes = notes
        )
    }

    suspend fun deleteLicense(licenseId: String): Result<Unit> {
        return repository.deleteLicense(licenseId)
    }

    suspend fun reportYapePayment(operationCode: String, planDetails: String): Result<Unit> {
        val cleanOp = operationCode.trim().take(80)
        val details = buildString {
            append("Pago por Yape reportado")
            if (planDetails.isNotBlank()) append(" · $planDetails")
            if (cleanOp.isNotBlank()) append(" · Op: $cleanOp")
        }
        return repository.logDriverEvent(
            eventType = "YAPE_PAYMENT_REPORTED",
            driverEmail = userEmail.orEmpty(),
            driverName = userDisplayName.orEmpty(),
            details = details,
            emailWebhookUrl = appConfig.value.emailWebhookUrl
        )
    }

    suspend fun markDriverEventHandled(eventId: String, handled: Boolean): Result<Unit> {
        return repository.markDriverEventHandled(eventId, handled)
    }

    suspend fun deleteDriverEvent(eventId: String): Result<Unit> {
        return repository.deleteDriverEvent(eventId)
    }

    fun exportAdminCamerasJson(): String = localStore.exportAdminCamerasJson()

    fun importAdminCamerasJson(rawJson: String): Result<Int> {
        val res = localStore.importAdminCamerasJson(rawJson)
        if (res.isSuccess) {
            _adminCameras.value = localStore.loadAdminCameras()
            _localRevision.value = _localRevision.value + 1
        }
        return res
    }

    fun reportQuick(
        type: CameraType,
        ahead200m: Boolean,
        voiceManager: VoiceAlertManager?,
        manualLatLng: Pair<Double, Double>? = null,
        customReference: String? = null
    ) {
        viewModelScope.launch {
            val targetLatLng = when {
                manualLatLng != null -> manualLatLng
                else -> {
                    val loc = AppRuntimeBus.driverLocation.value
                    if (loc == null) {
                        AppRuntimeBus.postBannerMessage(
                            "Sin señal GPS actual. Toca 'Marcar en el mapa' para elegir el punto."
                        )
                        return@launch
                    }
                    if (ahead200m) {
                        GeoMath.projectPointAhead(
                            loc.lat,
                            loc.lng,
                            loc.bearingDeg ?: 0f,
                            200.0
                        )
                    } else {
                        loc.lat to loc.lng
                    }
                }
            }

            if (!LimaBounds.isInside(targetLatLng.first, targetLatLng.second)) {
                AppRuntimeBus.postBannerMessage(
                    "Solo se permiten reportes dentro de Lima y Callao."
                )
                return@launch
            }

            val ref = customReference?.trim()?.takeIf { it.isNotBlank() } ?: when {
                manualLatLng != null -> "${type.displayLabel} marcada en mapa"
                ahead200m -> "${type.displayLabel} a 200 m adelante"
                else -> "${type.displayLabel} reportada aquí"
            }

            val result = repository.reportCamera(
                lat = targetLatLng.first,
                lng = targetLatLng.second,
                type = type,
                reference = ref
            )

            if (result.isSuccess) {
                _manualReportMode.value = false
                if (_settings.value.voiceEnabled) {
                    voiceManager?.speakReportConfirmation(_settings.value.voiceVolume)
                }
                AppRuntimeBus.postBannerMessage("Gracias, reporte enviado a la comunidad.")
            } else {
                val msg = result.exceptionOrNull()?.message ?: "Error al guardar el reporte."
                AppRuntimeBus.postBannerMessage(msg)
            }
        }
    }

    fun voteCamera(camera: CameraItem, isConfirm: Boolean) {
        viewModelScope.launch {
            val result = repository.voteCamera(camera, isConfirm)
            if (result.isSuccess) {
                _adminCameras.value = localStore.loadAdminCameras()
                _localRevision.value = _localRevision.value + 1
                val label = if (isConfirm) "Confirmaste: Sigue ahí." else "Reportaste: Ya no está."
                AppRuntimeBus.postBannerMessage(label)
            } else {
                AppRuntimeBus.postBannerMessage(
                    result.exceptionOrNull()?.message ?: "No se pudo registrar tu voto."
                )
            }
        }
    }

    fun testVoice(voiceManager: VoiceAlertManager) {
        voiceManager.speakTestVoice(_settings.value.voiceVolume)
    }

    fun simulateCamera500m(voiceManager: VoiceAlertManager) {
        voiceManager.speakApproachAlert(
            type = CameraType.FIXED,
            stageMeters = 500,
            volume = _settings.value.voiceVolume
        )
        viewModelScope.launch {
            _simulatedAlert.value = ActiveAlert(
                camera = CameraItem(
                    id = "sim_500m",
                    userId = "sim",
                    lat = LimaBounds.LIMA_CENTER_LAT,
                    lng = LimaBounds.LIMA_CENTER_LNG,
                    type = CameraType.FIXED,
                    reference = "SIMULACIÓN DE PRUEBA (500 m)",
                    confirmations = 1,
                    denials = 0,
                    createdAtMillis = System.currentTimeMillis(),
                    updatedAtMillis = System.currentTimeMillis(),
                    isExample = true
                ),
                distanceMeters = 500,
                isCritical200m = false
            )
            delay(5000L)
            _simulatedAlert.value = null
        }
    }
}
