package app.presto.ui

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.presto.R
import app.presto.chats.Favorites
import app.presto.chats.Notifier
import app.presto.chats.describe
import app.presto.messages.Messages
import app.presto.messages.Sender
import app.presto.telegram.Telegram
import kotlinx.coroutines.launch

private val StarColor = Color(0xFFF2C14E)

/** The messages of one chat, kept up to date with Telegram's updates; older ones load on demand. */
private class ChatLog(val chatId: Long) {
    val messages = mutableStateListOf<Telegram.Msg>()
    var loading by mutableStateOf(true)
    var complete by mutableStateOf(false)

    suspend fun loadOlder() {
        if (complete) return
        loading = true
        val older = Telegram.history(chatId, fromId = messages.firstOrNull()?.id ?: 0, limit = 40)
        val known = messages.map { it.id }.toSet()
        val fresh = older.filter { it.id !in known }
        if (fresh.isEmpty()) complete = true
        messages.addAll(0, fresh)
        loading = false
    }

    /** Applies a change; returns the id of a message that came from someone else, to mark it read. */
    fun apply(event: Telegram.MessageEvent): Long? {
        when (event) {
            is Telegram.MessageEvent.New -> if (event.message.chatId == chatId && messages.none { it.id == event.message.id }) {
                messages.add(event.message)
                return event.message.id.takeIf { !event.message.outgoing }
            }
            is Telegram.MessageEvent.Sent -> if (event.message.chatId == chatId) {
                val index = messages.indexOfFirst { it.id == event.oldId }
                if (index >= 0) messages[index] = event.message else if (messages.none { it.id == event.message.id }) messages.add(event.message)
            }
            is Telegram.MessageEvent.Edited -> if (event.chatId == chatId) {
                val index = messages.indexOfFirst { it.id == event.id }
                if (index >= 0) messages[index] = messages[index].copy(content = event.content, text = event.text)
            }
            is Telegram.MessageEvent.Deleted -> if (event.chatId == chatId) messages.removeAll { it.id in event.ids }
        }
        return null
    }
}

