package com.brokotha.core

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
import android.view.View
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Voxa-r character view — nijer Canvas drawing, kono asset/dependency nai.
 *
 * Look: kalo background-e holographic iridescent foil packet (corner-e
 * nil dot), packet khulle sada rounded-triangle character (play-button
 * shape, norom gol corner, halka nil shadow, 2ta kalo chokh) beriye
 * ase, ar main screen-e boro nil gol Start button (vitore sada triangle
 * character + "Start" lekha).
 *
 * [mode] 0 = packet, 1 = character, 2 = Start button.
 * [openProgress] 0 = bondho packet, 1 = character puropuri beriye geche
 * (mode 0-tei packet fade/shrink + character scale-up/fade-in hoy).
 * [spinDeg] packet/character scene-er ghorano angle (degree).
 *
 * Mode 1-e character nijei bob animation chalai (attach thakle
 * invalidate loop); mode 0/2 baire theke [openProgress]/[spinDeg]
 * bodle animate korte hoy.
 *
 * Premium 3D look (code-ei, asset chara): character/packet/button-e
 * extruded thickness (pichone garo layer), bevel kinara, upor-bam
 * gloss alo, niche shade, rim light, norom ground shadow, pulse
 * glow, ar layer onujayi parallax (glow/sparkle/shorir/mukh alada
 * hare sore). [expression] dile chokh-mukh norom vabe bodle jay
 * (hothat laf na diye frame-e frame-e lerp hoy).
 */
class VoxaCharacterView(context: Context) : View(context) {

    /** 0 = packet, 1 = character, 2 = Start button. */
    var mode: Int = 0
        set(value) {
            field = value
            invalidate()
            if (value == MODE_CHARACTER && isAttachedToWindow) {
                postInvalidateOnAnimation()
            }
        }

    /** 0 = bondho packet, 1 = character beriye geche. */
    var openProgress: Float = 0f
        set(value) {
            field = value
            invalidate()
        }

    /** Scene ghoranor angle, degree-te. */
    var spinDeg: Float = 0f
        set(value) {
            field = value
            invalidate()
        }

    /** Character-er mukher obostha. */
    enum class Expression { IDLE, LISTENING, SPEAKING, THINKING, HAPPY, SLEEPY }

    /**
     * Mukher expression. Bodlale chokh/mukh/bhru/glow norom lerp-e
     * notun obosthay jay; SPEAKING-e mukh kotha bolar moto nore,
     * tai tokhon view nijei frame loop chalai (attach thakle).
     */
    var expression: Expression = Expression.IDLE
        set(value) {
            if (field == value) return
            field = value
            invalidate()
            if (isAttachedToWindow) postInvalidateOnAnimation()
        }

