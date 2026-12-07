package app.presto.telegram

import android.content.Context
import androidx.core.content.edit
import app.presto.BuildConfig

/**
 * Telegram's api_id/api_hash: they identify the app (the client), not the account. Presto's own come
 * from the build (a GitHub Actions secret, or local.properties); custom ones, typed in the app, win
 * over them: they are needed by builds without keys, and if Presto's ever got blocked.
 */
object ApiKeys {
    data class Keys(val id: Int, val hash: String)

    private const val FILE = "telegram_keys"
    private const val KEY_ID = "api_id"
    private const val KEY_HASH = "api_hash"
    private val HASH = Regex("[0-9a-f]{32}")

    fun valid(id: Int, hash: String): Keys? = hash.trim().lowercase().let { if (id > 0 && HASH.matches(it)) Keys(id, it) else null }

    /** Presto's keys, if this build has them. */
    val builtIn: Keys? get() = valid(BuildConfig.TELEGRAM_API_ID, BuildConfig.TELEGRAM_API_HASH)

    fun custom(context: Context): Keys? = prefs(context).let { valid(it.getInt(KEY_ID, 0), it.getString(KEY_HASH, "") ?: "") }

    /** The keys to start TDLib with: the custom ones, else Presto's; null when there are none. */
    fun current(context: Context): Keys? = custom(context) ?: builtIn

    /** Saves custom keys; null goes back to Presto's. */
    fun saveCustom(context: Context, keys: Keys?) = prefs(context).edit(commit = true) {
        if (keys == null) clear() else putInt(KEY_ID, keys.id).putString(KEY_HASH, keys.hash)
    }

    private fun prefs(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
}
