package com.mooncompass

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/** Current surface weather for the observer's position, from Open-Meteo (no API key needed). */
data class WeatherInfo(
    val tempC: Double,
    val feelsC: Double,
    val humidity: Int,
    val cloudPct: Int,
    val windKmh: Double,
    val visibilityM: Double,
    val code: Int,
    val description: String,
    val isDay: Boolean,
    val fetchedAt: Long
) {
    /** Haze / fog present, or visibility shortened enough to dim the Moon. */
    val hazy: Boolean get() = code == 45 || code == 48 || (visibilityM > 0 && visibilityM < 6000.0)
    val cloudy: Boolean get() = cloudPct >= 60 || code == 3
    val moonBlocked: Boolean get() = code in setOf(3, 45, 48, 51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 71, 73, 75, 77, 80, 81, 82, 85, 86, 95, 96, 99)

    /** One-line "can I see the Moon?" verdict for the current sky. */
    fun viewingNote(): String = when {
        code in setOf(95, 96, 99) -> "Thunderstorms — no moon viewing"
        code in setOf(61, 63, 65, 66, 67, 80, 81, 82, 51, 53, 55, 56, 57) -> "Rain — the Moon is hidden"
        code in setOf(71, 73, 75, 77, 85, 86) -> "Snow — the Moon is hidden"
        code == 45 || code == 48 -> "Fog — the Moon is hidden"
        code == 3 || cloudPct >= 85 -> "Overcast — the Moon is hidden"
        cloudPct >= 50 -> "Mostly cloudy — the Moon plays peek-a-boo"
        hazy -> "Hazy — the Moon may look dim and orange"
        cloudPct >= 20 -> "A few clouds — good moon watching"
        else -> "Clear sky — great view of the Moon"
    }
}

object Weather {

    private fun desc(code: Int): String = when (code) {
        0 -> "Clear sky"
        1 -> "Mainly clear"
        2 -> "Partly cloudy"
        3 -> "Overcast"
        45, 48 -> "Fog"
        51 -> "Light drizzle"
        53 -> "Drizzle"
        55 -> "Heavy drizzle"
        56, 57 -> "Freezing drizzle"
        61 -> "Light rain"
        63 -> "Rain"
        65 -> "Heavy rain"
        66, 67 -> "Freezing rain"
        71 -> "Light snow"
        73 -> "Snow"
        75 -> "Heavy snow"
        77 -> "Snow grains"
        80 -> "Light showers"
        81 -> "Showers"
        82 -> "Heavy showers"
        85 -> "Snow showers"
        86 -> "Heavy snow showers"
        95 -> "Thunderstorm"
        96, 99 -> "Thunderstorm with hail"
        else -> "Weather code $code"
    }

    /**
     * Blocking network call: fetch current conditions. Call from a worker thread.
     * Returns null on any failure (offline, timeout, bad payload).
     */
    fun fetch(lat: Double, lon: Double): WeatherInfo? {
        var conn: HttpURLConnection? = null
        try {
            val u = String.format(
                Locale.US,
                "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f" +
                    "&current=temperature_2m,relative_humidity_2m,apparent_temperature,is_day," +
                    "weather_code,cloud_cover,visibility,wind_speed_10m&timezone=auto",
                lat, lon
            )
            conn = (URL(u).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 8000
                setRequestProperty("User-Agent", "MoonCompass/1.1 (github.com/RakibulWikiExpert/moon-compass)")
                setRequestProperty("Accept", "application/json")
            }
            if (conn.responseCode != 200) return null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val j = JSONObject(body)
            val cur = j.optJSONObject("current") ?: return null
            if (!cur.has("temperature_2m")) return null
            val code = cur.optInt("weather_code", 0)
            return WeatherInfo(
                tempC = cur.optDouble("temperature_2m", Double.NaN),
                feelsC = cur.optDouble("apparent_temperature", Double.NaN),
                humidity = cur.optInt("relative_humidity_2m", 0),
                cloudPct = cur.optInt("cloud_cover", 0),
                windKmh = cur.optDouble("wind_speed_10m", 0.0),
                visibilityM = cur.optDouble("visibility", -1.0),
                code = code,
                description = desc(code),
                isDay = cur.optInt("is_day", 1) == 1,
                fetchedAt = System.currentTimeMillis()
            )
        } catch (_: Throwable) {
            return null
        } finally {
            try { conn?.disconnect() } catch (_: Throwable) {}
        }
    }

    // --- tiny cache, so the UI has something to show offline ---

    fun save(json: String, lat: Double, lon: Double, prefs: android.content.SharedPreferences) {
        prefs.edit()
            .putString("weatherJson", json)
            .putString("weatherLat", lat.toString())
            .putString("weatherLon", lon.toString())
            .putLong("weatherAt", System.currentTimeMillis())
            .apply()
    }

    fun toJson(w: WeatherInfo): String = JSONObject().apply {
        put("tempC", w.tempC); put("feelsC", w.feelsC); put("humidity", w.humidity)
        put("cloudPct", w.cloudPct); put("windKmh", w.windKmh); put("visibilityM", w.visibilityM)
        put("code", w.code); put("isDay", w.isDay); put("fetchedAt", w.fetchedAt)
    }.toString()

    fun fromJson(s: String?): WeatherInfo? {
        if (s.isNullOrEmpty()) return null
        return try {
            val j = JSONObject(s)
            val code = j.optInt("code", 0)
            WeatherInfo(
                tempC = j.optDouble("tempC", Double.NaN),
                feelsC = j.optDouble("feelsC", Double.NaN),
                humidity = j.optInt("humidity", 0),
                cloudPct = j.optInt("cloudPct", 0),
                windKmh = j.optDouble("windKmh", 0.0),
                visibilityM = j.optDouble("visibilityM", -1.0),
                code = code,
                description = desc(code),
                isDay = j.optBoolean("isDay", true),
                fetchedAt = j.optLong("fetchedAt", 0L)
            )
        } catch (_: Throwable) {
            null
        }
    }
}
