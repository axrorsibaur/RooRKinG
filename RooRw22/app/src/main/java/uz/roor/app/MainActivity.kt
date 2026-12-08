package uz.roor.app

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.switchmaterial.SwitchMaterial
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private lateinit var map: MapView
    private lateinit var marker: Marker
    private var line: Polyline? = null
    private val wpMarkers = mutableListOf<Marker>()
    private val waypoints = mutableListOf<GeoPoint>()

    private lateinit var txtState: TextView
    private lateinit var txtCoords: TextView
    private lateinit var txtTelemetry: TextView
    private lateinit var txtStatus: TextView
    private lateinit var txtRouteInfo: TextView
    private lateinit var txtSpeed: TextView
    private lateinit var sbSpeed: SeekBar
    private lateinit var rbPoint: RadioButton
    private lateinit var rbRoute: RadioButton
    private lateinit var rbLocal: RadioButton
    private lateinit var rbController: RadioButton
    private lateinit var rbReceiver: RadioButton
    private lateinit var swRoad: SwitchMaterial
    private lateinit var swLoop: SwitchMaterial
    private lateinit var swJitter: SwitchMaterial
    private lateinit var swApply: SwitchMaterial
    private lateinit var btnStart: Button
    private lateinit var etUrl: EditText
    private lateinit var etRoom: EditText
    private lateinit var etDevice: EditText
    private lateinit var etTarget: EditText
    private lateinit var syncPanel: LinearLayout
    private lateinit var rgMode: RadioGroup

    private val prefs by lazy { getSharedPreferences("roor", MODE_PRIVATE) }

    private val permLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
            if (MockPermissionHelper.hasLocationPermission(this)) startFlow()
            else toast("Joylashuv ruxsati kerak")
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Configuration.getInstance().load(this, getSharedPreferences("osmdroid", MODE_PRIVATE))
        Configuration.getInstance().userAgentValue = packageName
        setContentView(R.layout.activity_main)

        map = findViewById(R.id.map)
        map.setTileSource(TileSourceFactory.MAPNIK)
        map.setMultiTouchControls(true)
        map.controller.setZoom(14.0)
        map.controller.setCenter(GeoPoint(41.2995, 69.2401))

        marker = Marker(map).apply {
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            title = "RooR"
            isEnabled = false
        }
        map.overlays.add(0, MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint): Boolean = onMapTap(p)
            override fun longPressHelper(p: GeoPoint): Boolean = false
        }))
        map.overlays.add(marker)

        bindViews()
        restoreSettings()
        setupListeners()
        updateModeUi()
    }

    private fun bindViews() {
        txtState = findViewById(R.id.txtState)
        txtCoords = findViewById(R.id.txtCoords)
        txtTelemetry = findViewById(R.id.txtTelemetry)
        txtStatus = findViewById(R.id.txtStatus)
        txtRouteInfo = findViewById(R.id.txtRouteInfo)
        txtSpeed = findViewById(R.id.txtSpeed)
        sbSpeed = findViewById(R.id.sbSpeed)
        rbPoint = findViewById(R.id.rbPoint)
        rbRoute = findViewById(R.id.rbRoute)
        rbLocal = findViewById(R.id.rbLocal)
        rbController = findViewById(R.id.rbController)
        rbReceiver = findViewById(R.id.rbReceiver)
        swRoad = findViewById(R.id.swRoad)
        swLoop = findViewById(R.id.swLoop)
        swJitter = findViewById(R.id.swJitter)
        swApply = findViewById(R.id.swApply)
        btnStart = findViewById(R.id.btnStart)
        etUrl = findViewById(R.id.etUrl)
        etRoom = findViewById(R.id.etRoom)
        etDevice = findViewById(R.id.etDevice)
        etTarget = findViewById(R.id.etTarget)
        syncPanel = findViewById(R.id.syncPanel)
        rgMode = findViewById(R.id.rgMode)
    }

    private fun restoreSettings() {
        etUrl.setText(prefs.getString("url", ""))
        etRoom.setText(prefs.getString("room", ""))
        etDevice.setText(prefs.getString("device", ""))
        etTarget.setText(prefs.getString("target", ""))
    }

    private fun saveSettings() {
        prefs.edit()
            .putString("url", etUrl.text.toString().trim())
            .putString("room", etRoom.text.toString().trim())
            .putString("device", etDevice.text.toString().trim())
            .putString("target", etTarget.text.toString().trim())
            .apply()
    }

    private fun setupListeners() {
        sbSpeed.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar, v: Int, fromUser: Boolean) {
                Engine.speedKmh = v.toFloat()
                txtSpeed.text = "Tezlik: $v km/soat (marshrutda)"
            }

            override fun onStartTrackingTouch(s: SeekBar) {}
            override fun onStopTrackingTouch(s: SeekBar) {}
        })
        Engine.speedKmh = sbSpeed.progress.toFloat()

        swLoop.setOnCheckedChangeListener { _, c -> Engine.loop = c }
        swJitter.setOnCheckedChangeListener { _, c -> Engine.jitter = c }
        Engine.loop = swLoop.isChecked
        Engine.jitter = swJitter.isChecked

        rgMode.setOnCheckedChangeListener { _, _ -> updateModeUi() }

        txtCoords.setOnClickListener {
            Engine.fix?.let { map.controller.animateTo(GeoPoint(it.lat, it.lon)) }
        }

        findViewById<Button>(R.id.btnSearch).setOnClickListener { showSearchDialog() }

        btnStart.setOnClickListener {
            if (Engine.running) {
                stopService(Intent(this, MockLocationService::class.java))
            } else if (!MockPermissionHelper.hasLocationPermission(this)) {
                permLauncher.launch(MockPermissionHelper.requiredPermissions())
            } else {
                startFlow()
            }
        }

        findViewById<Button>(R.id.btnClear).setOnClickListener { clearRoute() }
        findViewById<Button>(R.id.btnDev).setOnClickListener { openDeveloperSettings() }
    }

    private fun currentMode() = when {
        rbController.isChecked -> Mode.CONTROLLER
        rbReceiver.isChecked -> Mode.RECEIVER
        else -> Mode.LOCAL
    }

    private fun updateModeUi() {
        val m = currentMode()
        syncPanel.visibility = if (m == Mode.LOCAL) View.GONE else View.VISIBLE
        etDevice.visibility = if (m == Mode.RECEIVER) View.VISIBLE else View.GONE
        etTarget.visibility = if (m == Mode.CONTROLLER) View.VISIBLE else View.GONE
        swApply.visibility = if (m == Mode.CONTROLLER) View.VISIBLE else View.GONE
    }

    // ---------- Joy qidirish / koordinata ----------

    private fun showSearchDialog() {
        val et = EditText(this).apply {
            hint = "41.2995, 69.2401  yoki joy nomi"
            setSingleLine()
            setPadding(56, 32, 56, 16)
        }
        AlertDialog.Builder(this)
            .setTitle("Joy qidirish")
            .setView(et)
            .setPositiveButton("O'tish") { _, _ -> goTo(et.text.toString().trim()) }
            .setNegativeButton("Bekor", null)
            .show()
    }

    private fun parseCoords(q: String): GeoPoint? {
        val parts = q.split(",", ";", " ").filter { it.isNotBlank() }
        if (parts.size != 2) return null
        val lat = parts[0].trim().toDoubleOrNull() ?: return null
        val lon = parts[1].trim().toDoubleOrNull() ?: return null
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
        return GeoPoint(lat, lon)
    }

    private fun goTo(q: String) {
        if (q.isEmpty()) return
        val c = parseCoords(q)
        if (c != null) {
            applyPoint(c)
            return
        }
        txtStatus.text = "Qidirilmoqda..."
        scope.launch {
            val p = withContext(Dispatchers.IO) { Nominatim.search(q) }
            if (p == null) {
                txtStatus.text = Engine.lastStatus.ifEmpty { "Tayyor" }
                toast("Joy topilmadi")
            } else {
                applyPoint(p)
            }
        }
    }

    private fun applyPoint(p: GeoPoint) {
        map.controller.setZoom(16.0)
        map.controller.animateTo(p)
        onMapTap(p)
    }

    // ---------- Xarita ----------

    private fun onMapTap(p: GeoPoint): Boolean {
        if (currentMode() == Mode.RECEIVER) {
            toast("Qabul qiluvchi rejimda joy boshqaruvchidan keladi")
            return true
        }
        if (rbRoute.isChecked) {
            addWaypoint(p)
        } else {
            Engine.teleport(p.latitude, p.longitude)
            refresh()
        }
        return true
    }

    private fun addWaypoint(p: GeoPoint) {
        waypoints.add(p)
        val m = Marker(map).apply {
            position = p
            title = "${waypoints.size}-nuqta"
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
        }
        wpMarkers.add(m)
        map.overlays.add(m)
        drawLine(waypoints)
        txtRouteInfo.text = "Marshrut: ${waypoints.size} ta nuqta"
    }

    private fun drawLine(points: List<GeoPoint>) {
        line?.let { map.overlays.remove(it) }
        line = Polyline(map).apply {
            setPoints(points)
            outlinePaint.strokeWidth = 8f
            outlinePaint.color = 0xFF1E88E5.toInt()
        }
        map.overlays.add(1, line)
        map.invalidate()
    }

    private fun clearRoute() {
        waypoints.clear()
        wpMarkers.forEach { map.overlays.remove(it) }
        wpMarkers.clear()
        line?.let { map.overlays.remove(it) }
        line = null
        Engine.route = emptyList()
        txtRouteInfo.text = ""
        map.invalidate()
    }

    // ---------- Ishga tushirish ----------

    private fun startFlow() {
        val mode = currentMode()
        val needsMock = mode != Mode.CONTROLLER || swApply.isChecked

        if (needsMock && !MockPermissionHelper.isMockLocationApp(this)) {
            showMockDialog()
            return
        }
        if (!MockPermissionHelper.isIgnoringBatteryOptimizations(this) &&
            !prefs.getBoolean("battAsked", false)
        ) {
            prefs.edit().putBoolean("battAsked", true).apply()
            AlertDialog.Builder(this)
                .setTitle("Batareya cheklovi")
                .setMessage(
                    "Samsung One UI fonda ishlayotgan xizmatni to'xtatib qo'yishi mumkin. " +
                        "RooR'ni batareya cheklovidan chiqaring, so'ng yana \"Start RooR\" ni bosing."
                )
                .setPositiveButton("Ruxsat berish") { _, _ ->
                    try {
                        startActivity(MockPermissionHelper.batteryOptimizationIntent(this))
                    } catch (e: Exception) {
                        toast("Sozlamalar > Ilovalar > RooR > Batareya > Cheklovsiz")
                    }
                }
                .setNegativeButton("Keyinroq") { _, _ -> proceed(mode) }
                .show()
            return
        }
        proceed(mode)
    }

    private fun proceed(mode: Mode) {
        if (mode == Mode.RECEIVER) {
            launchService(mode)
            return
        }
        if (rbRoute.isChecked && waypoints.size >= 2) {
            txtStatus.text = "Yo'l hisoblanmoqda..."
            val pts = waypoints.toList()
            if (swRoad.isChecked) {
                scope.launch {
                    val r = withContext(Dispatchers.IO) { Osrm.route(pts) }
                    if (r == null) {
                        toast("OSRM javob bermadi, to'g'ri chiziq bilan yuriladi")
                        Engine.startRoute(pts)
                        txtRouteInfo.text = infoText(Engine.length(pts), null)
                    } else {
                        Engine.startRoute(r.points)
                        drawLine(r.points)
                        txtRouteInfo.text = infoText(r.distM, r.durS)
                    }
                    launchService(mode)
                }
            } else {
                Engine.startRoute(pts)
                txtRouteInfo.text = infoText(Engine.length(pts), null)
                launchService(mode)
            }
            return
        }
        if (Engine.fix == null) {
            toast("Avval xaritadan joy tanlang")
            return
        }
        launchService(mode)
    }

    private fun showMockDialog() {
        AlertDialog.Builder(this)
            .setTitle("Mock location yoqilmagan")
            .setMessage(
                "RooR'ni \"Mock location app\" (Soxta joylashuv ilovasi) qilib tanlash kerak:\n\n" +
                    "1. Dasturchi parametrlariga kiring.\n" +
                    "2. \"Soxta joylashuv ilovasini tanlash\" ni bosing.\n" +
                    "3. RooR ni tanlang va shu yerga qaytib, yana Start bosing.\n\n" +
                    "Dasturchi parametrlari ko'rinmasa: Sozlamalar > Telefon haqida > Dastur ma'lumotlari > " +
                    "\"Build raqami\"ni 7 marta bosing."
            )
            .setPositiveButton("Dasturchi sozlamalari") { _, _ -> openDeveloperSettings() }
            .setNegativeButton("Bekor", null)
            .show()
    }

    private fun openDeveloperSettings() {
        try {
            startActivity(MockPermissionHelper.developerSettingsIntent())
        } catch (e: Exception) {
            toast("Sozlamalar > Telefon haqida > Build raqamini 7 marta bosing")
        }
    }

    private fun infoText(distM: Double, durS: Double?): String {
        val km = String.format(Locale.US, "%.2f", distM / 1000.0)
        return if (durS != null) "Masofa: $km km, OSRM bo'yicha ~${(durS / 60).toInt()} daqiqa"
        else "Masofa: $km km (to'g'ri chiziq)"
    }

    private fun launchService(mode: Mode) {
        saveSettings()
        val i = Intent(this, MockLocationService::class.java)
            .setAction(MockLocationService.ACTION_START)
            .putExtra("mode", mode.name)
            .putExtra("url", etUrl.text.toString())
            .putExtra("room", etRoom.text.toString())
            .putExtra("device", etDevice.text.toString())
            .putExtra("target", etTarget.text.toString())
            .putExtra("applyLocal", swApply.isChecked)
        ContextCompat.startForegroundService(this, i)
    }

    // ---------- Ekranni yangilash ----------

    private fun refresh() {
        val f = Engine.fix
        txtCoords.text = if (f == null) "Tanlangan joy: yo'q" else String.format(
            Locale.US, "Tanlangan joy: %.6f, %.6f", f.lat, f.lon
        )
        if (f != null) {
            marker.position = GeoPoint(f.lat, f.lon)
            marker.isEnabled = true
        }

        val t = Engine.telemetry
        txtTelemetry.text = if (Engine.running && t != null) String.format(
            Locale.US,
            "Yuborilmoqda: %.6f, %.6f\nAniqlik %.1f m | Balandlik %.1f m | Tezlik %.2f m/s | Yo'nalish %.0f°",
            t.lat, t.lon, t.accuracy, t.altitude, t.speed, t.bearing
        ) else "Telemetriya: —"

        if (Engine.running) {
            txtState.text = "● ACTIVE"
            txtState.setTextColor(0xFF2E7D32.toInt())
        } else {
            txtState.text = "● STOPPED"
            txtState.setTextColor(0xFFC62828.toInt())
        }

        btnStart.text = if (Engine.running) "Stop RooR" else "Start RooR"
        val idle = !Engine.running
        for (i in 0 until rgMode.childCount) rgMode.getChildAt(i).isEnabled = idle
        if (Engine.lastStatus.isNotEmpty()) txtStatus.text = Engine.lastStatus
        map.invalidate()
    }

    override fun onResume() {
        super.onResume()
        map.onResume()
        Engine.onTick = { refresh() }
        Engine.onStatus = { txtStatus.text = it }
        refresh()
    }

    override fun onPause() {
        Engine.onTick = null
        Engine.onStatus = null
        map.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        scope.cancel()
        map.onDetach()
        super.onDestroy()
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()
}
