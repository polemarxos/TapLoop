package com.polemarxos.taploop.run

import com.polemarxos.taploop.data.Repeat
import com.polemarxos.taploop.data.Script
import com.polemarxos.taploop.data.Step
import kotlinx.coroutines.delay

enum class Outcome { DONE, INTERRUPTED, FAILED }
enum class End { FINISHED, FAILED, EMPTY }

/** Plays a script. Knows nothing about Android, so it can be tested with made-up time. */
class Engine(
    private val script: Script,
    private val now: () -> Long,
    private val perform: suspend (Step) -> Outcome,
    private val onCount: (Long) -> Unit = {},
) {
    suspend fun run(): End {
        if (script.steps.isEmpty()) return End.EMPTY
        val end = if (script.repeat == Repeat.DURATION) now() + script.duration else Long.MAX_VALUE
        var count = 0L
        var round = 0L
        while (script.repeat != Repeat.TIMES || round < script.times) {
            for (step in script.steps) {
                while (true) {
                    if (now() >= end) return End.FINISHED
                    when (perform(step)) {
                        Outcome.DONE -> break
                        // The user touched the screen: give way for a moment, then do this step again.
                        Outcome.INTERRUPTED -> delay(PAUSE)
                        Outcome.FAILED -> return End.FAILED
                    }
                }
                onCount(++count)
                val left = end - now()
                if (step.wait >= left) { delay(left.coerceAtLeast(0)); return End.FINISHED }
                delay(step.wait)
            }
            round++
        }
        return End.FINISHED
    }

    companion object { const val PAUSE = 600L }
}

/** Steps of the − / + buttons on the floating panel. */
object Ladder {
    val values = longArrayOf(
        1, 5, 10, 20, 30, 40, 50, 75, 100, 150, 200, 300, 400, 500, 750, 1000, 1500, 2000, 3000, 4000, 5000,
        7500, 10_000, 15_000, 20_000, 30_000, 45_000, 60_000, 90_000, 120_000, 180_000, 300_000, 600_000,
        900_000, 1_800_000, 3_600_000,
    )

    private val counts = longArrayOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 15, 20, 25, 30, 40, 50, 75, 100, 150, 200, 300, 500,
        750, 1000, 1500, 2000, 3000, 5000, 10_000, 20_000, 50_000, 100_000)

    fun oftener(v: Long): Long = counts.firstOrNull { it > v } ?: v
    fun fewer(v: Long): Long = counts.lastOrNull { it < v } ?: 1

    fun up(v: Long, max: Long): Long = (values.firstOrNull { it > v } ?: v).coerceAtMost(max)
    fun down(v: Long, min: Long): Long = (values.lastOrNull { it < v } ?: min).coerceAtLeast(min)
}

data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    /** True when the straight line between the two places touches the box. */
    fun hit(x1: Float, y1: Float, x2: Float, y2: Float): Boolean {
        var t0 = 0f
        var t1 = 1f
        val dx = x2 - x1
        val dy = y2 - y1
        for ((p, q) in listOf(-dx to x1 - left, dx to right - x1, -dy to y1 - top, dy to bottom - y1)) {
            if (p == 0f) { if (q < 0) return false; continue }
            val r = q / p
            if (p < 0) t0 = maxOf(t0, r) else t1 = minOf(t1, r)
            if (t0 > t1) return false
        }
        return true
    }
}

/**
 * Where the stop button goes while running: it stays where it is, unless a tap would land on it.
 * Returns left/top in pixels; null when no free place exists.
 */
fun placeStop(
    x: Int, y: Int, w: Int, h: Int, screenW: Int, screenH: Int, gap: Int, edge: Int, steps: List<Step>,
): Pair<Int, Int>? {
    fun free(px: Int, py: Int): Boolean {
        val box = Box(px - gap.toFloat(), py - gap.toFloat(), px + w + gap.toFloat(), py + h + gap.toFloat())
        return steps.none { s ->
            val ax = s.x * screenW
            val ay = s.y * screenH
            if (s.swipe) box.hit(ax, ay, s.x2 * screenW, s.y2 * screenH) else box.hit(ax, ay, ax, ay)
        }
    }
    val maxX = (screenW - w).coerceAtLeast(0)
    val maxY = (screenH - h - edge).coerceAtLeast(edge)
    val sx = x.coerceIn(0, maxX)
    val sy = y.coerceIn(edge.coerceAtMost(maxY), maxY)
    if (free(sx, sy)) return sx to sy
    val places = buildList {
        for (px in listOf(0, maxX, maxX / 2)) {
            var py = edge
            while (py <= maxY) { add(px to py); py += (h / 2).coerceAtLeast(1) }
        }
    }.sortedBy { (px, py) -> (px - sx).toLong() * (px - sx) + (py - sy).toLong() * (py - sy) }
    return places.firstOrNull { free(it.first, it.second) }
}
