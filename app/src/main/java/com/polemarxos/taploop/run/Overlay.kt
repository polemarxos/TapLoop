package com.polemarxos.taploop.run

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.hardware.display.DisplayManager
import android.os.Build
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.polemarxos.taploop.MainActivity
import com.polemarxos.taploop.R
import com.polemarxos.taploop.data.MAX_HOLD
import com.polemarxos.taploop.data.MAX_WAIT
import com.polemarxos.taploop.data.Repeat
import com.polemarxos.taploop.data.Script
import com.polemarxos.taploop.data.Settings
import com.polemarxos.taploop.data.Step
import com.polemarxos.taploop.data.Store
import com.polemarxos.taploop.localized
import com.polemarxos.taploop.timeText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot

private const val INK = 0xF01F1A18.toInt()
private const val ACCENT = 0xFFFF5A2C.toInt()
private const val STOP = 0xFFD92D20.toInt()

/** Size of the whole display in its present direction, bars and camera cut-out included. */
fun screenSize(context: Context): Pair<Int, Int> {
    val p = Point()
    @Suppress("DEPRECATION")
    context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY).getRealSize(p)
    return p.x to p.y
}

/** The floating panel, the points and the lines of the swipes. */
@SuppressLint("ClickableViewAccessibility")
class Overlay(
    private val service: Context,
    private val scope: CoroutineScope,
    private val onPlay: (String) -> Unit,
    private val onStop: () -> Unit,
) {
    private val wm = service.getSystemService(WindowManager::class.java)
    private var text: Context = localized(service)
    private var id: String? = null
    private var watch: Job? = null
    private var bar: Bar? = null
    private var barAt: LayoutParams? = null
    private var barHome: Pair<Int, Int>? = null
    private var lines: LinesView? = null
    private val markers = ArrayList<Marker>()
    private var sheet: View? = null
    private var hidden = false
    private var running = false
    private var size = screenSize(service)

    private class Marker(val stepId: String, val end: Boolean, val view: PointView, val at: LayoutParams)

    private fun dp(v: Int) = (v * service.resources.displayMetrics.density).toInt()

    // ---- showing and hiding ----

    fun show(scriptId: String) {
        hide()
        text = localized(service)
        size = screenSize(service)
        id = scriptId
        hidden = false
        val b = Bar(text)
        val at = params(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            x = dp(8)
            y = size.second / 6
        }
        lines = LinesView(text).also { v ->
            val p = params(size.first, size.second)
            p.flags = p.flags or LayoutParams.FLAG_NOT_TOUCHABLE
            wm.addView(v, p)
        }
        wm.addView(b, at)
        bar = b
        barAt = at
        watch = scope.launch {
            combine(Store.scripts, Store.settings) { all, s -> all.firstOrNull { it.id == scriptId } to s }
                .collect { (script, s) -> if (script == null) hide() else sync(script, s) }
        }
    }

    fun hide() {
        watch?.cancel()
        watch = null
        closeSheet()
        clearMarkers()
        lines?.let { wm.removeView(it) }
        bar?.let { wm.removeView(it) }
        lines = null
        bar = null
        barAt = null
        barHome = null
        id = null
        running = false
    }

    private fun clearMarkers() {
        markers.forEach { wm.removeView(it.view) }
        markers.clear()
    }

    /** True when the screen got another size or direction. */
    fun screenChanged(): Boolean {
        val now = screenSize(service)
        if (now == size) return false
        size = now
        val script = Store.find(id) ?: return true
        lines?.let { wm.updateViewLayout(it, (it.layoutParams as LayoutParams).apply { width = now.first; height = now.second }) }
        barHome = null
        moveBar(dp(8), now.second / 6)
        closeSheet()
        sync(script, Store.settings.value)
        return true
    }

    private fun params(w: Int, h: Int) = LayoutParams(
        w, h, LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_LAYOUT_IN_SCREEN or LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.LEFT
        if (Build.VERSION.SDK_INT >= 30) {
            setFitInsetsTypes(0)
            layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        } else {
            layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
    }

    // ---- points ----

    private fun sync(script: Script, settings: Settings) {
        val d = dp(settings.pointSize)
        val wanted = script.steps.flatMap { if (it.swipe) listOf(it.id to false, it.id to true) else listOf(it.id to false) }
        val same = markers.map { it.stepId to it.end } == wanted && markers.all { it.at.width == d }
        if (!same) {
            clearMarkers()
            script.steps.forEachIndexed { i, s ->
                addMarker(s, i + 1, false, d)
                if (s.swipe) addMarker(s, i + 1, true, d)
            }
            // The panel stays on top, so no point can cover its buttons.
            bar?.let { wm.removeView(it); wm.addView(it, barAt) }
        }
        markers.forEach { m ->
            val s = script.steps.first { it.id == m.stepId }
            m.at.x = ((if (m.end) s.x2 else s.x) * size.first).toInt() - d / 2
            m.at.y = ((if (m.end) s.y2 else s.y) * size.second).toInt() - d / 2
            wm.updateViewLayout(m.view, m.at)
        }
        look()
    }

    private fun addMarker(step: Step, number: Int, end: Boolean, d: Int) {
        val v = PointView(text, number, end)
        val m = Marker(step.id, end, v, params(d, d))
        v.contentDescription = text.getString(if (step.swipe) R.string.swipe_n else R.string.tap_n, number)
        drag(v, { m.at.x to m.at.y }, { x, y ->
            m.at.x = x.coerceIn(-d / 2, size.first - d / 2 - 1)
            m.at.y = y.coerceIn(-d / 2, size.second - d / 2 - 1)
            wm.updateViewLayout(v, m.at)
            drawLines()
        }, {
            val x = (m.at.x + d / 2f) / size.first
            val y = (m.at.y + d / 2f) / size.second
            id?.let { s -> Store.updateStep(s, m.stepId) { if (end) it.copy(x2 = x, y2 = y) else it.copy(x = x, y = y) } }
        }, { openSheet(m.stepId) })
        wm.addView(v, m.at)
        markers += m
    }

    /** Points let touches through while running and disappear while hidden. */
    private fun look() {
        markers.forEach { m ->
            m.view.visibility = if (hidden) View.GONE else View.VISIBLE
            m.view.alpha = if (running) 0.35f else 1f
            m.at.flags = if (running || hidden) m.at.flags or LayoutParams.FLAG_NOT_TOUCHABLE
            else m.at.flags and LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            wm.updateViewLayout(m.view, m.at)
        }
        drawLines()
    }

    private fun drawLines() {
        val v = lines ?: return
        v.alpha = if (running) 0.35f else 1f
        v.lines = if (hidden) emptyList() else markers.filter { it.end }.mapNotNull { e ->
            val s = markers.firstOrNull { it.stepId == e.stepId && !it.end } ?: return@mapNotNull null
            val r = e.at.width / 2f
            floatArrayOf(s.at.x + r, s.at.y + r, e.at.x + r, e.at.y + r, r)
        }
        v.invalidate()
    }

    private fun add(swipe: Boolean) {
        val s = Store.find(id) ?: return
        // Every new point a little further on, so they do not hide each other.
        val n = s.steps.size % 7
        val y = 0.35f + 0.06f * n
        val step = if (swipe) Step(true, 0.35f, y + 0.15f, 0.65f, y + 0.15f) else Step(false, 0.5f, y)
        hidden = false
        Store.update(s.id) { it.copy(steps = it.steps + step) }
    }

    // ---- running ----

    /** Switches the look. False when every place for the stop button would be tapped. */
    fun running(on: Boolean): Boolean {
        val b = bar ?: return false
        val at = barAt ?: return false
        running = on
        closeSheet()
        b.mode(on)
        look()
        val any = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        b.measure(any, any)
        if (on) {
            at.flags = at.flags or LayoutParams.FLAG_KEEP_SCREEN_ON
            val steps = Store.find(id)?.steps ?: return false
            val home = at.x to at.y
            val to = placeStop(at.x, at.y, b.measuredWidth, b.measuredHeight, size.first, size.second, dp(10), dp(36), steps)
                ?: return false
            barHome = home
            moveBar(to.first, to.second)
        } else {
            at.flags = at.flags and LayoutParams.FLAG_KEEP_SCREEN_ON.inv()
            val home = barHome ?: (at.x to at.y)
            barHome = null
            moveBar(home.first, home.second)
        }
        return true
    }

    fun count(n: Long) { bar?.count(n) }

    /** Middle of the handle: a touch there does nothing. */
    fun handlePlace(): Pair<Float, Float>? {
        val at = barAt ?: return null
        val b = bar ?: return null
        return at.x + b.measuredWidth / 2f to at.y + dp(12).toFloat()
    }

    private fun moveBar(x: Int, y: Int) {
        val b = bar ?: return
        val at = barAt ?: return
        val any = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        b.measure(any, any)
        at.x = x.coerceIn(0, (size.first - b.measuredWidth).coerceAtLeast(0))
        at.y = y.coerceIn(0, (size.second - b.measuredHeight).coerceAtLeast(0))
        wm.updateViewLayout(b, at)
    }

    private fun drag(v: View, from: () -> Pair<Int, Int>, move: (Int, Int) -> Unit, done: () -> Unit, tap: () -> Unit) {
        val slop = ViewConfiguration.get(service).scaledTouchSlop
        var sx = 0f
        var sy = 0f
        var start = 0 to 0
        var moved = false
        v.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { sx = e.rawX; sy = e.rawY; start = from(); moved = false }
                MotionEvent.ACTION_MOVE -> {
                    if (!moved && hypot(e.rawX - sx, e.rawY - sy) > slop) moved = true
                    if (moved) move(start.first + (e.rawX - sx).toInt(), start.second + (e.rawY - sy).toInt())
                }
                MotionEvent.ACTION_UP -> if (moved) done() else tap()
                MotionEvent.ACTION_CANCEL -> if (moved) done()
            }
            true
        }
    }

    // ---- views ----

    private inner class Bar(c: Context) : LinearLayout(c) {
        private val buttons = ArrayList<View>()
        private val play: ImageView
        private val counter: TextView
        private var stopping = false

        init {
            orientation = VERTICAL
            background = round(INK, 18)
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(4), 0, dp(4), dp(4))
            val handle = FrameLayout(c).apply {
                addView(View(c).apply { background = round(0x80FFFFFF.toInt(), 2) },
                    FrameLayout.LayoutParams(dp(22), dp(4), Gravity.CENTER))
                contentDescription = c.getString(R.string.bar_move)
            }
            addView(handle, LayoutParams(dp(46), dp(24)))
            drag(handle, { (barAt?.x ?: 0) to (barAt?.y ?: 0) }, ::moveBar, {}, {})

            play = button(R.drawable.ic_play, R.string.bar_play)
            // On touch-down: fast taps could cancel a normal click before it ends.
            play.setOnTouchListener { _, e ->
                if (e.actionMasked == MotionEvent.ACTION_DOWN) stopping = running
                if (stopping) {
                    if (e.actionMasked == MotionEvent.ACTION_DOWN) onStop()
                    true
                } else false
            }
            play.setOnClickListener { if (running) onStop() else this@Overlay.id?.let(onPlay) }
            counter = TextView(c).apply {
                setTextColor(Color.WHITE)
                textSize = 12f
                gravity = Gravity.CENTER
                maxLines = 1
                visibility = GONE
            }
            addView(counter, LayoutParams(dp(46), dp(22)))
            buttons += button(R.drawable.ic_add_tap, R.string.bar_add_tap).also { b -> b.setOnClickListener { add(false) } }
            buttons += button(R.drawable.ic_add_swipe, R.string.bar_add_swipe).also { b -> b.setOnClickListener { add(true) } }
            buttons += button(R.drawable.ic_eye, R.string.bar_hide).also { b ->
                b.setOnClickListener { hidden = !hidden; closeSheet(); look(); b.alpha = if (hidden) 0.45f else 1f }
            }
            buttons += button(R.drawable.ic_edit, R.string.bar_edit).also { b ->
                b.setOnClickListener {
                    val edit = this@Overlay.id
                    this@Overlay.hide()
                    service.startActivity(Intent(service, MainActivity::class.java)
                        .putExtra(MainActivity.EDIT, edit).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
            buttons += button(R.drawable.ic_close, R.string.bar_close).also { b -> b.setOnClickListener { this@Overlay.hide() } }
        }

        private fun button(icon: Int, label: Int) = ImageView(context).apply {
            setImageResource(icon)
            scaleType = ImageView.ScaleType.CENTER
            contentDescription = context.getString(label)
            background = RippleDrawable(ColorStateList.valueOf(0x50FFFFFF), if (icon == R.drawable.ic_play) round(ACCENT, 14) else null, round(Color.WHITE, 14))
            this@Bar.addView(this, LayoutParams(dp(46), dp(44)).apply { bottomMargin = dp(2) })
        }

        fun mode(on: Boolean) {
            buttons.forEach { it.visibility = if (on) GONE else VISIBLE }
            counter.visibility = if (on) VISIBLE else GONE
            counter.text = "0"
            play.setImageResource(if (on) R.drawable.ic_stop else R.drawable.ic_play)
            play.contentDescription = context.getString(if (on) R.string.bar_stop else R.string.bar_play)
            play.background = RippleDrawable(ColorStateList.valueOf(0x50FFFFFF), round(if (on) STOP else ACCENT, 14), null)
        }

        fun count(n: Long) { counter.text = if (n < 100_000) "$n" else "${n / 1000}k" }
    }

    /** For the pictures of the store: the panel as it looks before and while running. */
    internal fun picturePanel(run: Boolean, taps: Long): View = Bar(text).apply { mode(run); if (run) count(taps) }

    private fun round(color: Int, r: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(r).toFloat() }

    private fun closeSheet() { sheet?.let { wm.removeView(it) }; sheet = null }

    /** Small window for one point: its times, how often everything repeats, delete. No keyboard needed. */
    private fun openSheet(stepId: String) {
        closeSheet()
        val script = Store.find(id) ?: return
        val i = script.steps.indexOfFirst { it.id == stepId }
        if (i < 0) return
        val wide = size.first > size.second
        val v = SheetView(text, script, script.steps[i], i + 1, wide)
        val w = minOf(dp(if (wide) 620 else 320), size.first - dp(24))
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        val at = params(w, minOf(v.measuredHeight, size.second - dp(16))).apply { gravity = Gravity.CENTER }
        wm.addView(v, at)
        sheet = v
    }

    /** On a wide screen the repeat part stands beside the times, otherwise below them. */
    inner class SheetView(c: Context, script: Script, step: Step, number: Int, wide: Boolean) : ScrollView(c) {
        init {
            background = round(0xFF1F1A18.toInt(), 22)
            clipToOutline = true
            val all = LinearLayout(c).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(18), dp(14), dp(18), dp(8))
            }
            all.addView(label(c.getString(if (step.swipe) R.string.swipe_n else R.string.tap_n, number), 18f, true))
            val times = column()
            times.addView(title(if (step.swipe) R.string.swipe_time else R.string.hold_time))
            times.addView(stepper(step.hold, { timeText(resources, it) }, { Ladder.down(it, 1) }, { Ladder.up(it, MAX_HOLD) }) { v ->
                Store.updateStep(script.id, step.id) { it.copy(hold = v) }
            })
            times.addView(title(R.string.wait_time))
            times.addView(stepper(step.wait, { timeText(resources, it) }, { Ladder.down(it, 0) }, { Ladder.up(it, MAX_WAIT) }) { v ->
                Store.updateStep(script.id, step.id) { it.copy(wait = v) }
            })
            val repeat = repeatPart(script)
            all.addView(LinearLayout(c).apply {
                isBaselineAligned = false
                if (wide) {
                    addView(times, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                    addView(repeat, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = dp(24) })
                } else {
                    orientation = LinearLayout.VERTICAL
                    addView(times)
                    addView(repeat)
                }
            })
            all.addView(LinearLayout(c).apply {
                setPadding(0, dp(8), 0, 0)
                addView(link(R.string.delete, 0xFFFFB4AB.toInt()) {
                    closeSheet()
                    Store.update(script.id) { s -> s.copy(steps = s.steps.filter { it.id != step.id }) }
                })
                addView(View(c), LinearLayout.LayoutParams(0, 1, 1f))
                addView(link(R.string.done, 0xFFFFB59B.toInt()) { closeSheet() })
            })
            addView(all)
        }

        private fun column() = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

        /** Counts for the whole script, not only for this point. */
        private fun repeatPart(script: Script) = column().apply {
            addView(title(R.string.repeat_all))
            val times = stepper(script.times.toLong(), { "$it" }, Ladder::fewer, Ladder::oftener) { v ->
                Store.update(script.id) { it.copy(times = v.toInt()) }
            }
            val duration = stepper(script.duration, { timeText(resources, it) },
                { Ladder.down(it, 1000) }, { Ladder.up(it, MAX_WAIT) }) { v ->
                Store.update(script.id) { it.copy(duration = v) }
            }
            val options = listOf(Repeat.FOREVER to R.string.repeat_forever, Repeat.TIMES to R.string.repeat_times,
                Repeat.DURATION to R.string.repeat_duration)
            val rows = ArrayList<Pair<Repeat, TextView>>()
            fun mark(chosen: Repeat) {
                rows.forEach { (r, v) ->
                    val on = r == chosen
                    v.isSelected = on
                    v.text = (if (on) "✓  " else "") + context.getString(options.first { it.first == r }.second)
                    v.background = RippleDrawable(ColorStateList.valueOf(0x40FFFFFF),
                        round(if (on) 0xFF8A2C06.toInt() else 0xFF332925.toInt(), 12), null)
                }
                // Both keep their place, so the window does not jump.
                times.visibility = if (chosen == Repeat.TIMES) VISIBLE else INVISIBLE
                duration.visibility = if (chosen == Repeat.DURATION) VISIBLE else INVISIBLE
            }
            options.forEach { (r, _) ->
                val v = label("", 15f).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    minHeight = dp(40)
                    setPadding(dp(14), 0, dp(14), 0)
                    setOnClickListener { Store.update(script.id) { it.copy(repeat = r) }; mark(r) }
                }
                rows += r to v
                addView(v, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { bottomMargin = dp(6) })
            }
            addView(FrameLayout(context).apply { addView(times); addView(duration) })
            mark(script.repeat)
        }

        private fun label(s: String, sp: Float, bold: Boolean = false) = TextView(context).apply {
            text = s
            textSize = sp
            setTextColor(Color.WHITE)
            if (bold) typeface = Typeface.DEFAULT_BOLD
            // Room at the sides: the accent of Έ stands outside the letter and was cut off.
            setShadowLayer(dp(4).toFloat(), 0f, 0f, Color.TRANSPARENT)
        }

        private fun title(s: Int) = label(context.getString(s), 14f).apply { alpha = 0.75f; setPadding(0, dp(10), 0, dp(6)) }

        private fun link(s: Int, color: Int, run: () -> Unit) = label(context.getString(s), 15f, true).apply {
            setTextColor(color)
            gravity = Gravity.CENTER
            minHeight = dp(48)
            setPadding(dp(10), 0, dp(10), 0)
            background = RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), null, round(Color.WHITE, 12))
            setOnClickListener { run() }
        }

        private fun stepper(
            start: Long, show: (Long) -> String, down: (Long) -> Long, up: (Long) -> Long, save: (Long) -> Unit,
        ): View {
            var v = start
            val value = label(show(v), 18f, true).apply { gravity = Gravity.CENTER }
            fun step(sign: String, desc: Int, next: (Long) -> Long) = label(sign, 24f, true).apply {
                gravity = Gravity.CENTER
                contentDescription = context.getString(desc)
                background = RippleDrawable(ColorStateList.valueOf(0x50FFFFFF), round(0xFF4A3B35.toInt(), 14), null)
                setOnClickListener { v = next(v); value.text = show(v); save(v) }
            }
            return LinearLayout(context).apply {
                addView(step("−", R.string.less, down), LinearLayout.LayoutParams(dp(56), dp(46)))
                addView(value, LinearLayout.LayoutParams(0, dp(46), 1f))
                addView(step("+", R.string.more, up), LinearLayout.LayoutParams(dp(56), dp(46)))
            }
        }
    }
}

