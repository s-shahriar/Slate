package com.syed.slate.ui

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.syed.slate.SlateApp
import com.syed.slate.backend.GoogleSignIn
import com.syed.slate.backend.ModuleId
import com.syed.slate.content.ContentState
import com.syed.slate.update.DownloadProgress
import com.syed.slate.update.UpdateInfo
import kotlinx.coroutines.launch
import java.io.File

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** The exam being taken. Held in memory only, so a relaunch returns to the setup screen, as on the web. */
class ExamSpec(val module: ModuleId, val items: List<com.syed.slate.content.Item>, val label: String?)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class UpToDate(val version: String) : UpdateState
    data class Available(val info: UpdateInfo) : UpdateState
    data class Downloading(val progress: DownloadProgress) : UpdateState
    data object Verifying : UpdateState
    data class ReadyToInstall(val file: File, val info: UpdateInfo) : UpdateState
    data class NeedsPermission(val file: File, val info: UpdateInfo) : UpdateState
    data class Installing(val file: File, val info: UpdateInfo) : UpdateState
    data class Failed(val message: String) : UpdateState
}

class SlateViewModel(private val app: Application) : AndroidViewModel(app) {
    private val slate get() = app as SlateApp
    private val prefs = app.getSharedPreferences("settings", Context.MODE_PRIVATE)

    val online get() = slate.connectivity.online

    var themeMode by mutableStateOf(runCatching { ThemeMode.valueOf(prefs.getString("theme", "SYSTEM")!!) }.getOrDefault(ThemeMode.SYSTEM))
        private set

    var leftHand by mutableStateOf(prefs.getBoolean("leftHand", false))
        private set

    fun chooseLeftHand(v: Boolean) { leftHand = v; prefs.edit().putBoolean("leftHand", v).apply() }

    fun boolPref(key: String) = prefs.getBoolean(key, false)
    fun setBoolPref(key: String, v: Boolean) = prefs.edit().putBoolean(key, v).apply()

    fun setTheme(mode: ThemeMode) { themeMode = mode; prefs.edit().putString("theme", mode.name).apply() }

    fun module(id: ModuleId) = slate.module(id)

    var exam: ExamSpec? = null


    // ── offline content ──────────────────────────────────────────────────

    /**
     * Called when a module is opened. Shows the offline copy straight away, then asks the server's content version
     * (one tiny row): only when content changed since the last refresh does a delta refresh run, so what was added
     * or edited on the web reaches every screen without the Refresh button.
     */
    fun openModule(id: ModuleId) = viewModelScope.launch {
        val m = slate.module(id)
        m.content.load()
        if (online.value) m.content.refreshIfChanged()
        // Practice / utility rows: a cheap probe, fetches only what changed.
        if (online.value) launch { m.blobs.refresh() }
        // A download that was cut short (app closed, connection lost) is topped up here.
        if (online.value) (m.content.state.value as? ContentState.Ready)?.let { m.prefetchImages(it.content) }
        if (m.auth.session.value != null) {
            // Say so when this fails: a silent failure left General's marks out of date on the phone (a query for a
            // column its database lacked), with nothing on screen to show the numbers were old.
            val marks = runCatching { m.progress.pull() }
            val highlights = runCatching { m.highlights.pull() }
            if (marks.isFailure || highlights.isFailure) {
                if (online.value) com.syed.slate.ui.component.Notices.post(
                    com.syed.slate.ui.component.Notice("${id.title}: Important/Nailed আনা যায়নি — পুরনো তথ্য দেখাচ্ছে", com.syed.slate.ui.component.Notice.Kind.ERROR),
                )
            }
        }
    }

    private var lastResumeCheck = 0L

    /**
     * Back in the app: every module already opened checks the server's content version (refreshing only when it
     * moved), its blobs and the user's marks, so a deep screen never keeps an old number or a mark made elsewhere.
     */
    fun onAppResumed() {
        val now = System.currentTimeMillis()
        if (!online.value || now - lastResumeCheck < 20_000) return
        lastResumeCheck = now
        ModuleId.entries.forEach { id ->
            val m = slate.module(id)
            if (m.content.state.value !is ContentState.Ready) return@forEach
            viewModelScope.launch {
                launch { runCatching { m.blobs.refresh() } }
                if (m.auth.session.value != null) launch { runCatching { m.progress.pull() } }
                m.content.refreshIfChanged()
            }
        }
    }

    val imagesSaved get() = slate.images.cachedCount

    fun refreshContent(id: ModuleId) = viewModelScope.launch { launch { slate.module(id).blobs.refresh() }; slate.module(id).content.refresh() }
    fun clearContent(id: ModuleId) = viewModelScope.launch { slate.module(id).content.clear() }

    // ── accounts ─────────────────────────────────────────────────────────

    var authError by mutableStateOf<String?>(null)
        private set

