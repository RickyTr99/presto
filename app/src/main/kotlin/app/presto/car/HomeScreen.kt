package app.presto.car

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.constraints.ConstraintManager
import androidx.car.app.messaging.model.CarMessage
import androidx.car.app.messaging.model.ConversationCallback
import androidx.car.app.messaging.model.ConversationItem
import androidx.car.app.model.Action
import androidx.car.app.model.CarIcon
import androidx.car.app.model.CarText
import androidx.car.app.model.GridItem
import androidx.car.app.model.GridTemplate
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.SectionedItemList
import androidx.car.app.model.Tab
import androidx.car.app.model.TabContents
import androidx.car.app.model.TabTemplate
import androidx.car.app.model.Template
import androidx.core.app.Person
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.presto.R
import app.presto.Settings
import app.presto.chats.Favorites
import app.presto.chats.carChats
import app.presto.chats.chatName
import app.presto.chats.describe
import app.presto.messages.Messages
import app.presto.messages.QuickMessage
import app.presto.messages.Sender
import app.presto.telegram.Telegram
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Presto in the car: two tabs, the quick messages as a grid (one tap sends, two with the confirmation
 * on) and the chats, favorites first, which Android Auto reads aloud and answers by voice.
 */
class HomeScreen(carContext: CarContext) : Screen(carContext) {
    private enum class Mode { Loading, NotLinked, Ready }

    private var tab = TAB_MESSAGES
    private var mode = mode(Telegram.state.value)
    private var messages = Messages.list.value
    private var chats = Telegram.chats.value
    private var favorites = Favorites.list.value
    private var me = Telegram.account.value
    private var sendingId: Long? = null
    // How far the sending ring has filled, and what moves it.
    private var sendProgress = 0f
    private var filling: Job? = null
    private var sentId: Long? = null
    private var armedId: Long? = null
    private var disarm: Job? = null
    private var unsent: Job? = null

    // The last messages of the chats shown, and the last message each was loaded for.
    private val recent = HashMap<Long, List<Telegram.Msg>>()
    private val loadedFor = HashMap<Long, Long>()

