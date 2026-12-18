package com.mooncompass

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * Turns a rotation matrix (device -> world East/North/Up, i.e. Android's
 * SensorManager.getRotationMatrixFromVector / getRotationMatrix) into a compass heading.
 *
 * The heading is the azimuth (degrees clockwise from the sensor's north, usually magnetic) of
 * the direction the user is "looking through" the phone:
 *  - when the phone is held up (screen facing the user), that is the direction of the back
 *    camera, i.e. the device's -Z axis;
 *  - when the phone is nearly flat (screen up), it falls back to the direction of the phone's
 *    top edge (+Y), which is what people mean by "ahead" in that posture.
 * The two are blended smoothly so there is no jump while tilting.
 *
 * Using the matrix directly avoids depending on remapCoordinateSystem / getOrientation sign
 * conventions, which differ between postures.
 */
object Heading {
    fun fromRotationMatrix(R: FloatArray): Double = azimuthOfForward(
        R[0].toDouble(), R[1].toDouble(), R[2].toDouble(),
        R[3].toDouble(), R[4].toDouble(), R[5].toDouble(),
        R[6].toDouble(), R[7].toDouble(), R[8].toDouble()
    )

    /** R[r][c] given as r0c0, r0c1, r0c2, r1c0 ... ; columns are the device axes in world coords. */
    fun azimuthOfForward(
        r00: Double, r01: Double, r02: Double,
        r10: Double, r11: Double, r12: Double,
        r20: Double, r21: Double, r22: Double
    ): Double {
        // world vectors (world = East, North, Up)
        // back camera direction = -(device Z axis) = -(column 2)
        val bx = -r02; val by = -r12; val bz = -r22
        // top edge direction = device Y axis = column 1
        val tx = r01; val ty = r11; val tz = r21
        // how "flat" the screen is: |up-component of the screen normal|
        val flat = abs(r22)

        // smoothstep between tilted (0.55) and flat (0.95)
        val u = ((flat - 0.55) / 0.40).coerceIn(0.0, 1.0)
        val s = u * u * (3.0 - 2.0 * u)

        val fx = bx * (1.0 - s) + tx * s
        val fy = by * (1.0 - s) + ty * s
        if (hypot(fx, fy) < 1e-6) {
            // straight up/down: no meaningful horizontal bearing
            return Double.NaN
        }
        var az = atan2(fx, fy) * 180.0 / Math.PI
        if (az < 0) az += 360.0
        return az
    }
}
