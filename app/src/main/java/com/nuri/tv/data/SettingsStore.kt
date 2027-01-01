package com.nuri.tv.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * All connection details live only on the device, encrypted at rest with a
 * key in the Android Keystore. Nothing is sent anywhere except to the
 * provider server the user typed in.
 */
class SettingsStore(context: Context) {
    private val prefs: SharedPreferences = try {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "nuri_tv_secure",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    } catch (e: Exception) {
        // Very old / broken keystore fallback: private app storage only.
        context.getSharedPreferences("nuri_tv_private", Context.MODE_PRIVATE)
    }

    var server: String
        get() = prefs.getString("server", "") ?: ""
        set(v) = prefs.edit().putString("server", v.trim().trimEnd('/')).apply()

    var username: String
        get() = prefs.getString("username", "") ?: ""
        set(v) = prefs.edit().putString("username", v.trim()).apply()

    var password: String
        get() = prefs.getString("password", "") ?: ""
        set(v) = prefs.edit().putString("password", v).apply()

    var m3uUrl: String
        get() = prefs.getString("m3u_url", "") ?: ""
        set(v) = prefs.edit().putString("m3u_url", v.trim()).apply()

    var sourceKind: SourceKind
        get() = runCatching { SourceKind.valueOf(prefs.getString("source", "XTREAM") ?: "XTREAM") }
            .getOrDefault(SourceKind.XTREAM)
        set(v) = prefs.edit().putString("source", v.name).apply()

    /** "en" or "he" */
    var language: String
        get() = prefs.getString("language", "en") ?: "en"
        set(v) = prefs.edit().putString("language", v).apply()

    var showAllCategories: Boolean
        get() = prefs.getBoolean("show_all", false)
        set(v) = prefs.edit().putBoolean("show_all", v).apply()

    /** Target buffer in seconds for live playback. */
    var bufferSeconds: Int
        get() = prefs.getInt("buffer_seconds", 15)
        set(v) = prefs.edit().putInt("buffer_seconds", v).apply()

    val hasXtream: Boolean get() = server.isNotBlank() && username.isNotBlank() && password.isNotBlank()
    val hasM3u: Boolean get() = m3uUrl.isNotBlank()
    val isConfigured: Boolean get() = hasXtream || hasM3u || sourceKind == SourceKind.DEMO

    fun clearConnection() {
        prefs.edit()
            .remove("server").remove("username").remove("password").remove("m3u_url")
            .putString("source", SourceKind.XTREAM.name)
            .apply()
    }
}
