package com.mooncompass

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.AttributeSet
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * The sky-dome dial.
 *
 * The map is egocentric: the top of the phone is "straight ahead", the centre of the dial is
 * the zenith (overhead) and the inner ring is the horizon. North, East, South and West are
 * painted at their true compass azimuths so the whole sky rotates around you as you turn.
 * The Moon is drawn at its real azimuth and altitude, with the lit limb oriented the way it
 * really looks (towards the Sun), and the Sun is drawn too.
 *
 * When no compass sensor is available the dial can be dragged sideways to look around.
 */
class CompassView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    var headingDeg: Double = 0.0
        set(value) { field = value; invalidate() }

    var hasHeading: Boolean = true
    var onManualTurn: ((Double) -> Unit)? = null

    private var snap: SkySnapshot? = null
    private var snapRefHeading = 0.0

    private val density = resources.displayMetrics.density
    private fun dp(v: Float): Float = v * density
    private fun sp(v: Float): Float = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)

    private val cBg = Color.parseColor("#070B18")
    private val cSurface = Color.parseColor("#101830")
    private val cAccent = Color.parseColor("#7FB2FF")
    private val cMoon = Color.parseColor("#FFF4D6")
    private val cText = Color.parseColor("#EEF2FF")
    private val cMuted = Color.parseColor("#8A97B8")
    private val cRing = Color.parseColor("#2A3A66")
    private val cDim = Color.parseColor("#1B2748")

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        textAlign = Paint.Align.CENTER
    }
    private val litPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cMoon; style = Paint.Style.FILL }
    private val darkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1A2340"); style = Paint.Style.FILL }
    private val path = Path()
    private val oval = RectF()
    private val oval2 = RectF()

    private val stars: List<Triple<Float, Float, Float>> = run {
        val rnd = Random(7)
        List(110) {
            val rr = kotlin.math.sqrt(rnd.nextFloat()) * 0.94f
            val aa = rnd.nextFloat() * Math.PI * 2
            Triple((rr * cos(aa)).toFloat(), (rr * sin(aa)).toFloat(), 0.35f + rnd.nextFloat() * 0.65f)
        }
    }

    private var lastTouchX = 0f

    fun setSnapshot(s: SkySnapshot) {
        snap = s
        invalidate()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (hasHeading) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> { lastTouchX = event.x; return true }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - lastTouchX
                lastTouchX = event.x
                // dragging the sky right turns you left
                val delta = -dx / (width * 0.6) * 360.0
                onManualTurn?.invoke(delta)
                return true
            }
        }
        return true
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2f
        val cy = h / 2f
        val R = min(w, h) / 2f - dp(30f)
        if (R < dp(60f)) return
        val Rh = R * 0.66f // horizon ring radius
        val s = snap

        // ---- stars behind the dome ----
        for ((sx, sy, sa) in stars) {
            fillPaint.color = Color.argb((sa * 120).toInt(), 210, 224, 255)
            canvas.drawCircle(cx + sx * Rh, cy + sy * Rh, dp(0.9f) * sa, fillPaint)
        }

        // ---- outer disc: the ground band (everything beyond the horizon ring) ----
        fillPaint.color = Color.parseColor("#0D1530")
        canvas.drawCircle(cx, cy, R, fillPaint)
        strokePaint.color = cRing
        strokePaint.strokeWidth = dp(1.4f)
        canvas.drawCircle(cx, cy, R, strokePaint)

        // ---- sky dome inside the horizon ring ----
        fillPaint.shader = RadialGradient(
            cx, cy, Rh,
            intArrayOf(Color.parseColor("#16254F"), Color.parseColor("#0D1734"), Color.parseColor("#080D1E")),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, Rh, fillPaint)
        fillPaint.shader = null

        // altitude rings at 30 and 60 degrees above the horizon
        strokePaint.color = Color.parseColor("#1E2C55")
        strokePaint.strokeWidth = dp(1f)
        canvas.drawCircle(cx, cy, Rh * (1f - 30f / 90f), strokePaint)
        canvas.drawCircle(cx, cy, Rh * (1f - 60f / 90f), strokePaint)
        // horizon ring + a small "ground" tick pattern in the band beyond it
        strokePaint.color = Color.parseColor("#5C77C4")
        strokePaint.strokeWidth = dp(1.8f)
        canvas.drawCircle(cx, cy, Rh, strokePaint)
        strokePaint.color = Color.parseColor("#162349")
        strokePaint.strokeWidth = dp(1f)
        for (i in 0 until 72) {
            val a = Math.toRadians(i * 5.0)
            val r0 = Rh + dp(3f)
            val r1 = Rh + dp(9f)
            canvas.drawLine(
                cx + (r0 * sin(a)).toFloat(), cy - (r0 * cos(a)).toFloat(),
                cx + (r1 * sin(a)).toFloat(), cy - (r1 * cos(a)).toFloat(),
                strokePaint
            )
        }
        textPaint.textSize = sp(8f)
        textPaint.color = Color.parseColor("#7E90BC")
        textPaint.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        canvas.drawText("horizon", cx, cy + Rh - dp(4f), textPaint)


        // ---- compass rose: ticks + cardinals, rotated by heading ----
        for (az in 0 until 360 step 15) {
            val theta = Math.toRadians((az - headingDeg))
            val major = az % 90 == 0
            val mid = az % 45 == 0
            val len = if (major) dp(11f) else if (mid) dp(8f) else dp(4.5f)
            val r0 = R - dp(3f)
            val r1 = r0 - len
            strokePaint.color = if (major) cText else if (mid) cMuted else cDim
            strokePaint.strokeWidth = if (major) dp(2f) else dp(1.2f)
            canvas.drawLine(
                cx + (r0 * sin(theta)).toFloat(), cy - (r0 * cos(theta)).toFloat(),
                cx + (r1 * sin(theta)).toFloat(), cy - (r1 * cos(theta)).toFloat(),
                strokePaint
            )
            if (major || mid) {
                val label = when (az) {
                    0 -> "N"; 45 -> "NE"; 90 -> "E"; 135 -> "SE"
                    180 -> "S"; 225 -> "SW"; 270 -> "W"; 315 -> "NW"
                    else -> ""
                }
                textPaint.textSize = if (major) sp(15f) else sp(9.5f)
                textPaint.color = when (az) {
                    0 -> cAccent
                    90, 180, 270 -> cText
                    else -> cMuted
                }
                textPaint.typeface = Typeface.create("sans-serif-medium", if (major) Typeface.BOLD else Typeface.NORMAL)
                val tr = R - dp(if (major) 27f else 21f)
                canvas.drawText(
                    label,
                    cx + (tr * sin(theta)).toFloat(),
                    cy - (tr * cos(theta)).toFloat() + textPaint.textSize * 0.36f,
                    textPaint
                )
            }
        }

        // ---- Sun ----
        if (s != null && s.sunAlt > -30.0) {
            val (mx, my) = mapPoint(cx, cy, R, Rh, s.sunAz, s.sunAlt)
            val below = s.sunAlt < 0
            val a = if (below) 0.35f else 1f
            fillPaint.shader = RadialGradient(
                mx, my, dp(26f),
                intArrayOf(Color.argb((90 * a).toInt(), 255, 190, 90), Color.TRANSPARENT),
                floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
            )
            canvas.drawCircle(mx, my, dp(26f), fillPaint)
            fillPaint.shader = null
            if (below) {
                strokePaint.color = Color.argb(110, 255, 190, 90)
                strokePaint.strokeWidth = dp(1.4f)
                canvas.drawCircle(mx, my, dp(6f), strokePaint)
            } else {
                fillPaint.color = Color.parseColor("#FFC266")
                canvas.drawCircle(mx, my, dp(6.5f), fillPaint)
            }
            textPaint.textSize = sp(9.5f)
            textPaint.color = Color.argb(170, 255, 200, 130)
            textPaint.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            canvas.drawText("SUN", mx, my + dp(17f), textPaint)
        }

        // ---- Moon ----
        if (s != null) {
            val altShown = s.moonAlt.coerceAtLeast(-30.0)
            val (mx, my) = mapPoint(cx, cy, R, Rh, s.moonAz, altShown)
            val below = s.moonAlt < 0
            val rMoon = dp(13f)

            // glow
            if (!below) {
                fillPaint.shader = RadialGradient(
                    mx, my, dp(46f),
                    intArrayOf(Color.argb(110, 255, 240, 200), Color.argb(30, 255, 240, 200), Color.TRANSPARENT),
                    floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP
                )
                canvas.drawCircle(mx, my, dp(46f), fillPaint)
                fillPaint.shader = null
            }

            // On this flat sky map the lit limb should simply face the Sun's marker on screen,
            // which is both the honest projection of the geometry and always looks right.
            val (sx, sy) = mapPoint(cx, cy, R, Rh, s.sunAz, s.sunAlt.coerceAtLeast(-30.0))
            var limbAngle = Math.toDegrees(
                atan2((sx - mx).toDouble(), (sy - my).toDouble().let { -(it) })
            )
            if (limbAngle < 0) limbAngle += 360.0

            val save = canvas.save()
            if (below) canvas.saveLayerAlpha(mx - rMoon * 2, my - rMoon * 2, mx + rMoon * 2, my + rMoon * 2, 165)
            drawMoonDisc(canvas, mx, my, rMoon, s.illumFraction, limbAngle)
            if (below) canvas.restore()
            canvas.restoreToCount(save)

            // a small marker ring when the Moon is not up, so it is easy to spot underground
            if (below) {
                strokePaint.color = Color.parseColor("#55648C")
                strokePaint.strokeWidth = dp(1.2f)
                canvas.drawCircle(mx, my, rMoon + dp(4f), strokePaint)
            }
            // label placed on the side facing the centre of the sky, so it never collides with
            // the cardinal labels that live near the rim
            val vx = cx - mx; val vy = cy - my
            val vl = kotlin.math.hypot(vx, vy).coerceAtLeast(1f)
            val ux = vx / vl; val uy = vy / vl
            val label = if (below) "MOON (below)" else "MOON"
            textPaint.textSize = sp(10.5f)
            textPaint.color = if (below) Color.parseColor("#B9C3DD") else cMoon
            textPaint.typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            val gap = rMoon + dp(9f)
            if (kotlin.math.abs(ux) > 0.35f) {
                // label sits beside the disc, reaching inwards, never on top of it
                textPaint.textAlign = if (ux < 0) Paint.Align.RIGHT else Paint.Align.LEFT
                val lx = mx + ux * gap
                val ly = my + uy * gap * 0.4f
                canvas.drawText(label, lx, ly + textPaint.textSize * 0.36f, textPaint)
                textPaint.textAlign = Paint.Align.CENTER
            } else {
                val lx = mx
                val ly = if (uy < 0) my - gap - dp(2f) else my + gap + textPaint.textSize + dp(2f)
                canvas.drawText(label, lx, ly, textPaint)
            }
        }

        // ---- 'where the phone points' pointer ----
        fillPaint.color = cAccent
        val p = Path()
        p.moveTo(cx, cy - R - dp(2f))
        p.lineTo(cx - dp(7f), cy - R - dp(12f))
        p.lineTo(cx + dp(7f), cy - R - dp(12f))
        p.close()
        canvas.drawPath(p, fillPaint)

        // ---- legend (below the rim, clear of the S label) ----
        textPaint.textSize = sp(11f)
        textPaint.color = Color.parseColor("#A8B4D0")
        textPaint.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        canvas.drawText(
            "centre = overhead   ·   ring = horizon" + (if (!hasHeading) "   ·   drag to turn" else ""),
            cx, cy + R + dp(22f), textPaint
        )
    }

    /** Maps azimuth/altitude (degrees) to screen coordinates on the dome dial. */
    private fun mapPoint(cx: Float, cy: Float, R: Float, Rh: Float, azDeg: Double, altDeg: Double): Pair<Float, Float> {
        val r = if (altDeg >= 0) {
            Rh * (1f - (altDeg / 90.0).toFloat())
        } else {
            val t = min(1.0, -altDeg / 30.0).toFloat()
            Rh + (R - Rh - dp(10f)) * t
        }
        val theta = Math.toRadians(azDeg - headingDeg)
        // The dial matches what you see when you face [headingDeg]: straight ahead is up on
        // the screen, right is to your right, the centre is overhead and the horizon is the ring.
        return Pair((cx + r * sin(theta)).toFloat(), (cy - r * cos(theta)).toFloat())
    }

    /**
     * Draws a Moon disc at (x, y) with [litFraction] of it lit. [limbAngleDeg] is the screen
     * direction of the bright limb measured clockwise from 'up'.
     */
    private fun drawMoonDisc(canvas: Canvas, x: Float, y: Float, r: Float, litFraction: Double, limbAngleDeg: Double) {
        val k = litFraction.coerceIn(0.0, 1.0)
        val save = canvas.save()
        canvas.translate(x, y)
        canvas.rotate((limbAngleDeg - 90.0).toFloat())

        // dark body + outline
        canvas.drawCircle(0f, 0f, r, darkPaint)
        strokePaint.color = Color.parseColor("#33436E")
        strokePaint.strokeWidth = dp(1.2f)
        canvas.drawCircle(0f, 0f, r, strokePaint)

        // lit crescent / gibbous / full
        if (k > 0.005) {
            path.reset()
            oval.set(-r, -r, r, r)
            // lit limb: right half of the disc, top -> right -> bottom
            path.arcTo(oval, -90f, 180f)
            if (k >= 0.5) {
                val rx = (r * (2.0 * k - 1.0)).toFloat()
                oval2.set(-rx, -r, rx, r)
                // terminator: bottom -> left -> top
                path.arcTo(oval2, 90f, 180f)
            } else {
                val rx = (r * (1.0 - 2.0 * k)).toFloat()
                oval2.set(-rx, -r, rx, r)
                // terminator: bottom -> right -> top (lit sliver on the right)
                path.arcTo(oval2, 90f, -180f)
            }
            path.close()
            canvas.save()
            val clip = Path()
            clip.addCircle(0f, 0f, r, Path.Direction.CW)
            canvas.clipPath(clip)
            canvas.drawPath(path, litPaint)
            // subtle crater mottling for charm
            fillPaint.color = Color.argb(26, 150, 140, 120)
            canvas.drawCircle(-r * 0.25f, -r * 0.2f, r * 0.22f, fillPaint)
            canvas.drawCircle(r * 0.1f, r * 0.3f, r * 0.16f, fillPaint)
            canvas.restore()
        }
        canvas.restoreToCount(save)
    }
}
