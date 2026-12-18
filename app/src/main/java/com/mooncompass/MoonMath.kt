package com.mooncompass

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.sqrt as _unused

/**
 * Time scales and constants shared by the astronomy code.
 *
 * A "ut" value is Universal Time expressed as days since J2000.0 (2000-01-01 12:00 UT);
 * a "tt" value is Terrestrial Time in the same unit, running ahead of UT by Delta-T
 * (about 69 s in the 2020s).
 *
 * Lunar theory ported from Astronomy Engine (MIT License, Don Cross, github.com/cosinekitty/astronomy),
 * itself derived from Montenbruck & Pfleger "Astronomy on the Personal Computer" and the
 * Nautical Almanac Office's Improved Lunar Ephemeris (1954).
 */
internal object Astro {
    const val KM_PER_AU = 1.4959787069098932e8
    const val EARTH_RADIUS_KM = 6378.1366
    const val EARTH_FLATTENING = 0.996647180302104
    const val MOON_RADIUS_KM = 1738.1
    const val DEG = 0.017453292519943296
    const val RAD = 57.295779513082321
    const val ARCSEC = 4.84813681109536e-6
    const val J2000_MILLIS = 946728000000L // 2000-01-01T12:00:00Z
    const val MILLIS_PER_DAY = 86400000.0
    const val TROPICAL_YEAR = 365.24217

    fun utFromMillis(ms: Long): Double = (ms - J2000_MILLIS) / MILLIS_PER_DAY
    fun millisFromUt(ut: Double): Long = Math.round(J2000_MILLIS + ut * MILLIS_PER_DAY)

    /** Espenak & Meeus polynomial expression for Delta-T in seconds. */
    fun deltaT(ut: Double): Double {
        val y = 2000.0 + (ut - 14.0) / TROPICAL_YEAR
        if (y < -500) { val u = (y - 1820.0) / 100.0; return -20.0 + 32.0 * u * u }
        if (y < 500) {
            val u = y / 100.0; val u2 = u * u; val u3 = u * u2; val u4 = u2 * u2
            val u5 = u2 * u3; val u6 = u3 * u3
            return 10583.6 - 1014.41 * u + 33.78311 * u2 - 5.952053 * u3 - 0.1798452 * u4 +
                0.022174192 * u5 + 0.0090316521 * u6
        }
        if (y < 1600) {
            val u = (y - 1000.0) / 100.0; val u2 = u * u; val u3 = u * u2; val u4 = u2 * u2
            val u5 = u2 * u3; val u6 = u3 * u3
            return 1574.2 - 556.01 * u + 71.23472 * u2 + 0.319781 * u3 - 0.8503463 * u4 -
                0.005050998 * u5 + 0.0083572073 * u6
        }
        if (y < 1700) {
            val u = y - 1600.0; val u2 = u * u; val u3 = u * u2
            return 120.0 - 0.9808 * u - 0.01532 * u2 + u3 / 7129.0
        }
        if (y < 1800) {
            val u = y - 1700.0; val u2 = u * u; val u3 = u * u2; val u4 = u2 * u2
            return 8.83 + 0.1603 * u - 0.0059285 * u2 + 0.00013336 * u3 - u4 / 1174000.0
        }
        if (y < 1860) {
            val u = y - 1800.0; val u2 = u * u; val u3 = u * u2; val u4 = u2 * u2
            val u5 = u2 * u3; val u6 = u3 * u3; val u7 = u3 * u4
            return 13.72 - 0.332447 * u + 0.0068612 * u2 + 0.0041116 * u3 - 0.00037436 * u4 +
                0.0000121272 * u5 - 0.0000001699 * u6 + 0.000000000875 * u7
        }
        if (y < 1900) {
            val u = y - 1860.0; val u2 = u * u; val u3 = u * u2; val u4 = u2 * u2; val u5 = u2 * u3
            return 7.62 + 0.5737 * u - 0.251754 * u2 + 0.01680668 * u3 - 0.0004473624 * u4 + u5 / 233174.0
        }
        if (y < 1920) {
            val u = y - 1900.0; val u2 = u * u; val u3 = u * u2; val u4 = u2 * u2
            return -2.79 + 1.494119 * u - 0.0598939 * u2 + 0.0061966 * u3 - 0.000197 * u4
        }
        if (y < 1941) {
            val u = y - 1920.0; val u2 = u * u; val u3 = u * u2
            return 21.20 + 0.84493 * u - 0.076100 * u2 + 0.0020936 * u3
        }
        if (y < 1961) {
            val u = y - 1950.0; val u2 = u * u; val u3 = u * u2
            return 29.07 + 0.407 * u - u2 / 233.0 + u3 / 2547.0
        }
        if (y < 1986) {
            val u = y - 1975.0; val u2 = u * u; val u3 = u * u2
            return 45.45 + 1.067 * u - u2 / 260.0 - u3 / 718.0
        }
        if (y < 2005) {
            val u = y - 2000.0; val u2 = u * u; val u3 = u * u2; val u4 = u2 * u2; val u5 = u2 * u3
            return 63.86 + 0.3345 * u - 0.060374 * u2 + 0.0017275 * u3 + 0.000651814 * u4 +
                0.00002373599 * u5
        }
        if (y < 2050) { val u = y - 2000.0; return 62.92 + 0.32217 * u + 0.005589 * u * u }
        if (y < 2150) { val u = (y - 1820.0) / 100.0; return -20.0 + 32.0 * u * u - 0.5628 * (2150.0 - y) }
        val u = (y - 1820.0) / 100.0
        return -20.0 + 32.0 * u * u
    }

