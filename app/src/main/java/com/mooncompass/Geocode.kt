package com.mooncompass

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

/** Place-name lookup using OpenStreetMap Nominatim (free, no API key; needs a User-Agent). */
object Geocode {

    private const val UA = "MoonCompass/1.1 (github.com/RakibulWikiExpert/moon-compass)"

    /**
     * Nominatim usage policy: at most one request per second, and cache results.
     * The caller keeps its own cache (SharedPreferences); this class only adds a small
     * in-memory throttle so rapid re-location updates do not hammer the server.
     */
    @Volatile private var lastCallAt = 0L

    private fun throttle() {
        val wait = 1100L - (System.currentTimeMillis() - lastCallAt)
        if (wait > 0) {
            try { Thread.sleep(wait) } catch (_: InterruptedException) {}
        }
        lastCallAt = System.currentTimeMillis()
    }

    /** Short human-readable place, e.g. "Dhaka, Dhaka Division, Bangladesh". Null on failure. */
    fun reverse(lat: Double, lon: Double): String? {
        var conn: HttpURLConnection? = null
        try {
            throttle()
            val u = String.format(
                Locale.US,
                "https://nominatim.openstreetmap.org/reverse?format=jsonv2&zoom=12&addressdetails=1&accept-language=en&lat=%.5f&lon=%.5f",
                lat, lon
            )
            conn = (URL(u).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 8000
                setRequestProperty("User-Agent", UA)
                setRequestProperty("Accept", "application/json")
            }
            if (conn.responseCode != 200) return null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            return parseShort(body)
        } catch (_: Throwable) {
            return null
        } finally {
            try { conn?.disconnect() } catch (_: Throwable) {}
        }
    }

    /** Picks a nice short label out of Nominatim's JSON. */
    fun parseShort(json: String): String? {
        return try {
            val j = JSONObject(json)
            val a = j.optJSONObject("address")
            val parts = mutableListOf<String>()
            fun add(key: String) {
                val v = a?.optString(key, "")?.trim().orEmpty()
                if (v.isNotEmpty() && parts.none { it.equals(v, ignoreCase = true) }) parts.add(v)
            }
            // send it out of "area", then "city/town/village", then "state", then "country"
            add("suburb"); add("city_district"); add("city"); add("town"); add("village"); add("municipality")
            val locality = a?.optString("city", "")?.ifEmpty { a.optString("town", "") }?.ifEmpty { a.optString("village", "") } ?: ""
            // If a locality exists, drop the noisy suburb/district entries.
            if (locality.isNotEmpty()) {
                val keep = mutableListOf<String>()
                for (p in parts) {
                    if (p.equals(locality, true)) { keep.add(p); break }
                }
                if (keep.isNotEmpty()) { parts.clear(); parts.addAll(keep) }
            }
            add("state"); add("country")
            if (parts.isEmpty()) {
                j.optString("display_name", "").split(",").take(3).joinToString(", ").trim().ifEmpty { null }
            } else parts.joinToString(", ")
        } catch (_: Throwable) {
            null
        }
    }

    /** Forward search: returns up to 5 "Display name|lat|lon" strings for a typed place. */
    fun search(query: String): List<String> {
        var conn: HttpURLConnection? = null
        try {
            throttle()
            val q = URLEncoder.encode(query, "UTF-8")
            val u = "https://nominatim.openstreetmap.org/search?format=jsonv2&limit=5&accept-language=en&q=$q"
            conn = (URL(u).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 8000
                setRequestProperty("User-Agent", UA)
                setRequestProperty("Accept", "application/json")
            }
            if (conn.responseCode != 200) return emptyList()
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val arr = org.json.JSONArray(body)
            val out = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val name = o.optString("display_name", "").split(",").take(3).joinToString(", ").trim()
                val la = o.optString("lat", ""); val lo = o.optString("lon", "")
                if (name.isNotEmpty() && la.isNotEmpty() && lo.isNotEmpty()) out.add("$name|$la|$lo")
            }
            return out
        } catch (_: Throwable) {
            return emptyList()
        } finally {
            try { conn?.disconnect() } catch (_: Throwable) {}
        }
    }
}
