package com.polemarxos.taploop

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.appcompat.app.AppCompatDelegate
import com.polemarxos.taploop.data.Repeat
import com.polemarxos.taploop.data.Script
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols

/** Before Android 13 a service does not follow the language chosen in the app by itself. */
fun localized(context: Context): Context {
    val l = AppCompatDelegate.getApplicationLocales()
    if (l.isEmpty) return context
    return context.createConfigurationContext(Configuration(context.resources.configuration).apply { setLocale(l[0]) })
}

/** 40 ms, 1.5 s, 2 min */
fun timeText(r: Resources, ms: Long): String {
    val f = DecimalFormat("0.##", DecimalFormatSymbols.getInstance(r.configuration.locales[0]))
    return when {
        ms < 1000 -> "$ms ${r.getString(R.string.unit_ms)}"
        ms < 60_000 -> "${f.format(ms / 1000.0)} ${r.getString(R.string.unit_s)}"
        else -> "${f.format(ms / 60_000.0)} ${r.getString(R.string.unit_min)}"
    }
}

fun summary(r: Resources, s: Script): String {
    val points = r.getQuantityString(R.plurals.points, s.steps.size, s.steps.size)
    val repeat = when (s.repeat) {
        Repeat.FOREVER -> r.getString(R.string.sum_forever)
        Repeat.TIMES -> r.getQuantityString(R.plurals.times, s.times, s.times)
        Repeat.DURATION -> r.getString(R.string.sum_duration, timeText(r, s.duration))
    }
    return "$points · $repeat"
}
