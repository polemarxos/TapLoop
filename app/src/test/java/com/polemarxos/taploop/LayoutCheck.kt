package com.polemarxos.taploop

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.rules.ActivityScenarioRule
import com.polemarxos.taploop.data.Repeat
import com.polemarxos.taploop.data.Script
import com.polemarxos.taploop.data.Settings
import com.polemarxos.taploop.data.Step
import com.polemarxos.taploop.data.Store
import com.polemarxos.taploop.data.ThemeMode
import com.polemarxos.taploop.ui.Actions
import com.polemarxos.taploop.ui.AppScreen
import com.polemarxos.taploop.ui.LoopTheme
import com.polemarxos.taploop.ui.Page
import com.polemarxos.taploop.run.Overlay
import kotlinx.coroutines.MainScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.io.File
import java.util.Locale

/** Every screen at 320 dp with 130 % text, both languages → app/build/layout with -Pscreenshots */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w320dp-h780dp-xhdpi")
class LayoutCheck {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun allScreens() {
        val shot = Shooter(rule)
        for (lang in listOf("el", "en")) for (dark in listOf(false, true)) {
            val el = lang == "el"
            val all = listOf(
                Script(if (el) "Συλλογή νομισμάτων" else "Collect coins", listOf(Step(), Step(wait = 1500), Step(true)), id = "1"),
                Script(if (el) "Κύλιση" else "Scroll", listOf(Step(true)), Repeat.DURATION, id = "2"),
                Script("x", listOf(Step()), Repeat.TIMES, 1, id = "3"),
            )
            Store.setForTest(all)
            val tag = "$lang-${if (dark) "dark" else "light"}"
            fun page(name: String, p: Page, ready: Boolean = true, help: Boolean = false) {
                shot.show(lang, dark, 1.3f) { AppScreen(p, all, Settings(), ready, lang, "1.0.0", Actions0, help) }
                if (help) shot.saveDialog("$tag-$name") else shot.save("$tag-$name")
            }
            page("home", Page.Home)
            page("setup", Page.Home, ready = false)
            page("edit", Page.Edit("1"))
            page("edit-time", Page.Edit("2"), ready = false)
            page("options", Page.Options)
            page("help", Page.Home, ready = false, help = true)
        }
    }


    /** The window of a point: sizes in dp are those of a phone upright and on its side. */
    @Test fun pointWindow() {
        val out = File(System.getProperty("outDir") ?: ".", "app/build/layout").apply { mkdirs() }
        for (lang in listOf("el", "en")) for (wide in listOf(false, true)) for (rep in Repeat.entries) for (scale in listOf(1f, 1.3f)) {
            val c = rule.activity.createConfigurationContext(Configuration(rule.activity.resources.configuration).apply {
                setLocale(Locale.forLanguageTag(lang)); fontScale = scale })
            val s = Script("x", listOf(Step()), rep, id = "1")
            Store.setForTest(listOf(s))
            val o = Overlay(rule.activity, MainScope(), {}, {})
            val v = o.SheetView(c, s, s.steps[0], 1, wide)
            val d = c.resources.displayMetrics.density
            v.measure(View.MeasureSpec.makeMeasureSpec(((if (wide) 620 else 320) * d).toInt(), View.MeasureSpec.EXACTLY), 0)
            v.layout(0, 0, v.measuredWidth, v.measuredHeight)
            assertTrue("$wide $scale ${v.measuredHeight / d}", scale > 1f || v.measuredHeight / d <= if (wide) 344 else 640)
            if (System.getProperty("screenshots") == "true") {
                val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
                v.draw(Canvas(b))
                File(out, "sheet-$lang-$wide-$rep-$scale.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            // Choosing another way to repeat is saved at once.
            val texts = ArrayList<View>()
            v.findViewsWithText(texts, c.getString(R.string.repeat_times), View.FIND_VIEWS_WITH_TEXT)
            texts.first().performClick()
            assertEquals(Repeat.TIMES, Store.find("1")!!.repeat)
        }
    }

    private object Actions0 : Actions
}

class Shooter(private val rule: AndroidComposeTestRule<ActivityScenarioRule<ComponentActivity>, ComponentActivity>) {
    private val content = mutableStateOf<(@Composable () -> Unit)?>(null)
    private var started = false
    var outDir: File = File(System.getProperty("outDir") ?: ".", "app/build/layout").apply { mkdirs() }
    var enabled = System.getProperty("screenshots") == "true"

    fun show(lang: String, dark: Boolean, fontScale: Float, body: @Composable () -> Unit) {
        content.value = {
            val base = LocalContext.current
            val cfg = Configuration(LocalConfiguration.current).apply {
                setLocale(Locale.forLanguageTag(lang))
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                    (if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO)
            }
            val ctx: Context = base.createConfigurationContext(cfg)
            val d = LocalDensity.current
            CompositionLocalProvider(
                LocalContext provides ctx,
                LocalConfiguration provides cfg,
                LocalDensity provides Density(d.density, fontScale),
            ) {
                LoopTheme(if (dark) ThemeMode.DARK else ThemeMode.LIGHT, dynamic = false) { body() }
            }
        }
        if (!started) {
            started = true
            rule.setContent { content.value?.invoke() }
        }
        rule.mainClock.advanceTimeBy(2_000)
        rule.waitForIdle()
    }

    fun save(name: String) {
        if (!enabled) return
        draw(name, rule.activity.window.decorView)
    }

    fun saveDialog(name: String) {
        val dialog = ShadowDialog.getLatestDialog() ?: error("no dialog for $name")
        if (enabled) draw(name, dialog.window!!.decorView)
        dialog.dismiss()
        rule.waitForIdle()
    }

    private fun draw(name: String, view: View) {
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(android.graphics.Color.GRAY)
        view.draw(Canvas(bmp))
        File(outDir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
