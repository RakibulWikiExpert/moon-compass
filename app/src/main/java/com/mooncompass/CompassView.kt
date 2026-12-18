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
 * The sky-dome dial with an observer standing at the centre.
 *
 * The map is egocentric: the top of the screen is "straight ahead", the centre of the dial is
 * the zenith (overhead) and the bright ring is the horizon. Inside the ring is sky, outside the
 * ring is ground. North, East, South and West are painted at their true compass azimuths so the
 * whole sky turns around you as you turn.
 *
 * A little person stands where the observer stands, with compass petals (N/E/S/W), a golden
 * arrow that always points at the Moon, a green arrow to the Qibla (the Kaaba in Makkah) and
 * the Sun. The Moon is drawn at its real azimuth and altitude, with the lit limb facing the Sun.
 *
 * With no compass sensor the dial can be dragged sideways to look around.
 */
class CompassView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    var headingDeg: Double = 0.0
        set(value) { field = value; invalidate() }

    var hasHeading: Boolean = true
    var onManualTurn: ((Double) -> Unit)? = null

    private var snap: SkySnapshot? = null
    private var qibla: Qibla? = null
    private var weather: WeatherInfo? = null
    private var showQibla = true

    /** Distance from the dial centre to the figure's body, as a fraction of the horizon radius. */
    private val bodyFraction = 0.0f

    private val density = resources.displayMetrics.density
    private fun dp(v: Float): Float = v * density
    private fun sp(v: Float): Float = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)

    private val cAccent = Color.parseColor("#7FB2FF")
    private val cMoon = Color.parseColor("#FFF4D6")
    private val cText = Color.parseColor("#EEF2FF")
    private val cMuted = Color.parseColor("#8A97B8")
    private val cRing = Color.parseColor("#2A3A66")
    private val cDim = Color.parseColor("#1B2748")
    private val cQibla = Color.parseColor("#4CE08C")
    private val cGround = Color.parseColor("#0D1530")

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

    fun setSnapshot(s: SkySnapshot) { snap = s; invalidate() }
    fun setQibla(q: Qibla?) { qibla = q; invalidate() }
    fun setWeather(w: WeatherInfo?) { weather = w; invalidate() }
    fun setShowQibla(v: Boolean) { showQibla = v; invalidate() }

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

        // ---- ground disc ----
        fillPaint.color = cGround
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

        // ---- stars (drawn within the dome, hidden by nothing) ----
        for ((sx, sy, sa) in stars) {
            fillPaint.color = Color.argb((sa * 120).toInt(), 210, 224, 255)
            canvas.drawCircle(cx + sx * Rh * 0.96f, cy + sy * Rh * 0.96f, dp(0.9f) * sa, fillPaint)
        }

        // altitude rings at 30 and 60 degrees above the horizon
        strokePaint.color = Color.parseColor("#1E2C55")
        strokePaint.strokeWidth = dp(1f)
        canvas.drawCircle(cx, cy, Rh * (1f - 30f / 90f), strokePaint)
        canvas.drawCircle(cx, cy, Rh * (1f - 60f / 90f), strokePaint)

        // ---- weather veil: clouds or haze inside the dome ----
        val wx = weather
        if (wx != null) {
            val veil = Path().apply { addCircle(cx, cy, Rh - dp(1.5f), Path.Direction.CW) }
            canvas.save()
            canvas.clipPath(veil)
            if (wx.cloudPct > 15) {
                val a = ((wx.cloudPct - 15) / 85f * 0.42f).coerceIn(0f, 0.42f)
                fillPaint.color = Color.argb((a * 255).toInt(), 150, 166, 200)
                canvas.drawCircle(cx, cy, Rh, fillPaint)
            }
            if (wx.hazy) {
                fillPaint.color = Color.argb(46, 210, 190, 150)
                canvas.drawCircle(cx, cy, Rh, fillPaint)
            }
            canvas.restore()
            val wtxt = buildString {
                append("clouds ").append(wx.cloudPct).append('%')
                if (wx.hazy) append("  ·  hazy")
            }
            textPaint.textSize = sp(9f)
            textPaint.color = Color.parseColor("#9FB2D8")
            textPaint.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            canvas.drawText(wtxt, cx, cy - Rh + dp(15f), textPaint)
        }

        // horizon ring + tick pattern in the ground band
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

        // faint cross-hairs on the horizon ring at the true cardinal points
        for (az in intArrayOf(0, 90, 180, 270)) {
            val th = Math.toRadians(az.toDouble() - headingDeg)
            strokePaint.color = if (az == 0) Color.parseColor("#7FB2FF") else Color.parseColor("#3E5290")
            strokePaint.strokeWidth = dp(if (az == 0) 1.6f else 1.1f)
            canvas.drawLine(
                cx + ((Rh - dp(if (az == 0) 9f else 5f)) * sin(th)).toFloat(),
                cy - ((Rh - dp(if (az == 0) 9f else 5f)) * cos(th)).toFloat(),
                cx + ((Rh + dp(9f)) * sin(th)).toFloat(),
                cy - ((Rh + dp(9f)) * cos(th)).toFloat(),
                strokePaint
            )
        }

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

            if (!below) {
                fillPaint.shader = RadialGradient(
                    mx, my, dp(46f),
                    intArrayOf(Color.argb(110, 255, 240, 200), Color.argb(30, 255, 240, 200), Color.TRANSPARENT),
                    floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP
                )
                canvas.drawCircle(mx, my, dp(46f), fillPaint)
                fillPaint.shader = null
            }

            // On this flat sky map the lit limb faces the Sun's marker on screen.
            val (sx, sy) = mapPoint(cx, cy, R, Rh, s.sunAz, s.sunAlt.coerceAtLeast(-30.0))
            var limbAngle = Math.toDegrees(atan2((sx - mx).toDouble(), -(sy - my).toDouble()))
            if (limbAngle < 0) limbAngle += 360.0

            val save = canvas.save()
            if (below) canvas.saveLayerAlpha(mx - rMoon * 2, my - rMoon * 2, mx + rMoon * 2, my + rMoon * 2, 165)
            drawMoonDisc(canvas, mx, my, rMoon, s.illumFraction, limbAngle)
            if (below) canvas.restore()
            canvas.restoreToCount(save)

            if (below) {
                strokePaint.color = Color.parseColor("#55648C")
                strokePaint.strokeWidth = dp(1.2f)
                canvas.drawCircle(mx, my, rMoon + dp(4f), strokePaint)
            }
            val vx = cx - mx; val vy = cy - my
            val vl = kotlin.math.hypot(vx, vy).coerceAtLeast(1f)
            val ux = vx / vl; val uy = vy / vl
            val label = if (below) "MOON (below)" else "MOON"
            textPaint.textSize = sp(10.5f)
            textPaint.color = if (below) Color.parseColor("#B9C3DD") else cMoon
            textPaint.typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            val gap = rMoon + dp(9f)
            if (abs(ux) > 0.35f) {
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

        // ---- the observer, compass petals and pointers ----
        drawObserver(canvas, cx, cy, Rh, s)

        // ---- "where the phone points" marker at the rim ----
        fillPaint.color = cAccent
        val p = Path()
        p.moveTo(cx, cy - R - dp(2f))
        p.lineTo(cx - dp(7f), cy - R - dp(12f))
        p.lineTo(cx + dp(7f), cy - R - dp(12f))
        p.close()
        canvas.drawPath(p, fillPaint)

        // ---- legend ----
        textPaint.textSize = sp(11f)
        textPaint.color = Color.parseColor("#A8B4D0")
        textPaint.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        canvas.drawText(
            "centre = overhead   ·   ring = horizon" + (if (!hasHeading) "   ·   drag to turn" else ""),
            cx, cy + R + dp(22f), textPaint
        )
    }

    // ------------------------------------------------------------------ observer + pointers

    private fun drawObserver(canvas: Canvas, cx: Float, cy: Float, Rh: Float, s: SkySnapshot?) {
        val bx = cx
        val by = cy + Rh * bodyFraction

        // soft dark halo behind the figure so the stars and rings do not clutter it
        fillPaint.shader = RadialGradient(
            bx, by - Rh * 0.02f, Rh * 0.26f,
            intArrayOf(Color.argb(200, 7, 11, 24), Color.argb(150, 7, 11, 24), Color.TRANSPARENT),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawCircle(bx, by - Rh * 0.02f, Rh * 0.26f, fillPaint)
        fillPaint.shader = null

        // slim compass petals under the feet: N is highlighted, the others subtle
        val petalLen = Rh * 0.155f
        val petalHalfW = Rh * 0.030f
        val dirs = doubleArrayOf(0.0, 90.0, 180.0, 270.0)
        for (i in 0 until 4) {
            val th = Math.toRadians(dirs[i] - headingDeg)
            val dx = sin(th); val dy = -cos(th)
            val px = -dy; val py = dx
            val r0 = Rh * 0.105f
            val tipX = (bx + dx * petalLen).toFloat()
            val tipY = (by + dy * petalLen).toFloat()
            val aX = (bx + dx * r0 + px * petalHalfW).toFloat()
            val aY = (by + dy * r0 + py * petalHalfW).toFloat()
            val bX = (bx + dx * r0 - px * petalHalfW).toFloat()
            val bY = (by + dy * r0 - py * petalHalfW).toFloat()
            val pp = Path()
            pp.moveTo(aX, aY); pp.lineTo(tipX, tipY); pp.lineTo(bX, bY); pp.close()
            fillPaint.color = if (i == 0) Color.parseColor("#7FB2FF") else Color.parseColor("#2A3C6C")
            fillPaint.alpha = if (i == 0) 255 else 190
            canvas.drawPath(pp, fillPaint)
            fillPaint.alpha = 255
        }

        // pointers (Moon, Qibla): drawn before the figure so they emerge from behind it
        if (s != null) {
            arrowTo(canvas, bx, by, Math.toRadians(s.moonAz - headingDeg), Rh * 0.62f, cMoon, dp(2.0f), dp(6.5f), s.moonAlt < 0, Rh * 0.10f)
        }
        val q = qibla
        if (showQibla && q != null) {
            arrowTo(canvas, bx, by, Math.toRadians(q.bearingDeg - headingDeg), Rh * 0.44f, cQibla, dp(2.4f), dp(7f), false, Rh * 0.10f)
        }

        // ---- the little person (drawn larger, about 1/3 of the horizon radius tall) ----
        val skin = Color.parseColor("#F6CDA6")
        val shirt = Color.parseColor("#8CBDFF")
        val shirtDark = Color.parseColor("#5B8FE0")
        val pants = Color.parseColor("#33477E")
        val hair = Color.parseColor("#1F2744")

        val yTorsoTop = by - Rh * 0.030f
        val yTorsoBottom = by + Rh * 0.060f
        val yLegBottom = by + Rh * 0.135f
        val legW = Rh * 0.046f
        val legGap = Rh * 0.012f
        val shoulderW = Rh * 0.068f

        // legs
        fillPaint.color = pants
        canvas.drawRoundRect(RectF(bx - legGap - legW, yTorsoBottom - dp(2f), bx - legGap, yLegBottom), legW * 0.42f, legW * 0.42f, fillPaint)
        canvas.drawRoundRect(RectF(bx + legGap, yTorsoBottom - dp(2f), bx + legGap + legW, yLegBottom), legW * 0.42f, legW * 0.42f, fillPaint)
        // shoes
        fillPaint.color = Color.parseColor("#18213D")
        canvas.drawRoundRect(RectF(bx - legGap - legW - dp(2.5f), yLegBottom - dp(3f), bx - legGap + dp(2.5f), yLegBottom + dp(4f)), dp(4f), dp(4f), fillPaint)
        canvas.drawRoundRect(RectF(bx + legGap - dp(2.5f), yLegBottom - dp(3f), bx + legGap + legW + dp(2.5f), yLegBottom + dp(4f)), dp(4f), dp(4f), fillPaint)

        // arms, angled outward, with hands
        val armW = Rh * 0.030f
        val armTop = yTorsoTop + Rh * 0.004f
        val armLen = Rh * 0.085f
        for (side in intArrayOf(-1, 1)) {
            canvas.save()
            val ax = bx + side * (shoulderW + armW * 0.25f)
            canvas.rotate(side * 20f, ax, armTop)
            fillPaint.color = shirtDark
            canvas.drawRoundRect(RectF(ax - armW / 2, armTop, ax + armW / 2, armTop + armLen), armW / 2, armW / 2, fillPaint)
            fillPaint.color = skin
            canvas.drawCircle(ax, armTop + armLen + armW * 0.18f, armW * 0.62f, fillPaint)
            canvas.restore()
        }

        // torso
        fillPaint.color = shirt
        canvas.drawRoundRect(RectF(bx - shoulderW, yTorsoTop, bx + shoulderW, yTorsoBottom + Rh * 0.012f), Rh * 0.030f, Rh * 0.030f, fillPaint)
        // collar
        fillPaint.color = shirtDark
        canvas.drawArc(RectF(bx - Rh * 0.022f, yTorsoTop - Rh * 0.010f, bx + Rh * 0.022f, yTorsoTop + Rh * 0.024f), 0f, 180f, true, fillPaint)

        // neck
        fillPaint.color = skin
        canvas.drawRect(RectF(bx - Rh * 0.016f, yTorsoTop - Rh * 0.020f, bx + Rh * 0.016f, yTorsoTop + dp(1f)), fillPaint)

        // head
        val headR = Rh * 0.072f
        val headCy = yTorsoTop - Rh * 0.020f - headR * 0.86f
        fillPaint.color = skin
        canvas.drawCircle(bx, headCy, headR, fillPaint)
        // ears
        canvas.drawCircle(bx - headR * 0.98f, headCy + headR * 0.10f, headR * 0.17f, fillPaint)
        canvas.drawCircle(bx + headR * 0.98f, headCy + headR * 0.10f, headR * 0.17f, fillPaint)
        // hair cap
        fillPaint.color = hair
        canvas.drawArc(RectF(bx - headR, headCy - headR, bx + headR, headCy + headR), 190f, 160f, true, fillPaint)

        // face: eyes looking up towards where the arrow points, and a smile
        val eyeY = headCy + headR * 0.04f
        val eyeDx = headR * 0.36f
        fillPaint.color = Color.parseColor("#1A2340")
        canvas.drawCircle(bx - eyeDx, eyeY, headR * 0.115f, fillPaint)
        canvas.drawCircle(bx + eyeDx, eyeY, headR * 0.115f, fillPaint)
        fillPaint.color = Color.WHITE
        canvas.drawCircle(bx - eyeDx + headR * 0.035f, eyeY - headR * 0.035f, headR * 0.042f, fillPaint)
        canvas.drawCircle(bx + eyeDx + headR * 0.035f, eyeY - headR * 0.035f, headR * 0.042f, fillPaint)
        strokePaint.color = Color.parseColor("#1A2340")
        strokePaint.strokeWidth = dp(2.0f)
        strokePaint.strokeCap = Paint.Cap.ROUND
        canvas.drawArc(
            RectF(bx - headR * 0.36f, eyeY + headR * 0.14f, bx + headR * 0.36f, eyeY + headR * 0.52f),
            20f, 140f, false, strokePaint
        )
        strokePaint.strokeCap = Paint.Cap.BUTT

        // Qibla label at the arrow tip; the Moon already has its own label out by the disc
        if (showQibla && q != null) {
            val th = Math.toRadians(q.bearingDeg - headingDeg)
            val tipX = bx + sin(th) * Rh * 0.44f
            val tipY = by - cos(th) * Rh * 0.44f
            val lx = tipX - sin(th) * dp(18f)
            val ly = tipY + cos(th) * dp(18f)
            textPaint.textSize = sp(9.5f)
            textPaint.color = cQibla
            textPaint.typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            canvas.drawText("QIBLA", lx.toFloat(), (ly + textPaint.textSize * 0.36f).toFloat(), textPaint)
        }
    }

    /** A slim arrow from the observer's feet in the given screen angle (0 = up, clockwise). */
    private fun arrowTo(
        canvas: Canvas, bx: Float, by: Float, theta: Double, length: Float,
        color: Int, strokeW: Float, headLen: Float, dashed: Boolean, startR: Float
    ) {
        val dx = sin(theta).toFloat(); val dy = -cos(theta).toFloat()
        val tipX = bx + dx * length; val tipY = by + dy * length
        val startX = bx + dx * startR; val startY = by + dy * startR
        strokePaint.color = color
        strokePaint.strokeWidth = strokeW
        strokePaint.alpha = if (dashed) 170 else 255
        strokePaint.pathEffect = if (dashed) android.graphics.DashPathEffect(floatArrayOf(dp(5f), dp(5f)), 0f) else null
        canvas.drawLine(startX, startY, tipX - dx * headLen * 0.8f, tipY - dy * headLen * 0.8f, strokePaint)
        strokePaint.pathEffect = null
        // arrow head
        val px = -dy; val py = dx
        val hw = headLen * 0.62f
        val hp = Path()
        hp.moveTo(tipX, tipY)
        hp.lineTo(tipX - dx * headLen + px * hw, tipY - dy * headLen + py * hw)
        hp.lineTo(tipX - dx * headLen - px * hw, tipY - dy * headLen - py * hw)
        hp.close()
        fillPaint.color = color
        fillPaint.alpha = if (dashed) 170 else 255
        canvas.drawPath(hp, fillPaint)
        fillPaint.alpha = 255
        strokePaint.alpha = 255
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

        canvas.drawCircle(0f, 0f, r, darkPaint)
        strokePaint.color = Color.parseColor("#33436E")
        strokePaint.strokeWidth = dp(1.2f)
        canvas.drawCircle(0f, 0f, r, strokePaint)

        if (k > 0.005) {
            path.reset()
            oval.set(-r, -r, r, r)
            path.arcTo(oval, -90f, 180f)
            if (k >= 0.5) {
                val rx = (r * (2.0 * k - 1.0)).toFloat()
                oval2.set(-rx, -r, rx, r)
                path.arcTo(oval2, 90f, 180f)
            } else {
                val rx = (r * (1.0 - 2.0 * k)).toFloat()
                oval2.set(-rx, -r, rx, r)
                path.arcTo(oval2, 90f, -180f)
            }
            path.close()
            canvas.save()
            val clip = Path()
            clip.addCircle(0f, 0f, r, Path.Direction.CW)
            canvas.clipPath(clip)
            canvas.drawPath(path, litPaint)
            fillPaint.color = Color.argb(26, 150, 140, 120)
            canvas.drawCircle(-r * 0.25f, -r * 0.2f, r * 0.22f, fillPaint)
            canvas.drawCircle(r * 0.1f, r * 0.3f, r * 0.16f, fillPaint)
            canvas.restore()
        }
        canvas.restoreToCount(save)
    }
}
