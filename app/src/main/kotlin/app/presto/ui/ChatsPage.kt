package app.presto.ui

import android.content.Context
import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.presto.R
import app.presto.chats.Favorites
import app.presto.chats.describe
import app.presto.telegram.Telegram
import java.util.Calendar

/** The chats: favorites first as a row of photos, then all of Telegram's main list; a search on top. */
@Composable
fun ChatsPage(onOpen: (Long) -> Unit) {
    val chats by Telegram.chats.collectAsStateWithLifecycle()
    val favorites by Favorites.list.collectAsStateWithLifecycle()
    val me by Telegram.account.collectAsStateWithLifecycle()
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val favs = remember(chats, favorites) {
        val byId = chats.associateBy { it.id }
        favorites.mapNotNull { byId[it.chatId] }
    }
    val shown = remember(chats, query, searching) {
        val words = query.trim().lowercase().split(' ').filter { it.isNotEmpty() }
        if (!searching || words.isEmpty()) chats else chats.filter { chat -> words.all { it in chat.title.lowercase() } }
    }
    BackHandler(enabled = searching && LocalTabShown.current) {
        searching = false
        query = ""
    }

    LazyColumn(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 24.dp, bottom = BarSpace),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { PageTitle(stringResource(R.string.chats_title)) }
                FilledTonalIconButton(
                    onClick = {
                        searching = !searching
                        query = ""
                    },
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(Icons.Search, stringResource(R.string.picker_search), Modifier.size(22.dp))
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
        if (searching) {
            item {
                PrestoTextField(
                    query,
                    { query = it },
                    Modifier.fillMaxWidth(),
                    placeholder = stringResource(R.string.picker_search),
                    autoFocus = true,
                    leading = { Icon(Icons.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                )
            }
            item { Spacer(Modifier.height(16.dp)) }
        } else if (favs.isNotEmpty()) {
            item { SectionHeader(stringResource(R.string.chats_favorites)) }
            item { Spacer(Modifier.height(10.dp)) }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(favs, key = { it.id }) { chat -> FavoriteBubble(chat, me) { onOpen(chat.id) } }
                }
            }
            item { Spacer(Modifier.height(18.dp)) }
        }
        if (!searching) {
            item { SectionHeader(stringResource(R.string.chats_all)) }
            item { Spacer(Modifier.height(8.dp)) }
        }
        if (chats.isEmpty()) {
            item { Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
        } else if (shown.isEmpty()) {
            item {
                Text(
                    stringResource(R.string.picker_none),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
        items(shown, key = { it.id }) { chat -> ChatListRow(chat, me) { onOpen(chat.id) } }
    }
}

@Composable
private fun FavoriteBubble(chat: Telegram.ChatInfo, me: Telegram.Account?, onClick: () -> Unit) {
    val title = chatTitle(chat, me)
    Column(
        Modifier.width(68.dp).clip(RowShape).clickable(onClick = onClick).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box {
            ChatAvatar(title, chat.photo, chat.id, size = 56.dp)
            if (chat.unread > 0) {
                UnreadBadge(
                    chat.unread,
                    chat.muted,
                    Modifier.align(Alignment.TopEnd)
                        .border(2.dp, MaterialTheme.colorScheme.background, CircleShape),
                )
            }
        }
        Text(
            title,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ChatListRow(chat: Telegram.ChatInfo, me: Telegram.Account?, onClick: () -> Unit) {
    val title = chatTitle(chat, me)
    val context = LocalContext.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 68.dp).clip(RowShape).background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ChatAvatar(title, chat.photo, chat.id, size = 44.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    title,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                chat.last?.let { Text(listTime(context, it.date), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp) }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    chat.last?.let { preview(chat, it) } ?: "",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (chat.unread > 0) UnreadBadge(chat.unread, chat.muted)
            }
        }
    }
}

/** The last message in a row: "You: …" for one's own, "Name: …" in groups. */
@Composable
private fun preview(chat: Telegram.ChatInfo, last: Telegram.Msg): String {
    val text = describe(LocalResources.current, last)
    return when {
        last.outgoing -> stringResource(R.string.chat_preview_you, text)
        chat.kind == Telegram.Kind.Group && last.sender.isNotBlank() -> stringResource(R.string.chat_preview_sender, last.sender.substringBefore(' '), text)
        else -> text
    }
}

@Composable
fun UnreadBadge(count: Int, muted: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier.heightIn(min = 20.dp).widthIn(min = 20.dp).clip(CircleShape)
            .background(if (muted) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (count > 999) "999+" else count.toString(),
            color = if (muted) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

/** A message's time in the chat list: the hour today, the day this week, else the date. */
fun listTime(context: Context, seconds: Int): String {
    val millis = seconds * 1000L
    val now = Calendar.getInstance()
    val then = Calendar.getInstance().apply { timeInMillis = millis }
    return when {
        DateUtils.isToday(millis) -> DateFormat.getTimeFormat(context).format(then.time)
        now.timeInMillis - millis < 6 * DateUtils.DAY_IN_MILLIS ->
            DateUtils.formatDateTime(context, millis, DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_WEEKDAY)
        now.get(Calendar.YEAR) == then.get(Calendar.YEAR) ->
            DateUtils.formatDateTime(context, millis, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_NO_YEAR or DateUtils.FORMAT_ABBREV_MONTH)
        else -> DateUtils.formatDateTime(context, millis, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_NUMERIC_DATE)
    }
}

/** A message's time in a conversation: the hour today, else the date too. */
fun bubbleTime(context: Context, seconds: Int): String {
    val millis = seconds * 1000L
    return if (DateUtils.isToday(millis)) DateFormat.getTimeFormat(context).format(millis)
    else DateUtils.formatDateTime(context, millis, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH)
}
