package com.polemarxos.taploop.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Swipe
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.polemarxos.taploop.R
import com.polemarxos.taploop.data.MAX_HOLD
import com.polemarxos.taploop.data.MAX_WAIT
import com.polemarxos.taploop.data.Repeat
import com.polemarxos.taploop.data.Script
import com.polemarxos.taploop.data.Settings
import com.polemarxos.taploop.data.Step
import com.polemarxos.taploop.data.Store
import com.polemarxos.taploop.data.ThemeMode
import com.polemarxos.taploop.summary
import java.util.UUID

sealed interface Page {
    data object Home : Page
    data object Options : Page
    data class Edit(val id: String) : Page
}

interface Actions {
    fun go(p: Page) {}
    fun show(scriptId: String) {}
    fun openAccessibility() {}
    fun openAppInfo() {}
    fun setLanguage(tag: String) {}
    fun checkUpdate() {}
    fun openGitHub() {}
}

@Composable
fun AppScreen(
    page: Page, scripts: List<Script>, settings: Settings, ready: Boolean, language: String, version: String,
    actions: Actions, startHelp: Boolean = false,
) {
    BackHandler(page != Page.Home) { actions.go(Page.Home) }
    val script = (page as? Page.Edit)?.let { p -> scripts.firstOrNull { it.id == p.id } }
    when {
        script != null -> EditScreen(script, ready, actions)
        page == Page.Options -> OptionsScreen(settings, ready, language, version, actions)
        else -> HomeScreen(scripts, ready, actions, startHelp)
    }
}

// ---- list ----

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeScreen(scripts: List<Script>, ready: Boolean, actions: Actions, startHelp: Boolean) {
    var help by rememberSaveable { mutableStateOf(startHelp) }
    var delete by remember { mutableStateOf<Script?>(null) }
    val newName = stringResource(R.string.new_script, scripts.size + 1)
    Scaffold(
        topBar = {
            TopAppBar(title = { Text(stringResource(R.string.app_name)) }, actions = {
                IconButton({ actions.go(Page.Options) }) { Icon(Icons.Outlined.Settings, stringResource(R.string.settings)) }
            })
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                text = { Text(stringResource(R.string.new_button)) },
                icon = { Icon(Icons.Outlined.Add, null) },
                onClick = { Script(newName).let { Store.add(it); actions.go(Page.Edit(it.id)) } },
            )
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!ready) item { SetupCard(actions) { help = true } }
            else item {
                Text(stringResource(R.string.how), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (scripts.isEmpty()) item {
                Text(stringResource(R.string.empty), Modifier.padding(vertical = 32.dp),
                    style = MaterialTheme.typography.bodyLarge)
            }
            items(scripts, key = { it.id }) { s -> ScriptCard(s, ready, actions) { delete = s } }
        }
    }
    if (help) HelpDialog(actions) { help = false }
    delete?.let { s ->
        AlertDialog(
            onDismissRequest = { delete = null },
            title = { Text(stringResource(R.string.delete_title, s.name)) },
            text = { Text(stringResource(R.string.delete_text)) },
            confirmButton = { TextButton({ Store.delete(s.id); delete = null }) { Text(stringResource(R.string.delete)) } },
            dismissButton = { TextButton({ delete = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun SetupCard(actions: Actions, onHelp: () -> Unit) {
    Card(colors = CardDefaults.cardColors(MaterialTheme.colorScheme.secondaryContainer,
        MaterialTheme.colorScheme.onSecondaryContainer)) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.setup_title), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.setup_text), style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(12.dp))
            Button({ actions.openAccessibility() }) { Text(stringResource(R.string.setup_button)) }
            OutlinedButton(onHelp) { Text(stringResource(R.string.setup_help)) }
        }
    }
}

@Composable
private fun HelpDialog(actions: Actions, close: () -> Unit) = AlertDialog(
    onDismissRequest = close,
    title = { Text(stringResource(R.string.setup_help)) },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState())) { Text(stringResource(R.string.help_text)) }
    },
    confirmButton = { TextButton({ close(); actions.openAppInfo() }) { Text(stringResource(R.string.app_info)) } },
    dismissButton = { TextButton(close) { Text(stringResource(R.string.close)) } },
)

