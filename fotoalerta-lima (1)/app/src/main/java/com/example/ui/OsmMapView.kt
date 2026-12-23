package com.example.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.CameraItem
import com.example.model.CameraType
import com.example.model.DriverLocation
import com.example.model.LimaBounds
import com.example.model.MarkerColorStatus
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.DoubtfulGray
import com.example.ui.theme.OperativeAmber
import com.example.ui.theme.OperativeOrange
import com.example.ui.theme.RadarBlue
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Collections
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.tan

private sealed class TileFetchResult {
    data class Success(val bitmap: ImageBitmap) : TileFetchResult()
    data object InFlight : TileFetchResult()
    data object Error : TileFetchResult()
}

private class NativeTileStore(context: Context) {
    private val cacheDir = File(context.applicationContext.cacheDir, "lima_osm_tiles_v2").apply {
        mkdirs()
    }
    private val memoryCache = LruCache<String, ImageBitmap>(120)
    private val inFlight = Collections.synchronizedSet(HashSet<String>())
    private val downloadSemaphore = Semaphore(3)

    init {
        // Purge legacy v1 cache in case placeholder/watermark tiles were stored there
        runCatching {
            val legacyDir = File(context.applicationContext.cacheDir, "lima_osm_tiles")
            if (legacyDir.exists()) legacyDir.deleteRecursively()
        }
    }

    fun getCached(key: String): ImageBitmap? = memoryCache.get(key)

    suspend fun fetchTile(z: Int, x: Int, y: Int): TileFetchResult {
        val key = "${z}_${x}_${y}"
        memoryCache.get(key)?.let { return TileFetchResult.Success(it) }

        if (!inFlight.add(key)) {
            return TileFetchResult.InFlight
        }

        return try {
            withContext(Dispatchers.IO) {
                val diskFile = File(cacheDir, "$key.tile")
                if (diskFile.exists() && diskFile.length() > 150) {
                    val bmp = BitmapFactory.decodeFile(diskFile.absolutePath)
                    if (bmp != null && bmp.width >= 256 && bmp.height >= 256) {
                        val img = bmp.asImageBitmap()
                        memoryCache.put(key, img)
                        return@withContext TileFetchResult.Success(img)
                    }
                }

                downloadSemaphore.withPermit {
                    val frSub = arrayOf("a", "b", "c")[(x + y).mod(3)]
                    val urls = listOf(
                        "https://tile.openstreetmap.org/$z/$x/$y.png",
                        "https://$frSub.tile.openstreetmap.fr/osmfr/$z/$x/$y.png",
                        "https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/$z/$y/$x"
                    )

                    for (tileUrl in urls) {
                        try {
                            val conn = (URL(tileUrl).openConnection() as HttpURLConnection).apply {
                                requestMethod = "GET"
                                instanceFollowRedirects = true
                                connectTimeout = 8000
                                readTimeout = 8000
                                setRequestProperty(
                                    "User-Agent",
                                    "FotoAlertaLima-Peru/1.2 (Android)"
                                )
                                setRequestProperty("Accept", "image/png,image/jpeg,image/*")
                            }
                            val code = conn.responseCode
                            val contentType = conn.contentType?.lowercase().orEmpty()
                            if (code in 200..299 && (contentType.isEmpty() || contentType.startsWith("image/"))) {
                                val bytes = conn.inputStream.use { it.readBytes() }
                                conn.disconnect()
                                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                                if (bmp != null && bmp.width >= 256 && bmp.height >= 256) {
                                    try {
                                        diskFile.writeBytes(bytes)
                                    } catch (_: Exception) {
                                    }
                                    val img = bmp.asImageBitmap()
                                    memoryCache.put(key, img)
                                    return@withContext TileFetchResult.Success(img)
                                }
                            } else {
                                conn.disconnect()
                            }
                        } catch (_: Exception) {
                        }
                    }
                    TileFetchResult.Error
                }
            }
        } finally {
            inFlight.remove(key)
        }
    }
}

