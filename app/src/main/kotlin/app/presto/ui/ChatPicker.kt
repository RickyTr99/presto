package app.presto.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.presto.R
import app.presto.telegram.Telegram
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The name to show for [chat]: the chat with oneself is "Saved Messages", as in Telegram. */
@Composable
fun chatTitle(chat: Telegram.ChatInfo, me: Telegram.Account?): String =
    if (chat.kind == Telegram.Kind.Private && me != null && chat.userId == me.id) stringResource(R.string.chat_saved_messages)
    else chat.title.ifBlank { stringResource(R.string.chat_deleted) }

/** A round photo of a chat or account; until it is there (or without one), initials on a tonal circle. */
@Composable
fun ChatAvatar(name: String, photo: Telegram.Photo?, seed: Long, size: Dp = 40.dp) {
    val bitmap by produceState<ImageBitmap?>(null, photo?.fileId) {
        value = photo?.let { loadPhoto(it) }
    }
    val image = bitmap
    if (image != null) {
        Image(image, null, Modifier.size(size).clip(CircleShape), contentScale = ContentScale.Crop)
    } else {
        val (background, foreground) = when (Math.floorMod(seed, 3L)) {
            0L -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
            1L -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
            else -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        }
        Box(Modifier.size(size).clip(CircleShape).background(background), contentAlignment = Alignment.Center) {
            Text(initials(name), color = foreground, fontSize = (size.value * 0.38f).sp, fontWeight = FontWeight.Medium)
        }
    }
}

private fun initials(name: String): String =
    name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.substring(0, it.offsetByCodePoints(0, 1)) }.uppercase()

private suspend fun loadPhoto(photo: Telegram.Photo): ImageBitmap? {
    val path = Telegram.photoPath(photo) ?: return null
    return withContext(Dispatchers.IO) { BitmapFactory.decodeFile(path)?.asImageBitmap() }
}

/**
 * The chats of Telegram's main list, with a search: the recipient of a quick message.
 * Phase 3 opens it from the editor.
 */
@Composable
fun ChatPicker(onPick: (Telegram.ChatInfo) -> Unit, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val chats by Telegram.chats.collectAsStateWithLifecycle()
    val me by Telegram.account.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    val shown = remember(chats, query) {
        val words = query.trim().lowercase().split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) chats else chats.filter { chat -> words.all { it in chat.title.lowercase() } }
    }
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Back, stringResource(R.string.back), tint = MaterialTheme.colorScheme.onSurface)
            }
            Text(
                stringResource(R.string.picker_title),
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 22.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
        PrestoTextField(
            query,
            { query = it },
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            placeholder = stringResource(R.string.picker_search),
            leading = { Icon(Icons.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
        )
        if (chats.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (shown.isEmpty()) {
                    item {
                        Text(
                            stringResource(R.string.picker_none),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
                items(shown, key = { it.id }) { chat ->
                    ChatRow(chat, me) { onPick(chat) }
                }
            }
        }
    }
}

@Composable
private fun ChatRow(chat: Telegram.ChatInfo, me: Telegram.Account?, onClick: () -> Unit) {
    val title = chatTitle(chat, me)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RowShape).background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ChatAvatar(title, chat.photo, chat.id)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(stringResource(kindName(chat.kind)), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
        }
    }
}

fun kindName(kind: Telegram.Kind): Int = when (kind) {
    Telegram.Kind.Private -> R.string.chat_private
    Telegram.Kind.Group -> R.string.chat_group
    Telegram.Kind.Channel -> R.string.chat_channel
    Telegram.Kind.Secret -> R.string.chat_secret
}
