package com.akshar.healthapp

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Checks a small latest.json file online and, if there's a newer version, downloads it and
 * hands it to Android to install. Android always asks you to confirm the install.
 */
object Updater {
    data class Release(val versionCode: Int, val versionName: String, val apkUrl: String, val notes: String)
    sealed interface State {
        data object Idle : State
        data object Checking : State
        data object UpToDate : State
        data class Available(val release: Release) : State
        data class Downloading(val percent: Int) : State
        data object Installing : State
        data class Failed(val message: String) : State
    }

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state

    val enabled get() = BuildConfig.UPDATE_URL.isNotBlank()

    private fun open(url: String): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply {
        instanceFollowRedirects = true
        connectTimeout = 10_000
        readTimeout = 30_000
        setRequestProperty("Cache-Control", "no-cache")
    }

    suspend fun check(quiet: Boolean = false): Release? = withContext(Dispatchers.IO) {
        if (!enabled) return@withContext null
        if (!quiet) _state.value = State.Checking
        try {
            val c = open(BuildConfig.UPDATE_URL + "?t=" + System.currentTimeMillis())
            val json = JSONObject(c.inputStream.bufferedReader().readText())
            c.disconnect()
            val r = Release(json.getInt("versionCode"), json.getString("versionName"), json.getString("apkUrl"), json.optString("notes"))
            if (r.versionCode > BuildConfig.VERSION_CODE) { _state.value = State.Available(r); r }
            else { if (!quiet) _state.value = State.UpToDate; null }
        } catch (e: Exception) {
            if (!quiet) _state.value = State.Failed("Couldn't check for updates. Are you online?")
            null
        }
    }

    fun canInstall(context: Context) = context.packageManager.canRequestPackageInstalls()

    fun openInstallPermission(context: Context) {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    suspend fun install(context: Context, r: Release) = withContext(Dispatchers.IO) {
        try {
            _state.value = State.Downloading(0)
            val pi = context.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            val id = pi.createSession(params)
            pi.openSession(id).use { session ->
                val c = open(r.apkUrl)
                val total = c.contentLengthLong
                session.openWrite("app.apk", 0, if (total > 0) total else -1).use { out ->
                    c.inputStream.use { input ->
                        val buf = ByteArray(64 * 1024)
                        var done = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            done += n
                            if (total > 0) _state.value = State.Downloading((done * 100 / total).toInt())
                        }
                    }
                    session.fsync(out)
                }
                c.disconnect()
                _state.value = State.Installing
                val intent = Intent(context, InstallResultReceiver::class.java)
                val pending = PendingIntent.getBroadcast(context, id, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
                session.commit(pending.intentSender)
            }
        } catch (e: Exception) {
            _state.value = State.Failed("Download failed: ${e.message ?: "unknown error"}")
        }
    }

    internal fun failed(msg: String) { _state.value = State.Failed(msg) }
    internal fun idle() { _state.value = State.Idle }
}

class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                confirm?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)?.let(context::startActivity)
            }
            PackageInstaller.STATUS_SUCCESS -> Updater.idle()
            PackageInstaller.STATUS_FAILURE_ABORTED -> Updater.idle()
            else -> Updater.failed(intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "Install failed")
        }
    }
}