    fun ttFromUt(ut: Double): Double = ut + deltaT(ut) / 86400.0

    fun normLon(lon: Double): Double {
        var l = lon % 360.0
        if (l < 0) l += 360.0
        return l
    }

    fun wrap180(d: Double): Double {
        var x = (d + 180.0) % 360.0
        if (x < 0) x += 360.0
        return x - 180.0
    }

    fun frac(x: Double): Double = x - kotlin.math.floor(x)

    /** Greenwich apparent sidereal time in hours [0, 24). */
    fun gastHours(ut: Double, tt: Double): Double {
        val t = tt / 36525.0
        val tilt = ETilt.get(tt)
        val eqeq = 15.0 * tilt.ee
        val thet1 = 0.7790572732640 + 0.00273781191135448 * ut
        val thet3 = ut % 1.0
        var theta = 360.0 * ((thet1 + thet3) % 1.0)
        if (theta < 0) theta += 360.0
        val st = eqeq + 0.014506 +
            (((((-0.0000000368 * t - 0.000029956) * t - 0.00000044) * t + 1.3915817) * t) + 4612.156534) * t
        var gst = ((st / 3600.0 + theta + 360.0) % 360.0) / 15.0
        if (gst < 0) gst += 24.0
        return gst
    }
}

/**
 * Mean and true obliquity plus the IAU 2000B nutation terms needed for accurate-of-date
 * coordinates. Mirrors Astronomy Engine's e_tilt / iau2000b / precession_rot / nutation_rot.
 */
internal object ETilt {
    const val ASEC360 = 1296000.0

    class Tilt(val tt: Double, val dpsi: Double, val deps: Double, val ee: Double, val mobl: Double, val tobl: Double)

    private var cache: Tilt? = null

    fun get(tt: Double): Tilt {
        val c = cache
        if (c != null && abs(c.tt - tt) <= 1.0e-6) return c
        val nut = iau2000b(tt)
        val t = tt / 36525.0
        val meanOb = (((((-0.0000000434 * t - 0.000000576) * t + 0.00200340) * t - 0.0001831) * t -
            46.836769) * t + 84381.406) / 3600.0
        val trueOb = meanOb + nut.second / 3600.0
        val ee = nut.first * cos(meanOb * Astro.DEG) / 15.0
        val out = Tilt(tt, nut.first, nut.second, ee, meanOb, trueOb)
        cache = out
        return out
    }

