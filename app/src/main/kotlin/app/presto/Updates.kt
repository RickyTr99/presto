package app.presto

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Presto is installed from GitHub's releases, so nothing tells of a new one: this asks
 * GitHub for the latest release, at most twice a day, when the app opens. Only the public API, no account.
 */
object Updates {
    private const val TAG = "Presto/Updates"
    private const val LATEST = "https://api.github.com/repos/RickyTr99/presto/releases/latest"
    private const val EVERY_MS = 12 * 60 * 60 * 1000L
    private const val PREFS = "updates"

    /** A release newer than this build: its version, its page, and its APK if it has one. */
    data class Release(val version: String, val page: String, val apk: String?)

    private val _available = MutableStateFlow<Release?>(null)
    val available: StateFlow<Release?> = _available.asStateFlow()

    /** Asks GitHub, unless it did less than 12 hours ago (then the answer it had then). */
    suspend fun check(context: Context) {
        // Releases are app.presto; a development build (app.presto.debug) is another app and can't update to them.
        if (BuildConfig.BUILD_TYPE != "release") return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val json = if (now - prefs.getLong("checked", 0) < EVERY_MS) {
            prefs.getString("latest", null)
        } else {
            withContext(Dispatchers.IO) { fetch() }?.also { prefs.edit { putLong("checked", now).putString("latest", it) } }
        } ?: return
        _available.value = runCatching { parse(JSONObject(json)) }.getOrNull()?.takeIf { newer(it.version, BuildConfig.VERSION_NAME) }
    }

    private fun fetch(): String? = runCatching {
        val connection = URL(LATEST).openConnection() as HttpURLConnection
        connection.connectTimeout = 10_000
        connection.readTimeout = 10_000
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        try {
            if (connection.responseCode != 200) null else connection.inputStream.bufferedReader().readText()
        } finally {
            connection.disconnect()
        }
    }.onFailure { Log.w(TAG, "check", it) }.getOrNull()

    private fun parse(json: JSONObject): Release {
        val assets = json.optJSONArray("assets")
        val apk = assets?.let { list ->
            (0 until list.length()).map { list.getJSONObject(it) }
                .firstOrNull { it.optString("name").endsWith(".apk") }?.optString("browser_download_url")
        }
        return Release(json.getString("tag_name").removePrefix("v"), json.getString("html_url"), apk)
    }

    /** Whether [remote] (1.2.0) comes after [local] (1.1.3, 1.2.0-dev+abc1234: a build before 1.2.0). */
    fun newer(remote: String, local: String): Boolean {
        fun numbers(version: String) = version.substringBefore('+').substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val a = numbers(remote)
        val b = numbers(local)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        // Same numbers: a release is newer than the development builds that led to it.
        return '-' in local.substringBefore('+') && '-' !in remote
    }
}