    // Expression-er bortoman (smoothed) man — target-er dike lerp hoy.
    private var curEyeOpen = 1f
    private var curLookX = 0f
    private var curLookY = 0f
    private var curMouthOpen = 0f
    private var curSmile = 0.35f
    private var curHappyEyes = 0f
    private var curCheek = 0f
    private var curBrow = 0f
    private var curGlowBoost = 0.3f
    private var lastFrameMs = 0L

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }
    private val trianglePath = Path()
    private val sparklePath = Path()
    private val mouthPath = Path()
    private val packetRect = RectF()
    private val tmpRect = RectF()

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        lastFrameMs = 0L
        if (mode == MODE_CHARACTER || expression != Expression.IDLE) {
            postInvalidateOnAnimation()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val desired = (260f * resources.displayMetrics.density).toInt()
        setMeasuredDimension(
            resolveSize(desired, widthMeasureSpec),
            resolveSize(desired, heightMeasureSpec),
        )
    }

    override fun drawableStateChanged() {
        super.drawableStateChanged()
        if (mode == MODE_START) invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val cx = w / 2f
        val cy = h / 2f
        val base = min(w, h)

        val nowMs = SystemClock.uptimeMillis()
        val t = nowMs / 1000.0
        val dt = if (lastFrameMs == 0L) 0.016f
            else ((nowMs - lastFrameMs) / 1000f).coerceIn(0f, 0.05f)
        lastFrameMs = nowMs
        val faceSettled = updateFace(dt, t)

        when (mode) {
            MODE_CHARACTER -> {
                drawBlackBackground(canvas, w, h, cx, cy, base)
                // Norom bob + pashe sway + halka tilt, shob alada phase-e
                // jate jantrik na lage; breathing squash-stretch-o ache.
                val bob = (sin(t * 2.2) * base * 0.028).toFloat()
                val sway = (sin(t * 1.35 + 0.9) * base * 0.012).toFloat()
                val tilt = (sin(t * 2.2 + 0.6) * 2.0).toFloat()
                val breathe = (sin(t * 2.2 - 0.5) * 0.012).toFloat()
                val pulse = 0.85f + 0.15f * sin(t * 2.2 + 0.4).toFloat()
                // Parallax: glow pichone, ulto dike kom sore; sparkle majhe;
                // shorir shobcheye beshi — tatei depth bojha jay.
                drawGlow(
                    canvas, cx - sway * 0.45f, cy + bob * 0.4f,
                    base * 0.44f * pulse,
                    ((60f + 90f * curGlowBoost) * pulse).toInt(),
                )
                drawOrbitSparkles(canvas, cx - sway * 0.2f, cy + bob * 0.6f, base, t)
                drawGroundShadow(canvas, cx + sway * 0.5f, cy + base * 0.36f, base * 0.30f, bob, base)
                canvas.save()
                canvas.translate(sway, bob)
                canvas.rotate(spinDeg + tilt, cx, cy)
                canvas.scale(1f - breathe, 1f + breathe, cx, cy + base * 0.30f)
                drawCharacter(canvas, cx, cy, base * 0.62f, 1f, blinkScale(t))
                canvas.restore()
                if (isAttachedToWindow) postInvalidateOnAnimation()
            }
            MODE_START -> {
                drawStartButton(canvas, cx, cy, base, t)
                // Expression bodol/kotha bolar somoy nijei frame chalao;
                // IDLE + settled hole loop bondho (battery bache).
                if (isAttachedToWindow &&
                    (expression != Expression.IDLE || !faceSettled)
                ) {
                    postInvalidateOnAnimation()
                }
            }
            else -> {
                drawBlackBackground(canvas, w, h, cx, cy, base)
                canvas.save()
                canvas.rotate(spinDeg, cx, cy)
                drawPacketScene(canvas, cx, cy, base, t)
                canvas.restore()
                if (isAttachedToWindow &&
                    (expression != Expression.IDLE || !faceSettled)
                ) {
                    postInvalidateOnAnimation()
                }
            }
        }
    }

    /**
     * Expression target-er dike mukher man-gulo lerp kore.
     * Return: shob man target-e poucheche kina (loop bondho korar jonno).
     */
    private fun updateFace(dt: Float, t: Double): Boolean {
        // target: eyeOpen, lookX, lookY, mouthOpen, smile, happyEyes,
        // cheek, brow, glowBoost
        val target = when (expression) {
            Expression.IDLE ->
                floatArrayOf(1f, 0f, 0f, 0f, 0.35f, 0f, 0f, 0f, 0.3f)
            Expression.LISTENING ->
                floatArrayOf(1.18f, 0f, -0.25f, 0.12f, 0.45f, 0f, 0.15f, 0.7f, 1f)
            Expression.SPEAKING ->
                floatArrayOf(1f, 0f, 0f, 0f, 0.55f, 0f, 0.25f, 0.3f, 0.8f)
            Expression.THINKING ->
                floatArrayOf(0.82f, 0.8f, -0.7f, 0.05f, 0.05f, 0f, 0f, 1f, 0.5f)
            Expression.HAPPY ->
                floatArrayOf(1f, 0f, -0.1f, 0.25f, 1f, 1f, 1f, 0.5f, 0.9f)
            Expression.SLEEPY ->
                floatArrayOf(0.32f, 0f, 0.35f, 0.18f, 0.15f, 0f, 0.1f, -0.4f, 0.12f)
        }
        // SPEAKING-e mukh duto alada gotir sine mile kothar moto khole-bondho hoy.
        if (expression == Expression.SPEAKING) {
            val talk = abs(sin(t * 9.0)) * 0.65 + abs(sin(t * 23.0 + 1.3)) * 0.35
            target[3] = (0.15 + 0.85 * talk).toFloat()
        }
        val k = (1f - Math.exp((-dt * 11f).toDouble())).toFloat()
        curEyeOpen += (target[0] - curEyeOpen) * k
        curLookX += (target[1] - curLookX) * k
        curLookY += (target[2] - curLookY) * k
        curMouthOpen += (target[3] - curMouthOpen) * (if (expression == Expression.SPEAKING) 0.55f else k)
        curSmile += (target[4] - curSmile) * k
        curHappyEyes += (target[5] - curHappyEyes) * k
        curCheek += (target[6] - curCheek) * k
        curBrow += (target[7] - curBrow) * k
        curGlowBoost += (target[8] - curGlowBoost) * k
        val settled = abs(target[0] - curEyeOpen) < 0.01f &&
            abs(target[4] - curSmile) < 0.01f &&
            abs(target[5] - curHappyEyes) < 0.01f &&
            abs(target[8] - curGlowBoost) < 0.01f
        return settled && expression != Expression.SPEAKING
    }

    // ------------------------------------------------------------------
    // Packet scene (mode 0): packet fade/shrink, character beriye ase.
    // ------------------------------------------------------------------

    private fun drawPacketScene(canvas: Canvas, cx: Float, cy: Float, base: Float, t: Double) {
        val p = openProgress.coerceIn(0f, 1f)
        val packetSize = base * 0.60f
        // Parallax: spin-er sathe glow/sparkle packet-er cheye kom sore,
        // tai packet-ta shamne, alo pichone mone hoy (3D depth).
        val parX = sin(Math.toRadians(spinDeg.toDouble())).toFloat() * base * 0.018f
        val parY = cos(Math.toRadians(spinDeg.toDouble())).toFloat() * base * 0.010f

        // Character-er pichoner glow, beronor sathe bare.
        if (p > 0.02f) {
            drawGlow(
                canvas, cx - parX, cy - parY,
                base * (0.30f + 0.16f * p), (150f * p).toInt(),
            )
        }

        // Packet: openProgress barle choto hoy, niche name, fade hoy.
        val packetAlpha = (1f - p * 1.15f).coerceIn(0f, 1f)
        if (packetAlpha > 0.01f) {
            val scale = 1f - 0.22f * p
            canvas.save()
            canvas.translate(0f, p * packetSize * 0.10f)
            canvas.scale(scale, scale, cx, cy)
            drawPacket(canvas, cx, cy, packetSize, packetAlpha)
            canvas.restore()
        }

        // Sparkle: bondho obosthay halka, kholar somoy beshi jole +
        // kholar majhkhane charpash-e burst kona chhitke jay.
        drawSparkles(canvas, cx + parX * 0.5f, cy + parY * 0.5f, base, 0.35f + 0.65f * p, t)
        drawOpenBurst(canvas, cx, cy, base, p)

        // Character: packet-er vitor theke uthe scale-up + fade-in,
        // sheshe halka overshoot (easeOutBack) diye boshe.
        if (p > 0.01f) {
            val charAlpha = (p * 1.7f).coerceIn(0f, 1f)
            val charScale = 0.22f + 0.78f * easeOutBack(p)
            val rise = (1f - easeOutCubic(p)) * packetSize * 0.22f
            val charCy = cy + rise - p * base * 0.02f
            canvas.save()
            canvas.rotate((1f - p) * -9f, cx, charCy)
            drawCharacter(canvas, cx, charCy, base * 0.62f * charScale, charAlpha, 1f)
            canvas.restore()
        }
    }

    /** Iridescent foil packet: diagonal gradient, shine band, crease, nil dot. */
    private fun drawPacket(canvas: Canvas, cx: Float, cy: Float, size: Float, alpha: Float) {
        val half = size / 2f
        val left = cx - half
        val top = cy - half
        val right = cx + half
        val bottom = cy + half
        val corner = size * 0.055f
        packetRect.set(left, top, right, bottom)

        // Matir norom shadow (packet bhasche mone hoy).
        fillPaint.alpha = 255
        fillPaint.shader = RadialGradient(
            cx, bottom + size * 0.055f, size * 0.52f,
            Color.argb((120f * alpha).toInt(), 5, 20, 70),
            Color.TRANSPARENT, Shader.TileMode.CLAMP,
        )
        canvas.save()
        canvas.scale(1f, 0.22f, cx, bottom + size * 0.055f)
        canvas.drawCircle(cx, bottom + size * 0.055f, size * 0.52f, fillPaint)
        canvas.restore()
        fillPaint.shader = null

        // 3D thickness: pichone dan-niche sore jawa garo layer-gulo
        // packet-er pasher deyal (side face) banay.
        val thickX = size * 0.028f
        val thickY = size * 0.036f
        for (i in 5 downTo 1) {
            val f = i / 5f
            val shade = 1f - 0.55f * f
            fillPaint.color = Color.argb(
                (255f * alpha).toInt(),
                (38f * shade + 10f).toInt(),
                (70f * shade + 14f).toInt(),
                (150f * shade + 30f).toInt(),
            )
            tmpRect.set(
                left + thickX * f, top + thickY * f,
                right + thickX * f, bottom + thickY * f,
            )
            canvas.drawRoundRect(tmpRect, corner, corner, fillPaint)
        }

        // Foil gradient — spinDeg-er sathe rong sore, holographic vab ase.
        val shift = ((spinDeg % 360f) + 360f) % 360f / 360f
        val gx = left - size * shift
        fillPaint.shader = LinearGradient(
            gx, top, gx + size * 1.6f, bottom,
            FOIL_COLORS, FOIL_POSITIONS, Shader.TileMode.CLAMP,
        )
        fillPaint.alpha = (255f * alpha).toInt()
        canvas.drawRoundRect(packetRect, corner, corner, fillPaint)
        fillPaint.shader = null
        fillPaint.alpha = 255

        // Packet-er vitore clip kore shine band + crease.
        canvas.save()
        val clip = Path().apply { addRoundRect(packetRect, corner, corner, Path.Direction.CW) }
        canvas.clipPath(clip)

        // Diagonal sada shine band (duto, ekta mota halka, ekta soru ujjol).
        drawShineBand(canvas, cx, cy, size, -0.18f, 0.30f, (46f * alpha).toInt())
        drawShineBand(canvas, cx, cy, size, 0.16f, 0.10f, (70f * alpha).toInt())

        // Upor-bam corner theke halka alo.
        fillPaint.alpha = 255
        fillPaint.shader = RadialGradient(
            left + size * 0.18f, top + size * 0.12f, size * 0.75f,
            Color.argb((90f * alpha).toInt(), 255, 255, 255),
            Color.TRANSPARENT, Shader.TileMode.CLAMP,
        )
        canvas.drawRect(packetRect, fillPaint)
        fillPaint.shader = null

        // Seal crease: upore horizontal line + niche halka alo-r line.
        val sealY = top + size * 0.13f
        strokePaint.strokeWidth = size * 0.012f
        strokePaint.color = Color.argb((90f * alpha).toInt(), 20, 20, 60)
        canvas.drawLine(left, sealY, right, sealY, strokePaint)
        strokePaint.color = Color.argb((80f * alpha).toInt(), 255, 255, 255)
        canvas.drawLine(left, sealY + size * 0.018f, right, sealY + size * 0.018f, strokePaint)

        // Pasher seal line duto.
        strokePaint.strokeWidth = size * 0.008f
        strokePaint.color = Color.argb((55f * alpha).toInt(), 20, 20, 60)
        canvas.drawLine(left + size * 0.07f, top, left + size * 0.07f, bottom, strokePaint)
        canvas.drawLine(right - size * 0.07f, top, right - size * 0.07f, bottom, strokePaint)

        // Diagonal fold crease (corner theke majher dike halka).
        strokePaint.color = Color.argb((45f * alpha).toInt(), 255, 255, 255)
        canvas.drawLine(left, bottom, cx - size * 0.08f, cy + size * 0.10f, strokePaint)
        canvas.drawLine(right, bottom, cx + size * 0.08f, cy + size * 0.10f, strokePaint)
        canvas.restore()

        // Packet-er kinara + bevel: upore/bame ujjol, niche/dane garo —
        // alo upor-bam theke asche, tai kinara 3D otha mone hoy.
        strokePaint.strokeWidth = size * 0.009f
        strokePaint.color = Color.argb((110f * alpha).toInt(), 255, 255, 255)
        canvas.drawRoundRect(packetRect, corner, corner, strokePaint)
        strokePaint.strokeWidth = size * 0.014f
        strokePaint.color = Color.argb((170f * alpha).toInt(), 255, 255, 255)
        canvas.drawLine(left + corner, top + size * 0.007f, right - corner, top + size * 0.007f, strokePaint)
        canvas.drawLine(left + size * 0.007f, top + corner, left + size * 0.007f, bottom - corner, strokePaint)
        strokePaint.color = Color.argb((120f * alpha).toInt(), 15, 25, 80)
        canvas.drawLine(left + corner, bottom - size * 0.007f, right - corner, bottom - size * 0.007f, strokePaint)
        canvas.drawLine(right - size * 0.007f, top + corner, right - size * 0.007f, bottom - corner, strokePaint)

        // Upor-bam corner-e nil dot (sada ring + choto highlight shoho).
        val dotR = size * 0.058f
        val dotX = left + size * 0.055f
        val dotY = top + size * 0.055f
        fillPaint.color = Color.argb((255f * alpha).toInt(), 24, 104, 255)
        canvas.drawCircle(dotX, dotY, dotR, fillPaint)
        strokePaint.strokeWidth = size * 0.010f
        strokePaint.color = Color.argb((220f * alpha).toInt(), 255, 255, 255)
        canvas.drawCircle(dotX, dotY, dotR, strokePaint)
        fillPaint.color = Color.argb((200f * alpha).toInt(), 255, 255, 255)
        canvas.drawCircle(dotX - dotR * 0.32f, dotY - dotR * 0.32f, dotR * 0.26f, fillPaint)
    }

    private fun drawShineBand(
        canvas: Canvas, cx: Float, cy: Float, size: Float,
        offset: Float, bandWidth: Float, alpha: Int,
    ) {
        if (alpha <= 0) return
        canvas.save()
        canvas.rotate(-32f, cx, cy)
        fillPaint.shader = null
        fillPaint.color = Color.argb(alpha, 255, 255, 255)
        val bandCx = cx + offset * size
        tmpRect.set(bandCx - bandWidth * size / 2f, cy - size, bandCx + bandWidth * size / 2f, cy + size)
        canvas.drawRect(tmpRect, fillPaint)
        canvas.restore()
    }

    /** Ekta 4-mukho sparkle tara, ghurnon shoho. */
    private fun drawSparkleStar(
        canvas: Canvas, sx: Float, sy: Float, r: Float, rotDeg: Float, alpha: Int,
    ) {
        if (r <= 0.5f || alpha <= 0) return
        sparklePath.reset()
        sparklePath.moveTo(sx, sy - r)
        sparklePath.quadTo(sx, sy, sx + r, sy)
        sparklePath.quadTo(sx, sy, sx, sy + r)
        sparklePath.quadTo(sx, sy, sx - r, sy)
        sparklePath.quadTo(sx, sy, sx, sy - r)
        sparklePath.close()
        canvas.save()
        canvas.rotate(rotDeg, sx, sy)
        fillPaint.shader = null
        fillPaint.color = Color.argb(alpha.coerceIn(0, 255), 215, 242, 255)
        canvas.drawPath(sparklePath, fillPaint)
        // Majhe ujjol bindu — tara-ta jole othe.
        fillPaint.color = Color.argb((alpha * 0.9f).toInt().coerceIn(0, 255), 255, 255, 255)
        canvas.drawCircle(sx, sy, r * 0.16f, fillPaint)
        canvas.restore()
    }

    /** Char-pash-e sparkle: protteke alada phase-e twinkle kore, ghore. */
    private fun drawSparkles(
        canvas: Canvas, cx: Float, cy: Float, base: Float, strength: Float, t: Double,
    ) {
        for (i in SPARKLE_SPOTS.indices) {
            val s = SPARKLE_SPOTS[i]
            val twinkle = 0.55f + 0.45f * sin(t * 3.1 + i * 1.7).toFloat()
            val sx = cx + s[0] * base
            val sy = cy + s[1] * base + sin(t * 1.8 + i * 2.3).toFloat() * base * 0.008f
            val r = s[2] * base * (0.7f + 0.3f * strength) * twinkle
            val a = (210f * strength * twinkle).toInt()
            drawSparkleStar(canvas, sx, sy, r, (t * 24.0 + i * 40.0).toFloat() % 90f, a)
        }
        // Majhe majhe choto alo-bindu (dhulo-moto sparkle).
        fillPaint.shader = null
        for (i in 0 until 10) {
            val ang = i * 2.39996 // golden angle — soman vabe chorano
            val dist = base * (0.38f + 0.09f * ((i * 37) % 5) / 4f)
            val twinkle = 0.4f + 0.6f * abs(sin(t * 2.4 + i * 1.31)).toFloat()
            val sx = cx + cos(ang).toFloat() * dist
            val sy = cy + sin(ang).toFloat() * dist * 0.92f
            fillPaint.color = Color.argb(
                (150f * strength * twinkle).toInt().coerceIn(0, 255), 190, 230, 255,
            )
            canvas.drawCircle(sx, sy, base * 0.006f * twinkle + 1f, fillPaint)
        }
    }

    /** Packet kholar majhkhane kona charpash-e chhitke jay, fade hoy. */
    private fun drawOpenBurst(canvas: Canvas, cx: Float, cy: Float, base: Float, p: Float) {
        if (p <= 0.03f || p >= 0.98f) return
        val burst = sin(p * Math.PI).toFloat() // majhe shobcheye beshi
        for (i in 0 until 14) {
            val ang = i * (Math.PI * 2.0 / 14.0) + 0.22
            val dist = base * (0.16f + 0.34f * easeOutCubic(p)) *
                (0.8f + 0.2f * ((i * 29) % 3) / 2f)
            val sx = cx + cos(ang).toFloat() * dist
            val sy = cy + sin(ang).toFloat() * dist - base * 0.05f * p
            val r = base * 0.020f * burst * (0.6f + 0.4f * ((i * 17) % 3) / 2f)
            drawSparkleStar(
                canvas, sx, sy, r, (p * 160f + i * 30f) % 90f,
                (230f * burst).toInt(),
            )
        }
    }

    /** Character mode-e charpashe dhire ghora sparkle boloy. */
    private fun drawOrbitSparkles(canvas: Canvas, cx: Float, cy: Float, base: Float, t: Double) {
        for (i in 0 until 7) {
            val ang = t * 0.45 + i * (Math.PI * 2.0 / 7.0)
            val rx = base * 0.40f
            val ry = base * 0.34f
            val sx = cx + cos(ang).toFloat() * rx
            val sy = cy + sin(ang).toFloat() * ry
            // Pisoner diker sparkle choto/halka, shamner boro/ujjol — depth.
            val depth = (sin(ang).toFloat() + 1f) / 2f
            val twinkle = 0.6f + 0.4f * sin(t * 3.4 + i * 2.1).toFloat()
            val r = base * 0.016f * (0.55f + 0.65f * depth) * twinkle
            val a = ((70f + 150f * depth) * twinkle).toInt()
            drawSparkleStar(canvas, sx, sy, r, (t * 30.0 + i * 51.0).toFloat() % 90f, a)
        }
    }

    // ------------------------------------------------------------------
    // Character: sada rounded triangle, 2ta kalo chokh, halka nil shadow.
    // ------------------------------------------------------------------

    /**
     * [size] = triangle-er chaora map. [alpha] 0..1, [eyeScale] chokher
     * lomba map (blink-er jonno 1 theke kome).
     */
    private fun drawCharacter(
        canvas: Canvas, cx: Float, cy: Float, size: Float,
        alpha: Float, eyeScale: Float,
    ) {
        if (size <= 0f || alpha <= 0.01f) return
        val height = size * 0.94f

        // Norom nil drop shadow: dure halka, kache garo.
        fillPaint.shader = null
        for (i in SHADOW_STEPS.indices) {
            val off = size * SHADOW_STEPS[i]
            roundedTrianglePath(cx + off * 0.6f, cy + off, size, height)
            fillPaint.color = Color.argb(
                (SHADOW_ALPHAS[i] * alpha).toInt(), 70, 140, 255,
            )
            canvas.drawPath(trianglePath, fillPaint)
        }

        // 3D thickness (extrude): pichone dan-niche garo nilche layer
        // — character-er pasher deyal, alo upor-bam theke bole dan-nich
        // dikta chhayay thake.
        val thickX = size * 0.034f
        val thickY = size * 0.042f
        for (i in 6 downTo 1) {
            val f = i / 6f
            roundedTrianglePath(cx + thickX * f, cy + thickY * f, size, height)
            val shade = 1f - 0.5f * f
            fillPaint.color = Color.argb(
                (255f * alpha).toInt(),
                (150f * shade + 40f).toInt(),
                (185f * shade + 45f).toInt(),
                (235f * shade + 20f).toInt(),
            )
            canvas.drawPath(trianglePath, fillPaint)
        }

        // Shorir (shamner mukh): sada theke halka nilche gradient,
        // dan-dike ektu beshi shade — gol 3D vab.
        roundedTrianglePath(cx, cy, size, height)
        fillPaint.shader = LinearGradient(
            cx - size * 0.42f, cy - height / 2f, cx + size * 0.5f, cy + height / 2f,
            intArrayOf(
                Color.WHITE,
                Color.rgb(238, 246, 255),
                Color.rgb(205, 224, 252),
            ),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP,
        )
        fillPaint.alpha = (255f * alpha).toInt()
        canvas.drawPath(trianglePath, fillPaint)
        fillPaint.shader = null
        fillPaint.alpha = 255

        // Shorir-er vitore clip kore gloss + niche shade + bevel alo.
        canvas.save()
        canvas.clipPath(trianglePath)
        // Upor-bam gloss: norom sada alo (plastic/glass chamok).
        fillPaint.shader = RadialGradient(
            cx - size * 0.26f, cy - height * 0.34f, size * 0.62f,
            Color.argb((120f * alpha).toInt(), 255, 255, 255),
            Color.TRANSPARENT, Shader.TileMode.CLAMP,
        )
        tmpRect.set(cx - size / 2f, cy - height / 2f, cx + size / 2f, cy + height / 2f)
        canvas.drawRect(tmpRect, fillPaint)
        // Niche halka nil shade — tolata gol mone hoy.
        fillPaint.shader = LinearGradient(
            cx, cy + height * 0.08f, cx, cy + height / 2f,
            Color.TRANSPARENT,
            Color.argb((70f * alpha).toInt(), 110, 160, 235),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(tmpRect, fillPaint)
        fillPaint.shader = null
        canvas.restore()

        // Bevel kinara: baire halka nil, vitore sada rim light.
        roundedTrianglePath(cx, cy, size, height)
        strokePaint.strokeWidth = size * 0.016f
        strokePaint.color = Color.argb((120f * alpha).toInt(), 140, 185, 245)
        canvas.drawPath(trianglePath, strokePaint)
        canvas.save()
        canvas.scale(0.965f, 0.965f, cx - size * 0.06f, cy)
        strokePaint.strokeWidth = size * 0.010f
        strokePaint.color = Color.argb((150f * alpha).toInt(), 255, 255, 255)
        canvas.drawPath(trianglePath, strokePaint)
        canvas.restore()

        drawFace(canvas, cx, cy, size, height, alpha, eyeScale)
    }

    /**
     * Mukh: chokh (look/blink/happy arc), bhru, galer lalche vab, mukh
     * (hashi ba khola). Mukh shorir-er cheye ektu beshi sore (parallax),
     * tai mukh-ta shamne vashe mone hoy.
     */
    private fun drawFace(
        canvas: Canvas, cx: Float, cy: Float, size: Float, height: Float,
        alpha: Float, eyeScale: Float,
    ) {
        val faceCx = cx - size * 0.13f + curLookX * size * 0.020f
        val eyeY = cy - height * 0.05f + curLookY * size * 0.022f
        val eyeDx = size * 0.085f
        val eyeRx = size * 0.046f
        val open = (eyeScale * curEyeOpen).coerceIn(0.06f, 1.25f)
        val eyeRy = size * 0.072f * open

        // Gal: HAPPY/LISTENING-e halka golapi.
        if (curCheek > 0.03f) {
            fillPaint.shader = null
            for (side in intArrayOf(-1, 1)) {
                val gx = faceCx + side * size * 0.155f
                val gy = eyeY + size * 0.105f
                tmpRect.set(
                    gx - size * 0.052f, gy - size * 0.030f,
                    gx + size * 0.052f, gy + size * 0.030f,
                )
                fillPaint.color = Color.argb(
                    (95f * curCheek * alpha).toInt(), 255, 150, 170,
                )
                canvas.drawOval(tmpRect, fillPaint)
            }
        }

        for (side in intArrayOf(-1, 1)) {
            val ex = faceCx + side * eyeDx

            // Bhru: LISTENING/THINKING-e othe, SLEEPY-te name.
            if (abs(curBrow) > 0.05f) {
                val browY = eyeY - size * (0.105f + 0.018f * curBrow)
                val tiltY = side * curBrow * size * 0.016f *
                    if (expression == Expression.THINKING) 1f else 0.35f
                strokePaint.strokeWidth = size * 0.016f
                strokePaint.color = Color.argb(
                    (200f * abs(curBrow) * alpha).toInt(), 40, 48, 80,
                )
                canvas.drawLine(
                    ex - eyeRx * 0.95f, browY + tiltY,
                    ex + eyeRx * 0.95f, browY - tiltY, strokePaint,
                )
            }

            // Sadharon chokh (lomba gol) — HAPPY hole fade hoye jay.
            val ovalAlpha = (1f - curHappyEyes).coerceIn(0f, 1f)
            if (ovalAlpha > 0.03f) {
                tmpRect.set(ex - eyeRx, eyeY - eyeRy, ex + eyeRx, eyeY + eyeRy)
                fillPaint.shader = null
                fillPaint.color = Color.argb(
                    (255f * alpha * ovalAlpha).toInt(), 18, 20, 32,
                )
                canvas.drawOval(tmpRect, fillPaint)
                if (open > 0.35f) {
                    // Boro + choto duto highlight — chokh jibonto lage.
                    fillPaint.color = Color.argb(
                        (235f * alpha * ovalAlpha).toInt(), 255, 255, 255,
                    )
                    canvas.drawCircle(
                        ex + eyeRx * 0.32f + curLookX * eyeRx * 0.2f,
                        eyeY - eyeRy * 0.38f, eyeRx * 0.34f, fillPaint,
                    )
                    fillPaint.color = Color.argb(
                        (150f * alpha * ovalAlpha).toInt(), 190, 225, 255,
                    )
                    canvas.drawCircle(
                        ex - eyeRx * 0.30f, eyeY + eyeRy * 0.42f,
                        eyeRx * 0.18f, fillPaint,
                    )
                }
            }

            // HAPPY chokh: ulto U arc (^ ^).
            if (curHappyEyes > 0.03f) {
                strokePaint.strokeWidth = size * 0.020f
                strokePaint.color = Color.argb(
                    (255f * alpha * curHappyEyes).toInt(), 18, 20, 32,
                )
                tmpRect.set(
                    ex - eyeRx * 1.25f, eyeY - eyeRy * 0.75f,
                    ex + eyeRx * 1.25f, eyeY + eyeRy * 0.95f,
                )
                canvas.drawArc(tmpRect, 200f, 140f, false, strokePaint)
            }
        }

        // Mukh: khola thakle gol, na hole hashir arc (smile onujayi bak).
        val mouthY = cy + height * 0.145f + curLookY * size * 0.012f
        val mouthCx = faceCx + curLookX * size * 0.012f
        if (curMouthOpen > 0.08f) {
            val mw = size * (0.038f + 0.030f * curSmile)
            val mh = size * 0.075f * curMouthOpen
            tmpRect.set(mouthCx - mw, mouthY - mh * 0.35f, mouthCx + mw, mouthY + mh)
            fillPaint.shader = null
            fillPaint.color = Color.argb((255f * alpha).toInt(), 70, 30, 45)
            canvas.drawOval(tmpRect, fillPaint)
            // Jihba: niche halka golapi.
            tmpRect.set(
                mouthCx - mw * 0.62f, mouthY + mh * 0.38f,
                mouthCx + mw * 0.62f, mouthY + mh * 0.96f,
            )
            fillPaint.color = Color.argb((220f * alpha).toInt(), 255, 130, 155)
            canvas.drawOval(tmpRect, fillPaint)
        } else {
            val mw = size * (0.055f + 0.045f * curSmile)
            val curve = size * (0.010f + 0.045f * curSmile)
            mouthPath.reset()
            mouthPath.moveTo(mouthCx - mw, mouthY)
            mouthPath.quadTo(mouthCx, mouthY + curve * 2f, mouthCx + mw, mouthY)
            strokePaint.strokeWidth = size * 0.017f
            strokePaint.color = Color.argb((235f * alpha).toInt(), 35, 42, 70)
            canvas.drawPath(mouthPath, strokePaint)
        }
    }

    /**
     * Play-button moto triangle path [trianglePath]-e banai: bam dik
     * khara, dan dike mukh, tin corner-i norom gol.
     */
    private fun roundedTrianglePath(cx: Float, cy: Float, width: Float, height: Float) {
        val ax = cx - width / 2f
        val ay = cy - height / 2f
        val bx = cx + width / 2f
        val by = cy
        val cx2 = cx - width / 2f
        val cy2 = cy + height / 2f
        val xs = floatArrayOf(ax, bx, cx2)
        val ys = floatArrayOf(ay, by, cy2)

        // Corner radius choto edge-er ordhek-er beshi hobe na.
        var minEdge = Float.MAX_VALUE
        for (i in 0..2) {
            val j = (i + 1) % 3
            val dx = xs[j] - xs[i]
            val dy = ys[j] - ys[i]
            minEdge = min(minEdge, sqrt(dx * dx + dy * dy))
        }
        val r = min(width * 0.17f, minEdge * 0.46f)

        trianglePath.reset()
        for (i in 0..2) {
            val prev = (i + 2) % 3
            val next = (i + 1) % 3
            val p1x = xs[i] + unitX(xs[prev] - xs[i], ys[prev] - ys[i]) * r
            val p1y = ys[i] + unitY(xs[prev] - xs[i], ys[prev] - ys[i]) * r
            val p2x = xs[i] + unitX(xs[next] - xs[i], ys[next] - ys[i]) * r
            val p2y = ys[i] + unitY(xs[next] - xs[i], ys[next] - ys[i]) * r
            if (i == 0) trianglePath.moveTo(p1x, p1y) else trianglePath.lineTo(p1x, p1y)
            trianglePath.quadTo(xs[i], ys[i], p2x, p2y)
        }
        trianglePath.close()
    }

    private fun unitX(dx: Float, dy: Float): Float {
        val len = sqrt(dx * dx + dy * dy)
        return if (len == 0f) 0f else dx / len
    }

    private fun unitY(dx: Float, dy: Float): Float {
        val len = sqrt(dx * dx + dy * dy)
        return if (len == 0f) 0f else dy / len
    }

    /**
     * Majhe majhe chokh pitpit: smoothstep-e bondho-khola, majhe majhe
     * double-blink (proti 3 cycle-e ekbar) — jibonto lage.
     */
    private fun blinkScale(t: Double): Float {
        val cycle = 4.2
        val phase = t % cycle
        val blink = blinkCurve(phase)
        val doubleBlink = if ((t / cycle).toInt() % 3 == 1) {
            blinkCurve(phase - 0.30)
        } else {
            1f
        }
        return min(blink, doubleBlink)
    }

    /** Ekta blink: 0.09s bondho, 0.05s dhore, 0.11s khola. */
    private fun blinkCurve(phase: Double): Float {
        fun smooth(x: Double): Float {
            val c = x.coerceIn(0.0, 1.0)
            return (c * c * (3.0 - 2.0 * c)).toFloat()
        }
        return when {
            phase < 0.0 || phase >= 0.25 -> 1f
            phase < 0.09 -> 1f - smooth(phase / 0.09) * 0.93f
            phase < 0.14 -> 0.07f
            else -> 0.07f + smooth((phase - 0.14) / 0.11) * 0.93f
        }
    }

    // ------------------------------------------------------------------
    // Start button (mode 2): boro nil gol, triangle upore, "Start" niche.
    // ------------------------------------------------------------------

    private fun drawStartButton(
        canvas: Canvas, cx: Float, cy: Float, base: Float, t: Double,
    ) {
        val radius = base * 0.44f
        val pressScale = if (isPressed) 0.962f else 1f
        // Chap dile button niche name + shadow kome — chap khawa 3D vab.
        val pressDrop = if (isPressed) radius * 0.022f else 0f

        // Baire pulse glow (expression onujayi jole).
        val pulse = 0.88f + 0.12f * sin(t * 2.4).toFloat()
        drawGlow(
            canvas, cx, cy, radius * 1.28f * pulse,
            ((45f + 85f * curGlowBoost) * pulse).toInt(),
        )

        // Ghurnayman alo-ring: spinDeg diye ghore (active obosthay
        // MainActivity spin chalai) — lekha/character ghore na, shudhu
        // kinara alo ghore, tai pora jay abar kaj cholche-o bojha jay.
        val spinNorm = ((spinDeg % 360f) + 360f) % 360f
        if (spinNorm > 0.5f || expression != Expression.IDLE) {
            canvas.save()
            canvas.rotate(spinDeg, cx, cy)
            strokePaint.strokeWidth = radius * 0.045f
            strokePaint.color = Color.argb(
                (90f + 110f * curGlowBoost).toInt().coerceIn(0, 255), 140, 220, 255,
            )
            tmpRect.set(
                cx - radius * 1.045f, cy - radius * 1.045f,
                cx + radius * 1.045f, cy + radius * 1.045f,
            )
            canvas.drawArc(tmpRect, -70f, 105f, false, strokePaint)
            strokePaint.color = Color.argb(70, 255, 120, 220)
            canvas.drawArc(tmpRect, 115f, 55f, false, strokePaint)
            // Ring-er mathay ujjol bindu.
            fillPaint.shader = null
            fillPaint.color = Color.argb(235, 220, 248, 255)
            canvas.drawCircle(
                cx + radius * 1.045f * cos(Math.toRadians(35.0)).toFloat(),
                cy + radius * 1.045f * sin(Math.toRadians(35.0)).toFloat(),
                radius * 0.038f, fillPaint,
            )
            canvas.restore()
        }

        canvas.save()
        canvas.translate(0f, pressDrop)
        canvas.scale(pressScale, pressScale, cx, cy)

        // Matir norom shadow: chap dile choto/garo hoy.
        val shadowR = radius * if (isPressed) 0.96f else 1.04f
        fillPaint.alpha = 255
        fillPaint.shader = RadialGradient(
            cx, cy + radius * 0.20f, shadowR,
            Color.argb(if (isPressed) 150 else 115, 0, 50, 180),
            Color.TRANSPARENT, Shader.TileMode.CLAMP,
        )
        canvas.save()
        canvas.scale(1f, 0.42f, cx, cy + radius * 0.20f)
        canvas.drawCircle(cx, cy + radius * 0.20f, shadowR, fillPaint)
        canvas.restore()
        fillPaint.shader = null

        // 3D thickness: button-er pasher deyal (niche garo nil layer).
        for (i in 5 downTo 1) {
            val f = i / 5f
            fillPaint.color = Color.rgb(
                (0f + 8f * (1f - f)).toInt(),
                (52f + 30f * (1f - f)).toInt(),
                (165f + 45f * (1f - f)).toInt(),
            )
            canvas.drawCircle(cx, cy + radius * 0.045f * f, radius, fillPaint)
        }

        // Nil dome: radial gradient, alo upor-bam theke.
        fillPaint.shader = RadialGradient(
            cx - radius * 0.38f, cy - radius * 0.44f, radius * 1.6f,
            intArrayOf(
                Color.rgb(135, 210, 255),
                Color.rgb(35, 125, 255),
                Color.rgb(0, 70, 218),
            ),
            floatArrayOf(0f, 0.52f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, radius, fillPaint)
        fillPaint.shader = null

        // Dome-er vitore clip: gloss, niche shade, dan pashe rim shade.
        canvas.save()
        val domeClip = Path().apply {
            addCircle(cx, cy, radius, Path.Direction.CW)
        }
        canvas.clipPath(domeClip)
        canvas.save()
        canvas.rotate(-18f, cx, cy - radius * 0.55f)
        tmpRect.set(
            cx - radius * 0.55f, cy - radius * 0.86f,
            cx + radius * 0.55f, cy - radius * 0.28f,
        )
        fillPaint.shader = RadialGradient(
            cx, cy - radius * 0.60f, radius * 0.62f,
            Color.argb(105, 255, 255, 255), Color.TRANSPARENT,
            Shader.TileMode.CLAMP,
        )
        canvas.drawOval(tmpRect, fillPaint)
        canvas.restore()
        // Niche inner shadow — dome gol mone hoy.
        fillPaint.shader = LinearGradient(
            cx, cy + radius * 0.35f, cx, cy + radius,
            Color.TRANSPARENT, Color.argb(95, 0, 35, 130),
            Shader.TileMode.CLAMP,
        )
        tmpRect.set(cx - radius, cy, cx + radius, cy + radius)
        canvas.drawRect(tmpRect, fillPaint)
        fillPaint.shader = null
        canvas.restore()

        // Bevel kinara: baire halka, vitore sada rim (upore beshi).
        strokePaint.strokeWidth = radius * 0.020f
        strokePaint.color = Color.argb(80, 190, 230, 255)
        canvas.drawCircle(cx, cy, radius - strokePaint.strokeWidth / 2f, strokePaint)
        strokePaint.strokeWidth = radius * 0.030f
        strokePaint.color = Color.argb(165, 255, 255, 255)
        tmpRect.set(
            cx - radius * 0.965f, cy - radius * 0.965f,
            cx + radius * 0.965f, cy + radius * 0.965f,
        )
        canvas.drawArc(tmpRect, 165f, 150f, false, strokePaint)
        strokePaint.color = Color.argb(70, 0, 40, 140)
        canvas.drawArc(tmpRect, 25f, 130f, false, strokePaint)

        // Sada triangle character upore (expression shoho, halka bob).
        // IDLE-te frame loop bondho thake bole blink/bob tokhon sthir
        // (na hole chokh bondho obosthay atke thakte parto).
        val animating = spinNorm > 0.5f || expression != Expression.IDLE
        val charBob = if (animating) sin(t * 2.2).toFloat() * radius * 0.012f else 0f
        drawCharacter(
            canvas, cx, cy - radius * 0.30f + charBob,
            radius * 0.88f, 1f, if (animating) blinkScale(t) else 1f,
        )

        // "Start" sada bold niche, govir shadow shoho (3D lekha).
        textPaint.textSize = radius * 0.34f
        textPaint.letterSpacing = 0.02f
        val fm = textPaint.fontMetrics
        val textY = cy + radius * 0.52f - (fm.ascent + fm.descent) / 2f
        textPaint.color = Color.argb(110, 0, 35, 130)
        canvas.drawText("Start", cx, textY + radius * 0.030f, textPaint)
        textPaint.color = Color.argb(70, 0, 60, 170)
        canvas.drawText("Start", cx, textY + radius * 0.016f, textPaint)
        textPaint.color = Color.WHITE
        canvas.drawText("Start", cx, textY, textPaint)

        canvas.restore()
    }

    // ------------------------------------------------------------------
    // Sahajjo: background, glow, matir shadow, easing.
    // ------------------------------------------------------------------

    private fun drawBlackBackground(canvas: Canvas, w: Float, h: Float, cx: Float, cy: Float, base: Float) {
        fillPaint.alpha = 255
        fillPaint.shader = RadialGradient(
            cx, cy, base * 0.85f,
            intArrayOf(Color.rgb(16, 20, 38), Color.BLACK),
            floatArrayOf(0f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, w, h, fillPaint)
        fillPaint.shader = null
    }

    /**
     * Tin-stor glow: bairer cyan halka, majhe nil, vitore sada-nil
     * ujjol kendro — ek stor-er cheye onek govir/premium lage.
     */
    private fun drawGlow(canvas: Canvas, cx: Float, cy: Float, radius: Float, alpha: Int) {
        if (alpha <= 0 || radius <= 0f) return
        val a = alpha.coerceIn(0, 255)
        fillPaint.alpha = 255
        fillPaint.shader = RadialGradient(
            cx, cy, radius,
            intArrayOf(
                Color.argb((a * 0.85f).toInt(), 190, 232, 255),
                Color.argb((a * 0.55f).toInt(), 80, 170, 255),
                Color.argb((a * 0.22f).toInt(), 40, 110, 255),
                Color.TRANSPARENT,
            ),
            floatArrayOf(0f, 0.38f, 0.72f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, radius, fillPaint)
        fillPaint.shader = null
    }

    private fun drawGroundShadow(
        canvas: Canvas, cx: Float, cy: Float, halfWidth: Float,
        bob: Float, base: Float,
    ) {
        // Character upore uthle shadow choto/halka, niche namle boro/garo.
        // Gradient diye kinara norom — flat oval-er moto lage na.
        val lift = (bob / (base * 0.028f)).coerceIn(-1f, 1f)
        val scaleX = 1f - 0.12f * lift
        val alpha = (130f - 45f * lift).toInt().coerceIn(0, 255)
        fillPaint.alpha = 255
        fillPaint.shader = RadialGradient(
            cx, cy, halfWidth * scaleX,
            intArrayOf(
                Color.argb(alpha, 25, 70, 190),
                Color.argb((alpha * 0.45f).toInt(), 30, 90, 210),
                Color.TRANSPARENT,
            ),
            floatArrayOf(0f, 0.62f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.save()
        canvas.scale(1f, 0.20f, cx, cy)
        canvas.drawCircle(cx, cy, halfWidth * scaleX, fillPaint)
        canvas.restore()
        fillPaint.shader = null
    }

    private fun easeOutCubic(p: Float): Float {
        val q = 1f - p
        return 1f - q * q * q
    }

    private fun easeOutBack(p: Float): Float {
        val c1 = 1.70158f
        val c3 = c1 + 1f
        val q = p - 1f
        return 1f + c3 * q * q * q + c1 * q * q
    }

    private companion object {
        const val MODE_CHARACTER = 1
        const val MODE_START = 2

        // Iridescent foil rong: cyan -> nil -> magenta -> sobuj -> beguni.
        val FOIL_COLORS = intArrayOf(
            Color.rgb(0, 229, 255),
            Color.rgb(64, 120, 255),
            Color.rgb(255, 64, 200),
            Color.rgb(64, 255, 170),
            Color.rgb(140, 90, 255),
        )
        val FOIL_POSITIONS = floatArrayOf(0f, 0.30f, 0.55f, 0.80f, 1f)

        // Packet-er charpasher sparkle jayga (x, y, map — base-er onupat).
        val SPARKLE_SPOTS = arrayOf(
            floatArrayOf(-0.40f, -0.34f, 0.030f),
            floatArrayOf(0.42f, -0.26f, 0.024f),
            floatArrayOf(0.38f, 0.36f, 0.028f),
            floatArrayOf(-0.44f, 0.22f, 0.020f),
            floatArrayOf(0.10f, -0.46f, 0.018f),
            floatArrayOf(-0.18f, 0.44f, 0.016f),
            floatArrayOf(0.46f, 0.08f, 0.015f),
        )

        // Character drop shadow layer (offset onupat + alpha).
        val SHADOW_STEPS = floatArrayOf(0.034f, 0.024f, 0.015f, 0.008f)
        val SHADOW_ALPHAS = intArrayOf(26, 42, 62, 84)
    }
}
