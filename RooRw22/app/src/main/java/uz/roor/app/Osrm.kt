package uz.roor.app

import org.json.JSONArray
import org.json.JSONObject
import org.osmdroid.util.GeoPoint
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class RouteResult(val points: List<GeoPoint>, val distM: Double, val durS: Double)

/**
 * Yo'l bo'yicha marshrut (onlayn). Standart: OSRM ommaviy demo serveri (faqat sinov uchun).
 * Jiddiy yuklama bilan sinash uchun o'z OSRM serveringizni ko'tarib BASE'ni almashtiring.
 */
object Osrm {
    const val BASE = "https://router.project-osrm.org"

    /** Tarmoq so'rovi: faqat background thread'dan chaqiring. */
    fun route(pts: List<GeoPoint>): RouteResult? {
        return try {
            val coords = pts.joinToString(";") { "${it.longitude},${it.latitude}" }
            val url = URL("$BASE/route/v1/driving/$coords?overview=full&geometries=geojson")
            val c = url.openConnection() as HttpURLConnection
            c.connectTimeout = 8000
            c.readTimeout = 12000
            c.setRequestProperty("User-Agent", "RooR/2.0 (QA lab tool)")
            if (c.responseCode != 200) return null
            val j = JSONObject(c.inputStream.bufferedReader().readText())
            val r = j.getJSONArray("routes").getJSONObject(0)
            val arr = r.getJSONObject("geometry").getJSONArray("coordinates")
            val list = ArrayList<GeoPoint>(arr.length())
            for (i in 0 until arr.length()) {
                val p = arr.getJSONArray(i)
                list.add(GeoPoint(p.getDouble(1), p.getDouble(0)))
            }
            RouteResult(list, r.getDouble("distance"), r.getDouble("duration"))
        } catch (e: Exception) {
            null
        }
    }
}

/** Joy nomi bo'yicha qidirish (OpenStreetMap Nominatim). Faqat background thread'dan chaqiring. */
object Nominatim {
    fun search(query: String): GeoPoint? {
        return try {
            val url = URL(
                "https://nominatim.openstreetmap.org/search?format=json&limit=1&q=" +
                    URLEncoder.encode(query, "UTF-8")
            )
            val c = url.openConnection() as HttpURLConnection
            c.connectTimeout = 8000
            c.readTimeout = 10000
            c.setRequestProperty("User-Agent", "RooR/2.0 (QA lab tool)")
            if (c.responseCode != 200) return null
            val arr = JSONArray(c.inputStream.bufferedReader().readText())
            if (arr.length() == 0) return null
            val o = arr.getJSONObject(0)
            GeoPoint(o.getString("lat").toDouble(), o.getString("lon").toDouble())
        } catch (e: Exception) {
            null
        }
    }
}