    private fun iau2000b(tt: Double): Pair<Double, Double> {
        fun mod(x: Double) = (x % ASEC360) * Astro.ARCSEC
        val t = tt / 36525.0
        val elp = mod(1287104.79305 + t * 129596581.0481)
        val f = mod(335779.526232 + t * 1739527262.8478)
        val d = mod(1072260.70369 + t * 1602961601.2090)
        val om = mod(450160.398036 - t * 6962890.5431)
        var sarg = sin(om); var carg = cos(om)
        var dp = (-172064161.0 - 174666.0 * t) * sarg + 33386.0 * carg
        var de = (92052331.0 + 9086.0 * t) * carg + 15377.0 * sarg
        var arg = 2.0 * (f - d + om)
        sarg = sin(arg); carg = cos(arg)
        dp += (-13170906.0 - 1675.0 * t) * sarg - 13696.0 * carg
        de += (5730336.0 - 3015.0 * t) * carg - 4587.0 * sarg
        arg = 2.0 * (f + om)
        sarg = sin(arg); carg = cos(arg)
        dp += (-2276413.0 - 234.0 * t) * sarg + 2796.0 * carg
        de += (978459.0 - 485.0 * t) * carg + 1374.0 * sarg
        arg = 2.0 * om
        sarg = sin(arg); carg = cos(arg)
        dp += (2074554.0 + 207.0 * t) * sarg - 698.0 * carg
        de += (-897492.0 + 470.0 * t) * carg - 291.0 * sarg
        sarg = sin(elp); carg = cos(elp)
        dp += (1475877.0 - 3633.0 * t) * sarg + 11817.0 * carg
        de += (73871.0 - 184.0 * t) * carg - 1924.0 * sarg
        return Pair(-0.000135 + dp * 1.0e-7, 0.000388 + de * 1.0e-7)
    }

    /** Precession rotation. Layout follows Astronomy Engine's RotationMatrix.rot[r][c] with rotate(). */
    fun precession(tt: Double, from2000: Boolean): Array<DoubleArray> {
        val t = tt / 36525.0
        var eps0 = 84381.406
        var psia = (((((-0.0000000951 * t + 0.000132851) * t - 0.00114045) * t - 1.0790069) * t + 5038.481507) * t)
        var omegaa = (((((+0.0000003337 * t - 0.000000467) * t - 0.00772503) * t + 0.0512623) * t - 0.025754) * t + eps0)
        var chia = (((((-0.0000000560 * t + 0.000170663) * t - 0.00121197) * t - 2.3814292) * t + 10.556403) * t)
        eps0 *= Astro.ARCSEC; psia *= Astro.ARCSEC; omegaa *= Astro.ARCSEC; chia *= Astro.ARCSEC
        val sa = sin(eps0); val ca = cos(eps0)
        val sb = sin(-psia); val cb = cos(-psia)
        val sc = sin(-omegaa); val cc = cos(-omegaa)
        val sd = sin(chia); val cd = cos(chia)
        val xx = cd * cb - sb * sd * cc
        val yx = cd * sb * ca + sd * cc * cb * ca - sa * sd * sc
        val zx = cd * sb * sa + sd * cc * cb * sa + ca * sd * sc
        val xy = -sd * cb - sb * cd * cc
        val yy = -sd * sb * ca + cd * cc * cb * ca - sa * cd * sc
        val zy = -sd * sb * sa + cd * cc * cb * sa + ca * cd * sc
        val xz = sb * sc
        val yz = -sc * cb * ca - sa * cc
        val zz = -sc * cb * sa + cc * ca
        // Their matrix multiplication is mat_vec(rot, v) == transpose(rot) * v in row/col terms;
        // we keep the identical storage so rotate() below is the same formula.
        return if (!from2000) arrayOf(
            doubleArrayOf(xx, yx, zx), doubleArrayOf(xy, yy, zy), doubleArrayOf(xz, yz, zz)
        ) else arrayOf(
            doubleArrayOf(xx, xy, xz), doubleArrayOf(yx, yy, yz), doubleArrayOf(zx, zy, zz)
        )
    }

    fun nutation(tt: Double, from2000: Boolean): Array<DoubleArray> {
        val tilt = get(tt)
        val oblm = tilt.mobl * Astro.DEG
        val oblt = tilt.tobl * Astro.DEG
        val psi = tilt.dpsi * Astro.ARCSEC
        val cobm = cos(oblm); val sobm = sin(oblm)
        val cobt = cos(oblt); val sobt = sin(oblt)
        val cpsi = cos(psi); val spsi = sin(psi)
        val xx = cpsi
        val yx = -spsi * cobm
        val zx = -spsi * sobm
        val xy = spsi * cobt
        val yy = cpsi * cobm * cobt + sobm * sobt
        val zy = cpsi * sobm * cobt - cobm * sobt
        val xz = spsi * sobt
        val yz = cpsi * cobm * sobt - sobm * cobt
        val zz = cpsi * sobm * sobt + cobm * cobt
        // from2000 -> convert J2000 to mean-of-date in their naming (their "From2000" matrix)
        return if (from2000) arrayOf(
            doubleArrayOf(xx, xy, xz), doubleArrayOf(yx, yy, yz), doubleArrayOf(zx, zy, zz)
        ) else arrayOf(
            doubleArrayOf(xx, yx, zx), doubleArrayOf(xy, yy, zy), doubleArrayOf(xz, yz, zz)
        )
    }
}

