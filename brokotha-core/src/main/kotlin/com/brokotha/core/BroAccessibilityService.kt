package com.brokotha.core

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.accessibilityservice.AccessibilityService.GestureResultCallback
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * ব্রো অ্যাক্সেসিবিলিটি সার্ভিস: স্ক্রিন পড়া, ট্যাপ/লং প্রেস/সোয়াইপ,
 * ব্যাক/হোম ও ফোকাসড ইডিটেবলে টেক্সট সেট করা। কোরোটিন নেই, কলব্যাক-ভিত্তিক।
 */
class BroAccessibilityService : AccessibilityService() {

    companion object {
        /** সার্ভিস ইনস্ট্যান্স, @Volatile দিয়ে থ্রেড নিরাপদ। */
        @Volatile
        var instance: BroAccessibilityService? = null
            private set

        private const val MAX_DEPTH = 40        // সর্বোচ্চ নেস্ট ডিপ
        private const val MAX_NODES = 300       // সর্বোচ্চ নোড সংখ্যা (low-RAM ফোন)
        private const val MAX_MASKED = 32       // পাসওয়ার্ড মাস্কের সর্বোচ্চ দৈর্ঘ্য
        private const val TAP_MS = 100L
        private const val LONG_PRESS_MS = 600L
        private const val SWIPE_MS = 300L

        private val mainHandler = Handler(Looper.getMainLooper())
    }

    /** সার্ভিস চালু হলে ইনস্ট্যান্স সেট। */
    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    /** সার্ভিস বন্ধ হলে ইনস্ট্যান্স মুছে ফেলা। */
    override fun onUnbind(intent: android.content.Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    /** একটি স্ট্রোকের গেসচার বানায়। */
    private fun singleStroke(
        x1: Float, y1: Float,
        x2: Float, y2: Float,
        durationMs: Long
    ): GestureDescription = GestureDescription.Builder()
        .addStroke(
            GestureDescription.StrokeDescription(
                Path().apply {
                    moveTo(x1, y1)
                    lineTo(x2, y2)
                },
                0L,
                durationMs
            )
        )
        .build()

    /** গেসচার চালায়; ফলাফল কলব্যাকে Boolean আসে। */
    private fun runGesture(
        description: GestureDescription,
        onResult: (Boolean) -> Unit
    ) {
        val callback = object : GestureResultCallback() {
            override fun onCompleted(gesture: GestureDescription) {
                onResult(true)
            }

            override fun onCancelled(gesture: GestureDescription) {
                onResult(false)
            }
        }
        if (!dispatchGesture(description, callback, mainHandler)) onResult(false)
    }

    /** দেওয়া পয়েন্টে ট্যাপ। */
    fun tap(x: Float, y: Float, onResult: (Boolean) -> Unit) =
        runGesture(singleStroke(x, y, x, y, TAP_MS), onResult)

    /** দেওয়া পয়েন্টে লং প্রেস। */
    fun longPress(x: Float, y: Float, onResult: (Boolean) -> Unit) =
        runGesture(singleStroke(x, y, x, y, LONG_PRESS_MS), onResult)

    /** (x1, y1) থেকে (x2, y2) পর্যন্ত সোয়াইপ। */
    fun swipe(
        x1: Float, y1: Float,
        x2: Float, y2: Float,
        onResult: (Boolean) -> Unit
    ) = runGesture(singleStroke(x1, y1, x2, y2, SWIPE_MS), onResult)

    /** গ্লোবাল ব্যাক অ্যাকশন। */
    fun goBack(): Boolean =
        performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)

    /** গ্লোবাল হোম অ্যাকশন। */
    fun goHome(): Boolean =
        performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)

    /** সাম্প্রতিক অ্যাপের তালিকা। */
    fun goRecents(): Boolean =
        performGlobalAction(AccessibilityService.GLOBAL_ACTION_RECENTS)

    /** নোটিফিকেশন প্যানেল খোলা। */
    fun openNotifications(): Boolean =
        performGlobalAction(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS)

    /** ফোকাসড ইডিটেবলে টেক্সট সেট করে; পাসওয়ার্ড ফিল্ডে false। */
    fun setFocusedText(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val node = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return false
        if (node.isPassword) return false       // পাসওয়ার্ডে টেক্সট লেখা নিষেধ
        if (!node.isEditable) return false       // শুধু ইডিটেবল নোডে লেখা যায়
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    /** সাধারণ ডেটা সহ একটি নোড (পাসওয়ার্ড টেক্সট মাস্ক করা থাকে)। */
    data class UiNode(
        val text: String?,
        val contentDescription: String?,
        val className: String?,
        val clickable: Boolean,
        val editable: Boolean,
        val password: Boolean,
        val bounds: Rect,
        val isFocused: Boolean,
        val children: List<UiNode> = emptyList()
    )

    /** বর্তমান উইন্ডোর রুট নোড ট্রি পড়ে; ডিপ ও নোড সীমা রক্ষণ করে। */
    fun readWindowTree(): UiNode? {
        val root = rootInActiveWindow ?: return null
        return buildNode(root, 0, intArrayOf(0))
    }

    private fun buildNode(
        node: AccessibilityNodeInfo,
        depth: Int,
        budget: IntArray
    ): UiNode? {
        if (depth > MAX_DEPTH || budget[0] >= MAX_NODES) return null
        budget[0]++

        val children = mutableListOf<UiNode>()
        val childCount = node.childCount
        for (i in 0 until childCount) {
            if (budget[0] >= MAX_NODES) break
            val child = node.getChild(i) ?: continue
            val built = buildNode(child, depth + 1, budget)
            if (built != null) children.add(built)
        }

        return UiNode(
            text = readableText(node),
            contentDescription = node.contentDescription?.toString(),
            className = node.className?.toString(),
            clickable = node.isClickable,
            editable = node.isEditable,
            password = node.isPassword,
            bounds = Rect().also { node.getBoundsInScreen(it) },
            isFocused = node.isFocused,
            children = children
        )
    }

    /** পাসওয়ার্ড হলে টেক্সট মাস্ক করে, আরলে মূল টেক্সট ফেরত দেয়। */
    private fun readableText(node: AccessibilityNodeInfo): String? {
        val raw = node.text?.toString()?.takeIf { it.isNotBlank() } ?: return null
        return if (node.isPassword) "•".repeat(raw.length.coerceAtMost(MAX_MASKED)) else raw
    }
}