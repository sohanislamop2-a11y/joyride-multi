package com.brokotha.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
 * Voxa-r mach bondhu.
 *
 * Prothom pochondo: assets/fish/fish_frame_000.png … 047.png (48 frame,
 * 512x512 transparent) frame animation. Frame gulo ekbar-i background
 * thread-e decode hoye shared cache-e thake (sorbochcho 512px), tai
 * Intro ar Main duijaygay-i eki cache kaj kore, abar decode hoy na.
 *
 * Cache ready na howa porjonto, ba kono frame na pele / decode fail
 * hole / OOM hole, ager pura Canvas-e aka mach-tai fallback hisebe
 * chole — faka screen ba crash hobe na. Frame mode-e bubble/seaweed
 * chobir vitorei ache, tai canvas-er bubble/seaweed tokhon aka hoy na.
 *
 * [excited] true hole druto shatar kate (mic shunche ba kaj cholche
 * bojhate) ar frame-o druto chole (24 fps, nahole 12 fps).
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

    private val framePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val frameDst = RectF()

    /** Frame animation-er choloman obosthan (frame number, vognangsho soho). */
    private var framePhase = 0.0
    private var lastDrawAt = 0L

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        running = true
        lastDrawAt = 0L
        ensureFramesLoading(context.applicationContext)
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

        // Mach-ta dan-bam ghure; prante gele mukh ultay.
        val cycle = (t * speed) % 2.0
        val goingRight = cycle < 1.0
        val progress = if (goingRight) cycle else 2.0 - cycle
        val fishLen = minOf(w * 0.42f, h * 1.15f)
        val margin = fishLen * 0.62f
        val cx = (margin + (w - 2 * margin) * progress).toFloat()
        val cy = h * 0.52f + (sin(t * 2.1) * h * 0.055).toFloat()
        val dir = if (goingRight) 1f else -1f

        val frames = readyFrames()
        if (frames != null) {
            drawFrameFish(canvas, frames, now, cx, cy, fishLen, dir)
        } else {
            // Canvas fallback: cache ready na / fail — ager aka mach.
            lastDrawAt = now
            drawSeaweed(canvas, w, h, t)
            spawnBubble(now, cx + dir * fishLen * 0.48f, cy - fishLen * 0.05f)
            drawBubbles(canvas, h)
            drawFish(canvas, cx, cy, fishLen, dir, t)
        }

        if (running) postInvalidateOnAnimation()
    }

    /**
     * 48 frame-er animation: excited hole 24 fps, nahole 12 fps.
     * Frame chobite mach pray 88% chaora ar kendro theke ektu upore,
     * tai draw size/offset shei onujayi milano.
     */
    private fun drawFrameFish(
        canvas: Canvas,
        frames: Array<Bitmap>,
        now: Long,
        cx: Float,
        cy: Float,
        fishLen: Float,
        dir: Float,
    ) {
        val dtMs = if (lastDrawAt == 0L) 0L else (now - lastDrawAt).coerceIn(0L, 100L)
        lastDrawAt = now
        val fps = if (excited) 24.0 else 12.0
        framePhase = (framePhase + dtMs * fps / 1000.0) % FRAME_COUNT
        val bitmap = frames[framePhase.toInt()]

        val drawSize = fishLen / 0.88f
        val frameCx = cx
        val frameCy = cy + drawSize * 0.08f
        frameDst.set(
            frameCx - drawSize / 2f,
            frameCy - drawSize / 2f,
            frameCx + drawSize / 2f,
            frameCy + drawSize / 2f,
        )
        canvas.save()
        if (dir < 0f) canvas.scale(-1f, 1f, frameCx, frameCy)
        canvas.drawBitmap(bitmap, null, frameDst, framePaint)
        canvas.restore()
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
            quadTo(-len * 0.58f, -bodyH * 0.55f + wag * bodyH * 0.22f, -len * 0.62f, -bodyH * 0.62f + wag * bodyH * 0.3f)
            quadTo(-len * 0.5f, wag * bodyH * 0.18f, -len * 0.62f, bodyH * 0.62f + wag * bodyH * 0.3f)
            quadTo(-len * 0.58f, bodyH * 0.55f + wag * bodyH * 0.22f, -len * 0.34f, 0f)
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
                quadTo(sx + len * 0.07f, 0f, sx, bodyH * 0.55f)
                lineTo(sx + len * 0.09f, bodyH * 0.55f)
                quadTo(sx + len * 0.16f, 0f, sx + len * 0.09f, -bodyH * 0.55f)
                close()
            }
            canvas.drawPath(stripe, stripePaint)
        }
        canvas.restore()

        // Pither pakhna.
        val dorsal = Path().apply {
            moveTo(-len * 0.18f, -bodyH * 0.42f)
            quadTo(len * 0.02f, -bodyH * 0.85f, len * 0.16f, -bodyH * 0.4f)
            quadTo(len * 0.0f, -bodyH * 0.3f, -len * 0.18f, -bodyH * 0.42f)
            close()
        }
        canvas.drawPath(dorsal, finPaint)

        // Pasher pakhna (dol khay).
        val sideFin = Path().apply {
            moveTo(len * 0.02f, bodyH * 0.12f)
            quadTo(-len * 0.16f, bodyH * (0.42f + wag * 0.1f), -len * 0.2f, bodyH * (0.6f + wag * 0.12f))
            quadTo(-len * 0.02f, bodyH * 0.52f, len * 0.1f, bodyH * 0.3f)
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
                quadTo(baseX + sway, h - weedH * 0.55f, baseX - sway * 0.6f, h - weedH)
            }
            canvas.drawPath(path, weedPaint)
        }
    }

    private companion object {
        const val FRAME_COUNT = 48
        const val MAX_FRAME_PX = 512

        private enum class FramesState { NOT_STARTED, LOADING, READY, FAILED }

        @Volatile
        private var framesState = FramesState.NOT_STARTED

        /** Sob frame ready holei ekbare publish hoy; ordhek cache kokhono na. */
        @Volatile
        private var cachedFrames: Array<Bitmap>? = null

        fun readyFrames(): Array<Bitmap>? =
            if (framesState == FramesState.READY) cachedFrames else null

        /**
         * Prothom FishView attach hole ekbar background thread-e 48 frame
         * decode kore. Jekono frame miss/fail/OOM hole FAILED — tokhon
         * Canvas fallback-i cholbe, bar bar try kore battery/RAM khabe na.
         */
        fun ensureFramesLoading(appContext: Context) {
            synchronized(this) {
                if (framesState != FramesState.NOT_STARTED) return
                framesState = FramesState.LOADING
            }
            Thread({
                val decoded = ArrayList<Bitmap>(FRAME_COUNT)
                try {
                    for (i in 0 until FRAME_COUNT) {
                        val name = "fish/fish_frame_%03d.png".format(i)
                        val bitmap = decodeFrame(appContext, name)
                            ?: throw IllegalStateException("frame decode fail: $name")
                        decoded.add(bitmap)
                    }
                    cachedFrames = decoded.toTypedArray()
                    framesState = FramesState.READY
                } catch (e: Exception) {
                    fail(decoded)
                } catch (e: OutOfMemoryError) {
                    fail(decoded)
                }
            }, "voxa-fish-frames").apply { isDaemon = true }.start()
        }

        private fun fail(decoded: List<Bitmap>) {
            decoded.forEach { if (!it.isRecycled) it.recycle() }
            cachedFrames = null
            framesState = FramesState.FAILED
        }

        /** Sorbochcho 512px-e decode: boro chobi ele inSampleSize diye namay. */
        private fun decodeFrame(appContext: Context, assetName: String): Bitmap? {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            appContext.assets.open(assetName).use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            // 512x512 source-e sample 1 thake; tar cheye boro hole
            // 512px ba tar niche namiye decode hoy.
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > MAX_FRAME_PX) {
                sample *= 2
            }
            val options = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            return appContext.assets.open(assetName).use {
                BitmapFactory.decodeStream(it, null, options)
            }
        }
    }
}
