package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.CameraRepository
import com.example.data.LocalCameraStore
import com.example.model.AccessStatus
import com.example.model.DriverLocation
import com.example.model.GpsStatus
import com.example.ui.AdminCamerasScreen
import com.example.ui.AdminMonetizationScreen
import com.example.ui.AuthScreen
import com.example.ui.LicenseGateScreen
import com.example.ui.MapDrivingScreen
import com.example.ui.SettingsWorkModeScreen
import com.example.ui.WelcomeSafetyScreen
import com.example.ui.signOutUser
import com.example.ui.theme.FotoAlertaTheme
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.FotoAlertaViewModel
import com.example.voice.VoiceAlertManager
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class AppScreen {
    MAP,
    SETTINGS,
    ADMIN,
    ADMIN_MONETIZATION
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FotoAlertaTheme {
                FotoAlertaRoot()
            }
        }
    }
}

@Composable
private fun FotoAlertaRoot() {
    val context = LocalContext.current
    val localStore = remember { LocalCameraStore(context.applicationContext) }
    var safetyAccepted by remember { mutableStateOf(localStore.loadSettings().safetyAccepted) }
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    if (!safetyAccepted) {
        WelcomeSafetyScreen(
            onAccept = {
                val updated = localStore.loadSettings().copy(safetyAccepted = true)
                localStore.saveSettings(updated)
                safetyAccepted = true
            }
        )
    } else {
        val user = currentUser
        if (user == null) {
            AuthScreen(
                onAuthSuccess = {
                    currentUser = Firebase.auth.currentUser
                }
            )
        } else {
            val uid = user.uid
            key(uid) {
                AuthenticatedAppContent(
                    currentUserId = uid,
                    userEmail = user.email,
                    userDisplayName = user.displayName
                )
            }
        }
    }
}

