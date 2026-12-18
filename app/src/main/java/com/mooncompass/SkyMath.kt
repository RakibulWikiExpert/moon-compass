package com.mooncompass

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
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
    val setAz: Double?
)

object SkyMath {

    const val RAD2DEG = 180.0 / Math.PI
    const val DEG2RAD = Math.PI / 180.0

    fun phaseName(k: Double, waxing: Boolean): String = when {
        k < 0.02 -> "New moon"
        k < 0.46 -> if (waxing) "Waxing crescent" else "Waning crescent"
        k < 0.54 -> if (waxing) "First quarter" else "Last quarter"
        k < 0.98 -> if (waxing) "Waxing gibbous" else "Waning gibbous"
        else -> "Full moon"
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

        val riseAz = rise?.let { MoonMath.moonAltGeom(it, obs).let { _ ->
            val t = Astro.ttFromUt(it); val e = MoonMath.moonEquator(it, t, obs, true)
            MoonMath.horizon(it, t, obs, e.ra, e.dec, true).az } }
        val setAz = set?.let { s ->
            val t = Astro.ttFromUt(s); val e = MoonMath.moonEquator(s, t, obs, true)
            MoonMath.horizon(s, t, obs, e.ra, e.dec, true).az }

        val distKm = moonEq.distAu * Astro.KM_PER_AU
        val diam = 2.0 * asin((Astro.MOON_RADIUS_KM / Astro.KM_PER_AU) / moonEq.distAu) * RAD2DEG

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
            riseAz = riseAz, setAz = setAz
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
        // local zenith unit vector in true-of-date equatorial coordinates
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
}
