package uz.roor.app

import android.Manifest
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Criteria
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import androidx.core.content.ContextCompat

object MockPermissionHelper {

    fun hasLocationPermission(ctx: Context): Boolean =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    fun requiredPermissions(): Array<String> {
        val list = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        if (Build.VERSION.SDK_INT >= 33) list.add(Manifest.permission.POST_NOTIFICATIONS)
        return list.toTypedArray()
    }

    /**
     * RooR "Mock location app" sifatida tanlanganmi?
     * Avval AppOps tekshiriladi, aniq bo'lmasa test provider bilan sinab ko'riladi.
     */
    @Suppress("DEPRECATION")
    fun isMockLocationApp(ctx: Context): Boolean {
        if (Engine.running) return true
        try {
            val ops = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
            val mode = if (Build.VERSION.SDK_INT >= 29) {
                ops.unsafeCheckOpNoThrow("android:mock_location", Process.myUid(), ctx.packageName)
            } else {
                ops.checkOpNoThrow("android:mock_location", Process.myUid(), ctx.packageName)
            }
            if (mode == AppOpsManager.MODE_ALLOWED) return true
        } catch (_: Exception) {
        }
        return probe(ctx)
    }

    @Suppress("DEPRECATION")
    private fun probe(ctx: Context): Boolean {
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val p = LocationManager.GPS_PROVIDER
        return try {
            try {
                lm.removeTestProvider(p)
            } catch (_: Exception) {
            }
            lm.addTestProvider(
                p, false, false, false, false, true, true, true,
                Criteria.POWER_LOW, Criteria.ACCURACY_FINE
            )
            lm.removeTestProvider(p)
            true
        } catch (e: Exception) {
            false
        }
    }

    fun developerSettingsIntent(): Intent = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)

    fun isIgnoringBatteryOptimizations(ctx: Context): Boolean {
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
        return pm.isIgnoringBatteryOptimizations(ctx.packageName)
    }

    fun batteryOptimizationIntent(ctx: Context): Intent =
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}"))
}
