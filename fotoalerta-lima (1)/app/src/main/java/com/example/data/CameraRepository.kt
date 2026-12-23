package com.example.data

import android.content.Context
import com.example.R
import com.example.model.AdminAccessConfig
import com.example.model.AppConfig
import com.example.model.AppConfigDoc
import com.example.model.CameraItem
import com.example.model.CameraReportDoc
import com.example.model.CameraType
import com.example.model.CameraVoteDoc
import com.example.model.DriverEvent
import com.example.model.DriverEventDoc
import com.example.model.DriverLicense
import com.example.model.DriverLicenseDoc
import com.example.model.LimaBounds
import com.example.model.UserTrialDoc
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class CameraRepository(
    private val db: FirebaseFirestore,
    private val localStore: LocalCameraStore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        localStore = LocalCameraStore(context.applicationContext)
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Debes iniciar sesión con Google para sincronizar reportes.")
    }

    fun observeCameras(): Flow<List<CameraItem>> = flow {
        val uid = requireUserId()
        val path = "cameras"
        emitAll(
            db.collection(path)
                .whereEqualTo("region", LimaBounds.REGION_LIMA_CALLAO)
                .snapshots()
                .map { snapshot ->
                    val now = System.currentTimeMillis()
                    val remoteDocs = snapshot.toObjects(
                        CameraReportDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).mapNotNull { doc ->
                        if (!LimaBounds.isInside(doc.lat, doc.lng)) return@mapNotNull null
                        val type = CameraType.fromRaw(doc.type)
                        val createdMs = doc.createdAt?.toDate()?.time ?: now
                        val updatedMs = doc.updatedAt?.toDate()?.time ?: createdMs
                        val item = CameraItem(
                            id = doc.id,
                            userId = doc.userId,
                            lat = doc.lat,
                            lng = doc.lng,
                            type = type,
                            reference = doc.reference.ifBlank { type.displayLabel },
                            confirmations = doc.confirmations.toInt().coerceAtLeast(1),
                            denials = doc.denials.toInt().coerceAtLeast(0),
                            createdAtMillis = createdMs,
                            updatedAtMillis = updatedMs,
                            isExample = false
                        )
                        if (item.isExpired(now)) null else item
                    }

                    val adminCameras = localStore.loadAdminCameras()
                    val hideGlobalSeeds = localStore.loadCachedAppConfig().hideExampleSeeds
                    val seedExamples = if (hideGlobalSeeds) emptyList() else localStore.loadSeedCameras()
                    val existingIds = (remoteDocs + adminCameras).map { it.id }.toSet()
                    val localExtras = localStore.loadCachedCameras().filter {
                        it.id.startsWith("local_") && it.id !in existingIds && !it.isExpired(now)
                    }
                    val merged = adminCameras + remoteDocs + localExtras + seedExamples.filter { it.id !in existingIds }
                    localStore.saveCachedCameras(merged)
                    merged
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeAppConfig(): Flow<AppConfig> = flow {
        val uid = requireUserId()
        val path = "appConfig/public"
        emitAll(
            db.collection("appConfig").document("public")
                .snapshots()
                .map { snapshot ->
                    val doc = snapshot.toObject(
                        AppConfigDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    if (doc == null || !snapshot.exists()) {
                        localStore.loadCachedAppConfig()
                    } else {
                        AppConfig(
                            paywallEnabled = doc.paywallEnabled,
                            trialDays = doc.trialDays.toInt().coerceIn(0, 90),
                            hideExampleSeeds = doc.hideExampleSeeds,
                            latestVersionCode = doc.latestVersionCode.toInt().coerceAtLeast(1),
                            latestVersionName = doc.latestVersionName.ifBlank { "1.0" },
                            updateUrl = doc.updateUrl,
                            yapePhone = doc.yapePhone,
                            supportWhatsAppUrl = doc.supportWhatsAppUrl,
                            emailWebhookUrl = doc.emailWebhookUrl,
                            promoPriceLabel = doc.promoPriceLabel.ifBlank {
                                "Acceso completo · Pago mensual por Yape / WhatsApp"
                            }
                        ).also { localStore.saveCachedAppConfig(it) }
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveAppConfig(config: AppConfig): Result<Unit> {
        val docRef = db.collection("appConfig").document("public")
        return try {
            requireUserId()
            val payload = mapOf(
                "paywallEnabled" to config.paywallEnabled,
                "trialDays" to config.trialDays.coerceIn(0, 90).toLong(),
                "hideExampleSeeds" to config.hideExampleSeeds,
                "latestVersionCode" to config.latestVersionCode.coerceIn(1, 100000).toLong(),
                "latestVersionName" to config.latestVersionName.trim().take(30).ifBlank { "1.0" },
                "updateUrl" to config.updateUrl.trim().take(400),
                "yapePhone" to config.yapePhone.trim().take(60),
                "supportWhatsAppUrl" to config.supportWhatsAppUrl.trim().take(400),
                "emailWebhookUrl" to config.emailWebhookUrl.trim().take(400),
                "promoPriceLabel" to config.promoPriceLabel.trim().take(100),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            localStore.saveCachedAppConfig(config)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun logDriverEvent(
        eventType: String,
        driverEmail: String,
        driverName: String,
        details: String,
        emailWebhookUrl: String
    ): Result<Unit> {
        val docRef = db.collection("driverEvents").document()
        return try {
            val uid = requireUserId()
            val cleanEmail = driverEmail.trim().take(160)
            val cleanName = driverName.trim().take(100)
            val cleanDetails = details.trim().take(300)
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "email" to cleanEmail,
                    "displayName" to cleanName,
                    "eventType" to eventType,
                    "details" to cleanDetails,
                    "handled" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            DriverEmailNotifier.sendOwnerNotification(
                webhookUrl = emailWebhookUrl,
                eventType = eventType,
                driverEmail = cleanEmail,
                driverName = cleanName,
                details = cleanDetails
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    fun observeDriverEvents(): Flow<List<DriverEvent>> = flow {
        val uid = requireUserId()
        val path = "driverEvents"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        DriverEventDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map {
                        DriverEvent(
                            id = it.id,
                            userId = it.userId,
                            email = it.email,
                            displayName = it.displayName,
                            eventType = it.eventType,
                            details = it.details,
                            handled = it.handled,
                            createdAtMillis = it.createdAt?.toDate()?.time ?: System.currentTimeMillis()
                        )
                    }.sortedByDescending { it.createdAtMillis }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun markDriverEventHandled(eventId: String, handled: Boolean): Result<Unit> {
        val docRef = db.collection("driverEvents").document(eventId)
        return try {
            requireUserId()
            docRef.update(mapOf("handled" to handled)).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteDriverEvent(eventId: String): Result<Unit> {
        val docRef = db.collection("driverEvents").document(eventId)
        return try {
            requireUserId()
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    fun observeAndEnsureUserTrial(userId: String): Flow<Long?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "La sesión cambió." }
        val trialRef = db.collection("users").document(uid).collection("account").document("trial")
        try {
            val snap = trialRef.get().await()
            if (!snap.exists()) {
                trialRef.set(
                    mapOf(
                        "userId" to uid,
                        "trialStartedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, trialRef.path)
        }

        emitAll(
            trialRef.snapshots()
                .map { snapshot ->
                    val doc = snapshot.toObject(
                        UserTrialDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    val ms = doc?.trialStartedAt?.toDate()?.time
                    if (ms != null) {
                        localStore.saveLastKnownAccess(uid, localStore.getLastKnownAccess(uid), ms)
                    }
                    ms ?: localStore.getCachedTrialStart(uid)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.GET, trialRef.path)
                    }
                    throw error
                }
        )
    }

    fun observeUserLicense(email: String): Flow<DriverLicense?> = flow {
        val uid = requireUserId()
        val cleanEmail = email.trim().lowercase()
        if (cleanEmail.isBlank()) {
            emit(null)
            return@flow
        }
        val path = "licenses"
        emitAll(
            db.collection(path)
                .whereEqualTo("email", cleanEmail)
                .snapshots()
                .map { snapshot ->
                    val doc = snapshot.toObjects(
                        DriverLicenseDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).firstOrNull()
                    doc?.let {
                        DriverLicense(
                            id = it.id,
                            email = it.email,
                            active = it.active,
                            planName = it.planName.ifBlank { "Mensual" },
                            lifetime = it.lifetime,
                            expiresAtMillis = it.expiresAtMillis,
                            notes = it.notes,
                            updatedAtMillis = it.updatedAt?.toDate()?.time ?: System.currentTimeMillis()
                        )
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeAllLicenses(): Flow<List<DriverLicense>> = flow {
        val uid = requireUserId()
        val path = "licenses"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        DriverLicenseDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map {
                        DriverLicense(
                            id = it.id,
                            email = it.email,
                            active = it.active,
                            planName = it.planName.ifBlank { "Mensual" },
                            lifetime = it.lifetime,
                            expiresAtMillis = it.expiresAtMillis,
                            notes = it.notes,
                            updatedAtMillis = it.updatedAt?.toDate()?.time ?: System.currentTimeMillis()
                        )
                    }.sortedByDescending { it.updatedAtMillis }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun upsertLicense(
        email: String,
        active: Boolean,
        planName: String,
        lifetime: Boolean,
        daysValid: Int,
        notes: String
    ): Result<Unit> {
        val cleanEmail = email.trim().lowercase()
        if (cleanEmail.length < 3 || !cleanEmail.contains("@")) {
            return Result.failure(IllegalArgumentException("Ingresa un correo de Google válido."))
        }
        val docId = AdminAccessConfig.licenseDocIdForEmail(cleanEmail)
        val docRef = db.collection("licenses").document(docId)
        return try {
            requireUserId()
            val expiresAtMillis = if (lifetime) {
                0L
            } else {
                System.currentTimeMillis() + daysValid.coerceIn(1, 3650) * AdminAccessConfig.DAY_MILLIS
            }
            val cleanPlan = planName.trim().take(60).ifBlank { "Mensual" }
            val cleanNotes = notes.trim().take(200)

            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "email" to cleanEmail,
                        "active" to active,
                        "planName" to cleanPlan,
                        "lifetime" to lifetime,
                        "expiresAtMillis" to expiresAtMillis,
                        "notes" to cleanNotes,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "email" to cleanEmail,
                        "active" to active,
                        "planName" to cleanPlan,
                        "lifetime" to lifetime,
                        "expiresAtMillis" to expiresAtMillis,
                        "notes" to cleanNotes,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteLicense(licenseId: String): Result<Unit> {
        val docRef = db.collection("licenses").document(licenseId)
        return try {
            requireUserId()
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun publishAdminCameraToCloud(
        lat: Double,
        lng: Double,
        type: CameraType,
        reference: String
    ): Result<CameraItem> {
        val cleanRef = reference.trim().take(120).ifBlank { type.displayLabel }
        if (!LimaBounds.isInside(lat, lng)) {
            return Result.failure(
                IllegalArgumentException("Solo se permiten cámaras dentro de Lima y Callao.")
            )
        }
        val docRef = db.collection("cameras").document()
        return try {
            val uid = requireUserId()
            val now = System.currentTimeMillis()
            val payload = mapOf(
                "userId" to uid,
                "region" to LimaBounds.REGION_LIMA_CALLAO,
                "lat" to lat,
                "lng" to lng,
                "type" to type.name,
                "reference" to cleanRef,
                "confirmations" to 1L,
                "denials" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            val created = CameraItem(
                id = docRef.id,
                userId = uid,
                lat = lat,
                lng = lng,
                type = type,
                reference = cleanRef,
                confirmations = 1,
                denials = 0,
                createdAtMillis = now,
                updatedAtMillis = now,
                isExample = false
            )
            localStore.upsertLocalCamera(created)
            Result.success(created)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun syncAdminLocalCamerasToCloud(): Result<Int> {
        val localAdmins = localStore.loadAdminCameras()
        if (localAdmins.isEmpty()) return Result.success(0)
        var syncedCount = 0
        for (cam in localAdmins) {
            val res = publishAdminCameraToCloud(cam.lat, cam.lng, cam.type, cam.reference)
            if (res.isSuccess) {
                localStore.deleteAdminCamera(cam.id)
                syncedCount++
            }
        }
        return if (syncedCount > 0 || localAdmins.isEmpty()) {
            Result.success(syncedCount)
        } else {
            Result.failure(IllegalStateException("No se pudieron subir las cámaras locales. Revisa tu conexión."))
        }
    }

    suspend fun deleteCloudCamera(cameraId: String): Result<Unit> {
        val docRef = db.collection("cameras").document(cameraId)
        return try {
            requireUserId()
            docRef.delete().await()
            localStore.removeLocalCamera(cameraId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun syncPendingOfflineReports(): Int {
        if (auth.currentUser?.uid.isNullOrBlank()) return 0
        val pending = localStore.getPendingLocalReports()
        if (pending.isEmpty()) return 0
        var uploaded = 0
        for (item in pending) {
            val cleanRef = item.reference.removeSuffix(" (sin conexión)").trim()
            val res = reportCamera(item.lat, item.lng, item.type, cleanRef, isOfflineSync = true)
            if (res.isSuccess) {
                localStore.removeLocalCamera(item.id)
                uploaded++
            } else {
                break // Offline or daily limit reached
            }
        }
        return uploaded
    }


    fun observeUserVotes(userId: String): Flow<Map<String, String>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "La sesión cambió." }
        val path = "users/$userId/votes"
        emitAll(
            db.collection("users").document(userId).collection("votes")
                .snapshots()
                .map { snapshot ->
                    val docs = snapshot.toObjects(
                        CameraVoteDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    docs.associate { it.cameraId to it.voteType }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun reportCamera(
        lat: Double,
        lng: Double,
        type: CameraType,
        reference: String,
        isOfflineSync: Boolean = false
    ): Result<CameraItem> {
        val cleanRef = reference.trim().take(120).ifBlank { type.displayLabel }
        if (!LimaBounds.isInside(lat, lng)) {
            return Result.failure(
                IllegalArgumentException("Solo se aceptan reportes dentro de Lima y Callao.")
            )
        }
        if (!isOfflineSync && localStore.getTodayReportCount() >= LimaBounds.MAX_DAILY_REPORTS) {
            return Result.failure(
                IllegalStateException("Límite diario alcanzado: máximo 10 reportes por día.")
            )
        }

        val uid = auth.currentUser?.uid
        val now = System.currentTimeMillis()
        if (uid.isNullOrBlank()) {
            // Save locally if user is currently offline/signed out (e.g. background action before sign-in)
            val localId = "local_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            val item = CameraItem(
                id = localId,
                userId = "local",
                lat = lat,
                lng = lng,
                type = type,
                reference = cleanRef,
                confirmations = 1,
                denials = 0,
                createdAtMillis = now,
                updatedAtMillis = now,
                isExample = false
            )
            localStore.upsertLocalCamera(item)
            localStore.incrementTodayReportCount()
            return Result.success(item)
        }

        val docRef = db.collection("cameras").document()
        val dateKey = localStore.todayDateKey()
        val statRef = db.collection("users").document(uid).collection("dailyStats").document(dateKey)

        return try {
            val statSnap = statRef.get().await()
            val remoteCount = (statSnap.getLong("reportCount") ?: 0L).toInt()
            if (remoteCount >= LimaBounds.MAX_DAILY_REPORTS) {
                return Result.failure(
                    IllegalStateException("Límite diario alcanzado: máximo 10 reportes por día.")
                )
            }

            val cameraPayload = mapOf(
                "userId" to uid,
                "region" to LimaBounds.REGION_LIMA_CALLAO,
                "lat" to lat,
                "lng" to lng,
                "type" to type.name,
                "reference" to cleanRef,
                "confirmations" to 1L,
                "denials" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val batch = db.batch()
            batch.set(docRef, cameraPayload)
            if (statSnap.exists()) {
                batch.update(
                    statRef,
                    mapOf(
                        "reportCount" to FieldValue.increment(1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.set(
                    statRef,
                    mapOf(
                        "userId" to uid,
                        "dateKey" to dateKey,
                        "reportCount" to 1L,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()

            val created = CameraItem(
                id = docRef.id,
                userId = uid,
                lat = lat,
                lng = lng,
                type = type,
                reference = cleanRef,
                confirmations = 1,
                denials = 0,
                createdAtMillis = now,
                updatedAtMillis = now,
                isExample = false
            )
            localStore.upsertLocalCamera(created)
            if (!isOfflineSync) {
                localStore.incrementTodayReportCount()
            }
            Result.success(created)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            if (!isOfflineSync) {
                // Keep a local copy so the driver still benefits if offline
                val localItem = CameraItem(
                    id = "local_${UUID.randomUUID().toString().replace("-", "").take(16)}",
                    userId = uid,
                    lat = lat,
                    lng = lng,
                    type = type,
                    reference = "$cleanRef (sin conexión)",
                    confirmations = 1,
                    denials = 0,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                    isExample = false
                )
                localStore.upsertLocalCamera(localItem)
                localStore.incrementTodayReportCount()
            }
            Result.failure(e)
        }
    }

    suspend fun voteCamera(camera: CameraItem, isConfirm: Boolean): Result<Unit> {
        if (localStore.hasVotedLocally(camera.id)) {
            return Result.failure(IllegalStateException("Ya registraste tu voto en esta cámara."))
        }
        if (camera.isExample || camera.id.startsWith("local_") || camera.id.startsWith("seed_") || camera.id.startsWith("admin_")) {
            localStore.applyLocalVote(camera.id, isConfirm)
            return Result.success(Unit)
        }

        var path = "cameras/${camera.id}"
        return try {
            val uid = requireUserId()
            val voteRef = db.collection("users").document(uid).collection("votes").document(camera.id)
            val existingVote = voteRef.get().await()
            if (existingVote.exists()) {
                localStore.markVotedLocally(camera.id, existingVote.getString("voteType") ?: "confirm")
                return Result.failure(IllegalStateException("Solo se permite un voto por cámara."))
            }

            val cameraRef = db.collection("cameras").document(camera.id)
            path = cameraRef.path
            val voteType = if (isConfirm) "confirm" else "deny"
            val votePayload = mapOf(
                "userId" to uid,
                "cameraId" to camera.id,
                "voteType" to voteType,
                "createdAt" to FieldValue.serverTimestamp()
            )
            val field = if (isConfirm) "confirmations" else "denials"

            val batch = db.batch()
            batch.set(voteRef, votePayload)
            batch.update(
                cameraRef,
                mapOf(
                    field to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            localStore.applyLocalVote(camera.id, isConfirm)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }
}
