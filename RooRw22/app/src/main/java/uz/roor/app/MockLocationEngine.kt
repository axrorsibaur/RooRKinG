package uz.roor.app

import android.content.Context
import android.location.Criteria
import android.location.Location
import android.location.LocationManager
import android.location.provider.ProviderProperties
import android.os.Build
import android.os.SystemClock
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import java.util.Random
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** Telefonga haqiqatda yuborilgan (jitter bilan) qiymatlar. */
data class Telemetry(
    val lat: Double,
    val lon: Double,
    val accuracy: Float,
    val altitude: Double,
    val speed: Float,
    val bearing: Float
)

/**
 * GPS + Network test provider'lari va Google Fused mock rejimini boshqaradi.
 * Faqat main thread'dan foydalaning.
 */
class MockLocationEngine(ctx: Context) {

    companion object {
        private val PROVIDERS = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
        private const val BASE_ALTITUDE = 430.0
        private const val MIN_DRIFT_M = 1.0
        private const val MAX_DRIFT_M = 2.5
    }

    private val lm = ctx.applicationContext.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val fused: FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(ctx.applicationContext)
    private val rnd = Random()

    private var providersOn = false
    private var fusedAttempted = false
    private var fusedWarned = false
    private var offE = 0.0
    private var offN = 0.0
    private var driftBearing = rnd.nextFloat() * 360f
    private var tick = 0L

    /** Muvaffaqiyatda null, aks holda xato matni qaytaradi. */
    fun start(): String? {
        try {
            for (p in PROVIDERS) {
                try {
                    lm.removeTestProvider(p)
                } catch (_: Exception) {
                }
                addProvider(p)
                lm.setTestProviderEnabled(p, true)
            }
            providersOn = true
        } catch (e: SecurityException) {
            return "Ruxsat yo'q: Dasturchi sozlamalarida \"Mock location app\" = RooR qiling"
        } catch (e: Exception) {
            return "Xato: ${e.message}"
        }

        // Google Fused Location (Google Play Services) ham soxta joyni ko'rsin
        try {
            fusedAttempted = true
            fused.setMockMode(true).addOnFailureListener {
                if (!fusedWarned) {
                    fusedWarned = true
                    Engine.status("Fused mock yoqilmadi: ${it.message}")
                }
            }
        } catch (e: Exception) {
            Engine.status("Fused mock yoqilmadi: ${e.message}")
        }
        return null
    }

    @Suppress("DEPRECATION")
    private fun addProvider(p: String) {
        val gps = p == LocationManager.GPS_PROVIDER
        if (Build.VERSION.SDK_INT >= 31) {
            val props = ProviderProperties.Builder()
                .setHasNetworkRequirement(!gps)
                .setHasSatelliteRequirement(gps)
                .setHasCellRequirement(false)
                .setHasMonetaryCost(false)
                .setHasAltitudeSupport(true)
                .setHasSpeedSupport(true)
                .setHasBearingSupport(true)
                .setPowerUsage(ProviderProperties.POWER_USAGE_LOW)
                .setAccuracy(ProviderProperties.ACCURACY_FINE)
                .build()
            lm.addTestProvider(p, props)
        } else {
            lm.addTestProvider(
                p, !gps, gps, false, false, true, true, true,
                Criteria.POWER_LOW, Criteria.ACCURACY_FINE
            )
        }
    }

    /** Har soniyada chaqiriladi: tabiiy tebranish va telemetriya bilan joylashuv yuboradi. */
    fun push(f: Fix): Telemetry {
        tick++

        // 1.0-2.5 m radiusdagi silliq mikro-siljish
        if (Engine.jitter) {
            val rx = (rnd.nextDouble() * 2 - 1) * MAX_DRIFT_M
            val ry = (rnd.nextDouble() * 2 - 1) * MAX_DRIFT_M
            var nE = 0.6 * offE + 0.4 * rx
            var nN = 0.6 * offN + 0.4 * ry
            var mag = hypot(nE, nN)
            if (mag > MAX_DRIFT_M) {
                nE *= MAX_DRIFT_M / mag
                nN *= MAX_DRIFT_M / mag
            } else if (mag < MIN_DRIFT_M) {
                if (mag < 1e-6) {
                    val a = rnd.nextDouble() * 2 * Math.PI
                    nE = MIN_DRIFT_M * cos(a)
                    nN = MIN_DRIFT_M * sin(a)
                } else {
                    nE *= MIN_DRIFT_M / mag
                    nN *= MIN_DRIFT_M / mag
                }
            }
            offE = nE
            offN = nN
        } else {
            offE = 0.0
            offN = 0.0
        }

        val lat = f.lat + offN / 111320.0
        val lon = f.lon + offE / (111320.0 * cos(Math.toRadians(f.lat)))

        val moving = f.speed > 0.5f
        val speed = if (moving) {
            (f.speed + (rnd.nextFloat() - 0.5f) * 0.4f).coerceAtLeast(0.5f)
        } else if (Engine.jitter) {
            0.1f + rnd.nextFloat() * 0.3f
        } else {
            0f
        }
        val bearing = if (moving) {
            f.bearing
        } else {
            driftBearing = (driftBearing + (rnd.nextFloat() - 0.5f) * 20f + 360f) % 360f
            driftBearing
        }
        val accuracy = if (Engine.jitter) 3.5f + rnd.nextFloat() * 4.5f else 1f
        val altitude = BASE_ALTITUDE + sin(tick / 25.0) * 1.2 + (rnd.nextDouble() - 0.5) * 0.6

        val t = Telemetry(lat, lon, accuracy, altitude, speed, bearing)

        for (p in PROVIDERS) {
            try {
                lm.setTestProviderLocation(p, build(p, t))
            } catch (e: Exception) {
                Engine.status("Joylashuv yuborilmadi: ${e.message}")
            }
        }
        if (fusedAttempted) {
            try {
                fused.setMockLocation(build(LocationManager.GPS_PROVIDER, t))
            } catch (_: Exception) {
            }
        }
        return t
    }

    private fun build(provider: String, t: Telemetry): Location {
        val l = Location(provider)
        l.latitude = t.lat
        l.longitude = t.lon
        l.accuracy = t.accuracy
        l.altitude = t.altitude
        l.speed = t.speed
        l.bearing = t.bearing
        l.time = System.currentTimeMillis()
        l.elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
        l.verticalAccuracyMeters = 3f + rnd.nextFloat() * 2f
        l.speedAccuracyMetersPerSecond = 0.15f + rnd.nextFloat() * 0.15f
        l.bearingAccuracyDegrees = 5f + rnd.nextFloat() * 5f
        return l
    }

    /** Test provider'larni olib tashlaydi va Fused mock'ni o'chiradi: haqiqiy GPS qaytadi. */
    fun stop() {
        if (providersOn) {
            for (p in PROVIDERS) {
                try {
                    lm.removeTestProvider(p)
                } catch (_: Exception) {
                }
            }
            providersOn = false
        }
        if (fusedAttempted) {
            try {
                fused.setMockMode(false)
            } catch (_: Exception) {
            }
            fusedAttempted = false
        }
    }
}
