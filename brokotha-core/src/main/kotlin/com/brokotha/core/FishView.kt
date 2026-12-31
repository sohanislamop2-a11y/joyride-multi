package com.brokotha.core

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import kotlin.math.PI
import kotlin.math.sin

/**
 * BroKotha-r mach bondhu — pura canvas-e aka, kono chobi file nai.
 * Mach-ta aste aste shatar kate, lej nare, mukh diye bubble chare,
 * majhe majhe chokh pitpit kore. [excited] true hole druto shatar kate
 * (mic shunche ba kaj cholche bojhate).
 */
class FishView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    /** true = druto shatar + beshi bubble (shunche / kaj cholche). */
    @Volatile
    var excited: Boolean = false

    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 150, 60) }
    private val bellyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 205, 140) }
    private val finPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(230, 90, 40) }
    private val stripePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(20, 140, 150) }
    private val eyeWhitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(25, 25, 35) }
    private val bubblePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(110, 190, 235, 255)
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }
    private val weedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(150, 40, 170, 120)
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private data class Bubble(var x: Float, var y: Float, var r: Float, var speed: Float)

    private val bubbles = ArrayList<Bubble>()
    private var lastBubbleAt = 0L
    private var running = false

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        running = true
        postInvalidateOnAnimation()
    }

    override fun onDetachedFromWindow() {
        running = false
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val now = SystemClock.uptimeMillis()
        val t = now / 1000.0
        val speed = if (excited) 0.55 else 0.22

        drawSeaweed(canvas, w, h, t)

        // Mach-ta dan-bam ghure; prante gele mukh ultay.
        val cycle = (t * speed) % 2.0
        val goingRight = cycle < 1.0
        val progress = if (goingRight) cycle else 2.0 - cycle
        val fishLen = minOf(w * 0.42f, h * 1.15f)
        val margin = fishLen * 0.62f
        val cx = (margin + (w - 2 * margin) * progress).toFloat()
        val cy = h * 0.52f + (sin(t * 2.1) * h * 0.055).toFloat()
        val dir = if (goingRight) 1f else -1f

        spawnBubble(now, cx + dir * fishLen * 0.48f, cy - fishLen * 0.05f)
        drawBubbles(canvas, h)
        drawFish(canvas, cx, cy, fishLen, dir, t)

        if (running) postInvalidateOnAnimation()
    }

    private fun drawFish(canvas: Canvas, cx: Float, cy: Float, len: Float, dir: Float, t: Double) {
        val bodyH = len * 0.52f
        val wag = sin(t * if (excited) 14.0 else 8.0).toFloat()
        canvas.save()
        canvas.translate(cx, cy)
        canvas.scale(dir, 1f)
        // Halka dol khawa.
        canvas.rotate((sin(t * 2.1) * 4.0).toFloat())

        // Lej (pichone, wag kore).
        val tail = Path().apply {
            moveTo(-len * 0.34f, 0f)
            quadraticTo(-len * 0.58f, -bodyH * 0.55f + wag * bodyH * 0.22f, -len * 0.62f, -bodyH * 0.62f + wag * bodyH * 0.3f)
            quadraticTo(-len * 0.5f, wag * bodyH * 0.18f, -len * 0.62f, bodyH * 0.62f + wag * bodyH * 0.3f)
            quadraticTo(-len * 0.58f, bodyH * 0.55f + wag * bodyH * 0.22f, -len * 0.34f, 0f)
            close()
        }
        canvas.drawPath(tail, finPaint)

        // Shorir.
        val body = RectF(-len * 0.42f, -bodyH / 2f, len * 0.5f, bodyH / 2f)
        canvas.drawOval(body, bodyPaint)

        // Pet-er halka rong.
        val belly = RectF(-len * 0.3f, bodyH * 0.08f, len * 0.42f, bodyH * 0.48f)
        canvas.drawOval(belly, bellyPaint)

        // Gaye duto dag (clip kore shorirer vitore rakhi).
        canvas.save()
        val clip = Path().apply { addOval(body, Path.Direction.CW) }
        canvas.clipPath(clip)
        for (i in 0..1) {
            val sx = -len * 0.12f + i * len * 0.2f
            val stripe = Path().apply {
                moveTo(sx, -bodyH * 0.55f)
                quadraticTo(sx + len * 0.07f, 0f, sx, bodyH * 0.55f)
                lineTo(sx + len * 0.09f, bodyH * 0.55f)
                quadraticTo(sx + len * 0.16f, 0f, sx + len * 0.09f, -bodyH * 0.55f)
                close()
            }
            canvas.drawPath(stripe, stripePaint)
        }
        canvas.restore()

        // Pither pakhna.
        val dorsal = Path().apply {
            moveTo(-len * 0.18f, -bodyH * 0.42f)
            quadraticTo(len * 0.02f, -bodyH * 0.85f, len * 0.16f, -bodyH * 0.4f)
            quadraticTo(len * 0.0f, -bodyH * 0.3f, -len * 0.18f, -bodyH * 0.42f)
            close()
        }
        canvas.drawPath(dorsal, finPaint)

        // Pasher pakhna (dol khay).
        val sideFin = Path().apply {
            moveTo(len * 0.02f, bodyH * 0.12f)
            quadraticTo(-len * 0.16f, bodyH * (0.42f + wag * 0.1f), -len * 0.2f, bodyH * (0.6f + wag * 0.12f))
            quadraticTo(-len * 0.02f, bodyH * 0.52f, len * 0.1f, bodyH * 0.3f)
            close()
        }
        canvas.drawPath(sideFin, finPaint)

        // Chokh — majhe majhe pitpit.
        val eyeX = len * 0.3f
        val eyeY = -bodyH * 0.14f
        val eyeR = len * 0.075f
        val blinkPhase = (t % 3.7)
        if (blinkPhase < 0.12) {
            val lid = Paint(eyePaint).apply {
                style = Paint.Style.STROKE
                strokeWidth = eyeR * 0.45f
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawLine(eyeX - eyeR, eyeY, eyeX + eyeR, eyeY, lid)
        } else {
            canvas.drawCircle(eyeX, eyeY, eyeR, eyeWhitePaint)
            canvas.drawCircle(eyeX + eyeR * 0.25f, eyeY, eyeR * 0.55f, eyePaint)
            canvas.drawCircle(eyeX + eyeR * 0.45f, eyeY - eyeR * 0.25f, eyeR * 0.2f, eyeWhitePaint)
        }

        // Mukh — choto hashi, excited hole gol "o".
        val mouthPaint = Paint(eyePaint).apply {
            style = Paint.Style.STROKE
            strokeWidth = len * 0.016f
            strokeCap = Paint.Cap.ROUND
        }
        if (excited) {
            canvas.drawCircle(len * 0.44f, bodyH * 0.14f, len * 0.035f, mouthPaint)
        } else {
            canvas.drawArc(
                RectF(len * 0.36f, bodyH * 0.02f, len * 0.5f, bodyH * 0.3f),
                25f, 95f, false, mouthPaint,
            )
        }

        // Gal-e halka lalche dag.
        val cheekPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(90, 255, 90, 90) }
        canvas.drawCircle(len * 0.22f, bodyH * 0.16f, len * 0.055f, cheekPaint)

        canvas.restore()
    }

    private fun spawnBubble(now: Long, mouthX: Float, mouthY: Float) {
        val interval = if (excited) 260L else 750L
        if (now - lastBubbleAt < interval || bubbles.size >= 26) return
        lastBubbleAt = now
        val jitter = ((now % 37) - 18).toFloat()
        bubbles.add(
            Bubble(
                x = mouthX + jitter,
                y = mouthY,
                r = 5f + (now % 11).toFloat(),
                speed = 1.1f + (now % 7) * 0.22f,
            ),
        )
    }

    private fun drawBubbles(canvas: Canvas, h: Float) {
        val it = bubbles.iterator()
        while (it.hasNext()) {
            val b = it.next()
            b.y -= b.speed * if (excited) 1.7f else 1f
            b.x += sin((b.y + b.r * 10f) / 22f) * 0.7f
            if (b.y + b.r < 0f) {
                it.remove()
                continue
            }
            canvas.drawCircle(b.x, b.y, b.r, bubblePaint)
            canvas.drawCircle(b.x - b.r * 0.35f, b.y - b.r * 0.35f, b.r * 0.22f, bubblePaint)
        }
    }

    private fun drawSeaweed(canvas: Canvas, w: Float, h: Float, t: Double) {
        weedPaint.strokeWidth = h * 0.035f
        val spots = floatArrayOf(0.06f, 0.13f, 0.88f, 0.95f)
        for ((i, fx) in spots.withIndex()) {
            val baseX = w * fx
            val weedH = h * (0.34f + (i % 2) * 0.14f)
            val sway = (sin(t * 1.6 + i * PI / 2) * w * 0.018).toFloat()
            val path = Path().apply {
                moveTo(baseX, h)
                quadraticTo(baseX + sway, h - weedH * 0.55f, baseX - sway * 0.6f, h - weedH)
            }
            canvas.drawPath(path, weedPaint)
        }
    }
}
