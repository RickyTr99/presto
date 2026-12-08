package app.presto.car

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.constraints.ConstraintManager
import androidx.car.app.model.Action
import androidx.car.app.model.CarIcon
import androidx.car.app.model.GridItem
import androidx.car.app.model.GridTemplate
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.SectionedItemList
import androidx.car.app.model.Tab
import androidx.car.app.model.TabContents
import androidx.car.app.model.TabTemplate
import androidx.car.app.model.Template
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
import app.presto.telegram.Telegram
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Presto in the car: two tabs, the quick messages as a grid (one tap sends, two with the confirmation
 * on) and the chats, favorites first.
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
    private var armedId: Long? = null
    private var disarm: Job? = null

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
            val title = if (message.picksInCar) text(R.string.car_pick_title) else message.chatTitle.ifBlank { "…" }
            val item = GridItem.Builder().setTitle(title)
            if (message.id == sendingId) {
                // A loading tile has no image.
                item.setLoading(true).setText(message.carLabel)
            } else {
                val icon = CarIcon.Builder(IconCompat.createWithResource(carContext, message.icon.drawable)).setTint(carContext.accent()).build()
                item.setImage(icon, GridItem.IMAGE_TYPE_LARGE)
                    .setText(if (message.id == armedId) text(R.string.car_tap_again) else message.carLabel)
                    .setOnClickListener { onTap(message) }
            }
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
        invalidate()
        sendFromCar(this, message.chatId, message.chatTitle, message.text) {
            sendingId = null
            invalidate()
        }
    }

    // The chats.

    private fun conversations(): Template {
        if (chats.isEmpty()) return ListTemplate.Builder().setLoading(true).build()
        val (favs, others) = carChats(chats.filter { it.last != null }, favorites, carContext.limit(ConstraintManager.CONTENT_LIMIT_TYPE_LIST))
        val list = ListTemplate.Builder()
        if (favs.isNotEmpty()) {
            list.addSectionedList(SectionedItemList.create(rows(favs), text(R.string.chats_favorites)))
        }
        if (others.isNotEmpty()) {
            list.addSectionedList(SectionedItemList.create(rows(others), text(R.string.chats_recent)))
        }
        if (favs.isEmpty() && others.isEmpty()) list.setSingleList(ItemList.Builder().setNoItemsMessage(text(R.string.chats_none)).build())
        return list.build()
    }

    private fun rows(chats: List<Telegram.ChatInfo>): ItemList {
        val items = ItemList.Builder()
        chats.forEach { chat ->
            val title = chatName(carContext.resources, chat, me)
            val last = chat.last?.let { describe(carContext.resources, it) }.orEmpty()
            val row = Row.Builder()
                .setTitle(if (chat.unread > 0) "$title · ${chat.unread}" else title)
                .setImage(CarAvatars.icon(carContext, chat.photo, ::invalidate), Row.IMAGE_TYPE_LARGE)
                .setOnClickListener { screenManager.push(ChatScreen(carContext, chat.id, title)) }
            if (last.isNotBlank()) row.addText(last)
            items.addItem(row.build())
        }
        return items.build()
    }

    private companion object {
        const val TAB_MESSAGES = "messages"
        const val TAB_CHATS = "chats"
    }
}