internal data class Vec3(val x: Double, val y: Double, val z: Double) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    fun len(): Double = sqrt(x * x + y * y + z * z)
}

internal data class Equatorial(val ra: Double, val dec: Double, val distAu: Double)
internal data class Horizontal(val az: Double, val alt: Double) // azimuth degrees clockwise from north
data class Observer(val lat: Double, val lon: Double, val heightM: Double = 0.0)
internal data class LonLat(val lonRad: Double, val latRad: Double, val distAu: Double)

internal object MoonMath {
    private const val PI2 = 2.0 * Math.PI
    private const val ARC = 3600.0 * 180.0 / Math.PI
    private const val EARTH_RADIUS_AU = Astro.EARTH_RADIUS_KM / Astro.KM_PER_AU

    private fun rotate(rot: Array<DoubleArray>, v: Vec3): Vec3 = Vec3(
        rot[0][0] * v.x + rot[1][0] * v.y + rot[2][0] * v.z,
        rot[0][1] * v.x + rot[1][1] * v.y + rot[2][1] * v.z,
        rot[0][2] * v.x + rot[1][2] * v.y + rot[2][2] * v.z
    )

    private fun precess(v: Vec3, tt: Double, from2000: Boolean): Vec3 = rotate(ETilt.precession(tt, from2000), v)
    private fun nutate(v: Vec3, tt: Double, from2000: Boolean): Vec3 = rotate(ETilt.nutation(tt, from2000), v)

    fun gyration(v: Vec3, tt: Double, from2000: Boolean): Vec3 =
        if (from2000) nutate(precess(v, tt, true), tt, true) else precess(nutate(v, tt, false), tt, false)

