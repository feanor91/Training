package com.feanor91.treadmill.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val build: Int, val url: String, val sizeBytes: Long) : UpdateState
    data class Downloading(val percent: Int) : UpdateState
    data object ReadyToInstall : UpdateState
    /** Android demande d'abord d'autoriser l'installation d'applications depuis celle-ci. */
    data object NeedsPermission : UpdateState
    data class Failed(val message: String) : UpdateState
}

/**
 * Mise à jour depuis les Releases GitHub : compare le numéro de build installé à celui de la dernière Release
 * (tag « build-N », identique au versionCode), télécharge l'APK puis ouvre l'installateur d'Android.
 */
class Updater(private val app: Context, private val scope: CoroutineScope) {
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private val apkFile get() = File(app.cacheDir, "updates/$ASSET_NAME")

    @Suppress("DEPRECATION")
    val currentBuild: Int
        get() = runCatching {
            val info = app.packageManager.getPackageInfo(app.packageName, 0)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode.toInt() else info.versionCode
        }.getOrDefault(0)

    /** [silent] : au lancement, une erreur réseau ne doit rien afficher. */
    fun check(silent: Boolean = false) {
        val now = _state.value
        if (now is UpdateState.Checking || now is UpdateState.Downloading) return
        _state.value = UpdateState.Checking
        scope.launch {
            _state.value = withContext(Dispatchers.IO) {
                runCatching { fetchLatest() }.fold(
                    onSuccess = { it ?: UpdateState.UpToDate },
                    onFailure = { if (silent) UpdateState.Idle else UpdateState.Failed("Vérification impossible (${it.message ?: "réseau"})") },
                )
            }
        }
    }

    private fun fetchLatest(): UpdateState? {
        val json = open(API_LATEST, "application/vnd.github+json").inputStream.use { JSONObject(it.reader().readText()) }
        val build = json.optString("tag_name").removePrefix("build-").toIntOrNull() ?: return null
        if (build <= currentBuild) return null
        val assets = json.optJSONArray("assets") ?: return null
        for (i in 0 until assets.length()) {
            val a = assets.getJSONObject(i)
            if (a.optString("name") == ASSET_NAME) return UpdateState.Available(build, a.getString("browser_download_url"), a.optLong("size"))
        }
        return null
    }

    fun download() {
        val available = _state.value as? UpdateState.Available ?: return
        _state.value = UpdateState.Downloading(0)
        scope.launch {
            _state.value = withContext(Dispatchers.IO) {
                runCatching {
                    val file = apkFile.also { it.parentFile?.mkdirs(); it.delete() }
                    val conn = open(available.url, "application/octet-stream")
                    val total = conn.contentLengthLong.takeIf { it > 0 } ?: available.sizeBytes
                    var done = 0L
                    var lastPercent = -1
                    conn.inputStream.use { input ->
                        file.outputStream().use { out ->
                            val buf = ByteArray(64 * 1024)
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                done += n
                                val p = if (total > 0) (done * 100 / total).toInt().coerceIn(0, 99) else 0
                                if (p != lastPercent) { lastPercent = p; _state.value = UpdateState.Downloading(p) }
                            }
                        }
                    }
                    if (total > 0 && done < total) error("téléchargement incomplet")
                    UpdateState.ReadyToInstall as UpdateState
                }.getOrElse { UpdateState.Failed("Téléchargement impossible (${it.message ?: "réseau"})") }
            }
        }
    }

    /** Ouvre l'installateur d'Android ; sans l'autorisation « applications inconnues », ouvre d'abord ce réglage. */
    fun install() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !app.packageManager.canRequestPackageInstalls()) {
            _state.value = UpdateState.NeedsPermission
            app.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            return
        }
        runCatching {
            val uri = FileProvider.getUriForFile(app, "${app.packageName}.updates", apkFile)
            app.startActivity(
                Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.onFailure { _state.value = UpdateState.Failed("Installation impossible (${it.message})") }
    }

    private fun open(url: String, accept: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("Accept", accept)
            setRequestProperty("User-Agent", "TreadmillFTMS-Updater")
        }.also { if (it.responseCode !in 200..299) error("HTTP ${it.responseCode}") }

    private companion object {
        const val API_LATEST = "https://api.github.com/repos/feanor91/Training/releases/latest"
        const val ASSET_NAME = "treadmill-ftms.apk"
    }
}
