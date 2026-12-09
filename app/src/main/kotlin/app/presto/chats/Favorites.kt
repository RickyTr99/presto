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
            read = ::fromJson,
            write = ::toJson,
        )
        _list.value = store.load()
    }

    fun contains(chatId: Long) = _list.value.any { it.chatId == chatId }

    /** Puts the favorites in the order of [chatIds] (dragged on the phone); any left out keep their place at the end. */
    fun reorder(chatIds: List<Long>) {
        _list.update { list ->
            val byId = list.associateBy { it.chatId }
            chatIds.mapNotNull { byId[it] } + list.filter { it.chatId !in chatIds }
        }
        store.save(_list.value)
    }

    /** The whole list at once, from a backup. */
    fun replace(list: List<Favorite>) {
        _list.value = list.distinctBy { it.chatId }
        store.save(_list.value)
    }

    fun toJson(favorite: Favorite): JSONObject = JSONObject().put("chatId", favorite.chatId).put("title", favorite.title)

    fun fromJson(json: JSONObject) = Favorite(json.getLong("chatId"), json.optString("title"))

    /** Stars [chatId] at the end of the list, or takes it off. */
    fun toggle(chatId: Long, title: String) {
        _list.update { list ->
            if (list.any { it.chatId == chatId }) list.filter { it.chatId != chatId } else list + Favorite(chatId, title)
        }
        store.save(_list.value)
    }
}
