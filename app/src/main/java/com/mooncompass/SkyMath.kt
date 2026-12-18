package com.mooncompass

import java.time.Instant
import java.time.ZoneId
import java.time.chrono.HijrahDate
import java.time.format.DateTimeFormatter
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Everything the UI needs for one instant and one place. */
data class SkySnapshot(
    val ut: Double,
    val tt: Double,
    val moonAz: Double,
    val moonAlt: Double,
    val sunAz: Double,
    val sunAlt: Double,
    val moonDistanceKm: Double,
    val moonAngularDiameterDeg: Double,
    val illumFraction: Double,
    val phaseAngleDeg: Double,
    val elongationDeg: Double,
    val ageDays: Double,
    val waxing: Boolean,
    val phaseName: String,
    val brightSideAngleDeg: Double, // clockwise from "up" (zenith) in the visual field of the Moon
    val nextRiseUt: Double?,
    val nextSetUt: Double?,
    val nextTransitUt: Double?,
    val nextNewMoonUt: Double?,
    val nextFullMoonUt: Double?,
    val riseAz: Double?,
    val setAz: Double?,
    // v1.1 extras
    val moonEclLonDeg: Double,
    val moonZodiac: String,
    val nextPerigeeUt: Double?,
    val nextPerigeeKm: Double,
    val nextApogeeUt: Double?,
    val nextApogeeKm: Double,
    val sunRiseUt: Double?,
    val sunSetUt: Double?,
    val maxAltToday: Double,
    val maxAltTodayUt: Double?
)

/** Qibla direction and great-circle distance to the Kaaba, Masjid al-Haram, Makkah. */
data class Qibla(val bearingDeg: Double, val distanceKm: Double)

object SkyMath {

    const val RAD2DEG = 180.0 / Math.PI
    const val DEG2RAD = Math.PI / 180.0

    /** Kaaba (Masjid al-Haram), Makkah al-Mukarramah. */
    const val KAABA_LAT = 21.422487
    const val KAABA_LON = 39.826206
    const val EARTH_RADIUS_KM = 6371.0088
    const val MEAN_MOON_KM = 385000.6

    fun phaseName(k: Double, waxing: Boolean): String = when {
        k < 0.02 -> "New moon"
        k < 0.46 -> if (waxing) "Waxing crescent" else "Waning crescent"
        k < 0.54 -> if (waxing) "First quarter" else "Last quarter"
        k < 0.98 -> if (waxing) "Waxing gibbous" else "Waning gibbous"
        else -> "Full moon"
    }

