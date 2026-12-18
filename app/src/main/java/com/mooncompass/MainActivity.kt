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
    private lateinit var creditLine: TextView
    private lateinit var langBtn: TextView
    private lateinit var placeLabel: TextView
    private lateinit var weatherLine: TextView
    private lateinit var moonLine: TextView
    private lateinit var azLine: TextView
    private lateinit var riseLine: TextView
    private lateinit var setLine: TextView
    private lateinit var transitLine: TextView
    private lateinit var phaseLine: TextView
    private lateinit var fullMoonLine: TextView
    private lateinit var qiblaLine: TextView
    private lateinit var hijriLine: TextView
    private lateinit var signLine: TextView
    private lateinit var accLine: TextView
    private lateinit var factLine: TextView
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
    private var placeName: String = ""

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
    private var rawAz: Double = Double.NaN      // magnetic azimuth of the "forward" direction
    private var heading = 0.0                    // true azimuth after declination + user offset
    private var manualHeading = 0.0
    private var userOffset = 0.0                 // calibration offset, degrees
    private var magAccuracy = SensorManager.SENSOR_STATUS_NO_CONTACT
    private var smoothGravity = FloatArray(3)
    private var smoothMag = FloatArray(3)
    private var hasGravity = false
    private var hasMagData = false
    private var declinationDeg = 0.0

    // weather + place
    private var weather: WeatherInfo? = null
    private var lastWeatherAt = 0L
    private var lastPlaceAt = 0L
    private var placeForLat = Double.NaN
    private var placeForLon = Double.NaN

    // workers
    private val calcExec = Executors.newSingleThreadExecutor()
    private val netExec = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var lastSnapshot: SkySnapshot? = null
    private var calcScheduled = false
    private var netBusy = false
    private var factIndex = 0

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

    private val factTicker = object : Runnable {
        override fun run() {
            factIndex++
            val s = lastSnapshot
            if (s != null) factLine.text = fact(s, factIndex)
            main.postDelayed(this, 6000L)
        }
    }

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            lat = location.latitude
            lon = location.longitude
            val acc = if (location.hasAccuracy()) "±${location.accuracy.roundToInt()} m" else ""
            locSource = "GPS $acc".trim()
            prefs.edit().putString("lat", lat.toString()).putString("lon", lon.toString()).apply()
            onPlaceChanged()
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
        userOffset = prefs.getFloat("headingOffset", 0f).toDouble()
        placeName = prefs.getString("placeName", "") ?: ""
        placeForLat = prefs.getString("placeLat", "")?.toDoubleOrNull() ?: Double.NaN
        placeForLon = prefs.getString("placeLon", "")?.toDoubleOrNull() ?: Double.NaN
        weather = Weather.fromJson(prefs.getString("weatherJson", null))
        lastWeatherAt = prefs.getLong("weatherAt", 0L)

        buildUi()
        updateDeclination()
        compass.hasHeading = useRotVector || (accel != null && hasMag)
        if (!compass.hasHeading) compass.onManualTurn = { d ->
            manualHeading = (manualHeading + d + 360.0) % 360.0
            compass.headingDeg = manualHeading
        }
        compass.setQibla(SkyMath.qibla(lat, lon))
        maybeAskLocation()
        scheduleCalc()
        refreshWeatherIfNeeded()
        refreshPlaceIfNeeded(force = true)
    }

    override fun onResume() {
        super.onResume()
        registerSensors()
        main.post(ticker)
        main.postDelayed(factTicker, 6000L)
        if (hasLocationPermission()) startLocation()
        refreshWeatherIfNeeded()
    }

    private fun registerSensors() {
        sensorManager.unregisterListener(this)
        if (useRotVector) {
            sensorManager.registerListener(this, rotVector, SensorManager.SENSOR_DELAY_GAME)
        } else if (accel != null && mag != null) {
            sensorManager.registerListener(this, accel, SensorManager.SENSOR_DELAY_GAME)
            sensorManager.registerListener(this, mag, SensorManager.SENSOR_DELAY_GAME)
        }
    }

    override fun onPause() {
        super.onPause()
        sensorManager.unregisterListener(this)
        main.removeCallbacks(ticker)
        main.removeCallbacks(factTicker)
        stopLocation()
    }

    override fun onDestroy() {
        super.onDestroy()
        calcExec.shutdownNow()
        netExec.shutdownNow()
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
        val basePadTop = dp(8)
        val basePadBottom = dp(8)
        root.setPadding(dp(16), basePadTop, dp(16), basePadBottom)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(dp(16), basePadTop + bars.top, dp(16), basePadBottom + bars.bottom)
            insets
        }

        // ---------- header ----------
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val header = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val title = TextView(this).apply {
            text = L.t(this@MainActivity, "MOON COMPASS")
            setTextColor(Color.parseColor("#EEF2FF"))
            textSize = 19f
            letterSpacing = 0.22f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        }
        header.addView(title)
        timeLabel = TextView(this).apply {
            setTextColor(Color.parseColor("#7FB2FF"))
            textSize = 12.5f
            setPadding(0, dp(1), 0, 0)
        }
        header.addView(timeLabel)
        creditLine = TextView(this).apply {
            text = L.t(this@MainActivity, "Developed by Khokon")
            setTextColor(Color.parseColor("#9AA8C8"))
            textSize = 10.5f
            setPadding(0, dp(1), 0, 0)
        }
        header.addView(creditLine)
        headerRow.addView(header, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        langBtn = TextView(this).apply {
            text = if (L.lang(this@MainActivity) == L.EN) "বাংলা" else "English"
            textSize = 11.5f
            setTextColor(Color.parseColor("#7FB2FF"))
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setPadding(dp(8), dp(4), 0, dp(4))
            isClickable = true
            setOnClickListener { toggleLanguage() }
        }
        headerRow.addView(langBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        placeLabel = TextView(this).apply {
            setTextColor(Color.parseColor("#EEF2FF"))
            textSize = 12.5f
            gravity = Gravity.RIGHT
            maxLines = 2
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setOnClickListener { pickLocation() }
        }
        headerRow.addView(placeLabel, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(headerRow)

        // ---------- compass ----------
        compass = CompassView(this)
        compass.tr = { s -> L.t(this, s) }
        root.addView(compass, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        // ---------- readout ----------
        azLine = TextView(this).apply {
            setTextColor(Color.parseColor("#EEF2FF"))
            textSize = 16f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, dp(2), 0, 0)
        }
        root.addView(azLine)
        moonLine = TextView(this).apply {
            setTextColor(Color.parseColor("#FFF4D6"))
            textSize = 12.5f
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, dp(1), 0, dp(3))
        }
        root.addView(moonLine)

        weatherLine = TextView(this).apply {
            setTextColor(Color.parseColor("#9FE0C0"))
            textSize = 12f
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, 0, 0, dp(5))
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        root.addView(weatherLine)

        // ---------- info card ----------
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(18).toFloat()
                setColor(Color.parseColor("#101830"))
                setStroke(dp(1), Color.parseColor("#1E2C55"))
            }
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }
        fun cell(label: String): Pair<LinearLayout, TextView> {
            val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            val l = TextView(this).apply {
                text = label
                setTextColor(Color.parseColor("#8A97B8"))
                textSize = 9f
                letterSpacing = 0.12f
            }
            val v = TextView(this).apply {
                setTextColor(Color.parseColor("#EEF2FF"))
                textSize = 13f
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                maxLines = 1
            }
            box.addView(l); box.addView(v)
            return Pair(box, v)
        }
        fun row(): LinearLayout = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun add3(r: LinearLayout, a: Pair<LinearLayout, TextView>, b: Pair<LinearLayout, TextView>, c: Pair<LinearLayout, TextView>) {
            r.addView(a.first, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            r.addView(b.first, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            r.addView(c.first, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        val row1 = row()
        val cRise = cell(L.t(this, "RISE")); riseLine = cRise.second
        val cTransit = cell(L.t(this, "TRANSIT")); transitLine = cTransit.second
        val cSet = cell(L.t(this, "SET")); setLine = cSet.second
        add3(row1, cRise, cTransit, cSet)
        card.addView(row1)

        val row2 = row().apply { setPadding(0, dp(5), 0, 0) }
        val cNew = cell(L.t(this, "NEXT NEW MOON")); phaseLine = cNew.second
        val cFull = cell(L.t(this, "NEXT FULL MOON")); fullMoonLine = cFull.second
        val cSign = cell(L.t(this, "MOON IN")); signLine = cSign.second
        add3(row2, cNew, cFull, cSign)
        card.addView(row2)

        val row3 = row().apply { setPadding(0, dp(5), 0, 0) }
        val cQibla = cell(L.t(this, "QIBLA · KAABA")); qiblaLine = cQibla.second
        val cHijri = cell(L.t(this, "HIJRI · UMM AL-QURA")); hijriLine = cHijri.second
        val cAcc = cell(L.t(this, "COMPASS ACCURACY")); accLine = cAcc.second
        add3(row3, cQibla, cHijri, cAcc)
        card.addView(row3)
        root.addView(card)
        accLine.setTextColor(Color.parseColor("#7FB2FF"))
        accLine.setOnClickListener { showCalibrationDialog() }
        qiblaLine.setTextColor(Color.parseColor("#4CE08C"))

        factLine = TextView(this).apply {
            setTextColor(Color.parseColor("#A8B4D0"))
            textSize = 11f
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, dp(5), 0, dp(1))
            maxLines = 2
        }
        root.addView(factLine)

        locLine = TextView(this).apply {
            setTextColor(Color.parseColor("#8A97B8"))
            textSize = 10f
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, dp(2), 0, dp(6))
        }
        root.addView(locLine)

        // ---------- buttons ----------
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun button(label: String, primary: Boolean = false): TextView = TextView(this).apply {
            text = label
            textSize = 11.5f
            letterSpacing = 0.06f
            gravity = Gravity.CENTER
            setPadding(dp(3), dp(10), dp(3), dp(10))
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
        nowBtn = button("LIVE", true)
        dateBtn = button(L.t(this, "DATE"))
        locBtn = button(L.t(this, "PLACE"))
        gpsBtn = button(L.t(this, "GPS"))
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

    private fun updateNowButton() {
        nowBtn.setTextColor(Color.parseColor(if (liveTime) "#070B18" else "#EEF2FF"))
        (nowBtn.background as GradientDrawable).setColor(Color.parseColor(if (liveTime) "#7FB2FF" else "#16224A"))
        nowBtn.text = L.t(this, if (liveTime) "LIVE" else "GO LIVE")
    }

    /** Switches between English and বাংলা; rebuilding the screen applies it everywhere. */
    private fun toggleLanguage() {
        val next = if (L.lang(this) == L.EN) L.BN else L.EN
        L.setLang(this, next)
        recreate()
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
            onPlaceChanged()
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
                    onPlaceChanged()
                }
            }
            .setNegativeButton("Cancel", null)
            .setNeutralButton("Search name…") { _, _ -> searchPlace() }
            .show()
    }

    private fun searchPlace() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(8), dp(22), 0)
        }
        val et = EditText(this).apply {
            hint = "City, e.g. Dhaka or London"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#8A97B8"))
        }
        box.addView(et)
        AlertDialog.Builder(this)
            .setTitle("Find a place")
            .setView(box)
            .setPositiveButton("Search") { _, _ ->
                val q = et.text.toString().trim()
                if (q.length < 2) return@setPositiveButton
                Toast.makeText(this, "Searching…", Toast.LENGTH_SHORT).show()
                netExec.execute {
                    val results = Geocode.search(q)
                    main.post {
                        if (results.isEmpty()) {
                            Toast.makeText(this, "No place found (offline?)", Toast.LENGTH_SHORT).show()
                        } else choosePlace(results)
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun choosePlace(results: List<String>) {
        val labels = results.map { it.split("|")[0] }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Choose place")
            .setItems(labels) { _, which ->
                val parts = results[which].split("|")
                val la = parts.getOrNull(1)?.toDoubleOrNull() ?: return@setItems
                val lo = parts.getOrNull(2)?.toDoubleOrNull() ?: return@setItems
                lat = la; lon = lo
                locSource = "chosen place"
                prefs.edit().putString("lat", lat.toString()).putString("lon", lon.toString()).apply()
                placeName = parts[0]
                placeForLat = lat; placeForLon = lon
                prefs.edit().putString("placeName", placeName)
                    .putString("placeLat", lat.toString()).putString("placeLon", lon.toString()).apply()
                onPlaceChanged()
            }
            .show()
    }

    /** Called whenever lat/lon changes: refresh declination, Qibla, snapshots, place name, weather. */
    private fun onPlaceChanged() {
        updateDeclination()
        compass.setQibla(SkyMath.qibla(lat, lon))
        scheduleCalc()
        refreshPlaceIfNeeded()
        lastWeatherAt = 0L
        refreshWeatherIfNeeded()
    }

    // ---------------------------------------------------------------- weather + place

    private fun refreshWeatherIfNeeded() {
        val now = System.currentTimeMillis()
        val fresh = now - lastWeatherAt < 10 * 60 * 1000L
        val w = weather
        val sameSpot = w != null && prefs.getString("weatherLat", "")?.toDoubleOrNull()?.let { kotlin.math.abs(it - lat) < 0.05 } == true &&
            prefs.getString("weatherLon", "")?.toDoubleOrNull()?.let { kotlin.math.abs(it - lon) < 0.05 } == true
        if (fresh && sameSpot) { renderWeather(); return }
        if (netBusy) return
        netBusy = true
        val la = lat; val lo = lon
        netExec.execute {
            val info = Weather.fetch(la, lo)
            main.post {
                netBusy = false
                if (info != null) {
                    weather = info
                    lastWeatherAt = System.currentTimeMillis()
                    prefs.edit()
                        .putString("weatherJson", Weather.toJson(info))
                        .putString("weatherLat", la.toString())
                        .putString("weatherLon", lo.toString())
                        .putLong("weatherAt", lastWeatherAt)
                        .apply()
                }
                renderWeather()
            }
        }
    }

    private fun refreshPlaceIfNeeded(force: Boolean = false) {
        val now = System.currentTimeMillis()
        val same = !placeForLat.isNaN() && kotlin.math.abs(placeForLat - lat) < 0.01 && kotlin.math.abs(placeForLon - lon) < 0.01
        if (!force && same && placeName.isNotEmpty()) { renderPlace(); return }
        if (same && placeName.isNotEmpty()) { renderPlace(); return }
        if (now - lastPlaceAt < 3000L) return
        lastPlaceAt = now
        val la = lat; val lo = lon
        netExec.execute {
            val name = Geocode.reverse(la, lo)
            main.post {
                if (name != null) {
                    placeName = name
                    placeForLat = la; placeForLon = lo
                    prefs.edit().putString("placeName", name)
                        .putString("placeLat", la.toString()).putString("placeLon", lo.toString()).apply()
                }
                renderPlace()
            }
        }
    }

    private fun renderPlace() {
        placeLabel.text = if (placeName.isNotEmpty()) placeName else L.t(this, "Locating…")
    }

    private fun renderWeather() {
        val w = weather ?: run {
            weatherLine.text = L.t(this, "Weather: tap GPS or check connection")
            weatherLine.setTextColor(Color.parseColor("#8A97B8"))
            return
        }
        val icon = when {
            w.code in setOf(95, 96, 99) -> "⛈"
            w.code in setOf(61, 63, 65, 66, 67, 80, 81, 82, 51, 53, 55, 56, 57) -> "🌧"
            w.code in setOf(71, 73, 75, 77, 85, 86) -> "❄"
            w.code == 45 || w.code == 48 -> "🌫"
            w.code == 3 -> "☁"
            w.code == 2 -> "⛅"
            w.code == 1 -> "🌤"
            w.isDay -> "☀"
            else -> "🌙"
        }
        val temp = if (w.tempC.isNaN()) "--" else String.format(Locale.US, "%.0f°C", w.tempC)
        val desc = L.t(this, w.description)
        val clouds = L.t(this, "clouds")
        val hazy = if (w.hazy) " · " + L.t(this, "hazy") else ""
        weatherLine.text = "$icon $temp · $desc · $clouds ${w.cloudPct}%$hazy\n${L.t(this, w.viewingNote())}"
        weatherLine.setTextColor(
            when {
                w.moonBlocked -> Color.parseColor("#FF9C7A")
                w.hazy -> Color.parseColor("#FFC266")
                else -> Color.parseColor("#9FE0C0")
            }
        )
        compass.setWeather(w)
    }

    // ---------------------------------------------------------------- calibration

    private fun showCalibrationDialog() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(14), dp(22), dp(4))
        }
        val msg = TextView(this).apply {
            text = "If N/E/S/W looks rotated, recalibrate.\n\n" +
                "• Wave the phone in a figure-8 a few times to refresh the magnetometer, away from metal and magnets.\n" +
                "• Or hold the phone level, point its top edge at the Moon (or the Sun), and pick Align — the dial locks to that known true direction.\n\n" +
                "Manual offset: ${String.format(Locale.US, "%+.1f°", userOffset)} · declination here: ${String.format(Locale.US, "%+.1f°", declinationDeg)}"
            setTextColor(Color.parseColor("#D7DEF2"))
            textSize = 12.5f
            setLineSpacing(dp(2).toFloat(), 1f)
        }
        root.addView(msg)

        fun option(label: String, tint: Int, action: () -> Unit): TextView = TextView(this).apply {
            text = label
            textSize = 13.5f
            setTextColor(tint)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setPadding(dp(6), dp(11), dp(6), dp(11))
            isClickable = true
            setOnClickListener { action() }
        }
        var dialog: AlertDialog? = null
        val optFigure8 = option("↻  Recalibrate sensors (figure-8)", Color.parseColor("#7FB2FF")) {
            rawAz = Double.NaN
            hasGravity = false; hasMagData = false
            registerSensors()
            Toast.makeText(this, "Wave the phone in a figure-8 slowly, then hold it flat", Toast.LENGTH_LONG).show()
            dialog?.dismiss()
        }
        val optMoon = option("☾  Align with the Moon (point phone at it)", Color.parseColor("#FFF4D6")) {
            dialog?.dismiss(); alignTo(true)
        }
        val optSun = option("☀  Align with the Sun (point phone at it)", Color.parseColor("#FFC266")) {
            dialog?.dismiss(); alignTo(false)
        }
        val optReset = option("⟲  Clear manual offset (${String.format(Locale.US, "%+.1f°", userOffset)})", Color.parseColor("#A8B4D0")) {
            userOffset = 0.0
            prefs.edit().putFloat("headingOffset", 0f).apply()
            recomputeHeading()
            Toast.makeText(this, "Manual offset cleared", Toast.LENGTH_SHORT).show()
            dialog?.dismiss()
        }
        root.addView(optFigure8)
        root.addView(optMoon)
        root.addView(optSun)
        root.addView(optReset)

        dialog = AlertDialog.Builder(this)
            .setTitle("Compass calibration")
            .setView(root)
            .setNegativeButton("Close", null)
            .show()
    }

    /**
     * Locks the dial to a known true direction: the Moon or the Sun. The user holds the phone
     * pointing its "forward" direction at the object; we compare the raw sensor azimuth with
     * the computed true azimuth and store the difference as a calibration offset.
     */
    private fun alignTo(moon: Boolean) {
        val s = lastSnapshot
        if (s == null || rawAz.isNaN()) {
            Toast.makeText(this, "Sensor reading not ready yet — try again in a second", Toast.LENGTH_SHORT).show()
            return
        }
        val target = if (moon) s.moonAz else s.sunAz
        val what = if (moon) "Moon" else "Sun"
        AlertDialog.Builder(this)
            .setTitle("Align with the $what")
            .setMessage(
                "Hold the phone level and point its top edge straight at the $what now, then tap Align.\n\n" +
                    "$what true azimuth: ${String.format(Locale.US, "%.0f°", target)} ${SkyMath.compassPoint(target)} · " +
                    "raw sensor reading: ${String.format(Locale.US, "%.0f°", rawAz)}"
            )
            .setPositiveButton("Align") { _, _ ->
                val newOffset = Astro.wrap180(target - (rawAz + declinationDeg))
                userOffset = newOffset
                prefs.edit().putFloat("headingOffset", newOffset.toFloat()).apply()
                recomputeHeading()
                Toast.makeText(this, "Aligned to the $what · offset ${String.format(Locale.US, "%+.1f°", newOffset)}", Toast.LENGTH_LONG).show()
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
            // event.values[4] (when present) is the estimated heading accuracy in radians
            val acc = if (event.values.size > 4) event.values[4] else -1f
            if (acc >= 0f) {
                magAccuracy = when {
                    acc < 0.17f -> SensorManager.SENSOR_STATUS_ACCURACY_HIGH
                    acc < 0.35f -> SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM
                    else -> SensorManager.SENSOR_STATUS_ACCURACY_LOW
                }
                renderAccuracy()
            }
            val rot = FloatArray(9)
            SensorManager.getRotationMatrixFromVector(rot, event.values)
            val az = Heading.fromRotationMatrix(rot)
            if (!az.isNaN()) {
                rawAz = az
                recomputeHeading()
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
            rawAz = az
            recomputeHeading()
        }
    }

    private fun recomputeHeading() {
        if (rawAz.isNaN()) return
        val trueAz = (rawAz + declinationDeg + userOffset + 720.0) % 360.0
        applyHeading(trueAz)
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
        if (sensor?.type == Sensor.TYPE_MAGNETIC_FIELD) {
            magAccuracy = accuracy
            renderAccuracy()
        }
    }

    private fun accuracyLabel(): String = when (magAccuracy) {
        SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> "HIGH"
        SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> "MEDIUM"
        SensorManager.SENSOR_STATUS_ACCURACY_LOW -> "LOW"
        else -> "CALIBRATE"
    }

    private fun renderAccuracy() {
        if (!::accLine.isInitialized) return
        accLine.text = L.t(this, accuracyLabel()) + " ›"
        accLine.setTextColor(
            when (magAccuracy) {
                SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> Color.parseColor("#4CE08C")
                SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> Color.parseColor("#7FB2FF")
                else -> Color.parseColor("#FFC266")
            }
        )
    }

    // ---------------------------------------------------------------- computation

    private fun scheduleCalc() {
        if (calcScheduled) return
        calcScheduled = true
        val ms = simMillis
        val obs = Observer(lat, lon, 0.0)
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
        renderWeather()
        renderPlace()
        val azStr = String.format(Locale.US, "%.0f°", s.moonAz)
        val altStr = when {
            s.moonAlt >= 0 -> String.format(Locale.US, "%.0f° ", s.moonAlt) + L.t(this, "up")
            else -> String.format(Locale.US, "%.0f° ", -s.moonAlt) + L.t(this, "below horizon")
        }
        val dir = SkyMath.compassPoint(s.moonAz)
        azLine.text = L.t(this, "Moon:") + " $azStr $dir  ·  $altStr"
        moonLine.text = String.format(
            Locale.US, "%s · %.0f%% %s · %s km",
            L.t(this, s.phaseName), s.illumFraction * 100.0, L.t(this, "lit"), String.format(Locale.US, "%,d", s.moonDistanceKm.roundToInt())
        )

        fun evt(ut: Double?): String {
            if (ut == null) return "—"
            val t = Astro.millisFromUt(ut)
            return SkyMath.timeFmt(t, tz)
        }
        val rAz = s.riseAz?.let { "  " + String.format(Locale.US, "%.0f°", it) } ?: ""
        riseLine.text = evt(s.nextRiseUt) + rAz
        transitLine.text = evt(s.nextTransitUt)
        val sAz = s.setAz?.let { "  " + String.format(Locale.US, "%.0f°", it) } ?: ""
        setLine.text = evt(s.nextSetUt) + sAz

        phaseLine.text = s.nextNewMoonUt?.let { u ->
            val t = Astro.millisFromUt(u)
            SkyMath.timeFmt(t, tz) + "  " + SkyMath.dateFmt(t, tz)
        } ?: "—"
        fullMoonLine.text = s.nextFullMoonUt?.let { u ->
            val t = Astro.millisFromUt(u)
            SkyMath.timeFmt(t, tz) + "  " + SkyMath.dateFmt(t, tz)
        } ?: "—"
        signLine.text = s.moonZodiac

        val q = SkyMath.qibla(lat, lon)
        qiblaLine.text = String.format(Locale.US, "%.0f° %s · %s km", q.bearingDeg, SkyMath.compassPoint(q.bearingDeg), String.format(Locale.US, "%,d", q.distanceKm.roundToInt()))
        hijriLine.text = SkyMath.hijri(ms, tz).ifEmpty { "—" }

        val mag = String.format(Locale.US, "%+.1f°", declinationDeg)
        val declWord = if (L.lang(this) == L.BN) "চৌম্বক বিচ্যুতি" else "magnetic declination"
        locLine.text = String.format(
            Locale.US, "%.4f°, %.4f°  ·  %s  ·  %s %s", lat, lon, locSource, declWord, mag
        )
        factLine.text = fact(s, factIndex)
    }

    /** Rotating "did you know" facts drawn from the live numbers; follows the app language. */
    private fun fact(s: SkySnapshot, idx: Int): String {
        val bn = L.lang(this) == L.BN
        fun tpl(key: String, vararg args: String): String {
            val f = L.t(this, key)
            var out = f
            // L.t returns the KEY itself unchanged in English, so use English templates here
            if (out == key) out = englishFactTpl(key)
            return try { String.format(Locale.US, out, *args) } catch (_: Throwable) { out }
        }
        val facts = mutableListOf<String>()
        val lightSec = s.moonDistanceKm / 299792.458
        facts.add(tpl("FACT_LIGHT", String.format(Locale.US, "%.2f", lightSec), String.format(Locale.US, "%,d", s.moonDistanceKm.roundToInt())))
        s.nextPerigeeUt?.let { u ->
            val t = Astro.millisFromUt(u)
            val days = ((t - simMillis) / 86400000.0).coerceAtLeast(0.0)
            facts.add(tpl("FACT_PERIGEE", SkyMath.dateFmt(t, tz), String.format(Locale.US, "%,d", s.nextPerigeeKm.roundToInt()), String.format(Locale.US, "%.1f", days)))
        }
        s.nextApogeeUt?.let { u ->
            val t = Astro.millisFromUt(u)
            facts.add(tpl("FACT_APOGEE", SkyMath.dateFmt(t, tz), String.format(Locale.US, "%,d", s.nextApogeeKm.roundToInt())))
        }
        if (s.maxAltToday > -90.0) {
            facts.add(tpl("FACT_HIGH", String.format(Locale.US, "%.0f", s.maxAltToday), s.maxAltTodayUt?.let { SkyMath.timeFmt(Astro.millisFromUt(it), tz) } ?: "—"))
        }
        val arcmin = s.moonAngularDiameterDeg * 60.0
        val sizeWord = L.t(this, if (arcmin > 32.2) "big & bright" else if (arcmin < 29.6) "small & distant" else "average")
        facts.add(tpl("FACT_SIZE", String.format(Locale.US, "%.1f", arcmin), sizeWord))
        facts.add(tpl("FACT_AGE", String.format(Locale.US, "%.1f", s.ageDays), String.format(Locale.US, "%.0f", s.illumFraction * 100.0), String.format(Locale.US, "%.0f", s.phaseAngleDeg)))
        s.sunRiseUt?.let { u ->
            val sr = SkyMath.timeFmt(Astro.millisFromUt(u), tz)
            val ss = s.sunSetUt?.let { SkyMath.timeFmt(Astro.millisFromUt(it), tz) } ?: "—"
            facts.add(tpl("FACT_SUN", sr, ss))
        }
        val trivia = arrayOf(
            "The Moon drifts 3.8 cm farther from Earth every year",
            "The same side always faces us — we never see the far side from here",
            "A day on the Moon lasts 29.5 Earth days",
            "Moonlight is just reflected sunlight, 1.3 seconds old"
        )
        facts.add(L.t(this, trivia[(idx / facts.size.coerceAtLeast(1)) % trivia.size]))
        if (facts.isEmpty()) return ""
        return facts[idx % facts.size]
    }

    private fun englishFactTpl(key: String): String = when (key) {
        "FACT_LIGHT" -> "Moonlight takes %s s to reach you (%s km)"
        "FACT_PERIGEE" -> "Perigee %s (%s km) · in %s days"
        "FACT_APOGEE" -> "Apogee %s · %s km"
        "FACT_HIGH" -> "Today it climbs to %s° — highest at %s"
        "FACT_SIZE" -> "Looks %s′ across (average 31.1′) — %s"
        "FACT_AGE" -> "Moon age %s days · %s%% lit · phase angle %s°"
        "FACT_SUN" -> "Sunrise at %s · sunset at %s"
        else -> key
    }

    companion object {
        private const val REQ_LOC = 101
    }
}
