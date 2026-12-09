package app.presto.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlin.math.roundToInt
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector2D
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.launch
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
        Modifier.tabList(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = statusTop() + TopFade, bottom = BarSpace),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { PageTitle(stringResource(R.string.chats_title)) }
        item { Spacer(Modifier.height(10.dp)) }
        activateNotice()

        item { SectionHeader(stringResource(R.string.chats_favorites)) }
        // Four a row, in a card of their own tinted with the theme color, so they stand apart from the
        // settings below; the last cell after the favorites adds one.
        item(key = "favorites") {
            val primary = MaterialTheme.colorScheme.primary
            val keys = favorites.map<Favorite, Any> { it.chatId } + AddKey
            val byChat = favorites.associateBy { it.chatId }
            Box(
                Modifier.entrance()
                    .fillMaxWidth()
                    .animateContentSize(tween(380, easing = SpringEasing))
                    .clip(CardShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .background(primary.copy(alpha = 0.08f))
                    .border(1.dp, primary.copy(alpha = 0.22f), CardShape)
                    .padding(horizontal = 6.dp, vertical = 12.dp),
            ) {
                AnimatedGrid(
                    keys,
                    columns = 4,
                    rowGap = 8.dp,
                    movable = favorites.size,
                    onMove = { order -> Favorites.reorder(order.filterIsInstance<Long>()) },
                ) { key ->
                    val favorite = byChat[key]
                    if (favorite == null) {
                        AddBubble(onAdd)
                    } else {
                        val chat = byId[favorite.chatId]
                        val title = chat?.let { chatTitle(it, me) } ?: favorite.title
                        FavoriteBubble(favorite, title, chat)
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

private const val AddKey = "add"

/**
 * A cell being dragged through the grid: a copy of the order, changed as the cell passes over another one's
 * place, given to the grid's owner when the finger lifts.
 */
private class GridDrag {
    val order = mutableStateListOf<Any>()
    var key by mutableStateOf<Any?>(null)
    /** How far the finger has gone since the hold, and where the cell was then. */
    var offset by mutableStateOf(Offset.Zero)
    var origin = IntOffset.Zero
    /** The grid's measures, from its last layout: a cell's width, a row's height with its gap, the farthest a cell goes. */
    var cell = 0
    var row = 0
    var limit = IntOffset.Zero
}

/**
 * Cells [columns] a row that glide to their new place when the order changes (moved, added, taken off), and
 * grow in when new. Each cell keeps its state by its key. The first [movable] can be held and dragged to another
 * place among them; the new order goes to [onMove] when the finger lifts.
 */
@Composable
private fun AnimatedGrid(
    keys: List<Any>,
    columns: Int,
    rowGap: Dp,
    movable: Int,
    onMove: (List<Any>) -> Unit,
    cell: @Composable (Any) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val spots = remember { mutableMapOf<Any, Animatable<IntOffset, AnimationVector2D>>() }
    val drag = remember { GridDrag() }
    // The gestures outlive a composition: they read these as they are now.
    val currentKeys by rememberUpdatedState(keys)
    val currentMovable by rememberUpdatedState(movable)
    val currentOnMove by rememberUpdatedState(onMove)
    val shownKeys = if (drag.key != null) drag.order else keys
    // Cells there from the start just appear; the ones added later grow in.
    val shown = remember { object { var keys: Set<Any>? = null } }
    val before = shown.keys
    SideEffect { shown.keys = keys.toSet() }

    fun start(key: Any) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        drag.order.clear()
        drag.order.addAll(currentKeys)
        drag.origin = spots[key]?.value ?: IntOffset.Zero
        drag.offset = Offset.Zero
        drag.key = key
    }

    fun move(by: Offset) {
        val key = drag.key ?: return
        drag.offset += by
        if (drag.cell == 0 || drag.row == 0) return
        // The place under the cell's middle, among the movable ones.
        val x = drag.origin.x + drag.offset.x + drag.cell / 2f
        val y = drag.origin.y + drag.offset.y + drag.row / 2f
        val column = (x / drag.cell).toInt().coerceIn(0, columns - 1)
        val line = (y / drag.row).toInt().coerceAtLeast(0)
        val to = (line * columns + column).coerceIn(0, (currentMovable - 1).coerceAtLeast(0))
        val from = drag.order.indexOf(key)
        if (from >= 0 && to != from) {
            drag.order.add(to, drag.order.removeAt(from))
            haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
        }
    }

    fun end() {
        val key = drag.key ?: return
        // It glides from where the finger left it to its new place.
        spots[key] = Animatable(dropped(drag), IntOffset.VectorConverter)
        // Saved first, so the grid never shows the old order for a frame.
        currentOnMove(drag.order.toList())
        drag.key = null
        drag.offset = Offset.Zero
    }

    Layout(
        content = {
            shownKeys.forEach { key ->
                key(key) {
                    val grow = remember { Animatable(if (before == null || key in before) 1f else 0f) }
                    LaunchedEffect(Unit) { grow.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 400f)) }
                    val lifted by animateFloatAsState(if (drag.key == key) 1f else 0f, tween(200, easing = SpringEasing), label = "lift")
                    val index = shownKeys.indexOf(key)
                    Box(
                        Modifier.layoutId(key)
                            .graphicsLayer {
                                alpha = grow.value.coerceIn(0f, 1f)
                                scaleX = 0.6f + 0.4f * grow.value + 0.1f * lifted
                                scaleY = 0.6f + 0.4f * grow.value + 0.1f * lifted
                            }
                            .then(
                                if (index < movable) {
                                    Modifier.pointerInput(key) {
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = { start(key) },
                                            onDrag = { change, amount ->
                                                change.consume()
                                                move(amount)
                                            },
                                            onDragEnd = ::end,
                                            onDragCancel = ::end,
                                        )
                                    }
                                } else {
                                    Modifier
                                },
                            ),
                        contentAlignment = Alignment.TopCenter,
                    ) { cell(key) }
                }
            }
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth / columns
        val placeables = measurables.map { it.measure(Constraints(minWidth = width, maxWidth = width)) }
        val rows = placeables.chunked(columns).map { row -> row.maxOf { it.height } }
        val gap = rowGap.roundToPx()
        val height = rows.sum() + gap * (rows.size - 1).coerceAtLeast(0)
        drag.cell = width
        drag.row = (rows.firstOrNull() ?: 0) + gap
        drag.limit = IntOffset(constraints.maxWidth - width, height - (rows.lastOrNull() ?: 0))
        spots.keys.retainAll(shownKeys.toSet())
        layout(constraints.maxWidth, height) {
            var y = 0
            placeables.forEachIndexed { index, placeable ->
                val column = index % columns
                if (index > 0 && column == 0) y += rows[index / columns - 1] + gap
                val target = IntOffset(column * width, y)
                val key = measurables[index].layoutId!!
                val spot = spots.getOrPut(key) { Animatable(target, IntOffset.VectorConverter) }
                if (key == drag.key) {
                    // Under the finger, over the others.
                    placeable.place(dropped(drag), zIndex = 1f)
                } else {
                    if (spot.targetValue != target) scope.launch { spot.animateTo(target, tween(380, easing = SpringEasing)) }
                    placeable.place(spot.value)
                }
            }
        }
    }
}

/** Where the dragged cell is drawn: where it was plus how far the finger went, kept inside the grid. */
private fun dropped(drag: GridDrag) = IntOffset(
    (drag.origin.x + drag.offset.x.roundToInt()).coerceIn(0, drag.limit.x.coerceAtLeast(0)),
    (drag.origin.y + drag.offset.y.roundToInt()).coerceIn(0, drag.limit.y.coerceAtLeast(0)),
)

/** A favorite: its photo and name; a tap opens the way to take it off, a hold moves it. */
@Composable
private fun FavoriteBubble(favorite: Favorite, title: String, chat: Telegram.ChatInfo?) {
    var menu by remember { mutableStateOf(false) }
    Box {
        Bubble(title, onClick = { menu = true }) { ChatAvatar(title, chat?.photo, favorite.chatId, size = 60.dp) }
        DropdownMenu(menu, onDismissRequest = { menu = false }, shape = RoundedCornerShape(16.dp)) {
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
    val press = rememberPress(0.9f)
    Column(
        Modifier.pressScale(press).clip(RowShape).pressClick(press, onClick).padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        photo()
        Text(name, color = color, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(76.dp), textAlign = TextAlign.Center)
    }
}

/** A row with a few numbers to choose from, side by side; 0 reads "No". The fill slides to the one picked. */
@Composable
private fun ChoiceRow(title: String, choices: List<Int>, current: Int, onPick: (Int) -> Unit) {
    InfoRow(title) {
        PillChoices(
            count = choices.size,
            selected = choices.indexOf(current).coerceAtLeast(0),
            pill = MaterialTheme.colorScheme.primaryContainer,
            pillShape = RoundedCornerShape(9.dp),
            modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.background).padding(3.dp),
            spacing = 2.dp,
        ) { index, place, cover ->
            val value = choices[index]
            val selected = value == current
            val on = MaterialTheme.colorScheme.onPrimaryContainer
            val off = MaterialTheme.colorScheme.onSurfaceVariant
            Box(
                // No ripple: the sliding fill is the feedback.
                place.selectable(selected, interactionSource = null, indication = null, role = Role.RadioButton, onClick = { onPick(value) })
                    .padding(horizontal = 11.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    if (value == 0) stringResource(R.string.chats_none_short) else value.toString(),
                    style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium),
                    color = { lerp(off, on, cover()) },
                    maxLines = 1,
                )
            }
        }
    }
}
