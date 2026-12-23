package com.example.location

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import com.example.model.LimaBounds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.coroutines.resume

data class AddressSearchResult(
    val displayName: String,
    val lat: Double,
    val lng: Double
)

object AddressGeocoder {

    suspend fun searchInLima(context: Context, query: String): Result<List<AddressSearchResult>> {
        val trimmed = query.trim()
        if (trimmed.length < 3) {
            return Result.failure(IllegalArgumentException("Escribe al menos 3 caracteres de la dirección."))
        }

        val fullQuery = if (trimmed.contains("lima", ignoreCase = true) ||
            trimmed.contains("callao", ignoreCase = true)
        ) {
            trimmed
        } else {
            "$trimmed, Lima, Perú"
        }

        val androidResults = tryAndroidGeocoder(context, fullQuery)
        if (androidResults.isNotEmpty()) {
            return Result.success(androidResults)
        }

        return tryNominatimSearch(fullQuery)
    }

    private suspend fun tryAndroidGeocoder(
        context: Context,
        query: String
    ): List<AddressSearchResult> {
        if (!Geocoder.isPresent()) return emptyList()
        val geocoder = Geocoder(context.applicationContext, Locale.forLanguageTag("es-PE"))

        return try {
            val addresses: List<Address> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine { cont ->
                    geocoder.getFromLocationName(
                        query,
                        5,
                        LimaBounds.MIN_LAT,
                        LimaBounds.MIN_LNG,
                        LimaBounds.MAX_LAT,
                        LimaBounds.MAX_LNG,
                        object : Geocoder.GeocodeListener {
                            override fun onGeocode(addresses: MutableList<Address>) {
                                if (cont.isActive) cont.resume(addresses)
                            }

                            override fun onError(errorMessage: String?) {
                                if (cont.isActive) cont.resume(emptyList())
                            }
                        }
                    )
                }
            } else {
                withContext(Dispatchers.IO) {
                    @Suppress("DEPRECATION")
                    geocoder.getFromLocationName(
                        query,
                        5,
                        LimaBounds.MIN_LAT,
                        LimaBounds.MIN_LNG,
                        LimaBounds.MAX_LAT,
                        LimaBounds.MAX_LNG
                    ) ?: emptyList()
                }
            }

            addresses.mapNotNull { addr ->
                if (!LimaBounds.isInside(addr.latitude, addr.longitude)) return@mapNotNull null
                val line = buildString {
                    val maxIdx = addr.maxAddressLineIndex
                    if (maxIdx >= 0) {
                        for (i in 0..maxIdx) {
                            val part = addr.getAddressLine(i)
                            if (!part.isNullOrBlank()) {
                                if (isNotEmpty()) append(", ")
                                append(part)
                            }
                        }
                    } else {
                        listOfNotNull(addr.thoroughfare, addr.subThoroughfare, addr.locality)
                            .joinToString(" ")
                            .let { append(it) }
                    }
                }.ifBlank { query }
                AddressSearchResult(
                    displayName = line,
                    lat = addr.latitude,
                    lng = addr.longitude
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private suspend fun tryNominatimSearch(query: String): Result<List<AddressSearchResult>> =
        withContext(Dispatchers.IO) {
            try {
                val encoded = URLEncoder.encode(query, "UTF-8")
                val urlStr = "https://nominatim.openstreetmap.org/search" +
                    "?format=json&limit=5&bounded=1" +
                    "&viewbox=${LimaBounds.MIN_LNG},${LimaBounds.MAX_LAT},${LimaBounds.MAX_LNG},${LimaBounds.MIN_LAT}" +
                    "&q=$encoded"
                val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8000
                    readTimeout = 8000
                    setRequestProperty("User-Agent", "FotoAlertaLima/1.0 (Android)")
                    setRequestProperty("Accept", "application/json")
                }

                val code = conn.responseCode
                if (code !in 200..299) {
                    return@withContext Result.failure(
                        IllegalStateException("No se pudo buscar la dirección (código $code).")
                    )
                }

                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val arr = JSONArray(body)
                val out = mutableListOf<AddressSearchResult>()
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val lat = obj.optString("lat").toDoubleOrNull() ?: continue
                    val lng = obj.optString("lon").toDoubleOrNull() ?: continue
                    if (!LimaBounds.isInside(lat, lng)) continue
                    val name = obj.optString("display_name", query)
                    out.add(AddressSearchResult(displayName = name, lat = lat, lng = lng))
                }
                Result.success(out)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
}