private fun lngToWorldPx(lng: Double, zoom: Int, tilePx: Double): Double {
    val n = 2.0.pow(zoom)
    return ((lng + 180.0) / 360.0) * tilePx * n
}

private fun latToWorldPx(lat: Double, zoom: Int, tilePx: Double): Double {
    val clampedLat = lat.coerceIn(-85.0, 85.0)
    val rad = Math.toRadians(clampedLat)
    val n = 2.0.pow(zoom)
    return ((1.0 - ln(tan(rad) + 1.0 / cos(rad)) / PI) / 2.0) * tilePx * n
}

private fun worldPxToLng(px: Double, zoom: Int, tilePx: Double): Double {
    val n = 2.0.pow(zoom)
    return (px / (tilePx * n)) * 360.0 - 180.0
}

private fun worldPxToLat(py: Double, zoom: Int, tilePx: Double): Double {
    val n = 2.0.pow(zoom)
    val mercN = PI - (2.0 * PI * py) / (tilePx * n)
    return Math.toDegrees(atan(0.5 * (exp(mercN) - exp(-mercN))))
}

@Composable
fun OsmMapView(
    cameras: List<CameraItem>,
    driverLocation: DriverLocation?,
    followUser: Boolean,
    manualReportMode: Boolean,
    centerTrigger: Int,
    onMarkerClick: (String) -> Unit,
    onMapTap: (Double, Double) -> Unit,
    onUserPan: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val textMeasurer = rememberTextMeasurer()

    val tileStore = remember(context) { NativeTileStore(context) }

    // 512px per tile makes Lima street names sharp and easy to read while driving
    val tilePx = remember(density) { (256f * density.density.coerceIn(1.5f, 2.25f)).toDouble() }
    val hitRadiusPx = remember(density) { with(density) { 28.dp.toPx() } }

    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var centerLat by remember { mutableDoubleStateOf(LimaBounds.LIMA_CENTER_LAT) }
    var centerLng by remember { mutableDoubleStateOf(LimaBounds.LIMA_CENTER_LNG) }
    var zoom by remember { mutableIntStateOf(13) }
    var hasCenteredOnceOnGps by remember { mutableStateOf(false) }

    // Default to standard bright Voyager/OSM street colors so streets are unmistakably clear
    var nightTint by remember { mutableStateOf(false) }
    var tileTick by remember { mutableIntStateOf(0) }
    var retryTrigger by remember { mutableIntStateOf(0) }
    var tileOfflineError by remember { mutableStateOf(false) }

    val latestCameras by rememberUpdatedState(cameras)
    val latestManualMode by rememberUpdatedState(manualReportMode)
    val latestFollowUser by rememberUpdatedState(followUser)
    val latestMarkerClick by rememberUpdatedState(onMarkerClick)
    val latestMapTap by rememberUpdatedState(onMapTap)
    val latestUserPan by rememberUpdatedState(onUserPan)

    LaunchedEffect(driverLocation, followUser) {
        val loc = driverLocation ?: return@LaunchedEffect
        if (!hasCenteredOnceOnGps || followUser) {
            centerLat = loc.lat
            centerLng = loc.lng
            if (!hasCenteredOnceOnGps) {
                zoom = 15
                hasCenteredOnceOnGps = true
            }
        }
    }

    LaunchedEffect(centerTrigger) {
        if (centerTrigger == 0) return@LaunchedEffect
        val loc = driverLocation
        if (loc != null) {
            centerLat = loc.lat
            centerLng = loc.lng
            if (zoom < 15) zoom = 15
        } else {
            centerLat = LimaBounds.LIMA_CENTER_LAT
            centerLng = LimaBounds.LIMA_CENTER_LNG
            zoom = 13
        }
        retryTrigger++
    }

    // Readable night-slate tint (keeps streets clearly distinct from blocks, never pitch black)
    val nightColorFilter = remember {
        ColorFilter.colorMatrix(
            ColorMatrix(
                floatArrayOf(
                    -0.78f, 0f, 0f, 0f, 240f,
                    0f, -0.76f, 0f, 0f, 244f,
                    0f, 0f, -0.70f, 0f, 250f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
    }

    // Trigger missing visible tile downloads whenever viewport, zoom, or retry changes
    LaunchedEffect(canvasSize, centerLat, centerLng, zoom, retryTrigger) {
        if (canvasSize.width == 0 || canvasSize.height == 0) return@LaunchedEffect
        val cx = lngToWorldPx(centerLng, zoom, tilePx)
        val cy = latToWorldPx(centerLat, zoom, tilePx)
        val topLeftX = cx - canvasSize.width / 2.0
        val topLeftY = cy - canvasSize.height / 2.0
        val maxTile = 1 shl zoom

        val minTx = floor(topLeftX / tilePx).toInt()
        val maxTx = floor((topLeftX + canvasSize.width) / tilePx).toInt()
        val minTy = floor(topLeftY / tilePx).toInt()
        val maxTy = floor((topLeftY + canvasSize.height) / tilePx).toInt()

        var loadedInViewport = false
        for (ty in minTy..maxTy) {
            if (ty < 0 || ty >= maxTile) continue
            for (tx in minTx..maxTx) {
                val wx = ((tx % maxTile) + maxTile) % maxTile
                val key = "${zoom}_${wx}_${ty}"
                if (tileStore.getCached(key) == null) {
                    scope.launch {
                        when (tileStore.fetchTile(zoom, wx, ty)) {
                            is TileFetchResult.Success -> {
                                loadedInViewport = true
                                tileOfflineError = false
                                tileTick++
                            }
                            TileFetchResult.Error -> {
                                if (!loadedInViewport) {
                                    tileOfflineError = true
                                }
                            }
                            TileFetchResult.InFlight -> Unit
                        }
                    }
                } else {
                    loadedInViewport = true
                    tileOfflineError = false
                }
            }
        }
    }

    val districtRefs = remember {
        listOf(
            Triple("Centro de Lima", -12.0464, -77.0428),
            Triple("Miraflores", -12.1191, -77.0290),
            Triple("San Isidro", -12.0977, -77.0365),
            Triple("Surco", -12.1350, -76.9910),
            Triple("Callao", -12.0508, -77.1259),
            Triple("San Miguel", -12.0772, -77.0928),
            Triple("Los Olivos", -11.9912, -77.0715),
            Triple("S.J.L.", -12.0020, -77.0070)
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(if (nightTint) Color(0xFF1F2B3E) else Color(0xFFE8ECEF))
            .onSizeChanged { canvasSize = it }
            .pointerInput(Unit) {
                var pinchAccum = 1f
                detectTransformGestures { _, pan, gestureZoom, _ ->
                    if (pan.x != 0f || pan.y != 0f) {
                        if (latestFollowUser) latestUserPan()
                        val cx = lngToWorldPx(centerLng, zoom, tilePx) - pan.x
                        val cy = latToWorldPx(centerLat, zoom, tilePx) - pan.y
                        centerLng = worldPxToLng(cx, zoom, tilePx).coerceIn(-77.45, -76.60)
                        centerLat = worldPxToLat(cy, zoom, tilePx).coerceIn(-12.50, -11.55)
                    }
                    if (gestureZoom != 1f) {
                        pinchAccum *= gestureZoom
                        if (pinchAccum >= 1.35f && zoom < 18) {
                            zoom++
                            pinchAccum = 1f
                        } else if (pinchAccum <= 0.72f && zoom > 11) {
                            zoom--
                            pinchAccum = 1f
                        }
                    }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val w = size.width.toDouble()
                    val h = size.height.toDouble()
                    val cx = lngToWorldPx(centerLng, zoom, tilePx)
                    val cy = latToWorldPx(centerLat, zoom, tilePx)
                    val topLeftX = cx - w / 2.0
                    val topLeftY = cy - h / 2.0

                    if (!latestManualMode) {
                        var hitCamera: CameraItem? = null
                        var bestDist = hitRadiusPx.toDouble()
                        latestCameras.forEach { cam ->
                            val sx = lngToWorldPx(cam.lng, zoom, tilePx) - topLeftX
                            val sy = latToWorldPx(cam.lat, zoom, tilePx) - topLeftY
                            val d = hypot(offset.x - sx, offset.y - sy)
                            if (d <= bestDist) {
                                bestDist = d
                                hitCamera = cam
                            }
                        }
                        if (hitCamera != null) {
                            latestMarkerClick(hitCamera!!.id)
                            return@detectTapGestures
                        }
                    } else {
                        val tapLng = worldPxToLng(topLeftX + offset.x, zoom, tilePx)
                        val tapLat = worldPxToLat(topLeftY + offset.y, zoom, tilePx)
                        latestMapTap(tapLat, tapLng)
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Read tileTick to invalidate canvas as tiles stream in
            @Suppress("UNUSED_VARIABLE")
            val tick = tileTick

            val w = size.width.toDouble()
            val h = size.height.toDouble()
            val cx = lngToWorldPx(centerLng, zoom, tilePx)
            val cy = latToWorldPx(centerLat, zoom, tilePx)
            val topLeftX = cx - w / 2.0
            val topLeftY = cy - h / 2.0
            val maxTile = 1 shl zoom

            val minTx = floor(topLeftX / tilePx).toInt()
            val maxTx = floor((topLeftX + w) / tilePx).toInt()
            val minTy = floor(topLeftY / tilePx).toInt()
            val maxTy = floor((topLeftY + h) / tilePx).toInt()

            val tileSizeInt = IntSize(tilePx.roundToInt() + 1, tilePx.roundToInt() + 1)

            for (ty in minTy..maxTy) {
                if (ty < 0 || ty >= maxTile) continue
                for (tx in minTx..maxTx) {
                    val wx = ((tx % maxTile) + maxTile) % maxTile
                    val dx = (tx * tilePx - topLeftX).roundToInt()
                    val dy = (ty * tilePx - topLeftY).roundToInt()
                    val bmp = tileStore.getCached("${zoom}_${wx}_${ty}")
                    if (bmp != null) {
                        drawImage(
                            image = bmp,
                            dstOffset = IntOffset(dx, dy),
                            dstSize = tileSizeInt,
                            colorFilter = if (nightTint) nightColorFilter else null
                        )
                    } else {
                        // Subtle placeholder grid cell while tile loads
                        drawRect(
                            color = if (nightTint) Color(0xFF1E293B) else Color(0xFFDDE3EA),
                            topLeft = Offset(dx.toFloat(), dy.toFloat()),
                            size = androidx.compose.ui.geometry.Size(
                                tilePx.toFloat(),
                                tilePx.toFloat()
                            ),
                            style = Stroke(width = 1f)
                        )
                    }
                }
            }

            // If tiles aren't loaded yet, show district reference names so screen is never empty
            districtRefs.forEach { (name, dLat, dLng) ->
                val sx = (lngToWorldPx(dLng, zoom, tilePx) - topLeftX).toFloat()
                val sy = (latToWorldPx(dLat, zoom, tilePx) - topLeftY).toFloat()
                if (sx in -120f..size.width + 120f && sy in -60f..size.height + 60f) {
                    val tx = floor(lngToWorldPx(dLng, zoom, tilePx) / tilePx).toInt()
                    val ty = floor(latToWorldPx(dLat, zoom, tilePx) / tilePx).toInt()
                    val wx = ((tx % maxTile) + maxTile) % maxTile
                    if (tileStore.getCached("${zoom}_${wx}_${ty}") == null) {
                        val measured = textMeasurer.measure(
                            text = name,
                            style = TextStyle(
                                color = if (nightTint) Color(0xFF94A3B8) else Color(0xFF475569),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                        drawText(
                            textLayoutResult = measured,
                            topLeft = Offset(sx - measured.size.width / 2f, sy)
                        )
                    }
                }
            }

            // Lima & Callao coverage boundary
            val leftBound = (lngToWorldPx(LimaBounds.MIN_LNG, zoom, tilePx) - topLeftX).toFloat()
            val rightBound = (lngToWorldPx(LimaBounds.MAX_LNG, zoom, tilePx) - topLeftX).toFloat()
            val topBound = (latToWorldPx(LimaBounds.MAX_LAT, zoom, tilePx) - topLeftY).toFloat()
            val bottomBound = (latToWorldPx(LimaBounds.MIN_LAT, zoom, tilePx) - topLeftY).toFloat()
            drawRect(
                color = RadarBlue.copy(alpha = 0.35f),
                topLeft = Offset(leftBound, topBound),
                size = androidx.compose.ui.geometry.Size(
                    (rightBound - leftBound).coerceAtLeast(0f),
                    (bottomBound - topBound).coerceAtLeast(0f)
                ),
                style = Stroke(
                    width = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 12f))
                )
            )

            // Camera & road hazard markers
            val markerRadius = 15.dp.toPx()
            cameras.forEach { cam ->
                val sx = (lngToWorldPx(cam.lng, zoom, tilePx) - topLeftX).toFloat()
                val sy = (latToWorldPx(cam.lat, zoom, tilePx) - topLeftY).toFloat()
                if (sx in -60f..size.width + 60f && sy in -60f..size.height + 60f) {
                    val fill = when (cam.markerStatus) {
                        MarkerColorStatus.RED -> AlertCrimson
                        MarkerColorStatus.ORANGE -> OperativeOrange
                        MarkerColorStatus.AMBER -> OperativeAmber
                        MarkerColorStatus.CRIMSON -> Color(0xFFE11D48)
                        MarkerColorStatus.BLUE -> Color(0xFF2563EB)
                        MarkerColorStatus.PURPLE -> Color(0xFF9333EA)
                        MarkerColorStatus.GRAY -> DoubtfulGray
                    }
                    drawCircle(
                        color = Color.Black.copy(alpha = 0.45f),
                        radius = markerRadius + 3.dp.toPx(),
                        center = Offset(sx, sy + 2.dp.toPx())
                    )
                    drawCircle(
                        color = Color.White,
                        radius = markerRadius + 2.5.dp.toPx(),
                        center = Offset(sx, sy)
                    )
                    drawCircle(
                        color = fill,
                        radius = markerRadius,
                        center = Offset(sx, sy)
                    )
                    val symbol = when (cam.type) {
                        CameraType.FIXED -> "F"
                        CameraType.MOBILE -> "M"
                        CameraType.OPERATIVE -> "A"
                        CameraType.POTHOLE -> "B"
                        CameraType.ACCIDENT -> "X"
                        CameraType.POLICE_CHECK -> "P"
                        CameraType.ROAD_CLOSURE -> "O"
                        CameraType.TRAFFIC_JAM -> "T"
                    }
                    val layout = textMeasurer.measure(
                        text = symbol,
                        style = TextStyle(
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    )
                    drawText(
                        textLayoutResult = layout,
                        topLeft = Offset(
                            sx - layout.size.width / 2f,
                            sy - layout.size.height / 2f
                        )
                    )
                }
            }

            // Driver yellow car icon rotated toward driving heading
            driverLocation?.let { loc ->
                val ux = (lngToWorldPx(loc.lng, zoom, tilePx) - topLeftX).toFloat()
                val uy = (latToWorldPx(loc.lat, zoom, tilePx) - topLeftY).toFloat()
                val carYellow = Color(0xFFFFD600)
                val carBorder = Color(0xFF1E293B)
                val carGlass = Color(0xFF0F172A)

                drawCircle(
                    color = carYellow.copy(alpha = 0.24f),
                    radius = 27.dp.toPx(),
                    center = Offset(ux, uy)
                )

                val carW = 20.dp.toPx()
                val carH = 34.dp.toPx()
                val corner = CornerRadius(6.dp.toPx(), 6.dp.toPx())

                rotate(degrees = loc.bearingDeg ?: 0f, pivot = Offset(ux, uy)) {
                    // Shadow
                    drawRoundRect(
                        color = Color.Black.copy(alpha = 0.35f),
                        topLeft = Offset(ux - carW / 2f + 1.5.dp.toPx(), uy - carH / 2f + 2.dp.toPx()),
                        size = Size(carW, carH),
                        cornerRadius = corner
                    )
                    // Wheels
                    val wheelW = 3.dp.toPx()
                    val wheelH = 7.dp.toPx()
                    drawRoundRect(
                        color = carBorder,
                        topLeft = Offset(ux - carW / 2f - 1.5.dp.toPx(), uy - carH * 0.32f),
                        size = Size(wheelW, wheelH),
                        cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
                    )
                    drawRoundRect(
                        color = carBorder,
                        topLeft = Offset(ux + carW / 2f - 1.5.dp.toPx(), uy - carH * 0.32f),
                        size = Size(wheelW, wheelH),
                        cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
                    )
                    drawRoundRect(
                        color = carBorder,
                        topLeft = Offset(ux - carW / 2f - 1.5.dp.toPx(), uy + carH * 0.14f),
                        size = Size(wheelW, wheelH),
                        cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
                    )
                    drawRoundRect(
                        color = carBorder,
                        topLeft = Offset(ux + carW / 2f - 1.5.dp.toPx(), uy + carH * 0.14f),
                        size = Size(wheelW, wheelH),
                        cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
                    )
                    // Car body
                    drawRoundRect(
                        color = carYellow,
                        topLeft = Offset(ux - carW / 2f, uy - carH / 2f),
                        size = Size(carW, carH),
                        cornerRadius = corner
                    )
                    drawRoundRect(
                        color = carBorder,
                        topLeft = Offset(ux - carW / 2f, uy - carH / 2f),
                        size = Size(carW, carH),
                        cornerRadius = corner,
                        style = Stroke(width = 1.6.dp.toPx())
                    )
                    // Front windshield
                    drawRoundRect(
                        color = carGlass,
                        topLeft = Offset(ux - carW * 0.34f, uy - carH * 0.25f),
                        size = Size(carW * 0.68f, carH * 0.22f),
                        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                    )
                    // Rear window
                    drawRoundRect(
                        color = carGlass,
                        topLeft = Offset(ux - carW * 0.30f, uy + carH * 0.18f),
                        size = Size(carW * 0.60f, carH * 0.14f),
                        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                    )
                    // Front headlights
                    val lightRadius = 2.dp.toPx()
                    drawCircle(
                        color = Color(0xFFFFFDE7),
                        radius = lightRadius,
                        center = Offset(ux - carW * 0.28f, uy - carH * 0.45f)
                    )
                    drawCircle(
                        color = Color(0xFFFFFDE7),
                        radius = lightRadius,
                        center = Offset(ux + carW * 0.28f, uy - carH * 0.45f)
                    )
                }
            }
        }

        // Right-side map controls: Night/Day toggle + Zoom In / Zoom Out
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.End
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = CharcoalSurface.copy(alpha = 0.92f),
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { nightTint = !nightTint }
                    .testTag("map_style_toggle")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = if (nightTint) Icons.Filled.DarkMode else Icons.Filled.LightMode,
                        contentDescription = "Cambiar estilo de mapa",
                        tint = RadarBlue,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = if (nightTint) "Noche" else "Día",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = SlateElevated.copy(alpha = 0.94f),
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { if (zoom < 18) zoom++ }
                    .testTag("map_zoom_in")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Add, contentDescription = "Acercar mapa", tint = TextPrimary)
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = SlateElevated.copy(alpha = 0.94f),
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { if (zoom > 11) zoom-- }
                    .testTag("map_zoom_out")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Remove, contentDescription = "Alejar mapa", tint = TextPrimary)
                }
            }
        }

        // Attribution / offline retry pill
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = CharcoalSurface.copy(alpha = 0.88f),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 12.dp, bottom = 178.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(enabled = tileOfflineError) {
                    tileOfflineError = false
                    retryTrigger++
                }
                .testTag("map_attribution_pill")
        ) {
            Text(
                text = if (tileOfflineError) {
                    "Sin internet para calles nuevas · Toca para reintentar"
                } else {
                    "© OpenStreetMap"
                },
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.sp),
                color = if (tileOfflineError) OperativeOrange else TextSecondary,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}
