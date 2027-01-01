package com.nuri.tv.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.nuri.tv.BuildConfig
import com.nuri.tv.data.UpdateInfo
import com.nuri.tv.data.UpdateLogic
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val info: UpdateInfo) : UpdateState
    data class Downloading(val info: UpdateInfo, val percent: Int) : UpdateState
    data class NeedsInstallPermission(val info: UpdateInfo) : UpdateState
    data object Failed : UpdateState
}

/**
 * In-app updates from the public GitHub repo: version.json on main says what
 * the newest build is, the rolling "latest" release holds the APK. Builds
 * are signed with one permanent CI key, so the APK installs over the
 * existing app and keeps credentials, favorites and settings.
 */
class UpdateManager(private val context: Context) {
    val state = MutableStateFlow<UpdateState>(UpdateState.Idle)

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    val currentVersionCode: Int get() = BuildConfig.VERSION_CODE
    val currentVersionName: String get() = BuildConfig.VERSION_NAME

    suspend fun check() {
        if (state.value is UpdateState.Checking ||
            state.value is UpdateState.Downloading
        ) return
        state.value = UpdateState.Checking
        val info = withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder().url(UpdateLogic.VERSION_URL)
                    .header("User-Agent", "NuriTV/${BuildConfig.VERSION_NAME} (Android TV)")
                    .build()
                http.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) null
                    else resp.body?.string()?.let { UpdateLogic.parse(it) }
                }
            }.getOrNull()
        }
        state.value = when {
            info == null -> UpdateState.Failed
            UpdateLogic.isNewer(info, currentVersionCode) -> UpdateState.Available(info)
            else -> UpdateState.UpToDate
        }
    }

    fun canInstall(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            context.packageManager.canRequestPackageInstalls()

    /** Opens the system screen where the user allows installs from Nuri TV. */
    fun requestInstallPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        }
    }

    suspend fun downloadAndInstall(info: UpdateInfo) {
        if (!canInstall()) {
            state.value = UpdateState.NeedsInstallPermission(info)
            requestInstallPermission()
            return
        }
        state.value = UpdateState.Downloading(info, 0)
        val apk = withContext(Dispatchers.IO) {
            runCatching {
                val dir = File(context.cacheDir, "updates").apply { mkdirs() }
                val file = File(dir, "nuri-tv-update.apk")
                val req = Request.Builder().url(info.apkUrl)
                    .header("User-Agent", "NuriTV/${BuildConfig.VERSION_NAME} (Android TV)")
                    .build()
                http.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
                    val body = resp.body ?: throw IllegalStateException("Empty APK")
                    val total = body.contentLength()
                    body.byteStream().use { input ->
                        file.outputStream().use { output ->
                            val buffer = ByteArray(64 * 1024)
                            var downloaded = 0L
                            while (true) {
                                val read = input.read(buffer)
                                if (read <= 0) break
                                output.write(buffer, 0, read)
                                downloaded += read
                                if (total > 0) {
                                    state.value = UpdateState.Downloading(
                                        info,
                                        (downloaded * 100 / total).toInt().coerceIn(0, 100)
                                    )
                                }
                            }
                        }
                    }
                }
                file
            }.getOrNull()
        }
        if (apk == null || !apk.exists() || apk.length() == 0L) {
            state.value = UpdateState.Failed
            return
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apk
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
            .onFailure { state.value = UpdateState.Failed }
            .onSuccess { state.value = UpdateState.Available(info) }
    }
}
