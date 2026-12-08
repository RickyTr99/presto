package app.presto.messages

import android.content.Context
import android.net.Uri
import app.presto.chats.Favorites
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * The quick messages and the favorites in one JSON file the user keeps (a reinstall, a new phone). No session, no
 * keys: the Telegram account is linked again on its own.
 */
object Backup {
    private const val FORMAT = "presto-backup"

    suspend fun export(context: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val json = JSONObject()
            .put("format", FORMAT)
            .put("version", 1)
            .put("messages", JSONArray().apply { Messages.list.value.forEach { put(Messages.toJson(it)) } })
            .put("favorites", JSONArray().apply { Favorites.list.value.forEach { put(Favorites.toJson(it)) } })
        runCatching {
            context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(json.toString(2).toByteArray()) }
        }.isSuccess
    }

    /** What a backup file holds, read but not used yet; null if it isn't one. */
    class Contents(val messages: List<QuickMessage>, val favorites: List<app.presto.chats.Favorite>)

    suspend fun read(context: Context, uri: Uri): Contents? = withContext(Dispatchers.IO) {
        runCatching {
            val text = context.contentResolver.openInputStream(uri)!!.use { String(it.readBytes()) }
            val json = JSONObject(text)
            if (json.optString("format") != FORMAT) return@runCatching null
            val messages = json.optJSONArray("messages") ?: JSONArray()
            val favorites = json.optJSONArray("favorites") ?: JSONArray()
            Contents(
                List(messages.length()) { Messages.fromJson(messages.getJSONObject(it)) },
                List(favorites.length()) { Favorites.fromJson(favorites.getJSONObject(it)) },
            )
        }.getOrNull()
    }

    /** Puts [contents] in place of today's messages and favorites. */
    fun restore(contents: Contents) {
        Messages.replace(contents.messages)
        Favorites.replace(contents.favorites)
    }
}
