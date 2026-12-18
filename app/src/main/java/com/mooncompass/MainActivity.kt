package com.mooncompass

import android.Manifest
import android.annotation.SuppressLint
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.Executors
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity(), SensorEventListener {

    private lateinit var compass: CompassView
    private lateinit var timeLabel: TextView
    private lateinit var moonLine: TextView
    private lateinit var azLine: TextView
    private lateinit var riseLine: TextView
    private lateinit var setLine: TextView
    private lateinit var transitLine: TextView
    private lateinit var phaseLine: TextView
    private lateinit var locLine: TextView
    private lateinit var nowBtn: TextView
    private lateinit var dateBtn: TextView
    private lateinit var locBtn: TextView
    private lateinit var gpsBtn: TextView

    private val tz: TimeZone get() = TimeZone.getDefault()
    private val prefs by lazy { getSharedPreferences("moon", Context.MODE_PRIVATE) }

    // location state
    private var lat: Double = 23.8103
    private var lon: Double = 90.4125
    private var locSource: String = "default (Dhaka)"

    // time state
    private var liveTime: Boolean = true
    private var simMillis: Long = System.currentTimeMillis()

    // sensors
    private lateinit var sensorManager: SensorManager
    private var rotVector: Sensor? = null
    private var accel: Sensor? = null
    private var mag: Sensor? = null
    private var useRotVector = false
    private var hasMag = false
    private var heading = 0.0
    private var manualHeading = 0.0
    private var smoothGravity = FloatArray(3)
    private var smoothMag = FloatArray(3)
    private var hasGravity = false
    private var hasMagData = false
    private var declinationDeg = 0.0

    // workers
    private val calcExec = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var lastSnapshot: SkySnapshot? = null
    private var calcScheduled = false

    private val ticker = object : Runnable {
        override fun run() {
            if (liveTime) {
                simMillis = System.currentTimeMillis()
                scheduleCalc()
                updateTimeLabel()
            }
            main.postDelayed(this, 1000L)
        }
    }

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            lat = location.latitude
            lon = location.longitude
            val acc = if (location.hasAccuracy()) "±${location.accuracy.roundToInt()} m" else ""
            locSource = "GPS $acc".trim()
            prefs.edit().putString("lat", lat.toString()).putString("lon", lon.toString()).apply()
            scheduleCalc()
        }
        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        rotVector = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        accel = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        mag = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
        useRotVector = rotVector != null
        hasMag = mag != null

        lat = prefs.getString("lat", lat.toString())!!.toDoubleOrNull() ?: lat
        lon = prefs.getString("lon", lon.toString())!!.toDoubleOrNull() ?: lon
        if (prefs.contains("lat")) locSource = "saved location"

        buildUi()
        updateDeclination()
        compass.hasHeading = useRotVector || (accel != null && hasMag)
        if (!compass.hasHeading) compass.onManualTurn = { d ->
            manualHeading = (manualHeading + d + 360.0) % 360.0
            compass.headingDeg = manualHeading
        }
        maybeAskLocation()
        scheduleCalc()
    }

    override fun onResume() {
        super.onResume()
        if (useRotVector) {
            sensorManager.registerListener(this, rotVector, SensorManager.SENSOR_DELAY_UI)
        } else if (accel != null && mag != null) {
            sensorManager.registerListener(this, accel, SensorManager.SENSOR_DELAY_UI)
            sensorManager.registerListener(this, mag, SensorManager.SENSOR_DELAY_UI)
        }
        main.post(ticker)
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        ) startLocation()
    }

    override fun onPause() {
        super.onPause()
        sensorManager.unregisterListener(this)
        main.removeCallbacks(ticker)
        stopLocation()
    }

    override fun onDestroy() {
        super.onDestroy()
        calcExec.shutdownNow()
    }

    // ---------------------------------------------------------------- UI

    private fun dp(v: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics
    ).toInt()

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#070B18"))
        }
        val basePadTop = dp(10)
        val basePadBottom = dp(8)
        root.setPadding(dp(16), basePadTop, dp(16), basePadBottom)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(dp(16), basePadTop + bars.top, dp(16), basePadBottom + bars.bottom)
            insets
        }

        // ---------- header ----------
        val header = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val title = TextView(this).apply {
            text = "MOON COMPASS"
            setTextColor(Color.parseColor("#EEF2FF"))
            textSize = 20f
            letterSpacing = 0.22f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        }
        header.addView(title)
        timeLabel = TextView(this).apply {
            setTextColor(Color.parseColor("#7FB2FF"))
            textSize = 13f
            setPadding(0, dp(2), 0, 0)
        }
        header.addView(timeLabel)
        root.addView(header)

        // ---------- compass ----------
        compass = CompassView(this)
        root.addView(compass, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        // ---------- readout ----------
        azLine = TextView(this).apply {
            setTextColor(Color.parseColor("#EEF2FF"))
            textSize = 17f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, dp(4), 0, 0)
        }
        root.addView(azLine)
        moonLine = TextView(this).apply {
            setTextColor(Color.parseColor("#FFF4D6"))
            textSize = 13f
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, dp(2), 0, dp(8))
        }
        root.addView(moonLine)

        // ---------- info card (2 rows of 3 cells) ----------
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(18).toFloat()
                setColor(Color.parseColor("#101830"))
                setStroke(dp(1), Color.parseColor("#1E2C55"))
            }
            setPadding(dp(10), dp(10), dp(10), dp(10))
        }
        fun cell(label: String): Pair<LinearLayout, TextView> {
            val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            val l = TextView(this).apply {
                text = label
                setTextColor(Color.parseColor("#8A97B8"))
                textSize = 9.5f
                letterSpacing = 0.12f
            }
            val v = TextView(this).apply {
                setTextColor(Color.parseColor("#EEF2FF"))
                textSize = 14f
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            }
            box.addView(l); box.addView(v)
            return Pair(box, v)
        }
        val row1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val (b1, v1) = cell("RISE"); riseLine = v1
        val (b2, v2) = cell("TRANSIT"); transitLine = v2
        val (b3, v3) = cell("SET"); setLine = v3
        row1.addView(b1, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row1.addView(b2, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row1.addView(b3, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        card.addView(row1)
        val row2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(8), 0, 0)
        }
        val (b4, v4) = cell("NEXT NEW MOON"); phaseLine = v4
        val (b5, v5) = cell("NEXT FULL MOON")
        row2.addView(b4, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row2.addView(b5, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        card.addView(row2)
        root.addView(card)
        fullMoonLine = v5

        locLine = TextView(this).apply {
            setTextColor(Color.parseColor("#8A97B8"))
            textSize = 10.5f
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, dp(6), 0, dp(6))
        }
        root.addView(locLine)

        // ---------- buttons ----------
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun button(label: String, primary: Boolean = false): TextView = TextView(this).apply {
            text = label
            textSize = 12f
            letterSpacing = 0.08f
            gravity = Gravity.CENTER
            setPadding(dp(4), dp(10), dp(4), dp(10))
            setTextColor(Color.parseColor(if (primary) "#070B18" else "#EEF2FF"))
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(12).toFloat()
                setColor(Color.parseColor(if (primary) "#7FB2FF" else "#16224A"))
                setStroke(dp(1), Color.parseColor(if (primary) "#7FB2FF" else "#2A3A66"))
            }
            isClickable = true
            isFocusable = true
        }
        nowBtn = button("NOW", true)
        dateBtn = button("DATE & TIME")
        locBtn = button("PLACE")
        gpsBtn = button("GPS")
        val lp = { left: Int, right: Int -> LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(left, 0, right, 0) } }
        bar.addView(nowBtn, lp(0, dp(4)))
        bar.addView(dateBtn, lp(dp(4), dp(4)))
        bar.addView(locBtn, lp(dp(4), dp(4)))
        bar.addView(gpsBtn, lp(dp(4), 0))
        root.addView(bar)

        setContentView(root)

        nowBtn.setOnClickListener {
            liveTime = true
            simMillis = System.currentTimeMillis()
            updateNowButton()
            scheduleCalc()
        }
        dateBtn.setOnClickListener { pickDateTime() }
        locBtn.setOnClickListener { pickLocation() }
        gpsBtn.setOnClickListener {
            if (hasLocationPermission()) startLocation()
            else requestLocation()
        }
        compass.onManualTurn = { d ->
            manualHeading = (manualHeading + d + 360.0) % 360.0
            compass.headingDeg = manualHeading
        }
    }

    private lateinit var fullMoonLine: TextView

    private fun updateNowButton() {
        nowBtn.setTextColor(Color.parseColor(if (liveTime) "#070B18" else "#EEF2FF"))
        (nowBtn.background as GradientDrawable).setColor(Color.parseColor(if (liveTime) "#7FB2FF" else "#16224A"))
        nowBtn.text = if (liveTime) "LIVE" else "GO LIVE"
    }

    private fun updateTimeLabel() {
        val cal = Calendar.getInstance(tz).apply { timeInMillis = simMillis }
        val day = SkyMath.dateFmt(simMillis, tz)
        val time = SkyMath.timeFmt(simMillis, tz)
        val zone = cal.timeZone.getDisplayName(cal.timeZone.inDaylightTime(cal.time), TimeZone.SHORT)
        timeLabel.text = if (liveTime) "$day · $time · live" else "$day · $time · $zone · simulated"
        updateNowButton()
    }

    // ---------------------------------------------------------------- time picker

    private fun pickDateTime() {
        val cal = Calendar.getInstance(tz).apply { timeInMillis = simMillis }
        val dpd = DatePickerDialog(this, { _, y, m, d ->
            val cal2 = Calendar.getInstance(tz).apply {
                timeInMillis = simMillis
                set(Calendar.YEAR, y); set(Calendar.MONTH, m); set(Calendar.DAY_OF_MONTH, d)
            }
            val tpd = TimePickerDialog(this, { _, h, min ->
                cal2.set(Calendar.HOUR_OF_DAY, h); cal2.set(Calendar.MINUTE, min); cal2.set(Calendar.SECOND, 0)
                simMillis = cal2.timeInMillis
                liveTime = false
                scheduleCalc()
            }, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), true)
            tpd.show()
        }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH))
        dpd.show()
    }

    // ---------------------------------------------------------------- location

    private fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun requestLocation() {
        ActivityCompat.requestPermissions(
            this,
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
            REQ_LOC
        )
    }

    private fun maybeAskLocation() {
        if (!hasLocationPermission()) requestLocation()
    }

    @SuppressLint("MissingPermission")
    private fun startLocation() {
        if (!hasLocationPermission()) return
        val lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        var best: Location? = null
        for (p in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
            try {
                val l = lm.getLastKnownLocation(p)
                if (l != null && (best == null || l.time > best.time)) best = l
            } catch (_: SecurityException) {
            } catch (_: IllegalArgumentException) {
            }
        }
        if (best != null && best.time > 0) {
            lat = best.latitude; lon = best.longitude
            val acc = if (best.hasAccuracy()) "±${best.accuracy.roundToInt()} m" else ""
            locSource = "GPS $acc".trim()
            prefs.edit().putString("lat", lat.toString()).putString("lon", lon.toString()).apply()
            scheduleCalc()
        }
        for (p in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
            try {
                lm.requestLocationUpdates(p, 2000L, 5f, locationListener, Looper.getMainLooper())
            } catch (_: Exception) {
            }
        }
    }

    private fun stopLocation() {
        val lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        try { lm.removeUpdates(locationListener) } catch (_: Exception) {}
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_LOC) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startLocation()
            } else {
                Toast.makeText(this, "No location permission: using your chosen place", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun pickLocation() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(8), dp(22), 0)
        }
        fun field(hint: String, value: String): EditText = EditText(this).apply {
            this.hint = hint
            setText(value)
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#8A97B8"))
        }
        val etLat = field("Latitude (e.g. 23.8103)", "%.4f".format(Locale.US, lat))
        val etLon = field("Longitude (e.g. 90.4125)", "%.4f".format(Locale.US, lon))
        box.addView(etLat); box.addView(etLon)
        AlertDialog.Builder(this)
            .setTitle("Place")
            .setMessage("Latitude, decimal degrees (north +, south −). Longitude, east +, west −.")
            .setView(box)
            .setPositiveButton("Apply") { _, _ ->
                val nLat = etLat.text.toString().trim().toDoubleOrNull()
                val nLon = etLon.text.toString().trim().toDoubleOrNull()
                if (nLat == null || nLon == null || nLat !in -90.0..90.0 || nLon !in -180.0..180.0) {
                    Toast.makeText(this, "Invalid coordinates", Toast.LENGTH_SHORT).show()
                } else {
                    lat = nLat; lon = nLon
                    locSource = "manual"
                    prefs.edit().putString("lat", lat.toString()).putString("lon", lon.toString()).apply()
                    scheduleCalc()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // ---------------------------------------------------------------- sensors

    private fun updateDeclination() {
        declinationDeg = try {
            val year = GeomagDeclination.decimalYear(System.currentTimeMillis())
            GeomagDeclination.declination(lat, lon, 0.0, year)
        } catch (t: Throwable) {
            0.0
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
            val rot = FloatArray(9)
            SensorManager.getRotationMatrixFromVector(rot, event.values)
            val az = Heading.fromRotationMatrix(rot)
            if (!az.isNaN()) {
                applyHeading((az + declinationDeg + 360.0) % 360.0)
            }
        } else if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
            for (i in 0 until 3) smoothGravity[i] = smoothGravity[i] * 0.85f + event.values[i] * 0.15f
            hasGravity = true
            updateFromAccelMag()
        } else if (event.sensor.type == Sensor.TYPE_MAGNETIC_FIELD) {
            for (i in 0 until 3) smoothMag[i] = smoothMag[i] * 0.85f + event.values[i] * 0.15f
            hasMagData = true
            updateFromAccelMag()
        }
    }

    private fun updateFromAccelMag() {
        if (!hasGravity || !hasMagData) return
        val r = FloatArray(9)
        if (!SensorManager.getRotationMatrix(r, null, smoothGravity, smoothMag)) return
        val az = Heading.fromRotationMatrix(r)
        if (!az.isNaN()) {
            applyHeading((az + declinationDeg + 360.0) % 360.0)
        }
    }

    private fun applyHeading(az: Double) {
        // exponential smoothing to keep the dial calm
        var diff = az - heading
        if (diff > 180) diff -= 360.0
        if (diff < -180) diff += 360.0
        heading = (heading + diff * 0.25 + 360.0) % 360.0
        compass.headingDeg = heading
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        if (sensor?.type == Sensor.TYPE_MAGNETIC_FIELD && accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE) {
            // keep going; the WMM declination is still applied
        }
    }

    // ---------------------------------------------------------------- computation

    private fun scheduleCalc() {
        if (calcScheduled) return
        calcScheduled = true
        val ms = simMillis
        val obs = Observer(lat, lon, 0.0)
        updateDeclination()
        calcExec.execute {
            val snap = try { SkyMath.snapshot(ms, obs) } catch (t: Throwable) { null }
            main.post {
                calcScheduled = false
                if (snap != null) {
                    lastSnapshot = snap
                    compass.setSnapshot(snap)
                    render(snap, ms)
                }
            }
        }
    }

    private fun render(s: SkySnapshot, ms: Long) {
        updateTimeLabel()
        val azStr = String.format(Locale.US, "%.0f°", s.moonAz)
        val altStr = when {
            s.moonAlt >= 0 -> String.format(Locale.US, "%.0f° up", s.moonAlt)
            else -> String.format(Locale.US, "%.0f° below horizon", -s.moonAlt)
        }
        val dir = SkyMath.compassPoint(s.moonAz)
        azLine.text = "Moon: $azStr $dir  ·  $altStr"
        moonLine.text = String.format(
            Locale.US, "%s · %.0f%% lit · %s km away",
            s.phaseName, s.illumFraction * 100.0, String.format(Locale.US, "%,d", s.moonDistanceKm.roundToInt())
        )

        fun evt(ut: Double?): Pair<String, String> {
            if (ut == null) return Pair("—", "")
            val t = Astro.millisFromUt(ut)
            val whenDay = SkyMath.dayLabel(t, ms, tz)
            val day = if (SkyMath.sameLocalDay(t, ms, tz)) "today" else whenDay
            val txt = SkyMath.timeFmt(t, tz)
            return Pair(txt, day)
        }
        val (rTxt, _) = evt(s.nextRiseUt)
        val rAz = s.riseAz?.let { "  " + String.format(Locale.US, "%.0f°", it) } ?: ""
        riseLine.text = rTxt + rAz
        val (tTxt, _) = evt(s.nextTransitUt)
        transitLine.text = tTxt
        val (sTxt, _) = evt(s.nextSetUt)
        val sAz = s.setAz?.let { "  " + String.format(Locale.US, "%.0f°", it) } ?: ""
        setLine.text = sTxt + sAz

        phaseLine.text = s.nextNewMoonUt?.let { u ->
            val t = Astro.millisFromUt(u)
            SkyMath.timeFmt(t, tz) + "  " + SkyMath.dateFmt(t, tz)
        } ?: "—"
        fullMoonLine.text = s.nextFullMoonUt?.let { u ->
            val t = Astro.millisFromUt(u)
            SkyMath.timeFmt(t, tz) + "  " + SkyMath.dateFmt(t, tz)
        } ?: "—"

        val mag = String.format(Locale.US, "%+.1f°", declinationDeg)
        locLine.text = String.format(
            Locale.US, "%.4f°, %.4f°  ·  %s  ·  magnetic declination %s", lat, lon, locSource, mag
        )
    }

    companion object {
        private const val REQ_LOC = 101
    }
}
