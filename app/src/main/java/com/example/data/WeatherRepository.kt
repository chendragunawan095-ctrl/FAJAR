package com.example.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.math.roundToInt

class WeatherRepository {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    fun hasLocationPermission(context: Context): Boolean {
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return coarse || fine
    }

    suspend fun fetchCurrentWeatherFromGps(context: Context): Result<WeatherSummary> {
        if (!hasLocationPermission(context)) {
            return Result.failure(IllegalStateException("Izin lokasi GPS belum diaktifkan."))
        }
        val location = getCurrentOrLastLocation(context)
            ?: return Result.failure(
                IllegalStateException("Lokasi GPS tidak terdeteksi. Pastikan GPS perangkat aktif.")
            )
        val cityName = resolveCityName(context, location.latitude, location.longitude)
            ?: "Lokasi Saat Ini"
        return fetchWeatherByCoordinates(location.latitude, location.longitude, cityName)
    }

    suspend fun fetchCurrentWeather(cityName: String): Result<WeatherSummary> = withContext(Dispatchers.IO) {
        try {
            val cleanCity = cityName.trim().ifEmpty { "Jakarta" }
            val encoded = URLEncoder.encode(cleanCity, "UTF-8")
            val geoUrl = "https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=1&language=id&format=json"
            val geoRequest = Request.Builder().url(geoUrl).get().build()

            val (lat, lon, resolvedCity) = client.newCall(geoRequest).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("Gagal mencari lokasi cuaca (HTTP ${response.code}).")
                    )
                }
                val body = response.body?.string().orEmpty()
                val results = JSONObject(body).optJSONArray("results")
                val first = results?.optJSONObject(0)
                    ?: return@withContext Result.failure(
                        IllegalStateException("Kota \"$cleanCity\" tidak ditemukan.")
                    )
                Triple(
                    first.getDouble("latitude"),
                    first.getDouble("longitude"),
                    first.optString("name", cleanCity).ifBlank { cleanCity }
                )
            }

            fetchWeatherByCoordinates(lat, lon, resolvedCity)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.localizedMessage ?: "Gagal memuat cuaca saat ini."))
        }
    }

    suspend fun fetchWeatherByCoordinates(
        latitude: Double,
        longitude: Double,
        cityLabel: String
    ): Result<WeatherSummary> = withContext(Dispatchers.IO) {
        try {
            val forecastUrl = "https://api.open-meteo.com/v1/forecast?latitude=$latitude&longitude=$longitude&current=temperature_2m,weather_code&timezone=auto"
            val weatherRequest = Request.Builder().url(forecastUrl).get().build()

            client.newCall(weatherRequest).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("Gagal mengambil prakiraan cuaca (HTTP ${response.code}).")
                    )
                }
                val body = response.body?.string().orEmpty()
                val current = JSONObject(body).optJSONObject("current")
                    ?: return@withContext Result.failure(
                        IllegalStateException("Data cuaca tidak lengkap.")
                    )
                val temp = current.optDouble("temperature_2m", 27.0).roundToInt()
                val code = current.optInt("weather_code", 0)
                Result.success(
                    WeatherSummary(
                        city = cityLabel.trim().ifEmpty { "Lokasi Saat Ini" },
                        temperatureC = temp,
                        conditionText = describeWmoCode(code),
                        weatherCode = code
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.localizedMessage ?: "Gagal memuat cuaca saat ini."))
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun getCurrentOrLastLocation(context: Context): Location? {
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val providers = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && manager.allProviders.contains(LocationManager.FUSED_PROVIDER)) {
                add(LocationManager.FUSED_PROVIDER)
            }
            if (manager.isProviderEnabled(LocationManager.GPS_PROVIDER)) add(LocationManager.GPS_PROVIDER)
            if (manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) add(LocationManager.NETWORK_PROVIDER)
        }
        val activeProvider = providers.firstOrNull()

        // Try a fresh location fix first (8s max)
        if (activeProvider != null) {
            val fresh = withTimeoutOrNull(8_000L) {
                suspendCancellableCoroutine<Location?> { cont ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        val signal = CancellationSignal()
                        cont.invokeOnCancellation { signal.cancel() }
                        try {
                            manager.getCurrentLocation(
                                activeProvider,
                                signal,
                                ContextCompat.getMainExecutor(context)
                            ) { loc ->
                                if (cont.isActive) cont.resume(loc)
                            }
                        } catch (_: Exception) {
                            if (cont.isActive) cont.resume(null)
                        }
                    } else {
                        val listener = object : LocationListener {
                            override fun onLocationChanged(location: Location) {
                                manager.removeUpdates(this)
                                if (cont.isActive) cont.resume(location)
                            }
                            @Deprecated("Deprecated in Java")
                            override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) = Unit
                            override fun onProviderEnabled(provider: String) = Unit
                            override fun onProviderDisabled(provider: String) = Unit
                        }
                        cont.invokeOnCancellation { runCatching { manager.removeUpdates(listener) } }
                        try {
                            @Suppress("DEPRECATION")
                            manager.requestSingleUpdate(activeProvider, listener, Looper.getMainLooper())
                        } catch (_: Exception) {
                            if (cont.isActive) cont.resume(null)
                        }
                    }
                }
            }
            if (fresh != null) return fresh
        }

        // Fall back to the most recent cached location across available providers
        val allProviders = listOfNotNull(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) LocationManager.FUSED_PROVIDER else null,
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        )
        return allProviders
            .mapNotNull { provider ->
                runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
            }
            .maxByOrNull { it.time }
    }

    @Suppress("DEPRECATION")
    private suspend fun resolveCityName(
        context: Context,
        latitude: Double,
        longitude: Double
    ): String? = withContext(Dispatchers.IO) {
        if (!Geocoder.isPresent()) return@withContext null
        try {
            val geocoder = Geocoder(context, Locale.forLanguageTag("id-ID"))
            val addresses = geocoder.getFromLocation(latitude, longitude, 1).orEmpty()
            val addr = addresses.firstOrNull() ?: return@withContext null
            addr.subAdminArea
                ?.removePrefix("Kota ")
                ?.removePrefix("Kabupaten ")
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: addr.locality?.takeIf { it.isNotBlank() }
                ?: addr.adminArea?.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    private fun describeWmoCode(code: Int): String = when (code) {
        0 -> "Cerah"
        1 -> "Cerah berawan"
        2 -> "Berawan sebagian"
        3 -> "Berawan"
        45, 48 -> "Berkabut"
        51, 53, 55 -> "Gerimis"
        56, 57 -> "Gerimis dingin"
        61 -> "Hujan ringan"
        63 -> "Hujan sedang"
        65 -> "Hujan lebat"
        66, 67 -> "Hujan dingin"
        71, 73, 75, 77 -> "Bersalju"
        80, 81 -> "Hujan lokal"
        82 -> "Hujan deras"
        95, 96, 99 -> "Badai petir"
        else -> "Berawan"
    }
}
