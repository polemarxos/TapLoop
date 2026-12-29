package com.polemarxos.taploop.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Longest press or swipe Android accepts from a service. */
const val MAX_HOLD = 60_000L
const val MAX_WAIT = 24 * 60 * 60_000L

/**
 * One tap or swipe. Places are parts of the screen (0..1), so they survive another resolution.
 * [hold] = how long the finger stays down (for a swipe: how long it takes), [wait] = pause after it.
 */
data class Step(
    val swipe: Boolean = false,
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val x2: Float = 0.5f,
    val y2: Float = 0.35f,
    val hold: Long = if (swipe) 300 else 40,
    val wait: Long = if (swipe) 500 else 100,
    val id: String = UUID.randomUUID().toString(),
) {
    fun tidy() = copy(
        x = x.part(), y = y.part(), x2 = x2.part(), y2 = y2.part(),
        hold = hold.coerceIn(1, MAX_HOLD), wait = wait.coerceIn(0, MAX_WAIT),
    )

    private fun Float.part() = if (isNaN()) 0.5f else coerceIn(0f, 1f)
}

enum class Repeat { FOREVER, TIMES, DURATION }

data class Script(
    val name: String,
    val steps: List<Step> = listOf(Step()),
    val repeat: Repeat = Repeat.FOREVER,
    val times: Int = 100,
    val duration: Long = 10 * 60_000L,
    val id: String = UUID.randomUUID().toString(),
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("name", name).put("repeat", repeat.name)
        .put("times", times).put("duration", duration)
        .put("steps", JSONArray().apply {
            steps.forEach {
                put(JSONObject().put("id", it.id).put("swipe", it.swipe)
                    .put("x", it.x.toDouble()).put("y", it.y.toDouble())
                    .put("x2", it.x2.toDouble()).put("y2", it.y2.toDouble())
                    .put("hold", it.hold).put("wait", it.wait))
            }
        })

    companion object {
        fun fromJson(o: JSONObject): Script {
            val list = o.getJSONArray("steps")
            return Script(
                id = o.getString("id"),
                name = o.getString("name"),
                repeat = Repeat.entries.firstOrNull { it.name == o.optString("repeat") } ?: Repeat.FOREVER,
                times = o.optInt("times", 100).coerceAtLeast(1),
                duration = o.optLong("duration", 600_000L).coerceAtLeast(1000),
                steps = (0 until list.length()).map { i ->
                    val s = list.getJSONObject(i)
                    Step(
                        id = s.getString("id"), swipe = s.getBoolean("swipe"),
                        x = s.getDouble("x").toFloat(), y = s.getDouble("y").toFloat(),
                        x2 = s.getDouble("x2").toFloat(), y2 = s.getDouble("y2").toFloat(),
                        hold = s.getLong("hold"), wait = s.getLong("wait"),
                    ).tidy()
                },
            )
        }

        fun listToText(all: List<Script>): String = JSONArray().apply { all.forEach { put(it.toJson()) } }.toString()

        /** A damaged entry is skipped, the others stay. */
        fun listFromText(text: String): List<Script> {
            val a = runCatching { JSONArray(text) }.getOrNull() ?: return emptyList()
            return (0 until a.length()).mapNotNull { i -> runCatching { fromJson(a.getJSONObject(i)) }.getOrNull() }
        }
    }
}