@Composable
private fun ScriptCard(s: Script, ready: Boolean, actions: Actions, onDelete: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val copyName = stringResource(R.string.copy_name, s.name)
    Card(Modifier.fillMaxWidth().clickable { actions.go(Page.Edit(s.id)) }) {
        Column(Modifier.padding(start = 16.dp, top = 8.dp, end = 4.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(s.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                IconButton({ menu = true }) {
                    Icon(Icons.Outlined.MoreVert, stringResource(R.string.more_options))
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem({ Text(stringResource(R.string.edit)) }, { menu = false; actions.go(Page.Edit(s.id)) })
                        DropdownMenuItem({ Text(stringResource(R.string.duplicate)) }, {
                            menu = false
                            Store.addAfter(s.id, s.copy(id = UUID.randomUUID().toString(), name = copyName))
                        })
                        DropdownMenuItem({ Text(stringResource(R.string.delete)) }, { menu = false; onDelete() })
                    }
                }
            }
            Text(summary(LocalContext.current.resources, s), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(end = 12.dp))
            Spacer(Modifier.height(12.dp))
            FilledTonalButton({ actions.show(s.id) }, enabled = ready) {
                Icon(Icons.Outlined.PlayArrow, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.show_panel))
            }
        }
    }
}

// ---- one script ----

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditScreen(s: Script, ready: Boolean, actions: Actions) {
    var name by rememberSaveable(s.id) { mutableStateOf(s.name) }
    Scaffold(topBar = {
        TopAppBar(
            title = { Text(stringResource(R.string.edit_title)) },
            navigationIcon = {
                IconButton({ actions.go(Page.Home) }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back)) }
            },
        )
    }) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad).imePadding(),
            contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "head") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(name, { t ->
                        name = t.take(60)
                        if (t.isNotBlank()) Store.update(s.id) { it.copy(name = name.trim()) }
                    }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.name)) }, singleLine = true,
                        isError = name.isBlank(),
                        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences))
                    Head(stringResource(R.string.repeat))
                    Choice(listOf(
                        Repeat.FOREVER to stringResource(R.string.repeat_forever),
                        Repeat.TIMES to stringResource(R.string.repeat_times),
                        Repeat.DURATION to stringResource(R.string.repeat_duration),
                    ), s.repeat) { r -> Store.update(s.id) { it.copy(repeat = r) } }
                    if (s.repeat == Repeat.TIMES) NumberField(stringResource(R.string.how_many), s.times) { n ->
                        Store.update(s.id) { it.copy(times = n) }
                    }
                    if (s.repeat == Repeat.DURATION) TimeField(stringResource(R.string.how_long), s.duration, 1000, MAX_WAIT) { t ->
                        Store.update(s.id) { it.copy(duration = t) }
                    }
                    Head(stringResource(R.string.points_title))
                    Text(stringResource(R.string.points_text), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button({ actions.show(s.id) }, enabled = ready) { Text(stringResource(R.string.place_points)) }
                    if (!ready) Text(stringResource(R.string.turn_on_first), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error)
                }
            }
            itemsIndexed(s.steps, key = { _, it -> it.id }) { i, step -> StepCard(s, i, step) }
            item(key = "add") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ Store.update(s.id) { it.copy(steps = it.steps + Step(y = 0.35f + 0.06f * (it.steps.size % 7))) } }) {
                        Text(stringResource(R.string.add_tap))
                    }
                    OutlinedButton({ Store.update(s.id) { it.copy(steps = it.steps + Step(true, 0.35f, 0.5f, 0.65f, 0.5f)) } }) {
                        Text(stringResource(R.string.add_swipe))
                    }
                }
            }
        }
    }
}