    fun signIn(activity: Activity, id: ModuleId) = viewModelScope.launch {
        authError = null
        val m = slate.module(id)
        runCatching {
            val t = GoogleSignIn.requestToken(activity, m.config.googleWebClientId)
            m.auth.signInWithGoogle(t.idToken, t.rawNonce)
            m.progress.kick() // edits made while signed out go up now
            m.highlights.kick(); m.trash.kick()
            m.progress.pull(); m.highlights.pull()
        }.onFailure { authError = "${id.title}: ${it.message ?: "Sign-in failed"}" }
    }

    fun signOut(id: ModuleId) = slate.module(id).auth.signOut()

    // ── updates ──────────────────────────────────────────────────────────

    var update by mutableStateOf<UpdateState>(UpdateState.Idle)
        private set

    /** At launch: at most once a day, and silent unless there really is an update. */
    private fun autoCheckForUpdate() {
        if (System.currentTimeMillis() - prefs.getLong("lastUpdateCheck", 0) < DAY_MS) return
        viewModelScope.launch {
            if (!online.value) return@launch
            runCatching { slate.updates.checkForUpdate() }.onSuccess {
                prefs.edit().putLong("lastUpdateCheck", System.currentTimeMillis()).apply()
                if (it.available) update = UpdateState.Available(it)
            }
        }
    }

    fun checkForUpdate() {
        update = UpdateState.Checking
        viewModelScope.launch {
            runCatching { slate.updates.checkForUpdate() }
                .onSuccess {
                    prefs.edit().putLong("lastUpdateCheck", System.currentTimeMillis()).apply()
                    update = if (it.available) UpdateState.Available(it) else UpdateState.UpToDate(it.currentVersion)
                }
                .onFailure { update = UpdateState.Failed(it.message ?: "Check failed") }
        }
    }

    private var downloadJob: kotlinx.coroutines.Job? = null

    fun downloadUpdate(info: UpdateInfo) {
        if (downloadJob?.isActive == true) return // a second tap must not start a second writer on the same file
        // Show it at once: connecting can take seconds on a slow link, and silence reads as a frozen app.
        update = UpdateState.Downloading(DownloadProgress(0, null, 0))
        downloadJob = viewModelScope.launch {
            runCatching { slate.updates.download(info, { update = UpdateState.Downloading(it) }, { update = UpdateState.Verifying }) }
                .onSuccess { update = UpdateState.ReadyToInstall(it, info) }
                .onFailure { if (it !is kotlinx.coroutines.CancellationException) update = UpdateState.Failed(it.message ?: "Download failed") }
        }
    }

    /** Stops a running download; the partial file is kept, so the next Download resumes from it. */
    fun cancelDownload() {
        downloadJob?.cancel(); downloadJob = null
        update = UpdateState.Idle
    }

    /**
     * Installs the update with a PackageInstaller session (update/SelfInstaller.kt): no "scan this app?" step for a
     * downloaded file, and no prompt at all when Android allows a silent self-update. Sends the user to the
     * "install unknown apps" switch first if Slate may not install yet.
     */
    fun install(file: File, info: UpdateInfo) {
        if (!app.packageManager.canRequestPackageInstalls()) {
            update = UpdateState.NeedsPermission(file, info)
            app.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            return
        }
        update = UpdateState.Installing(file, info)
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { com.syed.slate.update.SelfInstaller.install(app, file) }
                .onFailure { update = UpdateState.Failed(it.message ?: "Could not start the install") }
        }
    }

    // Android's answer to the install session (success needs none: the app restarts as the new version).
    private fun watchInstallResults() = viewModelScope.launch {
        com.syed.slate.update.SelfInstaller.result.collect { r ->
            val s = update as? UpdateState.Installing ?: return@collect
            when (r) {
                com.syed.slate.update.SelfInstaller.Result.None -> return@collect
                // Back to the Install button: the downloaded file is kept.
                com.syed.slate.update.SelfInstaller.Result.Cancelled,
                com.syed.slate.update.SelfInstaller.Result.NeedsConfirmation -> update = UpdateState.ReadyToInstall(s.file, s.info)
                is com.syed.slate.update.SelfInstaller.Result.Failed -> update = UpdateState.Failed("Install failed: ${r.message}")
            }
            com.syed.slate.update.SelfInstaller.consume()
        }
    }

    fun dismissUpdate() { update = UpdateState.Idle }

    // Last in the class on purpose: Kotlin runs initializers top to bottom, and the coroutines started here run at
    // once on Dispatchers.Main.immediate. Declared above the fields they read (update, downloadJob, …), the install
    // watcher hit an uninitialized "update" delegate and crashed every launch (0.8.35).
    init {
        // A new version is running: its APK from the last update is no longer needed.
        if (prefs.getString("lastVersion", null) != com.syed.slate.BuildConfig.VERSION_NAME) {
            slate.updates.clearStaleDownloads()
            prefs.edit().putString("lastVersion", com.syed.slate.BuildConfig.VERSION_NAME).apply()
        }
        ModuleId.entries.forEach { id -> viewModelScope.launch { slate.module(id).content.load() } }
        autoCheckForUpdate()
        watchInstallResults()
    }

    private companion object { const val DAY_MS = 24L * 60 * 60 * 1000 }
}