    /** Geocentric ecliptic position of the Moon for mean ecliptic/equinox of date (radians, AU). */
    fun calcMoon(tt: Double): LonLat {
        val T = tt / 36525.0
        val T2 = T * T
        fun sine(phi: Double) = sin(PI2 * phi)
        var dlam = 0.0
        var ds = 0.0
        var gam1c = 0.0
        var sinpi = 3422.7000
        val s1 = sine(0.19833 + 0.05611 * T); val s2 = sine(0.27869 + 0.04508 * T)
        val s3 = sine(0.16827 - 0.36903 * T); val s4 = sine(0.34734 - 5.37261 * T)
        val s5 = sine(0.10498 - 5.37899 * T); val s6 = sine(0.42681 - 0.41855 * T)
        val s7 = sine(0.14943 - 5.37511 * T)
        val dl0 = 0.84 * s1 + 0.31 * s2 + 14.27 * s3 + 7.26 * s4 + 0.28 * s5 + 0.24 * s6
        val dl = 2.94 * s1 + 0.31 * s2 + 14.27 * s3 + 9.34 * s4 + 1.12 * s5 + 0.83 * s6
        val dls = -6.40 * s1 - 1.89 * s6
        val df = 0.21 * s1 + 0.31 * s2 + 14.27 * s3 - 88.70 * s4 - 15.30 * s5 + 0.24 * s6 - 1.86 * s7
        val dd = dl0 - dls
        val dgam = -3332e-9 * sine(0.59734 - 5.37261 * T) - 539e-9 * sine(0.35498 - 5.37899 * T) -
            64e-9 * sine(0.39943 - 5.37511 * T)

        val L0 = PI2 * Astro.frac(0.60643382 + 1336.85522467 * T - 0.00000313 * T2) + dl0 / ARC
        val L = PI2 * Astro.frac(0.37489701 + 1325.55240982 * T + 0.00002565 * T2) + dl / ARC
        val LS = PI2 * Astro.frac(0.99312619 + 99.99735956 * T - 0.00000044 * T2) + dls / ARC
        val F = PI2 * Astro.frac(0.25909118 + 1342.22782980 * T - 0.00000892 * T2) + df / ARC
        val D = PI2 * Astro.frac(0.82736186 + 1236.85308708 * T - 0.00000397 * T2) + dd / ARC

        val arg = doubleArrayOf(L, LS, F, D)
        val maxN = intArrayOf(4, 3, 4, 6)
        val fac = doubleArrayOf(1.000002208, 0.997504612 - 0.002495388 * T, 1.000002708 + 139.978 * dgam, 1.0)
        val co = Array(4) { DoubleArray(13) } // index 0..12 represents power -6..+6
        val si = Array(4) { DoubleArray(13) }
        for (i in 0 until 4) {
            val ca = cos(arg[i]) * fac[i]
            val sa = sin(arg[i]) * fac[i]
            co[i][6] = 1.0; si[i][6] = 0.0
            co[i][7] = ca; si[i][7] = sa
            for (j in 2..maxN[i]) {
                val pc = co[i][6 + j - 1]; val ps = si[i][6 + j - 1]
                co[i][6 + j] = pc * ca - ps * sa
                si[i][6 + j] = ps * ca + pc * sa
            }
            for (j in 1..maxN[i]) {
                co[i][6 - j] = co[i][6 + j]
                si[i][6 - j] = -si[i][6 + j]
            }
        }

        fun termSum(p: Int, q: Int, r: Int, s: Int): Pair<Double, Double> {
            var rx = 1.0
            var ry = 0.0
            val mult = intArrayOf(p, q, r, s)
            for (k in 0 until 4) {
                val m = mult[k]
                if (m != 0) {
                    val c = co[k][6 + m]; val sn = si[k][6 + m]
                    val nx = rx * c - ry * sn
                    val ny = ry * c + rx * sn
                    rx = nx; ry = ny
                }
            }
            return Pair(rx, ry)
        }

        for (t in LunarTerms.SOL) {
            val (x, y) = termSum(t[4].toInt(), t[5].toInt(), t[6].toInt(), t[7].toInt())
            dlam += t[0] * y
            ds += t[1] * y
            gam1c += t[2] * x
            sinpi += t[3] * x
        }
        var n = 0.0
        for (t in LunarTerms.NADD) {
            val (_, y) = termSum(t[1].toInt(), t[2].toInt(), t[3].toInt(), t[4].toInt())
            n += t[0] * y
        }
        dlam += 0.82 * sine(0.7736 - 62.5512 * T) + 0.31 * sine(0.0466 - 125.1025 * T) +
            0.35 * sine(0.5785 - 25.1042 * T) + 0.66 * sine(0.4591 + 1335.8075 * T) +
            0.64 * sine(0.3130 - 91.5680 * T) + 1.14 * sine(0.1480 + 1331.2898 * T) +
            0.21 * sine(0.5918 + 1056.5859 * T) + 0.44 * sine(0.5784 + 1322.8595 * T) +
            0.24 * sine(0.2275 - 5.7374 * T) + 0.28 * sine(0.2965 + 2.6929 * T) +
            0.33 * sine(0.3132 + 6.3368 * T)

        val sArg = F + ds / ARC
        val latSec = (1.000002708 + 139.978 * dgam) * (18518.511 + 1.189 + gam1c) * sin(sArg) -
            6.24 * sin(3.0 * sArg) + n
        val lonRad = PI2 * Astro.frac((L0 + dlam / ARC) / PI2)
        val latRad = Astro.ARCSEC * latSec
        val distAu = (ARC * EARTH_RADIUS_AU) / (0.999953253 * sinpi)
        return LonLat(lonRad, latRad, distAu)
    }

    /** Geocentric Moon vector in J2000 equatorial coordinates (AU). */
    fun geoMoon(ut: Double, tt: Double): Vec3 {
        val m = calcMoon(tt)
        val dc = m.distAu * cos(m.latRad)
        val ecl = Vec3(dc * cos(m.lonRad), dc * sin(m.lonRad), m.distAu * sin(m.latRad))
        val obl = ETilt.get(tt).mobl * Astro.DEG
        val c = cos(obl); val s = sin(obl)
        val ec = Vec3(ecl.x, ecl.y * c - ecl.z * s, ecl.y * s + ecl.z * c)
        return precess(ec, tt, false)
    }