@Composable
private fun StepCard(s: Script, i: Int, step: Step) {
    fun swap(to: Int) = Store.update(s.id) { x ->
        x.copy(steps = x.steps.toMutableList().apply { add(to, removeAt(i)) })
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 16.dp, top = 4.dp, end = 4.dp, bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(if (step.swipe) Icons.Outlined.Swipe else Icons.Outlined.TouchApp, null)
                Text(stringResource(if (step.swipe) R.string.swipe_n else R.string.tap_n, i + 1),
                    Modifier.weight(1f).padding(start = 8.dp), style = MaterialTheme.typography.titleSmall)
                if (s.steps.size > 1) {
                    IconButton({ swap(i - 1) }, enabled = i > 0) { Icon(Icons.Outlined.ArrowUpward, stringResource(R.string.move_up)) }
                    IconButton({ swap(i + 1) }, enabled = i < s.steps.lastIndex) { Icon(Icons.Outlined.ArrowDownward, stringResource(R.string.move_down)) }
                }
                IconButton({ Store.update(s.id) { x -> x.copy(steps = x.steps.filter { it.id != step.id }) } }) {
                    Icon(Icons.Outlined.Delete, stringResource(R.string.delete))
                }
            }
            Column(Modifier.padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TimeField(stringResource(if (step.swipe) R.string.swipe_time else R.string.hold_time), step.hold, 1, MAX_HOLD) { t ->
                    Store.updateStep(s.id, step.id) { it.copy(hold = t) }
                }
                TimeField(stringResource(R.string.wait_time), step.wait, 0, MAX_WAIT) { t ->
                    Store.updateStep(s.id, step.id) { it.copy(wait = t) }
                }
            }
        }
    }
}