@Composable
private fun AuthenticatedAppContent(
    currentUserId: String,
    userEmail: String?,
    userDisplayName: String?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val viewModel: FotoAlertaViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val dbId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(dbId)
                val store = LocalCameraStore(app)
                val repo = CameraRepository(db = db, localStore = store)
                FotoAlertaViewModel(
                    repository = repo,
                    localStore = store,
                    currentUserId = currentUserId,
                    userEmail = userEmail,
                    userDisplayName = userDisplayName
                )
            }
        }
    )

    val accessStatus by viewModel.accessStatus.collectAsStateWithLifecycle()

    val voiceManager = remember { VoiceAlertManager(context.applicationContext) }
    DisposableEffect(Unit) {
        onDispose { voiceManager.shutdown() }
    }

    var currentScreen by remember { mutableStateOf(AppScreen.MAP) }

    fun checkLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
    }

    var hasLocationPermission by remember { mutableStateOf(checkLocationPermission()) }

    val bgLocationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* Background location handled gracefully in Settings if denied */ }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = (results[Manifest.permission.ACCESS_FINE_LOCATION] == true) ||
            (results[Manifest.permission.ACCESS_COARSE_LOCATION] == true)
        hasLocationPermission = granted
        if (!granted) {
            viewModel.setGpsStatus(GpsStatus.PERMISSION_DENIED)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val hasBg = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_BACKGROUND_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasBg && Build.VERSION.SDK_INT == Build.VERSION_CODES.Q) {
                bgLocationLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
            }
        }
    }

    LaunchedEffect(Unit) {
        val toRequest = buildList {
            if (!checkLocationPermission()) {
                add(Manifest.permission.ACCESS_FINE_LOCATION)
                add(Manifest.permission.ACCESS_COARSE_LOCATION)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val notifGranted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!notifGranted) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }
        if (toRequest.isNotEmpty()) {
            permissionsLauncher.launch(toRequest.toTypedArray())
        }
    }

    // Keep map centered on current location when permission is granted even before starting driving
    DisposableEffect(hasLocationPermission) {
        if (!hasLocationPermission) {
            onDispose { }
        } else {
            val fused = LocationServices.getFusedLocationProviderClient(context)
            val callback = object : LocationCallback() {
                override fun onLocationResult(res: LocationResult) {
                    val loc = res.lastLocation ?: return
                    viewModel.updateForegroundPreviewLocation(
                        DriverLocation(
                            lat = loc.latitude,
                            lng = loc.longitude,
                            bearingDeg = if (loc.hasBearing() && loc.bearing != 0f) loc.bearing else null,
                            speedKmh = if (loc.hasSpeed()) loc.speed * 3.6f else 0f,
                            accuracyMeters = loc.accuracy,
                            timestampMillis = System.currentTimeMillis()
                        )
                    )
                }
            }
            val req = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 3000L)
                .setMinUpdateDistanceMeters(5f)
                .build()
            try {
                fused.requestLocationUpdates(req, callback, Looper.getMainLooper())
            } catch (_: SecurityException) {
            }
            onDispose {
                try {
                    fused.removeLocationUpdates(callback)
                } catch (_: Exception) {
                }
            }
        }
    }

    when (val access = accessStatus) {
        AccessStatus.Loading -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ObsidianBg),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(color = SafeEmerald)
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Verificando acceso de conductor...",
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextSecondary
                    )
                }
            }
        }

        is AccessStatus.Expired -> {
            LaunchedEffect(Unit) {
                viewModel.stopDriving(context)
            }
            LicenseGateScreen(
                userEmail = access.userEmail,
                config = access.config,
                onReportYapePayment = { opCode ->
                    viewModel.reportYapePayment(
                        operationCode = opCode,
                        planDetails = access.config.promoPriceLabel
                    )
                },
                onRefreshAccess = { viewModel.refreshAccessAndSync() },
                onSignOut = {
                    viewModel.stopDriving(context)
                    signOutUser(credentialManager = credentialManager, scope = scope)
                }
            )
        }

        is AccessStatus.Granted -> {
            when (currentScreen) {
                AppScreen.MAP -> MapDrivingScreen(
                    viewModel = viewModel,
                    voiceManager = voiceManager,
                    hasLocationPermission = hasLocationPermission,
                    onRequestLocationPermission = {
                        val reqs = buildList {
                            add(Manifest.permission.ACCESS_FINE_LOCATION)
                            add(Manifest.permission.ACCESS_COARSE_LOCATION)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                add(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                        permissionsLauncher.launch(reqs.toTypedArray())
                    },
                    onOpenSettings = { currentScreen = AppScreen.SETTINGS },
                    onAdminLocationPicked = { lat, lng ->
                        viewModel.onAdminPickedOnMap(lat, lng)
                        currentScreen = AppScreen.ADMIN
                    },
                    onOpenSystemAppSettings = {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.fromParts("package", context.packageName, null)
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK
                            }
                        )
                    }
                )

                AppScreen.SETTINGS -> SettingsWorkModeScreen(
                    viewModel = viewModel,
                    voiceManager = voiceManager,
                    userEmail = userEmail,
                    onOpenAdmin = {
                        if (viewModel.isAdmin) currentScreen = AppScreen.ADMIN
                    },
                    onOpenMonetization = {
                        if (viewModel.isAdmin) currentScreen = AppScreen.ADMIN_MONETIZATION
                    },
                    onBack = { currentScreen = AppScreen.MAP },
                    onSignOut = {
                        viewModel.stopDriving(context)
                        signOutUser(credentialManager = credentialManager, scope = scope)
                    }
                )

                AppScreen.ADMIN -> {
                    if (!viewModel.isAdmin) {
                        currentScreen = AppScreen.MAP
                    } else {
                        AdminCamerasScreen(
                            viewModel = viewModel,
                            onPickOnMap = {
                                viewModel.setAdminMapPickMode(true)
                                currentScreen = AppScreen.MAP
                            },
                            onBack = {
                                viewModel.setAdminMapPickMode(false)
                                currentScreen = AppScreen.SETTINGS
                            }
                        )
                    }
                }

                AppScreen.ADMIN_MONETIZATION -> {
                    if (!viewModel.isAdmin) {
                        currentScreen = AppScreen.MAP
                    } else {
                        AdminMonetizationScreen(
                            viewModel = viewModel,
                            onBack = { currentScreen = AppScreen.SETTINGS }
                        )
                    }
                }
            }
        }
    }
}
