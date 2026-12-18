package com.mooncompass

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * World Magnetic Model 2025 declination (magnetic north vs true north).
 *
 * Spherical-harmonic synthesis following the NOAA/NCEI WMM2025 technical report and the
 * MIT-licensed `geomagnetism` JavaScript port (naturalatlas/geomagnetism). Accuracy of the
 * declination is about 1/3 degree, which is ample for correcting a phone's magnetometer.
 */
internal object GeomagDeclination {

    // WGS-84 ellipsoid and WMM reference radius
    private const val A = 6378.137
    private const val B = 6356.7523142
    private const val RE = 6371.2
    private val EPSSQ: Double = 1.0 - (B * B) / (A * A)

    /**
     * Returns magnetic declination in degrees (east positive) at the given geodetic position
     * and instant. [year] is the decimal year, e.g. 2026.96.
     */
    fun declination(latDeg: Double, lonDeg: Double, heightKm: Double, year: Double): Double {
        val dyear = year - Wmm2025.EPOCH
        val nMax = Wmm2025.N_MAX
        val g = DoubleArray(Wmm2025.G.size)
        val h = DoubleArray(Wmm2025.H.size)
        for (n in 1..nMax) for (m in 0..n) {
            val i = n * (n + 1) / 2 + m
            g[i] = Wmm2025.G[i] + dyear * Wmm2025.DG[i]
            h[i] = Wmm2025.H[i] + dyear * Wmm2025.DH[i]
        }

        // geodetic -> geocentric spherical
        val phiD = latDeg * Math.PI / 180.0
        val sinlat = sin(phiD); val coslat = cos(phiD)
        val rc = A / sqrt(1.0 - EPSSQ * sinlat * sinlat)
        val xp = (rc + heightKm) * coslat
        val zp = (rc * (1.0 - EPSSQ) + heightKm) * sinlat
        val r = sqrt(xp * xp + zp * zp)
        val phigDeg = 180.0 / Math.PI * asin(zp / r)
        val phi = phigDeg * Math.PI / 180.0
        val lon = lonDeg * Math.PI / 180.0

        // harmonic variables
        val cosL = cos(lon); val sinL = sin(lon)
        val cosM = DoubleArray(nMax + 1); val sinM = DoubleArray(nMax + 1)
        cosM[0] = 1.0; sinM[0] = 0.0
        if (nMax >= 1) { cosM[1] = cosL; sinM[1] = sinL }
        for (m in 2..nMax) {
            cosM[m] = cosM[m - 1] * cosL - sinM[m - 1] * sinL
            sinM[m] = cosM[m - 1] * sinL + sinM[m - 1] * cosL
        }
        val ratio = RE / r
        val relPower = DoubleArray(nMax + 1)
        relPower[0] = ratio * ratio
        for (n in 1..nMax) relPower[n] = relPower[n - 1] * ratio

        // Schmidt semi-normalized associated Legendre functions (WMM "PcupLow", n <= 16)
        val x = sin(phi)
        val z = sqrt((1.0 - x) * (1.0 + x))
        val numTerms = (nMax + 1) * (nMax + 2) / 2
        val pcup = DoubleArray(numTerms)
        val dpcup = DoubleArray(numTerms)
        val sn = DoubleArray(numTerms)
        pcup[0] = 1.0
        sn[0] = 1.0
        for (n in 1..nMax) {
            for (m in 0..n) {
                val i = n * (n + 1) / 2 + m
                if (n == m) {
                    val i1 = (n - 1) * n / 2 + m - 1
                    pcup[i] = z * pcup[i1]
                    dpcup[i] = z * dpcup[i1] + x * pcup[i1]
                } else if (n == 1 && m == 0) {
                    val i1 = (n - 1) * n / 2 + m
                    pcup[i] = x * pcup[i1]
                    dpcup[i] = x * dpcup[i1] - z * pcup[i1]
                } else {
                    val i1 = (n - 2) * (n - 1) / 2 + m
                    val i2 = (n - 1) * n / 2 + m
                    if (m > n - 2) {
                        pcup[i] = x * pcup[i2]
                        dpcup[i] = x * dpcup[i2] - z * pcup[i2]
                    } else {
                        val k = ((n - 1.0) * (n - 1.0) - m * m) / ((2.0 * n - 1.0) * (2.0 * n - 3.0))
                        pcup[i] = x * pcup[i2] - k * pcup[i1]
                        dpcup[i] = x * dpcup[i2] - z * pcup[i2] - k * dpcup[i1]
                    }
                }
            }
        }
        for (n in 1..nMax) {
            val i0 = n * (n + 1) / 2
            val i1 = (n - 1) * n / 2
            sn[i0] = sn[i1] * (2.0 * n - 1.0) / n
            for (m in 1..n) {
                val i = n * (n + 1) / 2 + m
                val im = n * (n + 1) / 2 + m - 1
                sn[i] = sn[im] * sqrt(((n - m + 1.0) * (if (m == 1) 2.0 else 1.0)) / (n + m))
            }
        }
        for (n in 1..nMax) {
            for (m in 0..n) {
                val i = n * (n + 1) / 2 + m
                pcup[i] *= sn[i]
                dpcup[i] *= -sn[i]
            }
        }

        // field components in spherical geocentric frame
        var bx = 0.0
        var by = 0.0
        var bz = 0.0
        val cosPhi = cos(phi)
        for (n in 1..nMax) {
            for (m in 0..n) {
                val i = n * (n + 1) / 2 + m
                val gnm = g[i]; val hnm = h[i]
                val par = gnm * cosM[m] + hnm * sinM[m]
                bz -= relPower[n] * par * (n + 1) * pcup[i]
                by += relPower[n] * (gnm * sinM[m] - hnm * cosM[m]) * m * pcup[i]
                bx -= relPower[n] * par * dpcup[i]
            }
        }
        if (kotlin.math.abs(cosPhi) > 1e-10) {
            by /= cosPhi
        } else {
            // near the poles: by is computed via the limiting form
            by = 0.0
            var sq1 = 1.0
            val pcupS = DoubleArray(nMax + 1)
            pcupS[0] = 1.0
            val sinPhi = x
            for (n in 1..nMax) {
                val i = n * (n + 1) / 2 + 1
                val sq2 = sq1 * (2.0 * n - 1.0) / n
                val sq3 = sq2 * sqrt(2.0 * n / (n + 1.0))
                sq1 = sq2
                pcupS[n] = if (n == 1) pcupS[n - 1] else {
                    val k = ((n - 1.0) * (n - 1.0) - 1.0) / ((2.0 * n - 1.0) * (2.0 * n - 3.0))
                    sinPhi * pcupS[n - 1] - k * pcupS[n - 2]
                }
                by += relPower[n] * (g[i] * sinM[1] - h[i] * cosM[1]) * pcupS[n] * sq3
            }
        }

        // rotate from spherical to geodetic frame
        val psi = (phigDeg - latDeg) * Math.PI / 180.0
        val bxg = bx * cos(psi) - bz * sin(psi)
        val byg = by
        // magnetic declination: east-positive angle from true north to magnetic north
        return 180.0 / Math.PI * atan2(byg, bxg)
    }

    /** Decimal year (e.g. 2026.96) from milliseconds since the Unix epoch, UT. */
    fun decimalYear(epochMillis: Long): Double {
        val cal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
        cal.timeInMillis = epochMillis
        val year = cal.get(java.util.Calendar.YEAR)
        val start = java.util.GregorianCalendar(java.util.TimeZone.getTimeZone("UTC")).apply {
            clear(); set(year, java.util.Calendar.JANUARY, 1)
        }.timeInMillis
        val end = java.util.GregorianCalendar(java.util.TimeZone.getTimeZone("UTC")).apply {
            clear(); set(year + 1, java.util.Calendar.JANUARY, 1)
        }.timeInMillis
        return year + (epochMillis - start).toDouble() / (end - start).toDouble()
    }
}
