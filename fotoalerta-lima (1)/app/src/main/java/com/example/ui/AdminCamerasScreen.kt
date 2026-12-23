package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.location.AddressSearchResult
import com.example.model.CameraItem
import com.example.model.CameraType
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.OperativeOrange
import com.example.ui.theme.RadarBlue
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.SlateCard
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.FotoAlertaViewModel
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AdminCamerasScreen(
    viewModel: FotoAlertaViewModel,
    onPickOnMap: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val adminCameras by viewModel.adminCameras.collectAsStateWithLifecycle()
    val hideSeeds by viewModel.hideExampleSeeds.collectAsStateWithLifecycle()
    val driverLocation by viewModel.driverLocation.collectAsStateWithLifecycle()
    val pickedLatLng by viewModel.adminPickedLatLng.collectAsStateWithLifecycle()

    var addressQuery by remember { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }
    var searchResults by remember { mutableStateOf<List<AddressSearchResult>>(emptyList()) }

    var latText by remember { mutableStateOf("") }
    var lngText by remember { mutableStateOf("") }
    var referenceText by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf(CameraType.FIXED) }
    var publishToCloud by remember { mutableStateOf(true) }

    var feedbackMessage by remember { mutableStateOf<String?>(null) }
    var isErrorFeedback by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }

    LaunchedEffect(pickedLatLng) {
        pickedLatLng?.let { (lat, lng) ->
            latText = String.format(Locale.US, "%.6f", lat)
            lngText = String.format(Locale.US, "%.6f", lng)
            if (referenceText.isBlank()) {
                referenceText = "Punto elegido en mapa"
            }
            feedbackMessage = "Ubicación tomada del mapa. Completa la referencia y guarda."
            isErrorFeedback = false
            viewModel.clearAdminPickedLatLng()
        }
    }

    Scaffold(
        containerColor = ObsidianBg,
        topBar = {
            TopAppBar(
                modifier = Modifier.statusBarsPadding(),
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = CharcoalSurface,
                    titleContentColor = TextPrimary
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("admin_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Volver a ajustes",
                            tint = TextPrimary
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = "Administrador de cámaras",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "Guardado en la memoria de la app",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SafeEmerald
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            feedbackMessage?.let { msg ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isErrorFeedback) {
                        AlertCrimson.copy(alpha = 0.22f)
                    } else {
                        SafeEmerald.copy(alpha = 0.18f)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = if (isErrorFeedback) AlertCrimson else SafeEmerald
                        )
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary
                        )
                    }
                }
            }

            // Card 1: Search by Street Address in Lima / Callao
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = SlateCard),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, tint = RadarBlue)
                        Text(
                            text = "1. Buscar por dirección o avenida",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }
                    Text(
                        text = "Escribe la avenida o cruce en Lima / Callao para convertirla automáticamente a coordenadas.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted
                    )

                    OutlinedTextField(
                        value = addressQuery,
                        onValueChange = { addressQuery = it },
                        label = { Text("Ej. Av. Javier Prado Este 4200, Surco") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_address_input")
                    )

                    Button(
                        onClick = {
                            feedbackMessage = null
                            isSearching = true
                            scope.launch {
                                val res = viewModel.searchAddressInLima(context, addressQuery)
                                isSearching = false
                                if (res.isSuccess) {
                                    val found = res.getOrDefault(emptyList())
                                    searchResults = found
                                    if (found.isEmpty()) {
                                        feedbackMessage = "No se encontró esa dirección dentro de Lima y Callao. Prueba añadiendo el distrito o usa coordenadas/mapa."
                                        isErrorFeedback = true
                                    }
                                } else {
                                    searchResults = emptyList()
                                    feedbackMessage = res.exceptionOrNull()?.message
                                        ?: "Error al buscar la dirección."
                                    isErrorFeedback = true
                                }
                            }
                        },
                        enabled = !isSearching,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .testTag("admin_search_address_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = RadarBlue,
                            contentColor = Color.Black
                        )
                    ) {
                        if (isSearching) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = Color.Black,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(Icons.Filled.Search, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Buscar dirección", fontWeight = FontWeight.Bold)
                        }
                    }

                    if (searchResults.isNotEmpty()) {
                        Text(
                            text = "Toca un resultado para rellenar la ubicación:",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SafeEmerald
                        )
                        searchResults.forEach { result ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = SlateElevated,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        latText = String.format(Locale.US, "%.6f", result.lat)
                                        lngText = String.format(Locale.US, "%.6f", result.lng)
                                        referenceText = result.displayName.take(100)
                                        searchResults = emptyList()
                                        feedbackMessage = "Dirección seleccionada. Revisa el tipo y presiona Guardar."
                                        isErrorFeedback = false
                                    }
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = result.displayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = String.format(Locale.US, "%.5f, %.5f", result.lat, result.lng),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = RadarBlue
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Card 2: Coordinates / GPS / Map Pick & Save
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = SlateCard),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "2. Ubicación y detalles de la cámara",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val loc = driverLocation
                                if (loc == null) {
                                    feedbackMessage = "Aún no hay señal GPS. Activa ubicación o elige en el mapa."
                                    isErrorFeedback = true
                                } else {
                                    latText = String.format(Locale.US, "%.6f", loc.lat)
                                    lngText = String.format(Locale.US, "%.6f", loc.lng)
                                    feedbackMessage = "Coordenadas tomadas de tu GPS actual."
                                    isErrorFeedback = false
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(56.dp)
                                .testTag("admin_use_gps_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Filled.MyLocation, contentDescription = null, tint = RadarBlue)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("GPS actual", color = RadarBlue, fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = onPickOnMap,
                            modifier = Modifier
                                .weight(1f)
                                .height(56.dp)
                                .testTag("admin_pick_map_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Filled.AddLocationAlt, contentDescription = null, tint = OperativeOrange)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("En el mapa", color = OperativeOrange, fontWeight = FontWeight.Bold)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = latText,
                            onValueChange = { latText = it },
                            label = { Text("Latitud") },
                            placeholder = { Text("-12.0875") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_lat_input")
                        )
                        OutlinedTextField(
                            value = lngText,
                            onValueChange = { lngText = it },
                            label = { Text("Longitud") },
                            placeholder = { Text("-77.0045") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_lng_input")
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CameraType.entries.forEach { type ->
                            FilterChip(
                                selected = selectedType == type,
                                onClick = { selectedType = type },
                                label = { Text(type.displayLabel) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AlertCrimson,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }

                    OutlinedTextField(
                        value = referenceText,
                        onValueChange = { if (it.length <= 120) referenceText = it },
                        label = { Text("Dirección o referencia (ej. Av. Brasil cdra 28)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_reference_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Publicar en la nube para todos",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = "Todos tus clientes verán esta cámara en tiempo real.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextMuted
                            )
                        }
                        Switch(
                            checked = publishToCloud,
                            onCheckedChange = { publishToCloud = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = SafeEmerald)
                        )
                    }

                    Button(
                        onClick = {
                            val lat = latText.trim().replace(',', '.').toDoubleOrNull()
                            val lng = lngText.trim().replace(',', '.').toDoubleOrNull()
                            if (lat == null || lng == null) {
                                feedbackMessage = "Ingresa latitud y longitud válidas o busca una dirección primero."
                                isErrorFeedback = true
                                return@Button
                            }
                            scope.launch {
                                val res = viewModel.addAdminCamera(
                                    lat = lat,
                                    lng = lng,
                                    type = selectedType,
                                    reference = referenceText,
                                    publishToCloud = publishToCloud
                                )
                                if (res.isSuccess) {
                                    val savedId = res.getOrNull()?.id.orEmpty()
                                    latText = ""
                                    lngText = ""
                                    referenceText = ""
                                    addressQuery = ""
                                    feedbackMessage = if (savedId.startsWith("admin_")) {
                                        "Cámara guardada en memoria local. Sube a la nube cuando tengas señal."
                                    } else {
                                        "Cámara publicada en la nube para todos los conductores."
                                    }
                                    isErrorFeedback = false
                                } else {
                                    feedbackMessage = res.exceptionOrNull()?.message
                                        ?: "No se pudo guardar la cámara."
                                    isErrorFeedback = true
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                            .testTag("admin_save_camera_button"),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SafeEmerald,
                            contentColor = Color.Black
                        )
                    ) {
                        Text(
                            text = if (publishToCloud) "Publicar cámara en la nube" else "Guardar cámara en memoria",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Card 3: Saved Cameras in Device Memory + Seed toggle + Export/Import + Cloud Sync
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = SlateCard),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Cámaras en memoria local (${adminCameras.size})",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )

                    if (adminCameras.isNotEmpty()) {
                        Button(
                            onClick = {
                                scope.launch {
                                    val res = viewModel.syncLocalAdminCamerasToCloud()
                                    if (res.isSuccess) {
                                        feedbackMessage = "Se subieron ${res.getOrDefault(0)} cámara(s) a la nube para todos tus usuarios."
                                        isErrorFeedback = false
                                    } else {
                                        feedbackMessage = res.exceptionOrNull()?.message
                                            ?: "Error al subir a la nube."
                                        isErrorFeedback = true
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .testTag("admin_sync_cloud_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RadarBlue,
                                contentColor = Color.Black
                            )
                        ) {
                            Icon(Icons.Filled.CloudUpload, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Subir locales a la nube (${adminCameras.size})", fontWeight = FontWeight.Bold)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Ocultar 5 puntos de ejemplo",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = "Aplica para todos cuando hayas cargado ubicaciones reales.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextMuted
                            )
                        }
                        Switch(
                            checked = hideSeeds,
                            onCheckedChange = { viewModel.setHideExampleSeeds(it) },
                            colors = SwitchDefaults.colors(checkedThumbColor = SafeEmerald)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val json = viewModel.exportAdminCamerasJson()
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("FotoAlertaCamaras", json))
                                feedbackMessage = "Lista JSON copiada al portapapeles (${adminCameras.size} cámaras)."
                                isErrorFeedback = false
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = null, tint = RadarBlue)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Exportar JSON", color = RadarBlue)
                        }

                        OutlinedButton(
                            onClick = { showImportDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Filled.UploadFile, contentDescription = null, tint = OperativeOrange)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Importar JSON", color = OperativeOrange)
                        }
                    }

                    if (adminCameras.isEmpty()) {
                        Text(
                            text = "No tienes cámaras pendientes en memoria local. Las publicadas en la nube ya aparecen para todos.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextMuted
                        )
                    } else {
                        adminCameras.forEach { cam ->
                            AdminCameraRow(
                                camera = cam,
                                onDelete = {
                                    viewModel.deleteAdminCameraFromMemory(cam.id)
                                    feedbackMessage = "Cámara eliminada de la memoria."
                                    isErrorFeedback = false
                                }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showImportDialog) {
        var jsonInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            containerColor = CharcoalSurface,
            title = {
                Text("Importar lista JSON", color = TextPrimary)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Pega un arreglo JSON con lat, lng, type (FIXED/MOBILE/OPERATIVE) y reference.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    OutlinedTextField(
                        value = jsonInput,
                        onValueChange = { jsonInput = it },
                        label = { Text("[{\"lat\": -12.08, \"lng\": -77.00, ...}]") },
                        minLines = 4,
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val res = viewModel.importAdminCamerasJson(jsonInput)
                        showImportDialog = false
                        if (res.isSuccess) {
                            feedbackMessage = "Se importaron ${res.getOrDefault(0)} cámaras a la memoria del app."
                            isErrorFeedback = false
                        } else {
                            feedbackMessage = res.exceptionOrNull()?.message ?: "Error al importar JSON."
                            isErrorFeedback = true
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SafeEmerald,
                        contentColor = Color.Black
                    )
                ) {
                    Text("Importar", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) {
                    Text("Cancelar", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun AdminCameraRow(
    camera: CameraItem,
    onDelete: () -> Unit
) {
    val dotColor = if (camera.type == CameraType.FIXED) AlertCrimson else OperativeOrange
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = SlateElevated,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = camera.reference,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${camera.type.displayLabel} · ${String.format(Locale.US, "%.5f, %.5f", camera.lat, camera.lng)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextMuted
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = "Eliminar cámara",
                    tint = AlertCrimson
                )
            }
        }
    }
}
