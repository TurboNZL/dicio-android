package org.stypox.dicio.skills.navigation

import android.content.Context
import android.location.Geocoder
import android.net.Uri
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray

data class Place(val lat: Double, val lon: Double, val label: String)

/** Address lookup, and the saved home address (typed in settings, so speech errors don't matter). */
object NavigationHome {
    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("skill_settings_navigation", Context.MODE_PRIVATE)

    fun getText(context: Context): String = prefs(context).getString("home_text", "") ?: ""
    fun getLabel(context: Context): String = prefs(context).getString("home_label", "") ?: ""

    fun get(context: Context): Place? {
        val p = prefs(context)
        if (!p.contains("home_lat")) return null
        return Place(
            Double.fromBits(p.getLong("home_lat", 0)),
            Double.fromBits(p.getLong("home_lon", 0)),
            p.getString("home_label", "Home") ?: "Home",
        )
    }

    fun clear(context: Context) {
        prefs(context).edit().clear().commit()
    }

    /** Blocking: call from an IO dispatcher. Returns the resolved place, or null if not found. */
    fun save(context: Context, text: String): Place? {
        val place = geocode(context, text) ?: return null
        prefs(context).edit()
            .putString("home_text", text)
            .putString("home_label", place.label)
            .putLong("home_lat", place.lat.toBits())
            .putLong("home_lon", place.lon.toBits())
            .commit()
        return place
    }

    private val SUFFIXES = listOf(
        "avenue" to "ave", "street" to "st", "road" to "rd", "drive" to "dr",
        "boulevard" to "blvd", "lane" to "ln", "court" to "ct", "place" to "pl",
        "crescent" to "cres", "terrace" to "tce", "highway" to "hwy",
    )

    /** The query as given, then with street suffixes abbreviated, then expanded. */
    private fun variants(query: String): List<String> {
        var short = query
        var long = query
        for ((full, abbr) in SUFFIXES) {
            short = short.replace(Regex("\\b$full\\b", RegexOption.IGNORE_CASE), abbr)
            long = long.replace(Regex("\\b$abbr\\b\\.?", RegexOption.IGNORE_CASE), full)
        }
        return listOf(query, short, long).distinct()
    }

    /** Blocking: call from an IO dispatcher. Uses the system Geocoder, then Nominatim. */
    @Suppress("DEPRECATION")
    fun geocode(context: Context, query: String): Place? {
        for (q in variants(query)) {
            try {
                val a = Geocoder(context).getFromLocationName(q, 1)?.firstOrNull()
                if (a != null) {
                    return Place(a.latitude, a.longitude, a.getAddressLine(0) ?: q)
                }
            } catch (_: Exception) {
            }
            try {
                val url = "https://nominatim.openstreetmap.org/search?format=json&limit=1&q=" + Uri.encode(q)
                val request = Request.Builder().url(url).header("User-Agent", "Dicio-Android").build()
                OkHttpClient().newCall(request).execute().use { response ->
                    val array = JSONArray(response.body?.string() ?: "[]")
                    if (array.length() > 0) {
                        val o = array.getJSONObject(0)
                        return Place(
                            o.getString("lat").toDouble(),
                            o.getString("lon").toDouble(),
                            o.optString("display_name", q),
                        )
                    }
                }
            } catch (_: Exception) {
            }
        }
        return null
    }
}