    /** Geocentric Moon position referred to the true ecliptic/equinox of date (same as EclipticGeoMoon). */
    fun eclipticOfDateMoon(ut: Double, tt: Double): LonLat {
        val m = calcMoon(tt)
        val dc = m.distAu * cos(m.latRad)
        val ecm = Vec3(dc * cos(m.lonRad), dc * sin(m.lonRad), m.distAu * sin(m.latRad))
        val tilt = ETilt.get(tt)
        val obl = tilt.mobl * Astro.DEG
        val c = cos(obl); val s = sin(obl)
        val eqm = Vec3(ecm.x, ecm.y * c - ecm.z * s, ecm.y * s + ecm.z * c)
        val eqd = nutate(eqm, tt, true)
        val tobl = tilt.tobl * Astro.DEG
        val ct = cos(tobl); val st = sin(tobl)
        val ex = eqd.x
        val ey = eqd.y * ct + eqd.z * st
        val ez = -eqd.y * st + eqd.z * ct
        return LonLat(Astro.normLon(atan2(ey, ex) * Astro.RAD) * Astro.DEG, atan2(ez, kotlin.math.hypot(ex, ey)), m.distAu)
    }

    /** Observer's geocentric vector, J2000 equatorial (AU). */
    private fun geoPos(obs: Observer, ut: Double, tt: Double): Vec3 {
        val gast = Astro.gastHours(ut, tt)
        val phi = obs.lat * Astro.DEG
        val sinphi = sin(phi); val cosphi = cos(phi)
        val cc = 1.0 / kotlin.math.hypot(cosphi, Astro.EARTH_FLATTENING * sinphi)
        val ss = Astro.EARTH_FLATTENING * Astro.EARTH_FLATTENING * cc
        val htKm = obs.heightM / 1000.0
        val ach = Astro.EARTH_RADIUS_KM * cc + htKm
        val ash = Astro.EARTH_RADIUS_KM * ss + htKm
        val stlocl = (15.0 * gast + obs.lon) * Astro.DEG
        val v = Vec3(
            ach * cosphi * cos(stlocl) / Astro.KM_PER_AU,
            ach * cosphi * sin(stlocl) / Astro.KM_PER_AU,
            ash * sinphi / Astro.KM_PER_AU
        )
        return gyration(v, tt, false)
    }

    private fun toRaDec(v: Vec3): Equatorial {
        val xy = kotlin.math.hypot(v.x, v.y)
        var ra = atan2(v.y, v.x) * (12.0 / Math.PI)
        if (ra < 0) ra += 24.0
        return Equatorial(ra, atan2(v.z, xy) * Astro.RAD, v.len())
    }

    // --- Sun: Meeus ch. 25 low accuracy (apparent, ecliptic of date) ---

    class SunPos(val lonDeg: Double, val rAu: Double, val raHours: Double, val decDeg: Double)

    fun sunApparent(tt: Double): SunPos {
        val t = tt / 36525.0
        val l0 = Astro.normLon(280.46646 + 36000.76983 * t + 0.0003032 * t * t)
        val m = Astro.normLon(357.52911 + 35999.05029 * t - 0.0001537 * t * t)
        val e = 0.016708634 - 0.000042037 * t - 0.0000001267 * t * t
        val mr = m * Astro.DEG
        val c = (1.914602 - 0.004817 * t - 0.000014 * t * t) * sin(mr) +
            (0.019993 - 0.000101 * t) * sin(2 * mr) + 0.000289 * sin(3 * mr)
        val nu = mr + c * Astro.DEG
        val r = (1.000001018 * (1 - e * e)) / (1 + e * cos(nu))
        val omega = 125.04 - 1934.136 * t
        val lam = Astro.normLon(l0 + c - 0.00569 - 0.00478 * sin(omega * Astro.DEG)) * Astro.DEG
        val eps = ETilt.get(tt).tobl * Astro.DEG
        val dec = asin(sin(eps) * sin(lam)) * Astro.RAD
        var ra = atan2(cos(eps) * sin(lam), cos(lam)) * (12.0 / Math.PI)
        if (ra < 0) ra += 24.0
        return SunPos(Astro.normLon(lam * Astro.RAD), r, ra, dec)
    }

