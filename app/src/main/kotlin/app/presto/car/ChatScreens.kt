package app.presto.car

import android.text.format.DateUtils
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.constraints.ConstraintManager
import androidx.car.app.model.Action
import androidx.car.app.model.Header
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.SearchTemplate
import androidx.car.app.model.SectionedItemList
import androidx.car.app.model.Template
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.presto.R
import app.presto.chats.Favorites
import app.presto.chats.carChats
import app.presto.chats.chatName
import app.presto.chats.describe
import app.presto.messages.Messages
import app.presto.messages.QuickMessage
import app.presto.messages.Sender
import app.presto.telegram.Telegram
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** "To whom?": a quick message without a fixed chat goes to the one tapped here, favorites first. */
class PickChatScreen(carContext: CarContext, private val message: QuickMessage) : Screen(carContext) {
    private var sending = false

    init {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(Telegram.chats, Favorites.list, Telegram.account) { _, _, _ -> }.collect { if (!sending) invalidate() }
            }
        }
    }

    override fun onGetTemplate(): Template {
        val list = ListTemplate.Builder()
            .setHeader(Header.Builder().setTitle(message.carLabel).setStartHeaderAction(Action.BACK).build())
        val chats = Telegram.chats.value
        if (sending || chats.isEmpty()) return list.setLoading(true).build()
        val (favs, others) = carChats(chats, Favorites.list.value, carContext.limit(ConstraintManager.CONTENT_LIMIT_TYPE_LIST))
        if (favs.isNotEmpty()) list.addSectionedList(SectionedItemList.create(rows(favs), carContext.getString(R.string.chats_favorites)))
        if (others.isNotEmpty()) list.addSectionedList(SectionedItemList.create(rows(others), carContext.getString(R.string.chats_recent)))
        if (favs.isEmpty() && others.isEmpty()) list.setSingleList(ItemList.Builder().setNoItemsMessage(carContext.getString(R.string.chats_none)).build())
        return list.build()
    }

    private fun rows(chats: List<Telegram.ChatInfo>): ItemList {
        val me = Telegram.account.value
        val items = ItemList.Builder()
        chats.forEach { chat ->
            val title = chatName(carContext.resources, chat, me)
            items.addItem(
                Row.Builder()
                    .setTitle(title)
                    .setImage(CarAvatars.icon(carContext, chat.photo, ::invalidate), Row.IMAGE_TYPE_LARGE)
                    .setOnClickListener { send(chat.id, title) }
                    .build(),
            )
        }
        return items.build()
    }

    private fun send(chatId: Long, title: String) {
        if (sending) return
        sending = true
        invalidate()
        sendFromCar(this, chatId, title, message.text) { screenManager.pop() }
    }
}

/**
 * One chat in the car: its last messages, newest first, with the quick messages and the keyboard
 * (parked) in the header. Opening it marks the chat as read.
 */
class ChatScreen(carContext: CarContext, private val chatId: Long, private val title: String) : Screen(carContext) {
    private var messages: List<Telegram.Msg>? = null

    init {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                Telegram.chats
                    .map { chats -> chats.firstOrNull { it.id == chatId }?.last?.id }
                    .distinctUntilChanged()
                    .collect {
                        messages = runCatching { Telegram.history(chatId, limit = MESSAGES) }.getOrDefault(emptyList())
                        invalidate()
                        Sender.launch { Telegram.markRead(chatId) }
                    }
            }
        }
    }

    override fun onGetTemplate(): Template {
        val quick = Action.Builder()
            .setTitle(carContext.getString(R.string.car_quick))
            .setIcon(carContext.lineIcon(R.drawable.ic_send))
            .setOnClickListener { screenManager.push(QuickScreen(carContext, chatId, title)) }
            .build()
        val write = Action.Builder()
            .setTitle(carContext.getString(R.string.car_write))
            .setIcon(carContext.lineIcon(R.drawable.ic_keyboard))
            .setOnClickListener { screenManager.push(ComposeScreen(carContext, chatId, title)) }
            .build()
        val list = ListTemplate.Builder().setHeader(
            Header.Builder().setTitle(title).setStartHeaderAction(Action.BACK).addEndHeaderAction(quick).addEndHeaderAction(write).build(),
        )
        val shown = messages ?: return list.setLoading(true).build()
        val chat = Telegram.chats.value.firstOrNull { it.id == chatId }
        val me = Telegram.account.value
        val items = ItemList.Builder().setNoItemsMessage(carContext.getString(R.string.conversation_empty))
        shown.sortedByDescending { it.date }.take(carContext.limit(ConstraintManager.CONTENT_LIMIT_TYPE_LIST)).forEach { m ->
            val who = when {
                m.outgoing -> me?.name?.ifBlank { null } ?: carContext.getString(R.string.notify_me)
                chat?.isGroup == true -> m.sender.ifBlank { title }
                else -> title
            }
            val body = describe(carContext.resources, m).ifBlank { "…" }
            items.addItem(
                Row.Builder()
                    .setTitle(who)
                    .addText(body)
                    .addText(DateUtils.getRelativeTimeSpanString(m.date * 1000L).toString())
                    .build(),
            )
        }
        return list.setSingleList(items.build()).build()
    }

    private companion object {
        const val MESSAGES = 10
    }
}

