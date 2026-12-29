package com.polemarxos.taploop

import com.polemarxos.taploop.data.Repeat
import com.polemarxos.taploop.data.Script
import com.polemarxos.taploop.data.Step
import com.polemarxos.taploop.run.Box
import com.polemarxos.taploop.run.End
import com.polemarxos.taploop.run.Engine
import com.polemarxos.taploop.run.Ladder
import com.polemarxos.taploop.run.Outcome
import com.polemarxos.taploop.run.placeStop
import com.polemarxos.taploop.ui.readTime
import com.polemarxos.taploop.update.Updater
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CoreTests {
    private val a = Step(hold = 40, wait = 100, id = "a")
    private val b = Step(swipe = true, hold = 300, wait = 500, id = "b")

    @Test fun runsInOrderTheRightNumberOfTimes() = runTest {
        val done = ArrayList<String>()
        var count = 0L
        val end = Engine(Script("x", listOf(a, b), Repeat.TIMES, times = 3), { currentTime },
            { delay(it.hold); done += it.id; Outcome.DONE }) { count = it }.run()
        assertEquals(End.FINISHED, end)
        assertEquals("ababab", done.joinToString(""))
        assertEquals(6, count)
        assertEquals(3 * (40 + 100 + 300 + 500L), currentTime)
    }

    @Test fun stopsAfterTheTime() = runTest {
        var n = 0
        Engine(Script("x", listOf(a), Repeat.DURATION, duration = 1000), { currentTime }, { delay(it.hold); n++; Outcome.DONE }).run()
        assertEquals(1020, currentTime) // the tap that has begun is finished
        assertEquals(8, n)
    }

    @Test fun longWaitDoesNotOverrunTheTime() = runTest {
        Engine(Script("x", listOf(a.copy(wait = 60_000)), Repeat.DURATION, duration = 5000), { currentTime }, { delay(it.hold); Outcome.DONE }).run()
        assertEquals(5000, currentTime)
    }

    @Test fun foreverRunsUntilCancelled() = runTest {
        var n = 0
        val job = launch { Engine(Script("x", listOf(a)), { currentTime }, { delay(it.hold); n++; Outcome.DONE }).run() }
        delay(140_000 - 1)
        job.cancel()
        assertEquals(1000, n)
    }

    @Test fun touchPausesAndRepeatsTheSameStep() = runTest {
        val seen = ArrayList<String>()
        Engine(Script("x", listOf(a, b), Repeat.TIMES, times = 1), { currentTime }, {
            seen += it.id
            if (seen.size == 2) Outcome.INTERRUPTED else Outcome.DONE
        }).run()
        assertEquals("abb", seen.joinToString(""))
        assertEquals(100 + Engine.PAUSE + 500, currentTime)
    }

    @Test fun refusedOrEmptyEnds() = runTest {
        assertEquals(End.FAILED, Engine(Script("x"), { currentTime }, { Outcome.FAILED }).run())
        assertEquals(End.EMPTY, Engine(Script("x", emptyList()), { currentTime }, { Outcome.DONE }).run())
    }

    @Test fun saveAndLoad() {
        val all = listOf(Script("Ένα \"δύο\"", listOf(a, b.copy(x = 0.123f)), Repeat.TIMES, 7), Script("άδειο", emptyList()))
        assertEquals(all, Script.listFromText(Script.listToText(all)))
        assertTrue(Script.listFromText("broken").isEmpty())
        // One damaged entry does not take the others with it.
        val text = Script.listToText(all).replaceFirst("\"steps\"", "\"stepz\"")
        assertEquals(1, Script.listFromText(text).size)
    }

    @Test fun impossibleValuesAreRepaired() {
        val s = Step(x = -3f, y = Float.NaN, hold = 0, wait = -5).tidy()
        assertEquals(0f, s.x); assertEquals(0.5f, s.y); assertEquals(1, s.hold); assertEquals(0, s.wait)
        assertEquals(60_000, Step(hold = 999_999).tidy().hold)
    }

    @Test fun ladder() {
        assertEquals(150, Ladder.up(100, 60_000)); assertEquals(75, Ladder.down(100, 1))
        assertEquals(150, Ladder.up(123, 60_000)); assertEquals(100, Ladder.down(123, 1))
        assertEquals(60_000, Ladder.up(60_000, 60_000)); assertEquals(0, Ladder.down(1, 0)); assertEquals(1, Ladder.up(0, 9))
        assertEquals(7_200_000, Ladder.up(7_200_000, 86_400_000))
    }

    @Test fun newerVersions() {
        assertTrue(Updater.isNewer("1.1.10", "1.1.9")); assertFalse(Updater.isNewer("v1.1.0", "1.1.0")); assertFalse(Updater.isNewer("1.0.9", "1.1.0"))
        assertTrue(Updater.autoCheckDue(0, 1_800_000_000_000)); assertFalse(Updater.autoCheckDue(1000, 2000)); assertTrue(Updater.autoCheckDue(3000, 2000))
    }

    @Test fun counts() {
        assertEquals(100, Ladder.oftener(75)); assertEquals(1, Ladder.fewer(1)); assertEquals(1, Ladder.fewer(2))
        assertEquals(500_000, Ladder.oftener(500_000)); assertEquals(100_000, Ladder.fewer(500_000))
    }

    @Test fun typedTimes() {
        assertEquals(1500L, readTime("1,5", 1, 1, 60_000)); assertEquals(1500L, readTime("1.5", 1, 1, 60_000))
        assertNull(readTime("", 0, 1, 9)); assertNull(readTime("2", 2, 1, 60_000)); assertNull(readTime("1.2.3", 0, 1, 9))
    }

    @Test fun lineAndBox() {
        val box = Box(10f, 10f, 20f, 20f)
        assertTrue(box.hit(0f, 15f, 40f, 15f)); assertTrue(box.hit(15f, 15f, 15f, 15f))
        assertFalse(box.hit(0f, 0f, 40f, 5f)); assertFalse(box.hit(0f, 25f, 9f, 9f)); assertFalse(box.hit(5f, 5f, 5f, 5f))
    }

    @Test fun stopButtonIsNeverUnderATap() {
        fun at(vararg s: Step) = placeStop(20, 400, 150, 280, 1080, 2400, 30, 100, s.toList())
        assertEquals(20 to 400, at(a))
        val moved = at(a.copy(x = 80f / 1080, y = 500f / 2400))!!
        assertFalse(Box(moved.first - 30f, moved.second - 30f, moved.first + 180f, moved.second + 310f).hit(80f, 500f, 80f, 500f))
        assertNotNull(at(b.copy(x = 0f, y = 0.2f, x2 = 1f, y2 = 0.25f)))
        val everywhere = (0..40).flatMap { i -> listOf(0.03f, 0.1f, 0.5f, 0.45f, 0.55f, 0.9f, 0.97f).map { Step(x = it, y = i / 40f) } }
        assertNull(at(*everywhere.toTypedArray()))
    }

    @Test fun bothLanguagesHaveTheSameTexts() {
        fun read(dir: String) = Regex("<string name=\"(\\w+)\"[^>]*>(.*)</string>").findAll(File("src/main/res/$dir/strings.xml").readText())
            .associate { it.groupValues[1] to Regex("%\\d\\$[ds]").findAll(it.groupValues[2]).map { m -> m.value }.sorted().toList() }
        assertEquals(read("values") - "app_name", read("values-el"))
    }
}