/** One chat, as in any client: its messages, a star for the favorites, the quick messages, write or dictate. */
@Composable
fun ConversationScreen(chatId: Long, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val resources = LocalResources.current
    val chats by Telegram.chats.collectAsStateWithLifecycle()
    val favorites by Favorites.list.collectAsStateWithLifecycle()
    val quick by Messages.list.collectAsStateWithLifecycle()
    val me by Telegram.account.collectAsStateWithLifecycle()
    val chat = remember(chats, chatId) { chats.firstOrNull { it.id == chatId } }
    val title = chat?.let { chatTitle(it, me) } ?: favorites.firstOrNull { it.chatId == chatId }?.title ?: ""
    val starred = favorites.any { it.chatId == chatId }
    val log = remember(chatId) { ChatLog(chatId) }
    val list = rememberLazyListState()
    var text by rememberSaveable(chatId) { mutableStateOf("") }
    val canWrite = chat?.kind != Telegram.Kind.Channel

    LaunchedEffect(chatId) {
        Telegram.openChat(chatId)
        // Listening first: what comes while the history loads isn't lost.
        launch {
            Telegram.messageEvents.collect { event ->
                log.apply(event)?.let { Telegram.markRead(chatId, it) }
            }
        }
        log.loadOlder()
        log.messages.lastOrNull()?.let { Telegram.markRead(chatId, it.id) }
    }
    DisposableEffect(chatId) {
        Notifier.openOnPhone = chatId
        Notifier.clear(chatId)
        onDispose {
            Notifier.openOnPhone = null
            Sender.launch { Telegram.closeChat(chatId) }
        }
    }
    // Near the top of what's loaded: the older messages.
    LaunchedEffect(list, log) {
        snapshotFlow { list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.collect { last ->
            if (!log.loading && !log.complete && last >= log.messages.size - 5) log.loadOlder()
        }
    }

    fun send(message: String) {
        val trimmed = message.trim()
        if (trimmed.isEmpty()) return
        Sender.launch {
            val result = Sender.send(chatId, title, trimmed, fromCar = false)
            if (result is Telegram.SendResult.Failed) {
                Toast.makeText(context, resources.getString(R.string.sent_failed, result.message), Toast.LENGTH_SHORT).show()
            }
        }
    }

    val dictate = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val said = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (result.resultCode == Activity.RESULT_OK && !said.isNullOrBlank()) text = listOf(text.trim(), said).filter { it.isNotEmpty() }.joinToString(" ")
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).windowInsetsPadding(WindowInsets.safeDrawing)) {
        Row(
            Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow).padding(start = 4.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Back, stringResource(R.string.back), tint = MaterialTheme.colorScheme.onSurface)
            }
            ChatAvatar(title, chat?.photo, chatId)
            Text(
                title,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 17.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(start = 6.dp),
            )
            IconButton(onClick = { Favorites.toggle(chatId, chat?.title ?: title) }, modifier = Modifier.size(48.dp)) {
                Icon(
                    if (starred) Icons.StarFilled else Icons.Star,
                    stringResource(if (starred) R.string.chat_remove_favorite else R.string.chat_add_favorite),
                    tint = if (starred) StarColor else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                Modifier.fillMaxSize(),
                state = list,
                reverseLayout = true,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(log.messages.asReversed(), key = { it.id }) { message ->
                    Bubble(message, showSender = chat?.kind == Telegram.Kind.Group)
                }
                if (log.loading) {
                    item { Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(24.dp)) } }
                }
            }
            if (!log.loading && log.messages.isEmpty()) {
                Text(
                    stringResource(R.string.conversation_empty),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 14.sp,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
        }

        if (canWrite) {
            // This chat's quick messages, and those whose chat is picked at each send.
            val chips = remember(quick, chatId) { quick.filter { it.chatId == chatId || it.picksInCar }.distinctBy { it.text } }
            if (chips.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 8.dp),
                ) {
                    items(chips, key = { it.id }) { message ->
                        Row(
                            Modifier.height(36.dp).clip(RoundedCornerShape(18.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                                .clickable { send(message.text) }
                                .padding(start = 10.dp, end = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.of(message.icon), null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Text(message.carLabel, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, maxLines = 1)
                        }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PrestoTextField(
                    text,
                    { text = it.take(4096) },
                    Modifier.weight(1f),
                    placeholder = stringResource(R.string.conversation_hint),
                    singleLine = false,
                    capitalization = KeyboardCapitalization.Sentences,
                )
                val empty = text.isBlank()
                FilledIconButton(
                    onClick = {
                        if (empty) {
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            runCatching { dictate.launch(intent) }
                        } else {
                            send(text)
                            text = ""
                        }
                    },
                    modifier = Modifier.size(56.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                ) {
                    Icon(
                        if (empty) Icons.Mic else Icons.Send,
                        stringResource(if (empty) R.string.conversation_dictate else R.string.conversation_send),
                        Modifier.size(24.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun Bubble(message: Telegram.Msg, showSender: Boolean) {
    val context = LocalContext.current
    val mine = message.outgoing
    val shape = if (mine) RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp) else RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp)
    Box(Modifier.fillMaxWidth(), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
        Column(
            Modifier.widthIn(max = 300.dp).clip(shape)
                .background(if (mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (showSender && !mine && message.sender.isNotBlank()) {
                Text(message.sender, color = MaterialTheme.colorScheme.primary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
            val body = describe(LocalResources.current, message)
            val media = message.content != Telegram.Content.Text
            Text(
                body,
                color = if (mine) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = if (media) FontWeight.Medium else FontWeight.Normal,
            )
            Row(Modifier.align(Alignment.End), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (message.sending) {
                    Icon(Icons.Clock, null, Modifier.size(12.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                    bubbleTime(context, message.date),
                    color = (if (mine) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant).copy(alpha = 0.75f),
                    fontSize = 11.sp,
                )
            }
        }
    }
}
