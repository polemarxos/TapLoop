package com.polemarxos.taploop.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class Settings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    /** A volume key stops the taps. */
    val volumeStop: Boolean = true,
    /** Diameter of the points on the screen, in dp. */
    val pointSize: Int = 52,
    /** Look for a new version when the app opens, at most every 12 hours. */
    val autoUpdate: Boolean = true,
)

/** All saved scripts and settings. Used from the main thread only. */
object Store {
    private var sp: SharedPreferences? = null
    private val list = MutableStateFlow<List<Script>>(emptyList())
    private val set = MutableStateFlow(Settings())
    val scripts: StateFlow<List<Script>> = list
    val settings: StateFlow<Settings> = set

    fun init(context: Context, firstName: String) {
        if (sp != null) return
        val p = context.getSharedPreferences("taploop", Context.MODE_PRIVATE)
        sp = p
        val saved = p.getString("scripts", null)
        list.value = if (saved == null) listOf(Script(firstName)) else Script.listFromText(saved)
        if (saved == null) save()
        set.value = Settings(
            theme = ThemeMode.entries.firstOrNull { it.name == p.getString("theme", null) } ?: ThemeMode.SYSTEM,
            dynamicColor = p.getBoolean("dynamic", true),
            volumeStop = p.getBoolean("volumeStop", true),
            pointSize = p.getInt("pointSize", 52),
            autoUpdate = p.getBoolean("autoUpdate", true),
        )
    }

    fun find(id: String?): Script? = list.value.firstOrNull { it.id == id }

    fun add(s: Script) { list.value = list.value + s; save() }

    fun addAfter(id: String, s: Script) {
        val i = list.value.indexOfFirst { it.id == id }
        list.value = list.value.toMutableList().apply { add(i + 1, s) }
        save()
    }

    fun delete(id: String) { list.value = list.value.filter { it.id != id }; save() }

    fun update(id: String, change: (Script) -> Script) {
        list.value = list.value.map { if (it.id == id) change(it) else it }
        save()
    }

    fun updateStep(id: String, stepId: String, change: (Step) -> Step) = update(id) { s ->
        s.copy(steps = s.steps.map { if (it.id == stepId) change(it).tidy() else it })
    }

    fun setSettings(change: (Settings) -> Settings) {
        val s = change(set.value)
        set.value = s
        sp?.edit()?.putString("theme", s.theme.name)?.putBoolean("dynamic", s.dynamicColor)
            ?.putBoolean("volumeStop", s.volumeStop)?.putInt("pointSize", s.pointSize)
            ?.putBoolean("autoUpdate", s.autoUpdate)?.apply()
    }

    /** Time of the last successful automatic check for updates (0 = never). */
    var lastUpdateCheck: Long
        get() = sp?.getLong("lastUpdateCheck", 0L) ?: 0L
        set(v) { sp?.edit()?.putLong("lastUpdateCheck", v)?.apply() }

    fun setForTest(all: List<Script>, s: Settings = Settings()) { list.value = all; set.value = s }

    private fun save() { sp?.edit()?.putString("scripts", Script.listToText(list.value))?.apply() }
}
