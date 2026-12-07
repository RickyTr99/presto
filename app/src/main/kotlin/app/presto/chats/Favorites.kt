package app.presto.chats

import android.content.Context
import app.presto.messages.JsonStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONObject

/** A favorite chat; its name as it was when starred, for the car while Telegram's chats load. */
data class Favorite(val chatId: Long, val title: String)

/** The favorite chats, first on the phone and in the car, in the order they were starred. */
object Favorites {
    private lateinit var store: JsonStore<Favorite>
    private val _list = MutableStateFlow<List<Favorite>>(emptyList())
    val list: StateFlow<List<Favorite>> = _list.asStateFlow()

    fun start(context: Context) {
        if (::store.isInitialized) return
        store = JsonStore(
            context.applicationContext,
            "favorites.json",
            read = { Favorite(it.getLong("chatId"), it.optString("title")) },
            write = { JSONObject().put("chatId", it.chatId).put("title", it.title) },
        )
        _list.value = store.load()
    }

    fun contains(chatId: Long) = _list.value.any { it.chatId == chatId }

    /** Stars [chatId] at the end of the list, or takes it off. */
    fun toggle(chatId: Long, title: String) {
        _list.update { list ->
            if (list.any { it.chatId == chatId }) list.filter { it.chatId != chatId } else list + Favorite(chatId, title)
        }
        store.save(_list.value)
    }
}