@Composable
private fun NumberField(label: String, value: Int, onChange: (Int) -> Unit) {
    var text by rememberSaveable { mutableStateOf(value.toString()) }
    val n = text.toIntOrNull()?.takeIf { it >= 1 }
    OutlinedTextField(text, { t ->
        text = t.filter { it.isDigit() }.take(7)
        text.toIntOrNull()?.takeIf { it >= 1 }?.let(onChange)
    }, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true, isError = n == null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
}

private val UNITS = longArrayOf(1, 1000, 60_000)

private fun unitFor(ms: Long) = when {
    ms >= 60_000 && ms % 6000 == 0L -> 2
    ms >= 1000 && ms % 10 == 0L -> 1
    else -> 0
}

private fun numberText(ms: Long, unit: Int): String =
    java.math.BigDecimal(ms).divide(java.math.BigDecimal(UNITS[unit]), 5, java.math.RoundingMode.HALF_UP)
        .stripTrailingZeros().toPlainString()

/** Milliseconds for the typed text, or null when it is not a possible time. */
internal fun readTime(text: String, unit: Int, min: Long, max: Long): Long? =
    text.replace(',', '.').toDoubleOrNull()?.let { Math.round(it * UNITS[unit]) }?.takeIf { it in min..max }

/** A number with its unit; the typed text stays as the user wrote it. */
@Composable
private fun TimeField(label: String, ms: Long, min: Long, max: Long, onChange: (Long) -> Unit) {
    var unit by rememberSaveable { mutableStateOf(unitFor(ms)) }
    var text by rememberSaveable { mutableStateOf(numberText(ms, unit)) }
    // Changed somewhere else (on the floating panel): show the new value.
    LaunchedEffect(ms) {
        val typed = readTime(text, unit, min, max)
        if (typed != null && typed != ms) { unit = unitFor(ms); text = numberText(ms, unit) }
    }
    val bad = readTime(text, unit, min, max) == null
    var menu by remember { mutableStateOf(false) }
    val names = listOf(stringResource(R.string.unit_ms), stringResource(R.string.unit_s), stringResource(R.string.unit_min))
    OutlinedTextField(
        text, { t ->
            text = t.filter { it.isDigit() || it == '.' || it == ',' }.take(9)
            readTime(text, unit, min, max)?.let(onChange)
        },
        Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true, isError = bad,
        supportingText = if (bad) {
            { Text(stringResource(R.string.bad_time, com.polemarxos.taploop.timeText(LocalContext.current.resources, min),
                com.polemarxos.taploop.timeText(LocalContext.current.resources, max))) }
        } else null,
        trailingIcon = {
            TextButton({ menu = true }) {
                Text("${names[unit]} ▾")
                DropdownMenu(menu, { menu = false }) {
                    names.forEachIndexed { i, n ->
                        DropdownMenuItem({ Text(n) }, {
                            menu = false
                            unit = i
                            readTime(text, i, min, max)?.let(onChange)
                        })
                    }
                }
            }
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    )
}

// ---- settings ----

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OptionsScreen(s: Settings, ready: Boolean, language: String, version: String, actions: Actions) {
    Scaffold(topBar = {
        TopAppBar(
            title = { Text(stringResource(R.string.settings)) },
            navigationIcon = {
                IconButton({ actions.go(Page.Home) }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back)) }
            },
        )
    }) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState())) {
            ListItem(
                headlineContent = { Text(stringResource(R.string.accessibility)) },
                supportingContent = { Text(stringResource(if (ready) R.string.is_on else R.string.is_off)) },
                leadingContent = {
                    Icon(if (ready) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline, null,
                        tint = if (ready) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
                },
                modifier = Modifier.clickable { actions.openAccessibility() },
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.volume_stop)) },
                supportingContent = { Text(stringResource(R.string.volume_stop_text)) },
                trailingContent = { Switch(s.volumeStop, null) },
                modifier = Modifier.clickable { Store.setSettings { it.copy(volumeStop = !it.volumeStop) } },
            )
            Padded { Head(stringResource(R.string.point_size)) }
            Padded {
                Choice(listOf(40 to stringResource(R.string.small), 52 to stringResource(R.string.medium),
                    68 to stringResource(R.string.large)), s.pointSize) { v -> Store.setSettings { it.copy(pointSize = v) } }
            }
            Padded { Head(stringResource(R.string.language)) }
            Padded {
                Choice(listOf("" to stringResource(R.string.as_phone), "el" to "Ελληνικά", "en" to "English"), language) {
                    actions.setLanguage(it)
                }
            }
            Padded { Head(stringResource(R.string.theme)) }
            Padded {
                Choice(listOf(ThemeMode.SYSTEM to stringResource(R.string.as_phone),
                    ThemeMode.LIGHT to stringResource(R.string.light), ThemeMode.DARK to stringResource(R.string.dark)), s.theme) { v ->
                    Store.setSettings { it.copy(theme = v) }
                }
            }
            if (android.os.Build.VERSION.SDK_INT >= 31) ListItem(
                headlineContent = { Text(stringResource(R.string.wallpaper_colors)) },
                trailingContent = { Switch(s.dynamicColor, null) },
                modifier = Modifier.clickable { Store.setSettings { it.copy(dynamicColor = !it.dynamicColor) } },
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.auto_update)) },
                trailingContent = { Switch(s.autoUpdate, null) },
                modifier = Modifier.clickable { Store.setSettings { it.copy(autoUpdate = !it.autoUpdate) } },
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.check_updates)) },
                modifier = Modifier.clickable { actions.checkUpdate() },
            )
            ListItem(
                headlineContent = { Text("GitHub") },
                supportingContent = { Text("polemarxos/TapLoop") },
                modifier = Modifier.clickable { actions.openGitHub() },
            )
            ListItem(
                headlineContent = { Text("${stringResource(R.string.app_name)} $version") },
                supportingContent = { Text(stringResource(R.string.about)) },
            )
            Spacer(Modifier.navigationBarsPadding())
        }
    }
}

@Composable
private fun Padded(content: @Composable () -> Unit) = Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) { content() }

@Composable
private fun Head(text: String) = Text(text, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleSmall,
    color = MaterialTheme.colorScheme.primary)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Choice(options: List<Pair<T, String>>, selected: T, onPick: (T) -> Unit) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) ->
            FilterChip(value == selected, { onPick(value) }, { Text(label) },
                leadingIcon = if (value == selected) { { Icon(Icons.Outlined.Check, null, Modifier.size(18.dp)) } } else null)
        }
    }
}
