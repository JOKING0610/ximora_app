package com.joking.jstudio_app.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.SystemClock
import android.view.Choreographer
import android.view.View
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

enum class EmotionBallState { IDLE, THINKING, SEARCHING, REPLYING, LISTENING, SLEEPING }

enum class EmotionBallOneShot { WAKE, DONE, ERROR, CLICK }

class EmotionBallView(
    context: Context,
    private val ballDiameterDp: Float = BallStyle.BALL_DIAMETER_DP,
) : View(context) {

    private val density = resources.displayMetrics.density

    private val creamColor = BallStyle.BODY_COLOR.toInt()
    private val eyeColor = BallStyle.EYE_COLOR.toInt()
    private val errorRed = 0xFFE25B5B.toInt()
    private val badgeBlue = 0xFF2563EB.toInt()
    private val starGold = 0xFFD8BD82.toInt()
    private val confettiColors = intArrayOf(
        0xFF2563EB.toInt(), 0xFF0EA5E9.toInt(), 0xFF3FBE86.toInt(),
        0xFF5B9CFF.toInt(), 0xFF8AB4FF.toInt(), 0xFF35C3BD.toInt(),
    )


    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = eyeColor
    }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ribbonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val confettiPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = badgeBlue
    }
    private val zPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFA8A296.toInt()
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD_ITALIC)
        textAlign = Paint.Align.CENTER
    }

    private val bodyPath = Path()
    private var bodyPathReady = false
    private var bodyPathD = -1f

    private var bodyShader: RadialGradient? = null
    private var bodyShaderD = -1f
    private var bodyShaderColor = 0

    private var shadowShader: RadialGradient? = null
    private var shadowShaderR = -1f

    private val eyeRect = RectF()
    private val ribbonPath = Path()
    private val starPath = buildStarPath()

    private val confetti = ArrayList<ConfettiParticle>(64)


    private var baseState = EmotionBallState.IDLE

    private var gazeX = 0f
    private var gazeY = 0f
    private var tiltDeg = 0f
    private var breatheAmp = 0.012f
    private var breathePeriodMs = 3600f
    private var orbitAmt = 0f
    private var orbitPeriodSec = 1.5f
    private var orbitPhase = 0f
    private val orbitDirection = if (Random.nextBoolean()) 1f else -1f
    private var orbitHue = Random.nextFloat() * 360f
    private val orbitHueSpan = randomRange(-95f, 95f)
    private var eyeOpenSmoothed = 1f
    private var sleepAmt = 0f
    private var eyePulseSmoothed = 0f
    private var bobAmt = 0f
    private var bobOffsetPx = 0f


    private var blinking = false
    private var blinkStartMs = 0L
    private var blinkOpen = 1f
    private var nextBlinkMs = 0L


    private var oneShot: EmotionBallOneShot? = null
    private var oneShotStartMs = 0L
    private var confettiPending = false
    private var wakeOpen = -1f
    private var wakeBodyScale = 1f
    private var clickEyePulse = 0f
    private var clickLift = 0f
    private var doneLift = 0f
    private var errorShakeX = 0f
    private var displayBodyColor = 0


    private var dragging = false
    private var dragNx = 0f
    private var dragNy = 0f
    private var dragFactor = 0f
    private var dragReleaseStartMs = 0L
    private var dragMagnitude = 0f
    private var dragAngleDeg = 0f
    private var dragGazeX = 0f
    private var dragGazeY = 0f


    private var idleBounceStartMs = -1L
    private var nextIdleBounceAtMs = 0L
    private var idleLift = 0f
    private var idleSquashX = 0f
    private var idleSquashY = 0f


    private var unread = false


    private var animationEnabled = true
    private var frameScheduled = false
    private var lastFrameNanos = 0L
    private var frameNowMs = SystemClock.uptimeMillis()

    private var settleUntilMs = 0L

    private val frameCallback = Choreographer.FrameCallback { frameTimeNanos ->
        frameScheduled = false
        if (animationEnabled && isAttachedToWindow) {
            val dt = if (lastFrameNanos == 0L) {
                1f / 60f
            } else {
                ((frameTimeNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
            }
            lastFrameNanos = frameTimeNanos
            step(dt)
            invalidate()
            scheduleNextFrame()
        }
    }

    init {
        val now = SystemClock.uptimeMillis()
        nextBlinkMs = now + randomBlinkDelayMs()
        nextIdleBounceAtMs = now + randomRange(9000f, 18000f).toLong()
        displayBodyColor = creamColor
    }


    fun setBaseState(state: EmotionBallState) {
        if (baseState == state) return
        baseState = state
        val now = SystemClock.uptimeMillis()
        settleUntilMs = now + 900L

        if (state == EmotionBallState.SLEEPING) {
            blinking = false
            blinkOpen = 1f
        } else {
            nextBlinkMs = now + randomBlinkDelayMs()
        }

        if (state == EmotionBallState.IDLE) {
            idleBounceStartMs = -1L
            nextIdleBounceAtMs = now + randomRange(9000f, 18000f).toLong()
        } else {
            idleBounceStartMs = -1L
        }

        invalidate()
        scheduleFrame()
    }

    fun playOneShot(effect: EmotionBallOneShot) {
        oneShot = effect
        oneShotStartMs = SystemClock.uptimeMillis()
        if (effect == EmotionBallOneShot.DONE) confettiPending = true
        invalidate()
        scheduleFrame()
    }

    fun setDragging(dragging: Boolean, lookX: Float, lookY: Float) {
        if (dragging) {
            this.dragging = true
            dragNx = normalizeUnit(lookX)
            dragNy = normalizeUnit(lookY)
        } else if (this.dragging) {
            this.dragging = false
            dragReleaseStartMs = SystemClock.uptimeMillis()
        }
        invalidate()
        scheduleFrame()
    }

    fun setUnread(unread: Boolean) {
        if (this.unread == unread) return
        this.unread = unread
        invalidate()
    }

    fun release() {
        animationEnabled = false
        cancelFrame()
        confetti.clear()
    }


    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        animationEnabled = true
        lastFrameNanos = 0L
        scheduleFrame()
    }

    override fun onDetachedFromWindow() {
        cancelFrame()
        super.onDetachedFromWindow()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == VISIBLE) scheduleFrame() else cancelFrame()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility == VISIBLE) scheduleFrame() else cancelFrame()
    }

    private fun scheduleFrame() {
        scheduleNextFrame()
    }

    private fun scheduleNextFrame() {
        if (!animationEnabled || frameScheduled || !isAttachedToWindow) return
        frameScheduled = true
        val choreo = Choreographer.getInstance()
        val delayMs = when {
            needsVsyncFrames() || SystemClock.uptimeMillis() < settleUntilMs -> 0L
            baseState == EmotionBallState.SLEEPING -> 320L
            baseState == EmotionBallState.IDLE -> 150L
            else -> 33L
        }
        if (delayMs == 0L) choreo.postFrameCallback(frameCallback)
        else choreo.postFrameCallbackDelayed(frameCallback, delayMs)
    }

    private fun needsVsyncFrames(): Boolean {
        if (oneShot != null || confettiPending || confetti.isNotEmpty()) return true
        if (dragging || dragFactor > 0f) return true
        if (blinking || idleBounceStartMs >= 0L) return true
        return false
    }

    private fun cancelFrame() {
        frameScheduled = false
        Choreographer.getInstance().removeFrameCallback(frameCallback)
    }

    private fun step(dt: Float) {
        val now = SystemClock.uptimeMillis()
        frameNowMs = now
        val diameter = diameterPx()
        val target = targetPose(diameter, now)

        gazeX = approach(gazeX, target.gazeX, 10f, dt)
        gazeY = approach(gazeY, target.gazeY, 10f, dt)
        tiltDeg = approach(tiltDeg, target.tiltDeg, 6f, dt)
        breatheAmp = approach(breatheAmp, target.breatheAmp, 6f, dt)
        breathePeriodMs = approach(breathePeriodMs, target.breathePeriodMs, 5f, dt)
        orbitAmt = approach(orbitAmt, target.orbitAmt, 8f, dt)
        orbitPeriodSec = approach(orbitPeriodSec, target.orbitPeriodMs / 1000f, 5f, dt)
        eyeOpenSmoothed = approach(eyeOpenSmoothed, target.openness, 7f, dt)
        sleepAmt = approach(sleepAmt, target.sleepAmt, 7f, dt)
        eyePulseSmoothed = approach(eyePulseSmoothed, target.eyePulse, 12f, dt)
        bobAmt = approach(bobAmt, target.bobAmt, 9f, dt)

        bobOffsetPx = bobAmt * sin(TAU * phase01(now, 680f))

        updateBlink(now)
        updateOneShot(now, diameter)
        updateDrag(now, diameter)
        updateIdleBounce(now, diameter)

        if (orbitAmt > 0.01f) {
            orbitPhase = (orbitPhase + dt * orbitDirection * TAU /
                orbitPeriodSec.coerceAtLeast(0.4f)) % TAU
            orbitHue = (orbitHue + dt * 24f) % 360f
        }

        if (confettiPending && width > 0 && height > 0) {
            confettiPending = false
            spawnConfetti(diameter)
        }
        updateConfetti(dt, diameter)
    }

    private fun targetPose(d: Float, now: Long): TargetPose {
        var gx = 0f
        var gy = 0f
        var tilt = 0f
        var amp = 0.012f
        var period = 3600f
        var orbit = 0f
        var orbitPeriod = 1500f
        var openness = 1f
        var sleep = 0f
        var eyePulse = 0f
        var bob = 0f

        when (baseState) {
            EmotionBallState.IDLE -> {
                gx = 0.06f * d * tanh(2.8f * sin(TAU * phase01(now, 4800f)))
                gy = 0.02f * d * sin(TAU * phase01(now, 4100f) + 1.1f)
            }
            EmotionBallState.THINKING -> {
                gx = 0.05f * d * sin(TAU * phase01(now, 2600f))
                gy = -0.06f * d + 0.02f * d * sin(TAU * phase01(now, 2600f))
                tilt = -3f
                amp = 0.010f
                orbit = 1f
                orbitPeriod = 1500f
            }
            EmotionBallState.SEARCHING -> {
                val p = phase01(now, 700f)
                gx = 0.11f * d * if (p < 0.5f) p * 4f - 1f else 3f - p * 4f
                gy = 0.03f * d * sin(TAU * phase01(now, 900f))
                amp = 0.006f
                orbit = 1f
                orbitPeriod = 750f
            }
            EmotionBallState.REPLYING -> {
                gx = 0.02f * d * sin(TAU * phase01(now, 2600f))
                gy = -0.01f * d + 0.02f * d * sin(TAU * phase01(now, 680f))
                amp = 0.008f
                eyePulse = 0.05f * (1f - cos(TAU * phase01(now, 680f)))
                bob = 0.02f * d
            }
            EmotionBallState.LISTENING -> {
                gy = 0.06f * d * sin(TAU * phase01(now, 2200f))
                amp = 0.004f
            }
            EmotionBallState.SLEEPING -> {
                gy = 0.012f * d * sin(TAU * phase01(now, 5400f))
                tilt = -2f
                amp = 0.018f
                period = 5400f
                openness = 0.1f
                sleep = 1f
            }
        }
        return TargetPose(gx, gy, tilt, amp, period, orbit, orbitPeriod, openness, sleep, eyePulse, bob)
    }

    private fun updateBlink(now: Long) {
        if (baseState == EmotionBallState.SLEEPING) {
            blinking = false
            blinkOpen = 1f
            return
        }
        if (blinking) {
            val p = (now - blinkStartMs).toFloat() / BLINK_DURATION_MS
            if (p >= 1f) {
                blinking = false
                blinkOpen = 1f
                nextBlinkMs = now + randomBlinkDelayMs()
            } else {
                blinkOpen = 1f - 0.94f * sin(PI.toFloat() * p)
            }
        } else if (now >= nextBlinkMs) {
            blinking = true
            blinkStartMs = now
        }
    }

    private fun updateOneShot(now: Long, d: Float) {
        wakeOpen = -1f
        wakeBodyScale = 1f
        clickEyePulse = 0f
        clickLift = 0f
        doneLift = 0f
        errorShakeX = 0f
        displayBodyColor = creamColor

        val shot = oneShot ?: return
        val elapsed = now - oneShotStartMs

        when (shot) {
            EmotionBallOneShot.WAKE -> {
                if (elapsed >= WAKE_DURATION_MS) {
                    oneShot = null
                } else {
                    val e = easeOutCubic(elapsed / WAKE_DURATION_MS.toFloat())
                    wakeOpen = 0.05f + 0.95f * e
                    wakeBodyScale = 0.92f + 0.08f * e
                }
            }
            EmotionBallOneShot.CLICK -> {
                if (elapsed >= CLICK_DURATION_MS) {
                    oneShot = null
                } else {
                    val p = elapsed / CLICK_DURATION_MS.toFloat()
                    val wave = sin(PI.toFloat() * p)
                    clickEyePulse = 0.10f * wave
                    clickLift = -3f * density * wave
                }
            }
            EmotionBallOneShot.DONE -> {
                if (elapsed >= BOUNCE_TOTAL_MS) {
                    oneShot = null
                } else {
                    doneLift = -bounceHeight(elapsed, d)
                }
            }
            EmotionBallOneShot.ERROR -> {
                displayBodyColor = errorColorAt(elapsed)
                val decay = (1f - (elapsed / 700f).coerceIn(0f, 1f))
                errorShakeX = (sin(elapsed * 0.06f) + 0.35f * sin(elapsed * 0.143f)) *
                    2.4f * density * decay
                if (elapsed >= ERROR_TOTAL_MS) {
                    oneShot = null
                    displayBodyColor = creamColor
                }
            }
        }
    }

    private fun updateDrag(now: Long, d: Float) {
        if (dragging) {
            dragFactor = 1f
        } else if (dragFactor > 0f) {
            val p = (now - dragReleaseStartMs) / 300f
            dragFactor = if (p >= 1f) 0f else 1f - easeOutCubic(p)
        }

        dragMagnitude = min(1f, hypot(dragNx, dragNy)) * dragFactor
        dragAngleDeg = atan2(dragNy, dragNx) * 180f / PI.toFloat()
        dragGazeX = dragNx * dragFactor * 0.16f * d
        dragGazeY = dragNy * dragFactor * 0.10f * d
    }

    private fun updateIdleBounce(now: Long, d: Float) {
        idleLift = 0f
        idleSquashX = 0f
        idleSquashY = 0f
        if (baseState != EmotionBallState.IDLE || dragging) {
            idleBounceStartMs = -1L
            return
        }
        if (idleBounceStartMs < 0L) {
            if (now >= nextIdleBounceAtMs) {
                idleBounceStartMs = now
                nextIdleBounceAtMs = now + randomRange(9000f, 18000f).toLong()
            }
            return
        }
        val elapsed = now - idleBounceStartMs
        if (elapsed >= IDLE_BOUNCE_MS) {
            idleBounceStartMs = -1L
            return
        }
        val p = elapsed / IDLE_BOUNCE_MS.toFloat()
        val wave = sin(PI.toFloat() * p)
        idleLift = -0.06f * d * wave
        idleSquashX = 0.04f * wave
        idleSquashY = 0.05f * wave
    }

    private fun randomBlinkDelayMs(): Long {
        val lo: Long
        val hi: Long
        when (baseState) {
            EmotionBallState.IDLE -> { lo = 4000L; hi = 9000L }
            EmotionBallState.THINKING -> { lo = 3500L; hi = 7000L }
            EmotionBallState.SEARCHING -> { lo = 1600L; hi = 4000L }
            EmotionBallState.REPLYING -> { lo = 5000L; hi = 9000L }
            EmotionBallState.LISTENING -> { lo = 3000L; hi = 7000L }
            EmotionBallState.SLEEPING -> { lo = 4000L; hi = 9000L }
        }
        return lo + (Random.nextFloat() * (hi - lo).toFloat()).toLong()
    }


    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        canvas.save()
        canvas.clipRect(0f, 0f, w, h)

        val d = diameterPx()
        val r = d * 0.5f
        val cx = w * 0.5f
        val cy = h * 0.5f
        val now = frameNowMs

        val lift = idleLift + doneLift + clickLift + bobOffsetPx
        val shakeX = errorShakeX
        val tilt = tiltDeg
        val breatheScale = 1f + breatheAmp * sin(TAU * phase01(now, breathePeriodMs))
        val wakeScale = wakeBodyScale

        val bodySx = breatheScale * wakeScale *
            (1f + 0.07f * dragMagnitude + idleSquashX)
        val bodySy = breatheScale * wakeScale *
            (1f - 0.05f * dragMagnitude - idleSquashY)

        ensureBodyPath(d)
        ensureBodyShader(d, displayBodyColor)

        drawShadow(canvas, cx + shakeX, cy + r * 0.62f + lift * 0.3f, r)

        val orbitVisible = orbitAmt > 0.02f && bodyShader != null
        if (orbitVisible) prepareOrbit(r)

        if (orbitVisible) {
            canvas.save()
            canvas.translate(cx + shakeX, cy + lift)
            canvas.rotate(tilt)
            canvas.scale(breatheScale * wakeScale, breatheScale * wakeScale)
            drawRibbon(canvas, front = false)
            canvas.restore()
        }

        canvas.save()
        canvas.translate(cx + shakeX, cy + lift)
        canvas.rotate(tilt)
        if (dragMagnitude > 0.001f) {
            canvas.rotate(dragAngleDeg)
            canvas.scale(bodySx, bodySy)
            canvas.rotate(-dragAngleDeg)
        } else {
            canvas.scale(bodySx, bodySy)
        }
        bodyPaint.shader = bodyShader
        canvas.drawPath(bodyPath, bodyPaint)
        canvas.restore()

        canvas.save()
        canvas.translate(cx + shakeX, cy + lift)
        canvas.rotate(tilt)
        canvas.scale(breatheScale * wakeScale, breatheScale * wakeScale)
        drawEyes(canvas, d, r)
        canvas.restore()

        if (orbitVisible) {
            canvas.save()
            canvas.translate(cx + shakeX, cy + lift)
            canvas.rotate(tilt)
            canvas.scale(breatheScale * wakeScale, breatheScale * wakeScale)
            drawRibbon(canvas, front = true)
            canvas.restore()
        }

        drawConfetti(canvas)
        drawZzz(canvas, cx, cy + lift, r)
        drawBadge(canvas, w)

        canvas.restore()
    }

    private fun drawShadow(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        ensureShadowShader(r)
        shadowPaint.shader = shadowShader
        canvas.save()
        canvas.translate(cx, cy)
        canvas.scale(1f, 0.34f)
        canvas.drawCircle(0f, 0f, r * 0.95f, shadowPaint)
        canvas.restore()
    }

    private fun drawEyes(canvas: Canvas, d: Float, r: Float) {
        val baseOpen = if (wakeOpen >= 0f) {
            wakeOpen
        } else {
            (eyeOpenSmoothed * blinkOpen).coerceIn(0.02f, 1.2f)
        }
        val pulse = 1f + eyePulseSmoothed + clickEyePulse
        val radius = d * BallStyle.EYE_DIAMETER_RATIO * 0.5f * pulse
        val halfGap = d * BallStyle.EYE_CENTER_GAP_RATIO * 0.5f
        val eyeY = -r + d * BallStyle.EYE_CENTER_Y_RATIO
        val gx = gazeX + dragGazeX
        val gy = gazeY + dragGazeY

        for (side in -1..1 step 2) {
            val ex = side * halfGap + gx
            val ey = eyeY + gy
            val ry = radius * baseOpen
            eyeRect.set(ex - radius, ey - ry, ex + radius, ey + ry)
            canvas.drawOval(eyeRect, eyePaint)
        }
    }

    private fun drawRibbon(canvas: Canvas, front: Boolean) {
        ribbonPath.reset()
        var i = 0
        var any = false
        var headIncluded = false
        var tailIncluded = false

        while (i < ORBIT_POINTS) {
            val isFront = orbitPz[i] >= 0f
            if (isFront != front) {
                i++
                continue
            }
            val start = i
            while (i + 1 < ORBIT_POINTS && (orbitPz[i + 1] >= 0f) == isFront) i++
            val end = i
            val a = maxOf(0, start - 1)
            val b = minOf(ORBIT_POINTS - 1, end + 1)
            if (b > a) {
                appendRibbonSegment(a, b)
                any = true
                if (b == ORBIT_POINTS - 1) headIncluded = true
                if (a == 0) tailIncluded = true
            }
            i++
        }

        if (!any) return

        val x1 = orbitPx[0]
        val y1 = orbitPy[0]
        val x2 = orbitPx[ORBIT_POINTS - 1]
        val y2 = orbitPy[ORBIT_POINTS - 1]
        if (absF(x2 - x1) < 0.01f && absF(y2 - y1) < 0.01f) return

        ribbonPaint.shader = LinearGradient(
            x1, y1, x2, y2, orbitStops,
            floatArrayOf(0f, 0.25f, 0.5f, 0.75f, 1f), Shader.TileMode.CLAMP,
        )
        ribbonPaint.alpha = 255
        canvas.drawPath(ribbonPath, ribbonPaint)

        ribbonPaint.shader = null
        if (headIncluded) {
            ribbonPaint.color = orbitStops[4]
            canvas.drawCircle(
                orbitPx[ORBIT_POINTS - 1], orbitPy[ORBIT_POINTS - 1],
                orbitHalf[ORBIT_POINTS - 1], ribbonPaint,
            )
        }
        if (tailIncluded) {
            ribbonPaint.color = orbitStops[0]
            canvas.drawCircle(orbitPx[0], orbitPy[0], orbitHalf[0], ribbonPaint)
        }
    }

    private fun appendRibbonSegment(a: Int, b: Int) {
        ribbonPath.moveTo(
            orbitPx[a] + orbitNx[a] * orbitHalf[a],
            orbitPy[a] + orbitNy[a] * orbitHalf[a],
        )
        for (k in a + 1..b) {
            ribbonPath.lineTo(
                orbitPx[k] + orbitNx[k] * orbitHalf[k],
                orbitPy[k] + orbitNy[k] * orbitHalf[k],
            )
        }
        for (k in b downTo a) {
            ribbonPath.lineTo(
                orbitPx[k] - orbitNx[k] * orbitHalf[k],
                orbitPy[k] - orbitNy[k] * orbitHalf[k],
            )
        }
        ribbonPath.close()
    }

    private fun drawConfetti(canvas: Canvas) {
        for (p in confetti) {
            val u = (p.life / p.maxLife).coerceIn(0f, 1f)
            val fade = if (u < 0.1f) {
                u / 0.1f
            } else {
                (1f - (u - 0.1f) / 0.9f).pow(1.7f)
            }
            val size = (p.size * (1f - 0.4f * u)).coerceAtLeast(0.5f)
            canvas.save()
            canvas.translate(p.x, p.y)
            canvas.rotate(p.rotDeg)
            canvas.scale(size, size * p.stretch)
            confettiPaint.color = p.color
            confettiPaint.alpha = (fade * 255f).roundToInt().coerceIn(0, 255)
            when {
                p.star -> canvas.drawPath(starPath, confettiPaint)
                p.round -> canvas.drawCircle(0f, 0f, 1f, confettiPaint)
                else -> canvas.drawRoundRect(-0.5f, -0.5f, 0.5f, 0.5f, 0.24f, 0.24f, confettiPaint)
            }
            canvas.restore()
        }
    }

    private fun drawZzz(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        if (sleepAmt <= 0.02f) return
        for (i in 0..2) {
            val zp = phase01(frameNowMs, 3000f) + i / 3f
            val scrolled = ((zp % 1f) + 1f) % 1f
            val opacity = if (scrolled < 0.18f) {
                scrolled / 0.18f
            } else {
                1f - (scrolled - 0.18f) / 0.82f
            }
            val alpha = opacity * 0.8f * sleepAmt
            if (alpha <= 0.01f) continue

            val size = (6f + scrolled * 5f) * density
            zPaint.textSize = size
            zPaint.alpha = (alpha * 255f).roundToInt().coerceIn(0, 255)
            val x = cx + r * (0.58f + scrolled * 0.30f + 0.04f * sin(scrolled * 9f))
            val y = cy - r * (0.58f + scrolled * 0.37f)
            val baseline = y + size * 0.35f
            canvas.save()
            canvas.rotate(-10f + scrolled * 14f, x, baseline)
            canvas.drawText("z", x, baseline, zPaint)
            canvas.restore()
        }
    }

    private fun drawBadge(canvas: Canvas, w: Float) {
        if (!unread) return
        val radius = 2.5f * density
        val inset = 2f * density
        canvas.drawCircle(w - inset - radius, inset + radius, radius, badgePaint)
    }


    private fun prepareOrbit(r: Float) {
        val rad = r * 1.09f
        val spanArc = 2.7f
        val tilt = 0.18f
        val roll = 0.06f * sin(frameNowMs.toFloat() / 1300f)
        val cosRoll = cos(roll)
        val sinRoll = sin(roll)
        val cosTilt = cos(tilt)
        val sinTilt = sin(tilt)

        for (i in 0 until ORBIT_POINTS) {
            val u = i / (ORBIT_POINTS - 1).toFloat()
            val lam = orbitPhase - spanArc + spanArc * u
            val hx = rad * sin(lam)
            val hy = -rad * cos(lam) * sinTilt
            orbitPx[i] = hx * cosRoll - hy * sinRoll
            orbitPy[i] = hx * sinRoll + hy * cosRoll
            val z = cos(lam) * cosTilt
            orbitPz[i] = z
            val depth = 0.72f + 0.28f * maxOf(0f, z)
            orbitHalf[i] = r * 0.045f * (0.15f + 0.85f * u) * depth
        }

        for (i in 0 until ORBIT_POINTS) {
            val prev = if (i > 0) i - 1 else 0
            val next = if (i < ORBIT_POINTS - 1) i + 1 else ORBIT_POINTS - 1
            val dx = orbitPx[next] - orbitPx[prev]
            val dy = orbitPy[next] - orbitPy[prev]
            val len = hypot(dx, dy).coerceAtLeast(0.0001f)
            orbitNx[i] = -dy / len
            orbitNy[i] = dx / len
        }

        val alpha = (orbitAmt * 255f).roundToInt().coerceIn(0, 255)
        for (i in 0 until 5) {
            val frac = i / 4f
            val hue = ((orbitHue + orbitHueSpan * frac) % 360f + 360f) % 360f
            orbitStops[i] = Color.HSVToColor(
                alpha,
                floatArrayOf(hue, 0.56f, 0.56f + 0.11f * frac),
            )
        }
    }


    private fun spawnConfetti(d: Float) {
        val cx = width * 0.5f
        val cy = height * 0.5f
        val ratio = d / REFERENCE_DIAMETER
        val count = Random.nextInt(20, 29)

        for (i in 0 until count) {
            if (confetti.size >= 60) break
            val angle = i.toFloat() / count * TAU + randomRange(-0.35f, 0.35f)
            val speed = randomRange(170f, 360f) * ratio
            val star = Random.nextFloat() < 0.18f
            val round = !star && Random.nextFloat() < 0.30f
            val color = if (star) starGold else confettiColors[Random.nextInt(confettiColors.size)]
            val size = if (star) randomRange(4f, 7f) * ratio else randomRange(3.5f, 8f) * ratio

            confetti.add(
                ConfettiParticle(
                    x = cx + cos(angle) * randomRange(96f, 116f) * ratio,
                    y = cy + sin(angle) * randomRange(96f, 116f) * ratio,
                    vx = cos(angle) * speed,
                    vy = sin(angle) * speed - randomRange(20f, 75f) * ratio,
                    life = 0f,
                    maxLife = randomRange(0.45f, 0.85f),
                    rotDeg = randomRange(0f, 360f),
                    spinDeg = randomRange(-260f, 260f),
                    size = size,
                    stretch = if (!star && !round) 1.9f else 1f,
                    star = star,
                    round = round,
                    color = color,
                ),
            )
        }
    }

    private fun updateConfetti(dt: Float, d: Float) {
        if (confetti.isEmpty()) return
        val drag = 0.94f.pow(60f * dt)
        val gravity = 40f * d / REFERENCE_DIAMETER
        for (i in confetti.size - 1 downTo 0) {
            val p = confetti[i]
            p.life += dt
            if (p.life >= p.maxLife) {
                confetti.removeAt(i)
                continue
            }
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.vx *= drag
            p.vy = p.vy * drag + gravity * dt
            p.rotDeg += p.spinDeg * dt
        }
    }


    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        bodyPathReady = false
        bodyPathD = -1f
        bodyShader = null
        bodyShaderD = -1f
        shadowShader = null
        shadowShaderR = -1f
    }

    private fun diameterPx(): Float {
        val preferred = ballDiameterDp * density
        if (width <= 0 || height <= 0) return preferred
        val fit = minOf(width.toFloat(), height.toFloat()) * 0.78f
        return minOf(preferred, fit)
    }

    private fun ensureBodyPath(d: Float) {
        if (bodyPathReady && bodyPathD == d) return
        bodyPath.reset()
        val r = d * 0.5f
        val steps = 64
        for (i in 0..steps) {
            val theta = TAU * i / steps
            val rr = r * (1f + 0.009f * sin(3f * theta + 0.7f) +
                0.004f * cos(2f * theta - 1.1f))
            val x = rr * cos(theta)
            val y = rr * sin(theta)
            if (i == 0) bodyPath.moveTo(x, y) else bodyPath.lineTo(x, y)
        }
        bodyPath.close()
        bodyPathReady = true
        bodyPathD = d
    }

    private fun ensureBodyShader(d: Float, color: Int) {
        if (bodyShader != null && bodyShaderD == d && bodyShaderColor == color) return
        val r = d * 0.5f
        val light = if (color == creamColor) BallStyle.BODY_LIGHT.toInt() else shade(color, 0.22f)
        val dark = if (color == creamColor) BallStyle.BODY_DARK.toInt() else shade(color, -0.12f)
        bodyShader = RadialGradient(
            -r + 0.38f * d, -r + 0.32f * d, 0.85f * d,
            intArrayOf(light, color, dark),
            floatArrayOf(0f, 0.62f, 1f),
            Shader.TileMode.CLAMP,
        )
        bodyShaderD = d
        bodyShaderColor = color
    }

    private fun ensureShadowShader(r: Float) {
        if (shadowShader != null && shadowShaderR == r) return
        shadowShader = RadialGradient(
            0f, 0f, r * 0.95f,
            intArrayOf(0x2E000000, 0x00000000),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
        )
        shadowShaderR = r
    }


    private fun bounceHeight(elapsedMs: Long, d: Float): Float {
        val t = elapsedMs / 1000f
        var acc = 0f
        var i = 0
        while (i < BOUNCE_DURATIONS.size && t >= acc + BOUNCE_DURATIONS[i]) {
            acc += BOUNCE_DURATIONS[i]
            i++
        }
        if (i >= BOUNCE_DURATIONS.size) return 0f

        val n = ((t - acc) / BOUNCE_DURATIONS[i]).coerceIn(0f, 1f)
        val maxLift = (((height - d) * 0.5f) - 2f * density).coerceAtLeast(2f * density)
        val h = min(BOUNCE_HEIGHTS[i] * d / REFERENCE_DIAMETER, maxLift)
        return 4f * h * n * (1f - n)
    }

    private fun errorColorAt(elapsed: Long): Int {
        val e = elapsed.toFloat()
        if (e < 700f) {
            val bounds = floatArrayOf(0f, 170f, 340f, 510f, 700f)
            val colors = intArrayOf(errorRed, creamColor, errorRed, creamColor, errorRed)
            var i = 0
            while (i < 4 && e >= bounds[i + 1]) i++
            val span = bounds[i + 1] - bounds[i]
            val frac = if (span > 0f) ((e - bounds[i]) / span).coerceIn(0f, 1f) else 0f
            return blendColor(colors[i], colors[i + 1], frac)
        }
        val p = ((e - 700f) / 1500f).coerceIn(0f, 1f)
        return blendColor(errorRed, creamColor, easeOutCubic(p))
    }

    private fun blendColor(a: Int, b: Int, t: Float): Int {
        val p = t.coerceIn(0f, 1f)
        return Color.rgb(
            (Color.red(a) + (Color.red(b) - Color.red(a)) * p).roundToInt().coerceIn(0, 255),
            (Color.green(a) + (Color.green(b) - Color.green(a)) * p).roundToInt().coerceIn(0, 255),
            (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * p).roundToInt().coerceIn(0, 255),
        )
    }

    private fun shade(color: Int, amount: Float): Int {
        val target = if (amount < 0f) 0 else 255
        val a = kotlin.math.abs(amount)
        fun channel(v: Int): Int = (v + (target - v) * a).roundToInt().coerceIn(0, 255)
        return Color.rgb(
            channel(Color.red(color)),
            channel(Color.green(color)),
            channel(Color.blue(color)),
        )
    }

    private fun approach(current: Float, target: Float, rate: Float, dt: Float): Float {
        if (!target.isFinite()) return current
        val k = 1f - exp(-rate * dt)
        val v = current + (target - current) * k
        return if (v.isFinite()) v else target
    }

    private fun normalizeUnit(v: Float): Float = if (v.isFinite()) v.coerceIn(-1f, 1f) else 0f

    private fun phase01(now: Long, periodMs: Float): Float {
        if (periodMs <= 0f) return 0f
        val p = (now.toFloat() / periodMs) % 1f
        return if (p < 0f) p + 1f else p
    }

    private fun randomRange(minV: Float, maxV: Float): Float =
        minV + Random.nextFloat() * (maxV - minV)

    private fun easeOutCubic(t: Float): Float {
        val p = t.coerceIn(0f, 1f)
        return 1f - (1f - p) * (1f - p) * (1f - p)
    }

    private fun absF(v: Float): Float = if (v < 0f) -v else v

    private fun buildStarPath(): Path {
        val path = Path()
        for (i in 0 until 10) {
            val angle = -PI.toFloat() / 2f + i * PI.toFloat() / 5f
            val radius = if (i % 2 == 0) 1f else 0.42f
            val x = cos(angle) * radius
            val y = sin(angle) * radius
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return path
    }

    private data class TargetPose(
        val gazeX: Float,
        val gazeY: Float,
        val tiltDeg: Float,
        val breatheAmp: Float,
        val breathePeriodMs: Float,
        val orbitAmt: Float,
        val orbitPeriodMs: Float,
        val openness: Float,
        val sleepAmt: Float,
        val eyePulse: Float,
        val bobAmt: Float,
    )

    private class ConfettiParticle(
        var x: Float,
        var y: Float,
        var vx: Float,
        var vy: Float,
        var life: Float,
        val maxLife: Float,
        var rotDeg: Float,
        val spinDeg: Float,
        val size: Float,
        val stretch: Float,
        val star: Boolean,
        val round: Boolean,
        val color: Int,
    )

    private companion object {
        const val TAU = 6.2831855f
        const val REFERENCE_DIAMETER = 228f
        const val BLINK_DURATION_MS = 180f
        const val WAKE_DURATION_MS = 700L
        const val CLICK_DURATION_MS = 420L
        const val ERROR_TOTAL_MS = 2200L
        const val IDLE_BOUNCE_MS = 500L
        const val BOUNCE_TOTAL_MS = 1329L
        const val ORBIT_POINTS = 36

        val BOUNCE_DURATIONS = floatArrayOf(0.5f, 0.382f, 0.27f, 0.177f)
        val BOUNCE_HEIGHTS = floatArrayOf(48f, 28f, 14f, 6f)
    }

    private val orbitPx = FloatArray(ORBIT_POINTS)
    private val orbitPy = FloatArray(ORBIT_POINTS)
    private val orbitPz = FloatArray(ORBIT_POINTS)
    private val orbitHalf = FloatArray(ORBIT_POINTS)
    private val orbitNx = FloatArray(ORBIT_POINTS)
    private val orbitNy = FloatArray(ORBIT_POINTS)
    private val orbitStops = IntArray(5)
}
