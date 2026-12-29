package com.petouha.xilek.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val LATEST = "https://api.github.com/repos/Petouha/xilek/releases/latest"
private const val TIMEOUT = 15_000

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Looking : UpdateState
    data object UpToDate : UpdateState
    data object Unreachable : UpdateState
    data class Found(val release: Release, val failed: Boolean = false) : UpdateState
    data class Downloading(val release: Release, val percent: Int) : UpdateState
}

/**
 * Looks for a new version of Xilek and installs it. This is the only code that goes online, and it
 * only runs when the user asks.
 */
object Updater {
    // Not tied to a screen: leaving the settings must not stop a download.
    private val scope: CoroutineScope = MainScope()

    var state by mutableStateOf<UpdateState>(UpdateState.Idle)
        private set

    fun version(context: Context): String = checkNotNull(context.packageManager.getPackageInfo(context.packageName, 0).versionName)

    fun look(context: Context) {
        if (state is UpdateState.Looking || state is UpdateState.Downloading) return
        state = UpdateState.Looking
        val current = version(context)
        scope.launch {
            state = try {
                val answer = withContext(Dispatchers.IO) { connect(LATEST) { it.readBytes().decodeToString() } }
                newerRelease(answer, current)?.let { UpdateState.Found(it) } ?: UpdateState.UpToDate
            } catch (e: Exception) {
                // No connection, or an answer that makes no sense: either way, there is only to try again.
                UpdateState.Unreachable
            }
        }
    }

    /** Downloads [release] straight into Android's installer, which then asks the user to confirm. */
    fun install(context: Context, release: Release) {
        if (state is UpdateState.Downloading) return
        state = UpdateState.Downloading(release, 0)
        val app = context.applicationContext
        scope.launch {
            // Once Android has the APK, it is its turn. If the user says no there, the update is still offered here.
            state = try {
                withContext(Dispatchers.IO) { download(app, release) }
                UpdateState.Found(release)
            } catch (e: Exception) {
                UpdateState.Found(release, failed = true)
            }
        }
    }

    internal fun installFailed() {
        val found = state as? UpdateState.Found ?: return
        state = found.copy(failed = true)
    }

    private suspend fun download(app: Context, release: Release) {
        val installer = app.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        // Android then refuses anything that is not Xilek.
        params.setAppPackageName(app.packageName)
        val id = installer.createSession(params)
        try {
            installer.openSession(id).use { session ->
                session.openWrite("xilek.apk", 0, release.bytes).use { out ->
                    val sha256 = connect(release.url) { input ->
                        copy(input, release.bytes, out::write) { percent -> scope.launch { state = UpdateState.Downloading(release, percent) } }
                    }
                    if (sha256 != release.sha256) throw IOException("The file is not the one that was published")
                    session.fsync(out)
                }
                val answer = Intent(app, InstallAnswer::class.java)
                // Mutable: Android writes its answer in it.
                session.commit(PendingIntent.getBroadcast(app, id, answer, PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT).intentSender)
            }
        } catch (e: Exception) {
            installer.abandonSession(id)
            throw e
        }
    }

    /** Copies [input] and returns its SHA-256. */
    private fun copy(input: InputStream, total: Long, write: (ByteArray, Int, Int) -> Unit, onPercent: (Int) -> Unit): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        var done = 0L
        var shown = 0
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            write(buffer, 0, read)
            digest.update(buffer, 0, read)
            done += read
            val percent = (done * 100 / total).toInt()
            if (percent != shown) onPercent(percent)
            shown = percent
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun <T> connect(url: String, read: (InputStream) -> T): T {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT
            connection.readTimeout = TIMEOUT
            // Otherwise Android introduces itself with the model of the phone.
            connection.setRequestProperty("User-Agent", "Xilek")
            if (connection.responseCode != HttpURLConnection.HTTP_OK) throw IOException("GitHub answered ${connection.responseCode}")
            return connection.inputStream.use(read)
        } finally {
            connection.disconnect()
        }
    }
}

/** What Android says about the installation. */
class InstallAnswer : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION") // Its replacement needs Android 13.
                val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
                context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            // The user said no: that is not a failure.
            PackageInstaller.STATUS_FAILURE_ABORTED, PackageInstaller.STATUS_SUCCESS -> Unit
            else -> Updater.installFailed()
        }
    }
}