/** The quick messages, to send to one chat (from its screen in the car); and the keyboard, parked. */
class QuickScreen(carContext: CarContext, private val chatId: Long, private val title: String) : Screen(carContext) {
    private var sending = false

    init {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                Messages.list.collect { if (!sending) invalidate() }
            }
        }
    }

    override fun onGetTemplate(): Template {
        val write = Action.Builder()
            .setTitle(carContext.getString(R.string.car_write))
            .setIcon(carContext.lineIcon(R.drawable.ic_keyboard))
            .setOnClickListener { screenManager.push(ComposeScreen(carContext, chatId, title)) }
            .build()
        val list = ListTemplate.Builder()
            .setHeader(Header.Builder().setTitle(title).setStartHeaderAction(Action.BACK).addEndHeaderAction(write).build())
        if (sending) return list.setLoading(true).build()
        val items = ItemList.Builder().setNoItemsMessage(carContext.getString(R.string.car_empty))
        // The same texts for any chat: the recipient is this one.
        Messages.list.value.distinctBy { it.text }.take(carContext.limit(ConstraintManager.CONTENT_LIMIT_TYPE_LIST)).forEach { message ->
            items.addItem(
                Row.Builder()
                    .setTitle(message.carLabel)
                    .setImage(carContext.lineIcon(message.icon.drawable))
                    .setOnClickListener { send(message.text) }
                    .build(),
            )
        }
        return list.setSingleList(items.build()).build()
    }

    private fun send(text: String) {
        if (sending) return
        sending = true
        invalidate()
        sendFromCar(this, chatId, title, text) { screenManager.pop() }
    }
}

/**
 * Writes a message with the car's keyboard, which Android Auto gives only while parked; the search
 * field is the one text field its templates have.
 */
class ComposeScreen(carContext: CarContext, private val chatId: Long, private val title: String) : Screen(carContext) {
    private var text = ""
    private var sending = false

    override fun onGetTemplate(): Template {
        val items = ItemList.Builder()
        val trimmed = text.trim()
        if (trimmed.isNotEmpty()) {
            items.addItem(
                Row.Builder()
                    .setTitle(carContext.getString(R.string.car_send_to, title))
                    .addText(trimmed)
                    .setImage(carContext.lineIcon(R.drawable.ic_send))
                    .setOnClickListener { send() }
                    .build(),
            )
        }
        return SearchTemplate.Builder(object : SearchTemplate.SearchCallback {
            override fun onSearchTextChanged(searchText: String) {
                text = searchText
                invalidate()
            }

            override fun onSearchSubmitted(searchText: String) {
                text = searchText
                send()
            }
        })
            .setHeaderAction(Action.BACK)
            .setSearchHint(carContext.getString(R.string.conversation_hint))
            .setInitialSearchText(text)
            .setShowKeyboardByDefault(true)
            .setLoading(sending)
            .apply { if (!sending) setItemList(items.build()) }
            .build()
    }

    private fun send() {
        val trimmed = text.trim()
        if (sending || trimmed.isEmpty()) return
        sending = true
        invalidate()
        sendFromCar(this, chatId, title, trimmed) {
            // Back to the chats.
            screenManager.popToRoot()
        }
    }
}
