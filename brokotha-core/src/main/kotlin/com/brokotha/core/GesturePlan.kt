package com.brokotha.core

import kotlin.math.roundToLong
import kotlin.random.Random

/** Screen-er map, pixel-e. */
data class ScreenSize(val width: Int, val height: Int) {
    init {
        require(width > 0 && height > 0) { "Screen size positive hote hobe: ${width}x$height" }
    }
}

data class GesturePoint(val x: Float, val y: Float)

enum class SwipeDirection { UP, DOWN, LEFT, RIGHT }

enum class GlobalAction { BACK, HOME }

/** Ekta gesture-er plan; asol dispatch platform layer-er kaj. */
sealed interface GesturePlan {
    data class Tap(val point: GesturePoint, val durationMs: Long) : GesturePlan
    data class LongPress(val point: GesturePoint, val durationMs: Long) : GesturePlan
    data class Swipe(
        val start: GesturePoint,
        val end: GesturePoint,
        val direction: SwipeDirection,
        val durationMs: Long,
    ) : GesturePlan

    data class Global(val action: GlobalAction) : GesturePlan
}

object GesturePlanner {

    fun tap(
        screen: ScreenSize,
        point: GesturePoint,
        durationMs: Long = 80,
        variationSeed: Long? = null,
    ): GesturePlan.Tap {
        validate(screen, point)
        requireDuration(durationMs)
        val random = variationSeed?.let { Random(it) }
        return GesturePlan.Tap(
            point = random?.let { jitter(screen, point, it) } ?: point,
            durationMs = random?.let { varyDuration(durationMs, it) } ?: durationMs,
        )
    }

    fun longPress(
        screen: ScreenSize,
        point: GesturePoint,
        durationMs: Long = 600,
        variationSeed: Long? = null,
    ): GesturePlan.LongPress {
        validate(screen, point)
        requireDuration(durationMs)
        val random = variationSeed?.let { Random(it) }
        return GesturePlan.LongPress(
            point = random?.let { jitter(screen, point, it) } ?: point,
            durationMs = random?.let { varyDuration(durationMs, it) } ?: durationMs,
        )
    }

    /**
     * Direction theke start-end hisab: screen-er majhkhan diye,
     * [spanFraction] onupate lomba swipe (0.5 mane screen-er ordhek).
     */
    fun swipe(
        screen: ScreenSize,
        direction: SwipeDirection,
        durationMs: Long = 300,
        spanFraction: Float = 0.5f,
        variationSeed: Long? = null,
    ): GesturePlan.Swipe {
        requireDuration(durationMs)
        require(spanFraction > 0f && spanFraction <= 0.9f) {
            "spanFraction 0-er beshi ar 0.9-er moddhe hote hobe: $spanFraction"
        }
        val cx = (screen.width - 1) / 2f
        val cy = (screen.height - 1) / 2f
        val halfW = screen.width * spanFraction / 2f
        val halfH = screen.height * spanFraction / 2f
        val (start, end) = when (direction) {
            SwipeDirection.UP -> GesturePoint(cx, cy + halfH) to GesturePoint(cx, cy - halfH)
            SwipeDirection.DOWN -> GesturePoint(cx, cy - halfH) to GesturePoint(cx, cy + halfH)
            SwipeDirection.LEFT -> GesturePoint(cx + halfW, cy) to GesturePoint(cx - halfW, cy)
            SwipeDirection.RIGHT -> GesturePoint(cx - halfW, cy) to GesturePoint(cx + halfW, cy)
        }
        val random = variationSeed?.let { Random(it) }
        val finalStart = random?.let { jitter(screen, clamp(screen, start), it) } ?: clamp(screen, start)
        val finalEnd = random?.let { jitter(screen, clamp(screen, end), it) } ?: clamp(screen, end)
        return GesturePlan.Swipe(
            start = finalStart,
            end = finalEnd,
            direction = direction,
            durationMs = random?.let { varyDuration(durationMs, it) } ?: durationMs,
        )
    }

    fun global(action: GlobalAction): GesturePlan.Global = GesturePlan.Global(action)

    // Screen-er baire point hole ekhanei error, dispatch-e giye na.
    private fun validate(screen: ScreenSize, point: GesturePoint) {
        require(point.x >= 0f && point.x < screen.width && point.y >= 0f && point.y < screen.height) {
            "Point screen-er baire: (${point.x}, ${point.y}), screen ${screen.width}x${screen.height}"
        }
    }

    private fun requireDuration(durationMs: Long) {
        require(durationMs > 0) { "Duration positive hote hobe: $durationMs" }
    }

    private fun clamp(screen: ScreenSize, point: GesturePoint): GesturePoint = GesturePoint(
        x = point.x.coerceIn(0f, (screen.width - 1).toFloat()),
        y = point.y.coerceIn(0f, (screen.height - 1).toFloat()),
    )

    // Halka human-like norachora; seed fixed thakle test-e protibar same result.
    private fun jitter(screen: ScreenSize, point: GesturePoint, random: Random): GesturePoint {
        val maxPx = 6f
        return clamp(
            screen,
            GesturePoint(
                x = point.x + (random.nextFloat() * 2f - 1f) * maxPx,
                y = point.y + (random.nextFloat() * 2f - 1f) * maxPx,
            ),
        )
    }

    private fun varyDuration(durationMs: Long, random: Random): Long {
        val factor = 0.9f + random.nextFloat() * 0.2f // +/-10%
        return (durationMs * factor).roundToLong().coerceAtLeast(1)
    }
}
