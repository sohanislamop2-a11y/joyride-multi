package com.brokotha.core

import android.content.Context
import android.content.Intent
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

// BroKotha Part3: Accessibility service ar pure core-er majhe setu (adapter).
// ScreenSource/ActionRunner interface core-e, asol kaj BroAccessibilityService-e.
// Clean-room: nijer design, karo code copy na.

/**
 * Service-er UiNode gachh-ke core-er ScreenNode gachh-e bodlay.
 * Password text service-ei mask kora thake, ekhane ar khola hoy na.
 * Prottek read()-e click kora jay emon item-gulor number-talaika
 * [lastNumbered]-e rekhe dey, jate server decider number diye tap bolte pare.
 */
class ServiceScreenSource : ScreenSource {

    /** Sesh read()-er number-doa clickable item. Onno thread thekeo pora jay. */
    @Volatile
    var lastNumbered: List<NumberedItem> = emptyList()
        private set

    override fun read(): ScreenNode? {
        val tree = BroAccessibilityService.instance?.readWindowTree() ?: run {
            lastNumbered = emptyList()
            return null
        }
        val root = convert(tree)
        lastNumbered = root.flatten().numberedClickables()
        return root
    }

    /** Sesh screen-er number-doa item-gulo; screen pora na hole khali. */
    fun numbered(): List<NumberedItem> = lastNumbered

    private fun convert(node: BroAccessibilityService.UiNode): ScreenNode = ScreenNode(
        text = node.text,
        description = node.contentDescription,
        clickable = node.clickable,
        editable = node.editable,
        password = node.password,
        bounds = Bounds(
            left = node.bounds.left,
            top = node.bounds.top,
            right = node.bounds.right,
            bottom = node.bounds.bottom,
        ),
        children = node.children.map(::convert),
    )
}

/**
 * CoreAction asole phone-e chalai. Gesture callback-asha porjonto
 * sorbochcho 3 second opekkha kore (blocking; background thread theke dakun).
 * Service chalu na thakle gesture/back/home/type false ferot dey;
 * OpenApp/Wait/Stop service charao chole.
 */
class ServiceActionRunner(context: Context) : ActionRunner {

    private val appContext: Context = context.applicationContext

    override fun run(action: CoreAction): Boolean = when (action) {
        is CoreAction.Tap -> gesture { service, done ->
            service.tap(action.x.toFloat(), action.y.toFloat(), done)
        }
        is CoreAction.LongPress -> gesture { service, done ->
            service.longPress(action.x.toFloat(), action.y.toFloat(), done)
        }
        // Service-er swipe duration fixed (300ms), tai action.durationMs ekhane
        // kaj-e lage na — service API-te duration deoar jayga nai.
        is CoreAction.Swipe -> gesture { service, done ->
            service.swipe(
                action.startX.toFloat(), action.startY.toFloat(),
                action.endX.toFloat(), action.endY.toFloat(), done,
            )
        }
        CoreAction.Back -> BroAccessibilityService.instance?.goBack() ?: false
        CoreAction.Home -> BroAccessibilityService.instance?.goHome() ?: false
        is CoreAction.TypeText ->
            BroAccessibilityService.instance?.setFocusedText(action.text) ?: false
        is CoreAction.OpenApp -> openApp(action.packageName)
        is CoreAction.Wait -> waitMs(action.durationMs)
        is CoreAction.Stop -> true
    }

    /** Callback-ke latch diye blocking banai; 3 second-e na ele false. */
    private fun gesture(
        start: (BroAccessibilityService, (Boolean) -> Unit) -> Unit,
    ): Boolean {
        val service = BroAccessibilityService.instance ?: return false
        val latch = CountDownLatch(1)
        val result = AtomicBoolean(false)
        start(service) { ok ->
            result.set(ok)
            latch.countDown()
        }
        return try {
            latch.await(GESTURE_TIMEOUT_MS, TimeUnit.MILLISECONDS) && result.get()
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            false
        }
    }

    private fun openApp(packageName: String): Boolean {
        val intent = appContext.packageManager
            .getLaunchIntentForPackage(packageName) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            appContext.startActivity(intent)
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun waitMs(durationMs: Long): Boolean {
        if (durationMs <= 0) return true
        return try {
            Thread.sleep(durationMs)
            true
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            false
        }
    }

    private companion object {
        const val GESTURE_TIMEOUT_MS = 3_000L
    }
}