    /** Initial great-circle bearing (degrees from true north, clockwise) to the Kaaba, and distance in km. */
    fun qibla(latDeg: Double, lonDeg: Double): Qibla {
        val p1 = latDeg * DEG2RAD
        val p2 = KAABA_LAT * DEG2RAD
        val dl = (KAABA_LON - lonDeg) * DEG2RAD
        val y = sin(dl) * cos(p2)
        val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dl)
        var b = atan2(y, x) * RAD2DEG
        if (b < 0) b += 360.0
        val dphi = (KAABA_LAT - latDeg) * DEG2RAD
        val a = sin(dphi / 2) * sin(dphi / 2) + cos(p1) * cos(p2) * sin(dl / 2) * sin(dl / 2)
        val c = 2.0 * asin(min(1.0, sqrt(a)))
        return Qibla(b, EARTH_RADIUS_KM * c)
    }

    private val ZODIAC = arrayOf(
        "Aries", "Taurus", "Gemini", "Cancer", "Leo", "Virgo",
        "Libra", "Scorpio", "Sagittarius", "Capricorn", "Aquarius", "Pisces"
    )

    /** Tropical zodiac sign containing an ecliptic longitude (0..360 degrees). */
    fun zodiac(lonDeg: Double): String {
        val idx = (Astro.normLon(lonDeg) / 30.0).toInt().coerceIn(0, 11)
        return ZODIAC[idx]
    }

    /** Hijri date in the Umm al-Qura calendar for display, e.g. "9 Rajab 1448 AH". */
    fun hijri(epochMillis: Long, tz: TimeZone): String {
        return try {
            val d = HijrahDate.from(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.of(tz.id)))
            DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH).format(d) + " AH"
        } catch (t: Throwable) {
            ""
        }
    }

    /** Geometric altitude of the Sun (no refraction) in degrees. */
    private fun sunAltGeom(ut: Double, obs: Observer): Double {
        val tt = Astro.ttFromUt(ut)
        val eq = MoonMath.sunEquator(ut, tt, obs)
        return MoonMath.horizon(ut, tt, obs, eq.ra, eq.dec, false).alt
    }

    /** Standard sunrise/sunset: upper limb at the horizon, i.e. centre at -0.833 degrees. */
    fun sunRiseSet(startUt: Double, obs: Observer, rising: Boolean, windowDays: Double = 2.0): Double? {
        val target = -0.833
        val sgn = if (rising) 1.0 else -1.0
        fun f(ut: Double) = (sunAltGeom(ut, obs) - target) * sgn
        var t0 = startUt
        var f0 = f(t0)
        if (abs(f0) < 1e-9) return t0
        var t1 = t0 + 0.02
        val end = startUt + windowDays
        while (t1 <= end) {
            val f1 = f(t1)
            if (f0 < 0.0 && f1 >= 0.0) {
                var a = t0; var b = t1
                for (i in 0 until 30) {
                    val mid = 0.5 * (a + b)
                    if (f(mid) >= 0.0) b = mid else a = mid
                }
                return 0.5 * (a + b)
            }
            t0 = t1; f0 = f1; t1 += 0.02
        }
        return null
    }

    /** Next local extremum of the Moon's distance (perigee when [wantMin], apogee otherwise). */
    private fun nextDistanceExtremum(startUt: Double, wantMin: Boolean, windowDays: Double = 35.0): Pair<Double, Double>? {
        // geocentric distance: the topocentric one wobbles by Earth's radius every day
        fun dist(ut: Double): Double = MoonMath.calcMoon(Astro.ttFromUt(ut)).distAu * Astro.KM_PER_AU
        // coarse scan, 6 hours per step
        var prev = dist(startUt)
        var cur = dist(startUt + 0.25)
        var t = startUt + 0.25
        while (t < startUt + windowDays) {
            val next = dist(t + 0.25)
            val isExt = if (wantMin) (cur < prev && cur <= next) else (cur > prev && cur >= next)
            if (isExt) {
                // golden-section refine inside [t-0.25, t+0.25]
                var a = t - 0.25
                var b = t + 0.25
                val phi = 0.6180339887498949
                var c = b - phi * (b - a)
                var d = a + phi * (b - a)
                var fc = dist(c)
                var fd = dist(d)
                for (i in 0 until 40) {
                    if ((wantMin && fc < fd) || (!wantMin && fc > fd)) {
                        b = d; d = c; fd = fc
                        c = b - phi * (b - a); fc = dist(c)
                    } else {
                        a = c; c = d; fc = fd
                        d = a + phi * (b - a); fd = dist(d)
                    }
                }
                val tt = 0.5 * (a + b)
                return Pair(tt, dist(tt))
            }
            prev = cur; cur = next; t += 0.25
        }
        return null
    }

    /** Highest altitude the Moon reaches during the local calendar day containing [dayStartMs]. */
    private fun maxAltitudeOnDay(dayStartMs: Long, obs: Observer): Pair<Double, Double>? {
        val startUt = Astro.utFromMillis(dayStartMs)
        var bestAlt = -999.0
        var bestUt = Double.NaN
        val steps = 24 * 6 // 10-minute steps over 24 hours
        for (i in 0..steps) {
            val ut = startUt + i / 144.0
            val alt = MoonMath.moonAltGeom(ut, obs).first
            if (alt > bestAlt) { bestAlt = alt; bestUt = ut }
        }
        if (bestAlt <= -90.0) return null
        return Pair(bestUt, bestAlt)
    }

    fun snapshot(epochMillis: Long, obs: Observer): SkySnapshot {
        val ut = Astro.utFromMillis(epochMillis)
        val tt = Astro.ttFromUt(ut)

        val moonEq = MoonMath.moonEquator(ut, tt, obs, true)
        val moonHor = MoonMath.horizon(ut, tt, obs, moonEq.ra, moonEq.dec, true)
        val sunEq = MoonMath.sunEquator(ut, tt, obs)
        val sunHor = MoonMath.horizon(ut, tt, obs, sunEq.ra, sunEq.dec, true)
        val illum = MoonMath.illumination(ut, tt, obs)
        val brightAngle = brightSideAngle(ut, tt, obs, moonEq, sunEq)

        val rise = MoonMath.moonRiseSet(ut, obs, true)
        val set = MoonMath.moonRiseSet(ut, obs, false)
        val transit = MoonMath.moonTransit(ut, obs, 1.2)
        val newMoon = MoonMath.nextPhase(ut, 0.0)
        val fullMoon = MoonMath.nextPhase(ut, 180.0)

        val riseAz = rise?.let { r ->
            val t = Astro.ttFromUt(r); val e = MoonMath.moonEquator(r, t, obs, true)
            MoonMath.horizon(r, t, obs, e.ra, e.dec, true).az
        }
        val setAz = set?.let { s ->
            val t = Astro.ttFromUt(s); val e = MoonMath.moonEquator(s, t, obs, true)
            MoonMath.horizon(s, t, obs, e.ra, e.dec, true).az
        }

        val distKm = moonEq.distAu * Astro.KM_PER_AU
        val diam = 2.0 * asin((Astro.MOON_RADIUS_KM / Astro.KM_PER_AU) / moonEq.distAu) * RAD2DEG
        val ecl = MoonMath.eclipticOfDateMoon(ut, tt)
        val eclLonDeg = Astro.normLon(ecl.lonRad * RAD2DEG)

        val perigee = nextDistanceExtremum(ut, true)
        val apogee = nextDistanceExtremum(ut, false)
        val sunRise = sunRiseSet(ut, obs, true)
        val sunSet = sunRiseSet(ut, obs, false)

        // local calendar day containing epochMillis, for "highest today"
        val cal = Calendar.getInstance(TimeZone.getDefault())
        cal.timeInMillis = epochMillis
        cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
        val maxAlt = maxAltitudeOnDay(cal.timeInMillis, obs)

        return SkySnapshot(
            ut = ut, tt = tt,
            moonAz = moonHor.az, moonAlt = moonHor.alt,
            sunAz = sunHor.az, sunAlt = sunHor.alt,
            moonDistanceKm = distKm,
            moonAngularDiameterDeg = diam,
            illumFraction = illum.fraction,
            phaseAngleDeg = illum.phaseAngleDeg,
            elongationDeg = illum.elongationDeg,
            ageDays = illum.ageDays,
            waxing = illum.waxing,
            phaseName = phaseName(illum.fraction, illum.waxing),
            brightSideAngleDeg = brightAngle,
            nextRiseUt = rise, nextSetUt = set, nextTransitUt = transit,
            nextNewMoonUt = newMoon, nextFullMoonUt = fullMoon,
            riseAz = riseAz, setAz = setAz,
            moonEclLonDeg = eclLonDeg,
            moonZodiac = zodiac(eclLonDeg),
            nextPerigeeUt = perigee?.first,
            nextPerigeeKm = perigee?.second ?: 0.0,
            nextApogeeUt = apogee?.first,
            nextApogeeKm = apogee?.second ?: 0.0,
            sunRiseUt = sunRise,
            sunSetUt = sunSet,
            maxAltToday = maxAlt?.second ?: -90.0,
            maxAltTodayUt = maxAlt?.first
        )
    }

    /**
     * Screen angle (clockwise from "up" = zenith) of the bright limb as seen by an observer
     * looking straight at the Moon. Computed with vectors in the true-of-date equatorial frame
     * so no position-angle sign conventions can go wrong.
     */
    private fun brightSideAngle(ut: Double, tt: Double, obs: Observer, moonEq: Equatorial, sunEq: Equatorial): Double {
        val m = eqToUnit(moonEq.ra, moonEq.dec)
        val s = eqToUnit(sunEq.ra, sunEq.dec)
        val lst = (Astro.gastHours(ut, tt) + obs.lon / 15.0) * 15.0 * DEG2RAD
        val lat = obs.lat * DEG2RAD
        val z = doubleArrayOf(cos(lat) * cos(lst), cos(lat) * sin(lst), sin(lat))
        val b = normalize(doubleArrayOf(s[0] - dot(s, m) * m[0], s[1] - dot(s, m) * m[1], s[2] - dot(s, m) * m[2]))
        val uRaw = doubleArrayOf(z[0] - dot(z, m) * m[0], z[1] - dot(z, m) * m[1], z[2] - dot(z, m) * m[2])
        val uLen = sqrt(dot(uRaw, uRaw))
        val up = if (uLen > 1e-9) doubleArrayOf(uRaw[0] / uLen, uRaw[1] / uLen, uRaw[2] / uLen) else doubleArrayOf(0.0, 0.0, 1.0)
        val right = cross(m, up)
        val dx = dot(b, right)
        val dy = dot(b, up)
        if (dot(b, b) < 1e-12) return 0.0
        var ang = atan2(dx, dy) * RAD2DEG
        if (ang < 0) ang += 360.0
        return ang
    }

    private fun eqToUnit(raHours: Double, decDeg: Double): DoubleArray {
        val ra = raHours * 15.0 * DEG2RAD
        val dec = decDeg * DEG2RAD
        return doubleArrayOf(cos(dec) * cos(ra), cos(dec) * sin(ra), sin(dec))
    }

    private fun dot(a: DoubleArray, b: DoubleArray) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
    private fun cross(a: DoubleArray, b: DoubleArray) = doubleArrayOf(
        a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]
    )
    private fun normalize(a: DoubleArray): DoubleArray {
        val l = sqrt(dot(a, a))
        return if (l < 1e-12) doubleArrayOf(0.0, 0.0, 1.0) else doubleArrayOf(a[0] / l, a[1] / l, a[2] / l)
    }

    // --- formatting helpers ---

    fun compassPoint(azDeg: Double): String {
        val names = arrayOf("N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE", "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW")
        val idx = Math.floor(((azDeg % 360.0) + 360.0) % 360.0 / 22.5 + 0.5).toInt() % 16
        return names[idx]
    }

    /** Signed angular difference a - b wrapped to (-180, 180]. Positive means a is clockwise of b. */
    fun relAngle(a: Double, b: Double): Double = Astro.wrap180(a - b)

    fun timeFmt(epochMillis: Long, tz: TimeZone): String {
        val cal = Calendar.getInstance(tz)
        cal.timeInMillis = epochMillis
        return String.format(Locale.US, "%02d:%02d", cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
    }

    fun sameLocalDay(a: Long, b: Long, tz: TimeZone): Boolean {
        val ca = Calendar.getInstance(tz).apply { timeInMillis = a }
        val cb = Calendar.getInstance(tz).apply { timeInMillis = b }
        return ca.get(Calendar.YEAR) == cb.get(Calendar.YEAR) &&
            ca.get(Calendar.DAY_OF_YEAR) == cb.get(Calendar.DAY_OF_YEAR)
    }

    fun dayLabel(epochMillis: Long, refMillis: Long, tz: TimeZone): String {
        val ca = Calendar.getInstance(tz).apply { timeInMillis = epochMillis; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
        val cb = Calendar.getInstance(tz).apply { timeInMillis = refMillis; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
        val diff = Math.round((ca.timeInMillis - cb.timeInMillis) / 86400000.0)
        return when (diff) {
            0L -> "today"
            1L -> "tomorrow"
            -1L -> "yesterday"
            else -> if (diff > 1) "in $diff days" else "${-diff} days ago"
        }
    }

    fun dateFmt(epochMillis: Long, tz: TimeZone): String {
        val cal = Calendar.getInstance(tz)
        cal.timeInMillis = epochMillis
        val months = arrayOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
        return String.format(Locale.US, "%d %s %04d", cal.get(Calendar.DAY_OF_MONTH), months[cal.get(Calendar.MONTH)], cal.get(Calendar.YEAR))
    }

    fun dateTimeFmt(epochMillis: Long, tz: TimeZone): String = dateFmt(epochMillis, tz) + " · " + timeFmt(epochMillis, tz)

    /** "1h 12m" / "14m" / "now" style duration for events. */
    fun inFmt(eventUt: Double?, nowMs: Long): String {
        if (eventUt == null) return ""
        val ms = Astro.millisFromUt(eventUt) - nowMs
        if (ms < 0) return ""
        val mins = Math.round(ms / 60000.0)
        return if (mins < 1) "now" else if (mins < 60) "${mins}m" else "${mins / 60}h ${mins % 60}m"
    }
}
