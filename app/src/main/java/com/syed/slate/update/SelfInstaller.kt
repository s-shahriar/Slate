package com.syed.slate.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

/**
 * Installs a downloaded update through Android's PackageInstaller session, the way an app store updates an app
 * (NectarLink does the same), instead of handing the APK file to the system installer screen with ACTION_VIEW.
 *
 * Why: opening an APK file through the installer screen is a "sideload from a file", so Android 16 asks to scan it
 * every time. A session committed by the app for its own package is an update by the app itself; with
 * [PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED] (Android 12+, Slate's minSdk is 31) Android installs it
 * without a prompt whenever Slate is the app's installer of record, and otherwise shows one confirmation, which
 * [InstallResult] opens.
 */
object SelfInstaller {
    sealed interface Result {
        data object None : Result
        /** Android needs the user to confirm and the prompt could not be opened. */
        data object NeedsConfirmation : Result
        /** The user said no to Android's prompt; the downloaded update is still there to install. */
        data object Cancelled : Result
        data class Failed(val message: String) : Result
    }

    private val _result = MutableStateFlow<Result>(Result.None)
    /** What Android answered for the last install attempt (success needs no answer: the app restarts). */
    val result: StateFlow<Result> = _result

    fun consume() { _result.value = Result.None }

    /** Streams [apk] into an install session for this app and commits it. Call off the main thread. */
    fun install(context: Context, apk: File) {
        _result.value = Result.None
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }
        val id = installer.createSession(params)
        try {
            installer.openSession(id).use { session ->
                apk.inputStream().use { input ->
                    session.openWrite("base.apk", 0, apk.length()).use { output ->
                        input.copyTo(output)
                        session.fsync(output)
                    }
                }
                val done = PendingIntent.getBroadcast(
                    context, id,
                    Intent(context, InstallResult::class.java).setPackage(context.packageName),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
                )
                session.commit(done.intentSender)
            }
        } catch (e: Exception) {
            runCatching { installer.abandonSession(id) }
            throw e
        }
    }

    /** Android's answer to the session: open its confirmation, or report how it ended. */
    class InstallResult : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
                PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                    val confirm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(Intent.EXTRA_INTENT)
                    }?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    if (confirm == null || runCatching { context.startActivity(confirm) }.isFailure) {
                        _result.value = Result.NeedsConfirmation
                    }
                }
                // This process is replaced by the new version.
                PackageInstaller.STATUS_SUCCESS -> Unit
                PackageInstaller.STATUS_FAILURE_ABORTED -> _result.value = Result.Cancelled
                else -> {
                    val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "Install failed"
                    Log.w("SelfInstaller", "install failed: $msg")
                    _result.value = Result.Failed(msg)
                }
            }
        }
    }
}
