package com.polemarxos.taploop

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings as Phone
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.polemarxos.taploop.data.Store
import com.polemarxos.taploop.run.ClickService
import com.polemarxos.taploop.ui.Actions
import com.polemarxos.taploop.ui.AppScreen
import com.polemarxos.taploop.ui.LoopTheme
import com.polemarxos.taploop.ui.Page
import com.polemarxos.taploop.ui.UpdateDialog
import com.polemarxos.taploop.ui.UpdateState
import com.polemarxos.taploop.ui.UpdateUi
import com.polemarxos.taploop.update.Updater
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {
    private var page by mutableStateOf<Page>(Page.Home)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Store.init(applicationContext, getString(R.string.first_script))
        page = savedInstanceState?.getString("edit")?.let { Page.Edit(it) } ?: Page.Home
        if (savedInstanceState == null) { open(intent); autoCheckUpdate() }
        UpdateUi.onDownload = ::downloadUpdate
        val actions = object : Actions {
            override fun go(p: Page) { page = p }
            override fun show(scriptId: String) {
                ClickService.live.value?.let { it.showPanel(scriptId); moveTaskToBack(true) }
            }
            override fun openAccessibility() = launch(Intent(Phone.ACTION_ACCESSIBILITY_SETTINGS))
            override fun openAppInfo() =
                launch(Intent(Phone.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
            override fun checkUpdate() = this@MainActivity.checkUpdate()
            override fun openGitHub() = launch(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/${Updater.REPO}")))
            override fun setLanguage(tag: String) =
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
        }
        setContent {
            val scripts by Store.scripts.collectAsStateWithLifecycle()
            val settings by Store.settings.collectAsStateWithLifecycle()
            val service by ClickService.state.collectAsStateWithLifecycle()
            LoopTheme(settings.theme, settings.dynamicColor) {
                AppScreen(page, scripts, settings, service != null,
                    AppCompatDelegate.getApplicationLocales().toLanguageTags().take(2), BuildConfig.VERSION_NAME, actions)
                UpdateDialog()
            }
        }
    }

    /** Quietly looks for a new version; shows the dialog only when there is one. */
    private fun autoCheckUpdate() {
        val now = System.currentTimeMillis()
        if (!Store.settings.value.autoUpdate || !Updater.autoCheckDue(Store.lastUpdateCheck, now)) return
        lifecycleScope.launch {
            val found = runCatching { Updater.check() }.onSuccess { Store.lastUpdateCheck = now }.getOrNull()
            if (found != null && UpdateUi.state == null) UpdateUi.state = UpdateState.Available(found)
        }
    }

    private fun checkUpdate() {
        UpdateUi.state = UpdateState.Checking
        lifecycleScope.launch {
            UpdateUi.state = try {
                Updater.check()?.let { UpdateState.Available(it) } ?: UpdateState.UpToDate
            } catch (e: Exception) { UpdateState.Failed(e.message ?: e.javaClass.simpleName) }
        }
    }

    private fun downloadUpdate(release: Updater.Release) {
        if (!Updater.canInstall(this)) { launch(Updater.allowInstallIntent(this)); return }
        UpdateUi.state = UpdateState.Downloading(0f)
        lifecycleScope.launch {
            try {
                val apk = Updater.download(this@MainActivity, release) { UpdateUi.state = UpdateState.Downloading(it) }
                UpdateUi.state = null
                Updater.install(this@MainActivity, apk)
            } catch (e: Exception) { UpdateUi.state = UpdateState.Failed(e.message ?: e.javaClass.simpleName) }
        }
    }

    override fun onStart() { super.onStart(); ClickService.live.value?.hidePanel() }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); open(intent) }

    private fun open(intent: Intent?) {
        val id = intent?.getStringExtra(EDIT) ?: return
        intent.removeExtra(EDIT)
        if (Store.find(id) != null) page = Page.Edit(id)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        (page as? Page.Edit)?.let { outState.putString("edit", it.id) }
    }

    private fun launch(i: Intent) { runCatching { startActivity(i) } }

    companion object { const val EDIT = "edit" }
}
