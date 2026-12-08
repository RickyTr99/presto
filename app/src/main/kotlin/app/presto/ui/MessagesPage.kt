package app.presto.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.presto.Installer
import app.presto.R
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.ui.unit.Dp
import app.presto.messages.History
import app.presto.messages.Messages
import app.presto.messages.QuickMessage
import app.presto.telegram.Telegram

// Room for the floating bar under a page's last row.
val BarSpace = 112.dp

// More room while the "Activate" notice floats over the bar.
private val NoticeSpace = 64.dp

/** The room under a page's last row: the bar's, and the notice's while it shows. */
@Composable
fun barSpace(): Dp {
    val fromPlayStore by Installer.fromPlayStore.collectAsStateWithLifecycle()
    val space by animateDpAsState(if (fromPlayStore) BarSpace else BarSpace + NoticeSpace, label = "barSpace")
    return space
}

@Composable
fun PageTitle(title: String) {
    Text(
        title,
        color = MaterialTheme.colorScheme.onSurface,
        fontSize = 32.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.entrance().padding(horizontal = 4.dp),
    )
}

/**
 * The order being dragged: a copy of the saved one, swapped as the row passes half of its
 * neighbour, saved when the finger lifts.
 */
private class Reorder {
    /** The saved order, as last drawn. */
    var saved: List<Long> = emptyList()
    val order = mutableStateListOf<Long>()
    var dragging by mutableStateOf<Long?>(null)
    var offset by mutableFloatStateOf(0f)
    private var slot = 0f

    /** What to draw: the dragged order while a row moves, else the saved one. */
    val shown: List<Long> get() = if (dragging != null) order else saved

    fun start(id: Long, slot: Float) {
        order.clear()
        order.addAll(saved)
        dragging = id
        offset = 0f
        this.slot = slot
    }

    fun drag(dy: Float) {
        val index = order.indexOf(dragging ?: return)
        offset += dy
        if (offset > slot / 2 && index < order.lastIndex) {
            order.add(index + 1, order.removeAt(index))
            offset -= slot
        } else if (offset < -slot / 2 && index > 0) {
            order.add(index - 1, order.removeAt(index))
            offset += slot
        }
    }

    fun end() {
        if (dragging == null) return
        // Saved first, so the list never shows the old order for a frame.
        Messages.reorder(order.toList())
        dragging = null
        offset = 0f
    }
}

/** The quick messages, in the car's order: tap to edit, hold (or drag the handle) to move. */
@Composable
fun MessagesPage(onOpen: (Long) -> Unit, onNew: () -> Unit) {
    val messages by Messages.list.collectAsStateWithLifecycle()
    val history by History.list.collectAsStateWithLifecycle()
    val chats by Telegram.chats.collectAsStateWithLifecycle()
    val chatsById = remember(chats) { chats.associateBy { it.id } }
    val byId = remember(messages) { messages.associateBy { it.id } }
    val reorder = remember { Reorder() }
    reorder.saved = remember(messages) { messages.map { it.id } }

    // "New" shrinks to its "+" while the list goes down, and comes back as soon as it goes up.
    var fabWide by remember { mutableStateOf(true) }
    val scrollWatch = remember {
        object : NestedScrollConnection {
            // What the list really scrolled, not the swipe: a list too short to move leaves it as it is.
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (consumed.y < -2f) fabWide = false else if (consumed.y > 2f) fabWide = true
                return Offset.Zero
            }
        }
    }
    val fabPress = rememberPress(0.92f)

    Box(Modifier.fillMaxSize().nestedScroll(scrollWatch)) {
        LazyColumn(
            Modifier.tabList(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = statusTop() + TopFade, bottom = barSpace() + 72.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            item { PageTitle(stringResource(R.string.messages_title)) }
            item { Spacer(Modifier.height(18.dp)) }
            if (messages.isEmpty()) {
                item { EmptyCard() }
            }
            items(reorder.shown, key = { it }) { id ->
                val message = byId[id] ?: return@items
                val dragging = reorder.dragging == id
                MessageRow(
                    message,
                    chatsById[message.chatId],
                    reorder,
                    Modifier
                        .then(if (dragging) Modifier.zIndex(1f) else Modifier.animateItem())
                        .graphicsLayer { translationY = if (dragging) reorder.offset else 0f },
                ) { onOpen(id) }
            }
            history.firstOrNull()?.let { last ->
                item { Spacer(Modifier.height(22.dp)) }
                item { SectionHeader(stringResource(R.string.messages_last_send)) }
                item { Spacer(Modifier.height(8.dp)) }
                item { HistoryRow(last) }
            }
        }
        ExtendedFloatingActionButton(
            onClick = onNew,
            icon = { Icon(Icons.Plus, stringResource(R.string.messages_new)) },
            text = { Text(stringResource(R.string.messages_new)) },
            expanded = fabWide,
            interactionSource = fabPress.source,
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.align(Alignment.BottomEnd).windowInsetsPadding(WindowInsets.navigationBars)
                .padding(end = 20.dp, bottom = barSpace()).pressScale(fabPress),
        )
    }
}

@Composable
private fun EmptyCard() {
    Row(
        Modifier.entrance().fillMaxWidth().clip(CardShape).background(MaterialTheme.colorScheme.surfaceContainerLow).padding(20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Send, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(24.dp))
        }
        Text(
            stringResource(R.string.messages_empty),
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 17.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun MessageRow(
    message: QuickMessage,
    chat: Telegram.ChatInfo?,
    reorder: Reorder,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val me by Telegram.account.collectAsStateWithLifecycle()
    val title = when {
        message.picksInCar -> stringResource(R.string.editor_pick_in_car)
        chat != null -> chatTitle(chat, me)
        else -> message.chatTitle
    }
    val dragging = reorder.dragging == message.id
    val haptic = LocalHapticFeedback.current
    val gap = with(LocalDensity.current) { 2.dp.toPx() }
    var height by remember { mutableIntStateOf(0) }
    val start = { _: Any ->
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        reorder.start(message.id, height + gap)
    }
    val press = rememberPress()
    Row(
        modifier
            .entrance()
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .onSizeChanged { height = it.height }
            .pressScale(press)
            .then(if (dragging) Modifier.shadow(8.dp, RowShape) else Modifier)
            .clip(RowShape)
            .background(if (dragging) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainerLow)
            .pointerInput(message.id) {
                detectDragGesturesAfterLongPress(
                    onDragStart = start,
                    onDrag = { change, amount ->
                        change.consume()
                        reorder.drag(amount.y)
                    },
                    onDragEnd = reorder::end,
                    onDragCancel = reorder::end,
                )
            }
            .pressClick(press, onClick)
            .padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (message.picksInCar) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.People, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(22.dp))
            }
        } else {
            ChatAvatar(title, chat?.photo, message.chatId)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (message.location) listOf(stringResource(R.string.content_location), message.text).filter { it.isNotBlank() }.joinToString(" · ")
                else message.text,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.of(message.icon), null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        }
        // The handle moves the row at once, without the long press.
        Box(
            Modifier.size(40.dp, 48.dp).pointerInput(message.id) {
                detectDragGestures(
                    onDragStart = start,
                    onDrag = { change, amount ->
                        change.consume()
                        reorder.drag(amount.y)
                    },
                    onDragEnd = reorder::end,
                    onDragCancel = reorder::end,
                )
            },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Drag, stringResource(R.string.messages_move), tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(20.dp))
        }
    }
}
