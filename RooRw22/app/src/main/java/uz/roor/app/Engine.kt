package uz.roor.app

import org.osmdroid.util.GeoPoint
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

enum class Mode { LOCAL, CONTROLLER, RECEIVER }

data class Fix(val lat: Double, val lon: Double, val bearing: Float, val speed: Float)

/**
 * Joylashuv holati va harakat simulyatsiyasi. Hamma narsa main thread'da ishlaydi.
 */
object Engine {
    var fix: Fix? = null
    var speedKmh = 40f
    var running = false
    var jitter = true
    var loop = false
    var route: List<GeoPoint> = emptyList()
    var lastStatus = ""
    var telemetry: Telemetry? = null

    var onTick: (() -> Unit)? = null
    var onStatus: ((String) -> Unit)? = null

    private var seg = 0
    private var off = 0.0
    private var routeLen = 0.0

    fun status(msg: String) {
        lastStatus = msg
        onStatus?.invoke(msg)
    }

    /** Tanlangan nuqtaga bir zumda o'tish. */
    fun teleport(lat: Double, lon: Double) {
        route = emptyList()
        fix = Fix(lat, lon, fix?.bearing ?: 0f, 0f)
    }

    /** Boshqaruvchidan kelgan joylashuv (qabul qiluvchi rejim). */
    fun setExternal(f: Fix) {
        route = emptyList()
        fix = f
    }

    fun startRoute(points: List<GeoPoint>) {
        if (points.size < 2) return
        route = points
        seg = 0
        off = 0.0
        routeLen = length(points)
        fix = Fix(points[0].latitude, points[0].longitude, bearing(points[0], points[1]), 0f)
    }

    /** dt soniya ichida marshrut bo'ylab yurish. */
    fun step(dt: Double) {
        val f = fix ?: return
        var r = route
        if (r.size < 2) {
            if (f.speed != 0f) fix = f.copy(speed = 0f)
            return
        }
        if (speedKmh <= 0f) {
            fix = f.copy(speed = 0f)
            return
        }

        var remaining = speedKmh / 3.6 * dt
        var i = seg
        var o = off
        var brg = f.bearing

        while (remaining > 0.0 && i < r.size - 1) {
            val a = r[i]
            val b = r[i + 1]
            val len = distance(a, b)
            val left = len - o
            if (len > 0.0) brg = bearing(a, b)
            if (remaining < left) {
                o += remaining
                remaining = 0.0
            } else {
                remaining -= left
                i++
                o = 0.0
            }
        }

        if (i >= r.size - 1) {
            if (loop && routeLen > 1.0) {
                // oldinga-orqaga: marshrutni teskarisiga aylantiramiz
                route = r.reversed()
                r = route
                i = 0
                o = 0.0
            } else {
                val e = r.last()
                fix = Fix(e.latitude, e.longitude, brg, 0f)
                route = emptyList()
                status("Marshrut tugadi")
                return
            }
        }

        val a = r[i]
        val b = r[i + 1]
        val len = distance(a, b)
        val t = if (len > 0.0) o / len else 0.0
        fix = Fix(
            a.latitude + (b.latitude - a.latitude) * t,
            a.longitude + (b.longitude - a.longitude) * t,
            brg,
            (speedKmh / 3.6).toFloat()
        )
        seg = i
        off = o
    }

    fun distance(a: GeoPoint, b: GeoPoint): Double {
        val R = 6371000.0
        val dLat = Math.toRadians(b.latitude - a.latitude)
        val dLon = Math.toRadians(b.longitude - a.longitude)
        val h = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(a.latitude)) * cos(Math.toRadians(b.latitude)) * sin(dLon / 2).pow(2)
        return 2 * R * asin(min(1.0, sqrt(h)))
    }

    fun bearing(a: GeoPoint, b: GeoPoint): Float {
        val lat1 = Math.toRadians(a.latitude)
        val lat2 = Math.toRadians(b.latitude)
        val dLon = Math.toRadians(b.longitude - a.longitude)
        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        return ((Math.toDegrees(atan2(y, x)) + 360.0) % 360.0).toFloat()
    }

    fun length(points: List<GeoPoint>): Double {
        var s = 0.0
        for (i in 0 until points.size - 1) s += distance(points[i], points[i + 1])
        return s
    }
}
