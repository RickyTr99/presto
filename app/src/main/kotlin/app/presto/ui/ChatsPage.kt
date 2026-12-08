package app.presto.ui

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.presto.R
import app.presto.Settings
import app.presto.chats.Favorite
import app.presto.chats.Favorites
import app.presto.telegram.Telegram

/** The chats tab: the favorites, four photos a row in a tinted card, and how the car shows the chats. */
@Composable
fun ChatsPage(onAdd: () -> Unit) {
    val context = LocalContext.current
    val favorites by Favorites.list.collectAsStateWithLifecycle()
    val chats by Telegram.chats.collectAsStateWithLifecycle()
    val me by Telegram.account.collectAsStateWithLifecycle()
    val byId = remember(chats) { chats.associateBy { it.id } }
    var settings by remember { mutableStateOf(Settings.load(context)) }
    fun update(new: Settings) {
        settings = new
        new.save(context)
    }

    LazyColumn(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 24.dp, bottom = BarSpace),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { PageTitle(stringResource(R.string.chats_title)) }
        item { Spacer(Modifier.height(10.dp)) }

        item { SectionHeader(stringResource(R.string.chats_favorites)) }
        // Four a row, in a card of their own tinted with the theme color, so they stand apart from the
        // settings below; the last cell after the favorites adds one.
        item(key = "favorites") {
            val cells = favorites.map<Favorite, Favorite?> { it } + null
            val primary = MaterialTheme.colorScheme.primary
            Column(
                Modifier.fillMaxWidth()
                    .clip(CardShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .background(primary.copy(alpha = 0.08f))
                    .border(1.dp, primary.copy(alpha = 0.22f), CardShape)
                    .padding(horizontal = 6.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                cells.chunked(4).forEach { row ->
                    Row(Modifier.fillMaxWidth()) {
                        row.forEach { favorite ->
                            Box(Modifier.weight(1f), contentAlignment = Alignment.TopCenter) {
                                if (favorite == null) {
                                    AddBubble(onAdd)
                                } else {
                                    val chat = byId[favorite.chatId]
                                    val title = chat?.let { chatTitle(it, me) } ?: favorite.title
                                    FavoriteBubble(favorite, title, chat, favorites.indexOf(favorite), favorites.size)
                                }
                            }
                        }
                        repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(10.dp)) }

        item { SectionHeader(stringResource(R.string.chats_in_car)) }
        item {
            ChoiceRow(stringResource(R.string.chats_car_recent), Settings.RECENT_CHOICES, settings.carRecent) {
                update(settings.copy(carRecent = it))
            }
        }
        item {
            ChoiceRow(stringResource(R.string.chats_car_messages), Settings.MESSAGES_CHOICES, settings.carMessages) {
                update(settings.copy(carMessages = it))
            }
        }
        item {
            InfoRow(
                stringResource(R.string.chats_hide_muted),
                onClick = { update(settings.copy(hideMuted = !settings.hideMuted)) },
            ) {
                Switch(checked = settings.hideMuted, onCheckedChange = { update(settings.copy(hideMuted = it)) })
            }
        }
    }
}

/** A favorite: its photo and name; a tap opens what can be done with it (move it, take it off). */
@Composable
private fun FavoriteBubble(favorite: Favorite, title: String, chat: Telegram.ChatInfo?, index: Int, count: Int) {
    var menu by remember { mutableStateOf(false) }
    Box {
        Bubble(title, onClick = { menu = true }) { ChatAvatar(title, chat?.photo, favorite.chatId, size = 60.dp) }
        DropdownMenu(menu, onDismissRequest = { menu = false }, shape = RoundedCornerShape(16.dp)) {
            if (index > 0) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.chats_move_earlier)) },
                    onClick = {
                        menu = false
                        Favorites.move(favorite.chatId, -1)
                    },
                )
            }
            if (index < count - 1) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.chats_move_later)) },
                    onClick = {
                        menu = false
                        Favorites.move(favorite.chatId, 1)
                    },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.chat_remove_favorite), color = MaterialTheme.colorScheme.error) },
                onClick = {
                    menu = false
                    Favorites.toggle(favorite.chatId, favorite.title)
                },
            )
        }
    }
}

@Composable
private fun AddBubble(onClick: () -> Unit) {
    Bubble(stringResource(R.string.chats_add), color = MaterialTheme.colorScheme.primary, onClick = onClick) {
        Box(
            Modifier.size(60.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Plus, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
private fun Bubble(
    name: String,
    color: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit,
    photo: @Composable () -> Unit,
) {
    Column(
        Modifier.clip(RowShape).clickable(onClick = onClick).padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        photo()
        Text(name, color = color, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(76.dp), textAlign = TextAlign.Center)
    }
}

/** A row with a few numbers to choose from, side by side; 0 reads "No". */
@Composable
private fun ChoiceRow(title: String, choices: List<Int>, current: Int, onPick: (Int) -> Unit) {
    InfoRow(title) {
        Row(
            Modifier.clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.background).padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            choices.forEach { value ->
                val selected = value == current
                Box(
                    Modifier.clip(RoundedCornerShape(9.dp))
                        .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                        .selectable(selected, role = Role.RadioButton, onClick = { onPick(value) })
                        .padding(horizontal = 11.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (value == 0) stringResource(R.string.chats_none_short) else value.toString(),
                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }
}
