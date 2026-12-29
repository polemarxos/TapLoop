package com.polemarxos.taploop.run

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Path
import android.os.SystemClock
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast
import com.polemarxos.taploop.R
import com.polemarxos.taploop.data.Store
import com.polemarxos.taploop.data.Step
import com.polemarxos.taploop.localized
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** Makes the taps and swipes and holds the floating panel. Does not read the screen. */
class ClickService : AccessibilityService() {
    private val scope = MainScope()
    private var overlay: Overlay? = null
    private var job: Job? = null
    private var holdUntil = 0L
    private var swallow = 0

    private val screenOff = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = stop()
    }

    override fun onServiceConnected() {
        Store.init(this, localized(this).getString(R.string.first_script))
        if (overlay == null) {
            overlay = Overlay(this, scope, onPlay = ::start, onStop = ::stop)
            registerReceiver(screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF))
        }
        live.value = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    fun showPanel(scriptId: String) { stop(); overlay?.show(scriptId) }

    /** The panel would only be in the way while our own app is open. */
    fun hidePanel() { stop(); overlay?.hide() }

    private fun start(scriptId: String) {
        val script = Store.find(scriptId) ?: return
        val o = overlay ?: return
        if (job != null) return
        if (script.steps.isEmpty()) { say(R.string.no_points); return }
        if (!o.running(true)) { o.running(false); say(R.string.no_room); return }
        job = scope.launch {
            // Give the points time to let touches through before the first tap.
            delay(350)
            var shown = 0L
            val end = Engine(script, SystemClock::elapsedRealtime, ::perform) { n ->
                val t = SystemClock.elapsedRealtime()
                if (t - shown >= 100) { shown = t; o.count(n) }
            }.run()
            job = null
            o.running(false)
            say(if (end == End.FAILED) R.string.failed else R.string.finished)
        }
    }

    fun stop() {
        val j = job ?: return
        j.cancel()
        job = null
        overlay?.running(false)
        // A long press goes on inside Android; a new gesture on our own handle ends it.
        if (SystemClock.elapsedRealtime() < holdUntil) overlay?.handlePlace()?.let { (x, y) ->
            dispatchGesture(gesture(x, y, x, y, 1), null, null)
        }
        holdUntil = 0
    }

    private suspend fun perform(step: Step): Outcome {
        val (w, h) = screenSize(this)
        fun px(v: Float, size: Int) = (v * size).coerceIn(0f, size - 1f)
        val g = gesture(px(step.x, w), px(step.y, h),
            px(if (step.swipe) step.x2 else step.x, w), px(if (step.swipe) step.y2 else step.y, h), step.hold)
        holdUntil = SystemClock.elapsedRealtime() + step.hold
        return suspendCancellableCoroutine { c ->
            val ok = dispatchGesture(g, object : GestureResultCallback() {
                override fun onCompleted(d: GestureDescription?) { if (c.isActive) c.resume(Outcome.DONE) }
                override fun onCancelled(d: GestureDescription?) { if (c.isActive) c.resume(Outcome.INTERRUPTED) }
            }, null)
            if (!ok && c.isActive) c.resume(Outcome.FAILED)
        }
    }

    private fun gesture(x: Float, y: Float, x2: Float, y2: Float, time: Long): GestureDescription {
        val path = Path().apply { moveTo(x, y); if (x2 != x || y2 != y) lineTo(x2, y2) }
        return GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, time)).build()
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        val volume = event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || event.keyCode == KeyEvent.KEYCODE_VOLUME_UP
        if (!volume) return false
        if (event.action == KeyEvent.ACTION_DOWN && job != null && Store.settings.value.volumeStop) {
            swallow = event.keyCode
            stop()
            return true
        }
        if (swallow == event.keyCode) {
            if (event.action == KeyEvent.ACTION_UP) swallow = 0
            return true
        }
        return false
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // After a turn of the screen the places mean something else.
        if (overlay?.screenChanged() == true) stop()
    }

    override fun onUnbind(intent: Intent?): Boolean { shutDown(); return super.onUnbind(intent) }
    override fun onDestroy() { shutDown(); scope.cancel(); super.onDestroy() }

    private fun shutDown() {
        stop()
        overlay?.let { it.hide(); unregisterReceiver(screenOff) }
        overlay = null
        if (live.value === this) live.value = null
    }

    private fun say(text: Int) = Toast.makeText(this, localized(this).getString(text), Toast.LENGTH_SHORT).show()

    companion object {
        /** The running service, or null while it is switched off in the settings of the phone. */
        val live = MutableStateFlow<ClickService?>(null)
        val state: StateFlow<ClickService?> = live
    }
}
