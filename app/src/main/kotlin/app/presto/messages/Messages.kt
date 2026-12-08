package app.presto.messages

import android.content.Context
import android.util.AtomicFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** A ready-made message: one tile in the car. */
data class QuickMessage(
    val id: Long,
    /** The recipient; [PICK_IN_CAR] when the car asks for it at each send. */
    val chatId: Long,
    /** The chat's name when the message was saved: the car shows it even before Telegram's chats load. */
    val chatTitle: String,
    val text: String,
    /** A short name for the car; empty = the text. */
    val label: String,
    val icon: QuickIcon,
    /** Sends where the phone is (then [text], if any) instead of only the text. */
    val location: Boolean = false,
) {
    val carLabel: String get() = label.ifBlank { text }

    val picksInCar: Boolean get() = chatId == PICK_IN_CAR

    companion object {
        const val PICK_IN_CAR = 0L
    }
}

/** One send, from the car or from the phone. */
data class SentEntry(
    val time: Long,
    val chatTitle: String,
    val text: String,
    val fromCar: Boolean,
    val outcome: Outcome,
    /** Telegram's error, when it failed. */
    val error: String = "",
    /** While it is [Outcome.Pending]: the chat and the temporary id Telegram gave it, for the [Outbox]. */
    val chatId: Long = 0,
    val messageId: Long = 0,
) {
    enum class Outcome { Sent, Pending, Failed }
}

/**
 * A small JSON file in the app's private storage, loaded at start and rewritten on each change.
 * Its writes go one after the other, in the order of the changes.
 */
internal class JsonStore<T>(context: Context, name: String, private val read: (JSONObject) -> T, private val write: (T) -> JSONObject) {
    private val file = AtomicFile(File(context.filesDir, name))
    private val mutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun load(): List<T> = runCatching {
        val array = JSONArray(String(file.readFully()))
        List(array.length()) { read(array.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    fun save(items: List<T>) {
        scope.launch {
            mutex.withLock {
                val text = JSONArray().apply { items.forEach { put(write(it)) } }.toString()
                val out = file.startWrite()
                runCatching { out.write(text.toByteArray()) }
                    .onSuccess { file.finishWrite(out) }
                    .onFailure { file.failWrite(out) }
            }
        }
    }
}

/** The quick messages, in the car's order. Loaded with the process (see [app.presto.PrestoApp]). */
object Messages {
    private lateinit var store: JsonStore<QuickMessage>
    private val _list = MutableStateFlow<List<QuickMessage>>(emptyList())
    val list: StateFlow<List<QuickMessage>> = _list.asStateFlow()

    fun start(context: Context) {
        if (::store.isInitialized) return
        store = JsonStore(
            context.applicationContext,
            "messages.json",
            read = ::fromJson,
            write = ::toJson,
        )
        _list.value = store.load()
    }

    fun get(id: Long): QuickMessage? = _list.value.firstOrNull { it.id == id }

    fun fromJson(json: JSONObject) = QuickMessage(
        id = json.getLong("id"),
        chatId = json.getLong("chatId"),
        chatTitle = json.optString("chatTitle"),
        text = json.optString("text"),
        label = json.optString("label"),
        icon = QuickIcon.of(json.optString("icon")),
        location = json.optBoolean("location"),
    )

    fun toJson(message: QuickMessage): JSONObject = JSONObject().put("id", message.id).put("chatId", message.chatId)
        .put("chatTitle", message.chatTitle).put("text", message.text).put("label", message.label)
        .put("icon", message.icon.name).put("location", message.location)

    /** The whole list at once, from a backup. */
    fun replace(list: List<QuickMessage>) = change { list.distinctBy { it.id } }

    /** Adds [message] at the end, or replaces the one with its id. Returns the saved one. */
    fun save(message: QuickMessage): QuickMessage {
        var saved = message
        change { list ->
            if (list.any { it.id == message.id }) {
                list.map { if (it.id == message.id) message else it }
            } else {
                saved = message.copy(id = (list.maxOfOrNull { it.id } ?: 0) + 1)
                list + saved
            }
        }
        return saved
    }

    fun delete(id: Long) = change { list -> list.filter { it.id != id } }

    /** Puts the messages in the order of [ids] (the ones missing from it stay at the end). */
    fun reorder(ids: List<Long>) = change { list ->
        val byId = list.associateBy { it.id }
        ids.mapNotNull { byId[it] } + list.filter { it.id !in ids }
    }

    private inline fun change(crossinline edit: (List<QuickMessage>) -> List<QuickMessage>) {
        _list.update { edit(it) }
        store.save(_list.value)
    }
}

/** The last [MAX] sends, newest first. */
object History {
    private const val MAX = 50
    private lateinit var store: JsonStore<SentEntry>
    private val _list = MutableStateFlow<List<SentEntry>>(emptyList())
    val list: StateFlow<List<SentEntry>> = _list.asStateFlow()

    fun start(context: Context) {
        if (::store.isInitialized) return
        store = JsonStore(
            context.applicationContext,
            "history.json",
            read = {
                SentEntry(
                    time = it.getLong("time"),
                    chatTitle = it.optString("chatTitle"),
                    text = it.optString("text"),
                    fromCar = it.optBoolean("fromCar"),
                    outcome = runCatching { SentEntry.Outcome.valueOf(it.optString("outcome")) }.getOrDefault(SentEntry.Outcome.Sent),
                    error = it.optString("error"),
                    chatId = it.optLong("chatId"),
                    messageId = it.optLong("messageId"),
                )
            },
            write = {
                JSONObject().put("time", it.time).put("chatTitle", it.chatTitle).put("text", it.text)
                    .put("fromCar", it.fromCar).put("outcome", it.outcome.name).put("error", it.error)
                    .put("chatId", it.chatId).put("messageId", it.messageId)
            },
        )
        _list.value = store.load()
    }

    fun add(entry: SentEntry) {
        _list.update { (listOf(entry) + it).take(MAX) }
        store.save(_list.value)
    }

    /** The sends still waiting for the network. */
    fun pending(): List<SentEntry> = _list.value.filter { it.outcome == SentEntry.Outcome.Pending && it.messageId != 0L }

    /** How the pending send [messageId] ended. */
    fun settle(messageId: Long, outcome: SentEntry.Outcome, error: String = "") {
        if (_list.value.none { it.messageId == messageId && it.outcome == SentEntry.Outcome.Pending }) return
        _list.update { list ->
            list.map {
                if (it.messageId == messageId && it.outcome == SentEntry.Outcome.Pending) it.copy(outcome = outcome, error = error, messageId = 0)
                else it
            }
        }
        store.save(_list.value)
    }

    fun clear() {
        _list.value = emptyList()
        store.save(emptyList())
    }
}
