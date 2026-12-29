package com.polemarxos.taploop

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.polemarxos.taploop.data.Repeat
import com.polemarxos.taploop.data.Script
import com.polemarxos.taploop.data.Settings
import com.polemarxos.taploop.data.Step
import com.polemarxos.taploop.data.Store
import com.polemarxos.taploop.run.LinesView
import com.polemarxos.taploop.run.Overlay
import com.polemarxos.taploop.run.PointView
import com.polemarxos.taploop.ui.Actions
import com.polemarxos.taploop.ui.AppScreen
import com.polemarxos.taploop.ui.Page
import kotlinx.coroutines.MainScope
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.Locale

/** store/screenshots: the real panel, points and screens; the game behind them is made up. Needs -Pscreenshots. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class StoreScreenshots {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun make() {
        if (System.getProperty("screenshots") != "true") return
        val shot = Shooter(rule)
        for (lang in listOf("en", "el")) {
            val el = lang == "el"
            val root = File(System.getProperty("outDir")!!, if (el) "store/screenshots/el" else "store/screenshots").apply { mkdirs() }
            shot.outDir = root
            val all = listOf(
                Script(if (el) "Συλλογή νομισμάτων" else "Collect coins", listOf(Step(false, .5f, .43f), Step(false, .25f, .80f, wait = 1500), Step(true, .30f, .665f, .80f, .665f)), id = "1"),
                Script(if (el) "Αυτόματη κύλιση" else "Scroll by itself", listOf(Step(true, wait = 3000)), Repeat.DURATION, id = "2"),
                Script(if (el) "Γρήγορα πατήματα" else "Fast taps", listOf(Step(hold = 1, wait = 0)), Repeat.TIMES, 1000, id = "3"),
            )
            Store.setForTest(all)
            overGame(File(root, "1.png"), lang, all[0], run = false, sheet = false)
            overGame(File(root, "2.png"), lang, all[0].copy(repeat = Repeat.TIMES), run = false, sheet = true)
            overGame(File(root, "3.png"), lang, all[0], run = true, sheet = false)
            fun page(n: String, p: Page, dark: Boolean) {
                shot.show(lang, dark, 1f) { AppScreen(p, all, Settings(), true, lang, BuildConfig.VERSION_NAME, object : Actions {}) }
                shot.save(n)
            }
            page("4", Page.Home, false)
            page("5", Page.Edit("1"), false)
            page("6", Page.Options, true)
        }
    }

    private fun overGame(file: File, lang: String, s: Script, run: Boolean, sheet: Boolean) {
        val c = rule.activity.createConfigurationContext(Configuration(rule.activity.resources.configuration).apply { setLocale(Locale.forLanguageTag(lang)) })
        val d = c.resources.displayMetrics.density
        val w = (360 * d).toInt()
        val h = (780 * d).toInt()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val g = Canvas(bmp)
        game(g, w.toFloat(), h.toFloat(), d, lang == "el", if (run) 1284 else 0)
        val alpha = if (run) .35f else 1f
        fun put(v: View, x: Float, y: Float, vw: Int, vh: Int, a: Float = 1f) {
            val spec = { n: Int -> if (n > 0) View.MeasureSpec.makeMeasureSpec(n, View.MeasureSpec.EXACTLY) else 0 }
            v.measure(spec(vw), spec(vh))
            v.layout(0, 0, v.measuredWidth, v.measuredHeight)
            val n = g.saveLayerAlpha(null, (a * 255).toInt())
            g.translate(x, if (y < 0) (h - v.measuredHeight) / 2f else y)
            if (v is android.widget.ScrollView) g.clipPath(Path().apply { addRoundRect(0f, 0f, v.width.toFloat(), v.height.toFloat(), 22 * d, 22 * d, Path.Direction.CW) })
            v.draw(g)
            g.restoreToCount(n)
        }
        val r = 52 * d
        put(LinesView(c).apply {
            lines = s.steps.filter { it.swipe }.map { floatArrayOf(it.x * w, it.y * h, it.x2 * w, it.y2 * h, r / 2) }
        }, 0f, 0f, w, h, alpha)
        s.steps.forEachIndexed { i, p ->
            put(PointView(c, i + 1, false), p.x * w - r / 2, p.y * h - r / 2, r.toInt(), r.toInt(), alpha)
            if (p.swipe) put(PointView(c, i + 1, true), p.x2 * w - r / 2, p.y2 * h - r / 2, r.toInt(), r.toInt(), alpha)
        }
        val o = Overlay(c, MainScope(), {}, {})
        put(o.picturePanel(run, 1284), 8 * d, h / 6f, 0, 0)
        if (sheet) put(o.SheetView(c, s, s.steps[0], 1, false), 20 * d, -1f, (320 * d).toInt(), 0)
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** A made-up coin game. */
    private fun game(g: Canvas, w: Float, h: Float, d: Float, el: Boolean, extra: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, 0f, h, intArrayOf(0xFF14344A.toInt(), 0xFF1F6F78.toInt(), 0xFF8CC7A1.toInt()), floatArrayOf(0f, .6f, 1f), Shader.TileMode.CLAMP)
        g.drawRect(0f, 0f, w, h, p); p.shader = null
        fun hill(color: Int, top: Float, bend: Float) {
            p.color = color
            g.drawPath(Path().apply { moveTo(0f, h * top); cubicTo(w * .3f, h * (top - bend), w * .6f, h * (top + bend), w, h * (top - bend / 2)); lineTo(w, h); lineTo(0f, h); close() }, p)
        }
        hill(0xFF1B5A63.toInt(), .60f, .06f); hill(0xFF17474F.toInt(), .72f, .04f)
        p.textAlign = Paint.Align.CENTER; p.typeface = Typeface.DEFAULT_BOLD
        p.color = Color.WHITE; p.textSize = 40 * d
        g.drawText(java.text.NumberFormat.getInstance(Locale.forLanguageTag(if (el) "el" else "en")).format(24_716 + extra), w / 2 + 14 * d, h * .19f, p)
        p.textSize = 15 * d; p.color = 0xFFCFE8E2.toInt(); g.drawText(if (el) "νομίσματα" else "coins", w / 2 + 14 * d, h * .222f, p)
        val cx = w / 2; val cy = h * .43f; val r = 92 * d
        p.color = 0x55000000; g.drawCircle(cx, cy + 10 * d, r, p)
        p.color = 0xFFC98A12.toInt(); g.drawCircle(cx, cy + 5 * d, r, p)
        p.color = 0xFFFFC93C.toInt(); g.drawCircle(cx, cy, r, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 7 * d; p.color = 0xFFE8A820.toInt(); g.drawCircle(cx, cy, r * .78f, p); p.style = Paint.Style.FILL
        g.drawPath(Path().apply { for (i in 0 until 10) { val a = Math.PI * i / 5 - Math.PI / 2; val q = r * (if (i % 2 == 0) .56 else .25); val x = (cx + q * Math.cos(a)).toFloat(); val y = (cy + q * Math.sin(a)).toFloat(); if (i == 0) moveTo(x, y) else lineTo(x, y) }; close() }, p)
        p.color = 0x44000000; g.drawRoundRect(RectF(w * .22f, h * .655f, w * .88f, h * .675f), 20 * d, 20 * d, p)
        p.color = 0xFF5FE0C8.toInt(); g.drawRoundRect(RectF(w * .22f, h * .655f, w * .62f, h * .675f), 20 * d, 20 * d, p)
        val names = if (el) listOf("Αναβάθμιση" to "x2", "Βοηθός" to "+5/δ") else listOf("Upgrade" to "x2", "Helper" to "+5/s")
        names.forEachIndexed { i, (a, b) ->
            val l = w * (.06f + i * .46f)
            p.color = 0xEE0F2E36.toInt(); g.drawRoundRect(RectF(l, h * .745f, l + w * .42f, h * .855f), 18 * d, 18 * d, p)
            p.color = Color.WHITE; p.textSize = 16 * d; g.drawText(a, l + w * .21f, h * .775f, p)
            p.color = 0xFFFFC93C.toInt(); p.textSize = 17 * d; g.drawText(b, l + w * .21f, h * .842f, p)
        }
    }
}
