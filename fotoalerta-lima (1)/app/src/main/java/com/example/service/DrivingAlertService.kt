package com.example.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.os.Build
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.alerts.AlertEngine
import com.example.data.AppRuntimeBus
import com.example.data.LocalCameraStore
import com.example.location.GeoMath
import com.example.model.DriverLocation
import com.example.model.GpsStatus
import com.example.voice.VoiceAlertManager
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority

class DrivingAlertService : Service() {

    companion object {
        const val ACTION_START = "com.example.fotoalerta.START_DRIVING"
        const val ACTION_STOP = "com.example.fotoalerta.STOP_DRIVING"
        const val ACTION_SIMULATE_500M = "com.example.fotoalerta.SIMULATE_500M"

        private const val CHANNEL_ID = "fotoalerta_driving_channel"
        private const val NOTIFICATION_ID = 4041
    }

    private lateinit var fusedClient: FusedLocationProviderClient
    private lateinit var localStore: LocalCameraStore
    private lateinit var voiceManager: VoiceAlertManager
    private val alertEngine = AlertEngine()

    private var wakeLock: PowerManager.WakeLock? = null
    private var previousLatLng: Pair<Double, Double>? = null
    private var lastCalculatedBearing: Float? = null
    private var isTracking = false

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val loc = result.lastLocation ?: return
            handleNewLocation(loc)
        }
    }

    override fun onCreate() {
        super.onCreate()
        fusedClient = LocationServices.getFusedLocationProviderClient(this)
        localStore = LocalCameraStore(this)
        voiceManager = VoiceAlertManager(this)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopDriving()
                return START_NOT_STICKY
            }
            ACTION_SIMULATE_500M -> {
                val settings = localStore.loadSettings()
                voiceManager.speakApproachAlert(
                    type = com.example.model.CameraType.FIXED,
                    stageMeters = 500,
                    volume = settings.voiceVolume
                )
                return START_NOT_STICKY
            }
            else -> {
                startDriving()
                return START_STICKY
            }
        }
    }

    private fun startDriving() {
        val notification = buildOngoingNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        if (isTracking) return

        val hasFine = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasFine && !hasCoarse) {
            AppRuntimeBus.setGpsStatus(GpsStatus.PERMISSION_DENIED)
            AppRuntimeBus.setDriving(false)
            stopSelf()
            return
        }

        acquireWakeLock()
        alertEngine.reset()
        localStore.loadCachedCameras()
        AppRuntimeBus.setDriving(true)
        AppRuntimeBus.setGpsStatus(GpsStatus.SEARCHING)

        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000L)
            .setMinUpdateIntervalMillis(1000L)
            .setMinUpdateDistanceMeters(5f)
            .setWaitForAccurateLocation(false)
            .build()

        try {
            fusedClient.requestLocationUpdates(request, locationCallback, Looper.getMainLooper())
            isTracking = true
        } catch (_: SecurityException) {
            AppRuntimeBus.setGpsStatus(GpsStatus.PERMISSION_DENIED)
            stopDriving()
        }
    }

    private fun handleNewLocation(loc: Location) {
        val prev = previousLatLng
        val movedMeters = if (prev != null) {
            GeoMath.haversineMeters(prev.first, prev.second, loc.latitude, loc.longitude)
        } else {
            0.0
        }

        val bearing: Float? = when {
            loc.hasBearing() && loc.bearing != 0f -> {
                lastCalculatedBearing = loc.bearing
                loc.bearing
            }
            prev != null && movedMeters >= 3.0 -> {
                GeoMath.bearingDegrees(prev.first, prev.second, loc.latitude, loc.longitude).also {
                    lastCalculatedBearing = it
                }
            }
            else -> lastCalculatedBearing
        }
        previousLatLng = loc.latitude to loc.longitude

        val speedKmh = if (loc.hasSpeed()) loc.speed * 3.6f else 0f
        val driverLocation = DriverLocation(
            lat = loc.latitude,
            lng = loc.longitude,
            bearingDeg = bearing,
            speedKmh = speedKmh,
            accuracyMeters = loc.accuracy,
            timestampMillis = System.currentTimeMillis()
        )
        AppRuntimeBus.updateLocation(driverLocation)

        val settings = localStore.loadSettings()
        val cameras = AppRuntimeBus.cachedCameras.value.ifEmpty { localStore.loadCachedCameras() }
        val eval = alertEngine.evaluate(driverLocation, cameras, settings)
        AppRuntimeBus.setActiveAlert(eval.bannerAlert)

        eval.voiceTrigger?.let { trigger ->
            voiceManager.speakApproachAlert(
                type = trigger.camera.type,
                stageMeters = trigger.stageMeters,
                volume = settings.voiceVolume
            )
        }
        if (eval.voiceTrigger == null && eval.speedWarningLimitKmh != null) {
            voiceManager.speakSpeedLimitWarning(
                limitKmh = eval.speedWarningLimitKmh,
                volume = settings.voiceVolume
            )
        }
    }

    private fun stopDriving() {
        isTracking = false
        try {
            fusedClient.removeLocationUpdates(locationCallback)
        } catch (_: Exception) {
        }
        releaseWakeLock()
        voiceManager.stop()
        AppRuntimeBus.setDriving(false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "FotoAlertaLima::DrivingWakeLock").apply {
            acquire(8 * 60 * 60 * 1000L) // Max 8 hours safety cap
        }
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (_: Exception) {
        }
        wakeLock = null
    }

    private fun buildOngoingNotification(): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            100,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val cameraHerePi = PendingIntent.getBroadcast(
            this,
            101,
            Intent(this, ReportActionReceiver::class.java).apply {
                action = ReportActionReceiver.ACTION_REPORT_CAMERA_HERE
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val operativeHerePi = PendingIntent.getBroadcast(
            this,
            102,
            Intent(this, ReportActionReceiver::class.java).apply {
                action = ReportActionReceiver.ACTION_REPORT_OPERATIVE_HERE
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val potholeHerePi = PendingIntent.getBroadcast(
            this,
            103,
            Intent(this, ReportActionReceiver::class.java).apply {
                action = ReportActionReceiver.ACTION_REPORT_POTHOLE_HERE
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(getString(R.string.notif_ongoing_title))
            .setContentText(getString(R.string.notif_ongoing_text))
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, getString(R.string.action_camera_here), cameraHerePi)
            .addAction(0, getString(R.string.action_operative_here), operativeHerePi)
            .addAction(0, getString(R.string.action_pothole_here), potholeHerePi)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notif_channel_desc)
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        isTracking = false
        try {
            fusedClient.removeLocationUpdates(locationCallback)
        } catch (_: Exception) {
        }
        releaseWakeLock()
        voiceManager.shutdown()
        super.onDestroy()
    }
}