    init {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                watch(Telegram.state.map(::mode)) { mode = it }
                watch(Messages.list) { messages = it }
                watch(Telegram.chats) { chats = it }
                watch(Favorites.list) { favorites = it }
                watch(Telegram.account) { me = it }
            }
        }
    }

    private fun <T> kotlinx.coroutines.CoroutineScope.watch(flow: Flow<T>, set: (T) -> Unit) = launch {
        flow.distinctUntilChanged().collect {
            set(it)
            invalidate()
        }
    }

    private fun mode(state: Telegram.State) = when (state) {
        Telegram.State.Ready -> Mode.Ready
        Telegram.State.Starting, Telegram.State.LoggingOut -> Mode.Loading
        else -> Mode.NotLinked
    }

    private fun text(id: Int, vararg args: Any) = carContext.getString(id, *args)

    override fun onGetTemplate(): Template = when (mode) {
        Mode.Loading -> GridTemplate.Builder()
            .setTitle(text(R.string.app_name))
            .setHeaderAction(Action.APP_ICON)
            .setLoading(true)
            .build()
        Mode.NotLinked -> MessageTemplate.Builder(text(R.string.car_not_linked))
            .setTitle(text(R.string.app_name))
            .setHeaderAction(Action.APP_ICON)
            .build()
        Mode.Ready -> TabTemplate.Builder(object : TabTemplate.TabCallback {
            override fun onTabSelected(tabContentId: String) {
                tab = tabContentId
                invalidate()
            }
        })
            .setHeaderAction(Action.APP_ICON)
            .addTab(Tab.Builder().setTitle(text(R.string.tab_messages)).setIcon(carContext.lineIcon(R.drawable.ic_send)).setContentId(TAB_MESSAGES).build())
            .addTab(Tab.Builder().setTitle(text(R.string.tab_chats)).setIcon(carContext.lineIcon(R.drawable.ic_chats)).setContentId(TAB_CHATS).build())
            .setTabContents(TabContents.Builder(if (tab == TAB_CHATS) conversations() else grid()).build())
            .setActiveTabContentId(tab)
            .build()
    }

    // The quick messages.

    private fun grid(): Template {
        if (messages.isEmpty()) return MessageTemplate.Builder(text(R.string.car_empty)).build()
        val items = ItemList.Builder()
        messages.take(carContext.limit(ConstraintManager.CONTENT_LIMIT_TYPE_GRID)).forEach { message ->
            // The message on top, who gets it below; while it goes the tile keeps its picture and says so.
            val state = when (message.id) {
                sendingId -> TileImages.State.Sending
                sentId -> TileImages.State.Sent
                else -> TileImages.State.Ready
            }
            val title = when {
                state == TileImages.State.Sending -> text(R.string.car_sending)
                state == TileImages.State.Sent -> text(R.string.car_sent)
                message.id == armedId -> text(R.string.car_tap_again)
                else -> message.carLabel
            }
            val recipient = if (message.picksInCar) text(R.string.car_pick_title) else message.chatTitle.ifBlank { "…" }
            val item = GridItem.Builder()
                .setTitle(title)
                .setText(recipient)
                .setImage(TileImages.icon(carContext, message, state, ::invalidate, sendProgress), GridItem.IMAGE_TYPE_LARGE)
                .setOnClickListener { onTap(message) }
            items.addItem(item.build())
        }
        return GridTemplate.Builder().setSingleList(items.build()).build()
    }

    private fun onTap(message: QuickMessage) {
        if (sendingId != null) return
        // Choosing the chat is already a second tap.
        if (message.picksInCar) {
            screenManager.push(PickChatScreen(carContext, message))
            return
        }
        if (Settings.load(carContext).confirmInCar && armedId != message.id) {
            armedId = message.id
            disarm?.cancel()
            disarm = lifecycleScope.launch {
                delay(5_000)
                armedId = null
                invalidate()
            }
            invalidate()
            return
        }
        disarm?.cancel()
        armedId = null
        sendingId = message.id
        startFilling()
        sendFromCar(this, message.chatId, message.chatTitle, message.text, message.location) { result ->
            lifecycleScope.launch {
                finishFilling()
                sendingId = null
                if (result == Telegram.SendResult.Sent) {
                    sentId = message.id
                    unsent?.cancel()
                    unsent = lifecycleScope.launch {
                        delay(2_000)
                        sentId = null
                        invalidate()
                    }
                }
                invalidate()
            }
        }
    }

    /**
     * The ring fills while the message goes: fast at first, then slower and slower towards 90%, since how long the
     * server takes isn't known; the answer closes it. Android Auto only redraws on a new template, so it moves in
     * steps a few times a second.
     */
    private fun startFilling() {
        filling?.cancel()
        sendProgress = 0f
        invalidate()
        filling = lifecycleScope.launch {
            val start = System.currentTimeMillis()
            while (true) {
                delay(FILL_STEP_MS)
                val seconds = (System.currentTimeMillis() - start) / 1000f
                sendProgress = 0.9f * (1f - kotlin.math.exp(-seconds / 1.2f))
                invalidate()
            }
        }
    }

    /** The answer came: the ring closes, briefly, before the tile says how it went. */
    private suspend fun finishFilling() {
        filling?.cancel()
        filling = null
        sendProgress = 1f
        invalidate()
        delay(FILL_STEP_MS * 2)
    }

    // The chats.

    private fun conversations(): Template {
        if (chats.isEmpty()) return ListTemplate.Builder().setLoading(true).build()
        val (favs, others) = carChats(chats.filter { it.last != null }, favorites, Settings.load(carContext), carContext.limit(ConstraintManager.CONTENT_LIMIT_TYPE_LIST))
        loadRecent(favs + others)
        val self = Person.Builder().setName(me?.name?.ifBlank { null } ?: text(R.string.car_me)).setKey(SELF).build()
        val list = ListTemplate.Builder()
        if (favs.isNotEmpty()) {
            list.addSectionedList(SectionedItemList.create(items(favs, self), text(R.string.chats_favorites)))
        }
        if (others.isNotEmpty()) {
            list.addSectionedList(SectionedItemList.create(items(others, self), text(R.string.chats_recent)))
        }
        if (favs.isEmpty() && others.isEmpty()) list.setSingleList(ItemList.Builder().setNoItemsMessage(text(R.string.chats_none)).build())
        return list.build()
    }

    private fun items(chats: List<Telegram.ChatInfo>, self: Person): ItemList {
        val items = ItemList.Builder()
        chats.forEach { items.addItem(conversation(it, self)) }
        return items.build()
    }

    private fun conversation(chat: Telegram.ChatInfo, self: Person): ConversationItem {
        val title = chatName(carContext.resources, chat, me)
        val shown = recent[chat.id]?.takeIf { it.isNotEmpty() } ?: listOfNotNull(chat.last)
        val messages = shown.takeLast(Settings.load(carContext).carMessages).map { m ->
            val sender = if (m.outgoing) self else Person.Builder()
                .setName(m.sender.ifBlank { title })
                .setKey(if (chat.isGroup) "u${m.senderId}" else "c${chat.id}")
                .build()
            CarMessage.Builder()
                .setSender(sender)
                .setBody(CarText.create(describe(carContext.resources, m).ifBlank { "…" }))
                .setReceivedTimeEpochMillis(m.date * 1000L)
                .setRead(m.outgoing || m.id <= chat.lastReadInbox)
                .build()
        }
        return ConversationItem.Builder()
            .setId(chat.id.toString())
            .setTitle(CarText.create(title))
            .setIcon(CarAvatars.icon(carContext, chat.photo, ::invalidate))
            .setSelf(self)
            .setGroupConversation(chat.isGroup)
            .setMessages(messages)
            .setConversationCallback(object : ConversationCallback {
                override fun onMarkAsRead() {
                    Sender.launch { Telegram.markRead(chat.id) }
                }

                override fun onTextReply(replyText: String) {
                    sendFromCar(this@HomeScreen, chat.id, title, replyText)
                    Sender.launch { Telegram.markRead(chat.id) }
                }
            })
            .addAction(
                Action.Builder()
                    .setTitle(text(R.string.car_quick))
                    .setIcon(carContext.lineIcon(R.drawable.ic_send))
                    .setOnClickListener { screenManager.push(QuickScreen(carContext, chat.id, title)) }
                    .build(),
            )
            .build()
    }

    /** Loads the last messages of [shown] chats whose last message changed; the list draws again after. */
    private fun loadRecent(shown: List<Telegram.ChatInfo>) {
        shown.forEach { chat ->
            val last = chat.last?.id ?: return@forEach
            if (loadedFor[chat.id] == last) return@forEach
            loadedFor[chat.id] = last
            lifecycleScope.launch {
                recent[chat.id] = Telegram.history(chat.id, limit = Settings.load(carContext).carMessages)
                invalidate()
            }
        }
    }

    private companion object {
        const val FILL_STEP_MS = 150L
        const val TAB_MESSAGES = "messages"
        const val TAB_CHATS = "chats"
        const val SELF = "me"
    }
}