    /** Topocentric equatorial coordinates of the Moon, true equator/equinox of date. */
    fun moonEquator(ut: Double, tt: Double, obs: Observer?, topocentric: Boolean = true): Equatorial {
        val gc = geoMoon(ut, tt)
        var v = gc
        if (topocentric && obs != null) {
            v = gc - geoPos(obs, ut, tt)
        }
        return toRaDec(gyration(v, tt, true))
    }

    /** Topocentric equatorial coordinates of the Sun, true equator/equinox of date. */
    fun sunEquator(ut: Double, tt: Double, obs: Observer?): Equatorial {
        val s = sunApparent(tt)
        val eps = ETilt.get(tt).tobl * Astro.DEG
        val lam = s.lonDeg * Astro.DEG
        val g = Vec3(cos(lam), sin(lam) * cos(eps), sin(lam) * sin(eps))
        val gv = Vec3(g.x * s.rAu, g.y * s.rAu, g.z * s.rAu)
        val v = if (obs != null) gv - geoPos(obs, ut, tt) else gv
        return toRaDec(v)
    }

    fun hourAngleHours(ut: Double, tt: Double, obs: Observer, raHours: Double): Double =
        Astro.gastHours(ut, tt) + obs.lon / 15.0 - raHours

    /** Horizontal coordinates from topocentric RA/Dec; [refraction] applies atmospheric bending. */
    fun horizon(ut: Double, tt: Double, obs: Observer, raHours: Double, decDeg: Double, refraction: Boolean): Horizontal {
        val ha = hourAngleHours(ut, tt, obs, raHours) * 15.0 * Astro.DEG
        val lat = obs.lat * Astro.DEG
        val dec = decDeg * Astro.DEG
        val sinAlt = sin(lat) * sin(dec) + cos(lat) * cos(dec) * cos(ha)
        var alt = asin(sinAlt.coerceIn(-1.0, 1.0)) * Astro.RAD
        val az = atan2(-sin(ha) * cos(dec), cos(lat) * sin(dec) - sin(lat) * cos(dec) * cos(ha))
        val azDeg = Astro.normLon(az * Astro.RAD)
        if (refraction) alt += refraction(alt)
        return Horizontal(azDeg, alt)
    }

    fun refraction(altitudeDeg: Double): Double {
        if (altitudeDeg < -90.0 || altitudeDeg > 90.0) return 0.0
        val hd = kotlin.math.max(altitudeDeg, -1.0)
        var r = (1.02 / kotlin.math.tan((hd + 10.3 / (hd + 5.11)) * Astro.DEG)) / 60.0
        if (altitudeDeg < -1.0) r *= (altitudeDeg + 90.0) / 89.0
        return r
    }

    class MoonIllum(
        val fraction: Double,
        val phaseAngleDeg: Double,
        val elongationDeg: Double,
        val ageDays: Double,
        val waxing: Boolean,
        val brightLimbAngleDeg: Double
    )

    /** Illumination of the Moon's disc as seen from the observer. */
    fun illumination(ut: Double, tt: Double, obs: Observer?): MoonIllum {
        val m = eclipticOfDateMoon(ut, tt)
        val s = sunApparent(tt)
        val mLon = m.lonRad * Astro.RAD
        val dLon = (mLon - s.lonDeg) * Astro.DEG
        val cosPsi = cos(m.latRad) * cos(dLon)
        val psi = acos(cosPsi.coerceIn(-1.0, 1.0))
        val r = s.rAu
        val delta = m.distAu
        val i = atan2(r * sin(psi), delta - r * cos(psi))
        val k = (1.0 + cos(i)) / 2.0
        val diff = Astro.normLon(mLon - s.lonDeg)
        val age = diff / 360.0 * 29.530588853
        val waxing = diff < 180.0
        // Position angle of bright limb, Meeus ch. 48 (measured from celestial north, eastward).
        val sunEq = sunEquator(ut, tt, obs)
        val moonEq = moonEquator(ut, tt, obs, topocentric = obs != null)
        val asR = sunEq.ra * 15.0 * Astro.DEG
        val dsR = sunEq.dec * Astro.DEG
        val amR = moonEq.ra * 15.0 * Astro.DEG
        val dmR = moonEq.dec * Astro.DEG
        val chi = atan2(
            cos(dsR) * sin(asR - amR),
            sin(dsR) * cos(dmR) - cos(dsR) * sin(dmR) * cos(asR - amR)
        )
        val chiDeg = Astro.normLon(chi * Astro.RAD)
        // For a waning Moon the bright limb position angle is offset by 180 degrees.
        val limb = if (waxing) chiDeg else Astro.normLon(chiDeg + 180.0)
        return MoonIllum(k, i * Astro.RAD, psi * Astro.RAD, age, waxing, limb)
    }

