package com.example.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

class WeatherRepository {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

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

            val forecastUrl = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,weather_code&timezone=auto"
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
                        city = resolvedCity,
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