/** A numbered ring. The exact place of the tap is the dot in the middle. */
class PointView(c: Context, private val number: Int, private val end: Boolean) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        val r = width / 2f
        val line = r * 0.12f
        p.style = Paint.Style.FILL
        p.color = if (end) 0x66FFFFFF else 0x66FF5A2C
        canvas.drawCircle(r, r, r - line, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = line * 1.9f
        p.color = Color.WHITE
        canvas.drawCircle(r, r, r - line * 1.2f, p)
        p.strokeWidth = line
        p.color = ACCENT
        canvas.drawCircle(r, r, r - line * 1.2f, p)
        p.style = Paint.Style.FILL
        p.color = Color.WHITE
        canvas.drawCircle(r, r, r * 0.13f, p)
        p.color = INK
        canvas.drawCircle(r, r, r * 0.08f, p)
        // Number above the dot, so the dot stays free.
        p.textAlign = Paint.Align.CENTER
        p.typeface = Typeface.DEFAULT_BOLD
        p.textSize = r * 0.62f
        val s = if (end) "$number\u2009›" else "$number"
        p.style = Paint.Style.STROKE
        p.strokeWidth = r * 0.12f
        p.strokeJoin = Paint.Join.ROUND
        p.color = INK
        canvas.drawText(s, r, r * 0.74f, p)
        p.style = Paint.Style.FILL
        p.color = Color.WHITE
        canvas.drawText(s, r, r * 0.74f, p)
    }
}

/** Dashed lines between the two ends of each swipe. */
class LinesView(c: Context) : View(c) {
    var lines: List<FloatArray> = emptyList()
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }

    override fun onDraw(canvas: Canvas) {
        val d = resources.displayMetrics.density
        for ((x1, y1, x2, y2, r) in lines) {
            val len = hypot(x2 - x1, y2 - y1)
            if (len <= 2 * r || abs(len) < 1f) continue
            val ux = (x2 - x1) / len * r
            val uy = (y2 - y1) / len * r
            p.pathEffect = null
            p.color = 0x99000000.toInt()
            p.strokeWidth = 6 * d
            canvas.drawLine(x1 + ux, y1 + uy, x2 - ux, y2 - uy, p)
            p.pathEffect = DashPathEffect(floatArrayOf(8 * d, 8 * d), 0f)
            p.color = Color.WHITE
            p.strokeWidth = 3 * d
            canvas.drawLine(x1 + ux, y1 + uy, x2 - ux, y2 - uy, p)
        }
    }
}
