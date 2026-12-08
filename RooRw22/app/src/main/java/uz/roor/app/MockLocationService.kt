package uz.roor.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import org.json.JSONObject

/**
 * Foreground service: har 1000 ms'da MockLocationEngine orqali joylashuv yuboradi
 * va (rejimga qarab) relay-server bilan almashadi.
 */
class MockLocationService : Service() {

    companion object {
        const val ACTION_START = "uz.roor.app.START"
        const val ACTION_STOP = "uz.roor.app.STOP"
        private const val CHANNEL = "roor"
        private const val WAKE_TIMEOUT_MS = 12L * 60 * 60 * 1000
    }

    private val handler = Handler(Looper.getMainLooper())
    private var engine: MockLocationEngine? = null
    private var sync: SyncClient? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var mode = Mode.LOCAL
    private var target = ""
    private var deviceId = ""
    private var applyLocal = true

    private val tick = object : Runnable {
        override fun run() {
            if (mode != Mode.RECEIVER) Engine.step(1.0)
            val f = Engine.fix
            if (f != null) {
                if (mode == Mode.CONTROLLER) {
                    sync?.send(
                        JSONObject()
                            .put("type", "loc")
                            .put("target", if (target.isEmpty()) "*" else target)
                            .put("lat", f.lat)
                            .put("lon", f.lon)
                            .put("bearing", f.bearing.toDouble())
                            .put("speed", f.speed.toDouble())
                            .put("ts", System.currentTimeMillis())
                    )
                }
                if (mode != Mode.CONTROLLER || applyLocal) {
                    engine?.push(f)?.let { Engine.telemetry = it }
                }
            }
            Engine.onTick?.invoke()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (Engine.running || intent == null) return START_NOT_STICKY

        startForegroundCompat()

        mode = try {
            Mode.valueOf(intent.getStringExtra("mode") ?: "LOCAL")
        } catch (e: Exception) {
            Mode.LOCAL
        }
        target = intent.getStringExtra("target")?.trim() ?: ""
        deviceId = intent.getStringExtra("device")?.trim() ?: ""
        applyLocal = intent.getBooleanExtra("applyLocal", true)
        val url = intent.getStringExtra("url")?.trim() ?: ""
        val room = intent.getStringExtra("room")?.trim() ?: ""

        if (mode != Mode.CONTROLLER || applyLocal) {
            val e = MockLocationEngine(this)
            val err = e.start()
            if (err != null) {
                Engine.status(err)
                stopSelf()
                return START_NOT_STICKY
            }
            engine = e
        }

        if (mode != Mode.LOCAL) {
            if (url.isEmpty() || room.isEmpty()) {
                Engine.status("Server manzili va xona kodini kiriting")
                stopSelf()
                return START_NOT_STICKY
            }
            sync = SyncClient(url, room, deviceId, ::onRemoteLoc) { Engine.status(it) }
            sync?.connect()
        }

        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "RooR:mock").apply {
            setReferenceCounted(false)
            acquire(WAKE_TIMEOUT_MS)
        }

        Engine.running = true
        Engine.status(
            when (mode) {
                Mode.LOCAL -> "ACTIVE (mahalliy)"
                Mode.CONTROLLER -> "ACTIVE (boshqaruvchi)"
                Mode.RECEIVER -> "ACTIVE (qabul qiluvchi), joy kutilmoqda"
            }
        )
        handler.post(tick)
        return START_NOT_STICKY
    }

    private fun onRemoteLoc(j: JSONObject) {
        if (mode != Mode.RECEIVER) return
        val t = j.optString("target", "*")
        if (t.isNotEmpty() && t != "*" && t != deviceId) return
        Engine.setExternal(
            Fix(
                j.getDouble("lat"),
                j.getDouble("lon"),
                j.optDouble("bearing", 0.0).toFloat(),
                j.optDouble("speed", 0.0).toFloat()
            )
        )
    }

    private fun startForegroundCompat() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "RooR", NotificationManager.IMPORTANCE_LOW)
        )
        val stop = PendingIntent.getService(
            this, 0,
            Intent(this, MockLocationService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        val open = PendingIntent.getActivity(
            this, 1, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val n: Notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("RooR ishlayapti")
            .setContentText("Test joylashuv yuborilmoqda")
            .setContentIntent(open)
            .addAction(0, "To'xtatish", stop)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } else {
            startForeground(1, n)
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        sync?.close()
        sync = null
        engine?.stop()
        engine = null
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        Engine.running = false
        Engine.telemetry = null
        Engine.status("STOPPED")
        Engine.onTick?.invoke()
        super.onDestroy()
    }
}