    // --- Numeric event searches (robust, no assumptions about the Moon's declination) ---

    fun moonAltGeom(ut: Double, obs: Observer): Pair<Double, Double> {
        val tt = Astro.ttFromUt(ut)
        val eq = moonEquator(ut, tt, obs, true)
        return Pair(horizon(ut, tt, obs, eq.ra, eq.dec, false).alt, eq.distAu)
    }

    /**
     * Upper-limb rise (rising=true) or set (rising=false) of the Moon, using the standard
     * definition: top edge of the disc at 34 arcminutes of refraction. Returns UT days or null
     * when the event does not happen within [windowDays] (circumpolar / no-rise days).
     */
    fun moonRiseSet(startUt: Double, obs: Observer, rising: Boolean, windowDays: Double = 2.0): Double? {
        fun f(ut: Double): Double {
            val (alt, dist) = moonAltGeom(ut, obs)
            val sd = asin((Astro.MOON_RADIUS_KM / Astro.KM_PER_AU) / dist) * Astro.RAD
            return alt + sd + 34.0 / 60.0
        }
        val sgn = if (rising) 1.0 else -1.0
        var t0 = startUt
        var f0 = f(t0) * sgn
        if (abs(f0) < 1e-9) return t0
        var t1 = t0 + 0.02
        val end = startUt + windowDays
        while (t1 <= end) {
            val f1 = f(t1) * sgn
            if (f0 < 0.0 && f1 >= 0.0) {
                var a = t0; var b = t1
                for (i in 0 until 30) {
                    val mid = 0.5 * (a + b)
                    if (f(mid) * sgn >= 0.0) b = mid else a = mid
                }
                return 0.5 * (a + b)
            }
            t0 = t1; f0 = f1; t1 += 0.02
        }
        return null
    }

    /** Next upper transit of the Moon (hour angle crosses zero from negative to positive). */
    fun moonTransit(startUt: Double, obs: Observer, windowDays: Double = 1.2): Double? {
        fun ha(ut: Double): Double {
            val tt = Astro.ttFromUt(ut)
            val eq = moonEquator(ut, tt, obs, true)
            var d = hourAngleHours(ut, tt, obs, eq.ra) % 24.0
            if (d < -12.0) d += 24.0
            if (d > 12.0) d -= 24.0
            return d
        }
        var t0 = startUt
        var h0 = ha(t0)
        var t1 = t0 + 0.02
        while (t1 < startUt + windowDays) {
            val h1 = ha(t1)
            if (h0 <= 0.0 && h1 > 0.0) {
                var a = t0; var b = t1
                for (i in 0 until 30) {
                    val mid = 0.5 * (a + b)
                    if (ha(mid) > 0.0) b = mid else a = mid
                }
                return 0.5 * (a + b)
            }
            t0 = t1; h0 = h1; t1 += 0.02
        }
        return null
    }

    /** Next time the Moon-Sun ecliptic longitude difference equals [targetDeg] (0 new, 90 first qtr, 180 full, 270 last qtr). */
    fun nextPhase(startUt: Double, targetDeg: Double): Double? {
        fun diff(ut: Double): Double {
            val tt = Astro.ttFromUt(ut)
            val m = eclipticOfDateMoon(ut, tt)
            val s = sunApparent(tt)
            return Astro.wrap180(Astro.normLon(m.lonRad * Astro.RAD - s.lonDeg) - targetDeg)
        }
        var t0 = startUt
        var f0 = diff(t0)
        var t1 = t0 + 0.25
        while (t1 < startUt + 32.0) {
            val f1 = diff(t1)
            if (f0 < 0.0 && f1 >= 0.0) {
                var a = t0; var b = t1
                for (i in 0 until 40) {
                    val mid = 0.5 * (a + b)
                    if (diff(mid) >= 0.0) b = mid else a = mid
                }
                return 0.5 * (a + b)
            }
            t0 = t1; f0 = f1; t1 += 0.25
        }
        return null
    }
}
