package app.presto.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.TextStyle
import kotlin.math.roundToInt
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.presto.R
import app.presto.chats.Favorites
import app.presto.messages.Messages
import app.presto.messages.QuickIcon
import app.presto.messages.QuickMessage
import app.presto.messages.Position
import app.presto.messages.Sender
import app.presto.telegram.Telegram

/** Writes a quick message: recipient, text, the car's label, icon. [id] 0 = a new one. */
@Composable
fun EditorScreen(id: Long, onClose: () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val original = remember(id) { Messages.get(id) }
    var chatId by rememberSaveable { mutableStateOf(original?.chatId ?: 0L) }
    var pickInCar by rememberSaveable { mutableStateOf(original?.picksInCar ?: false) }
    var chatName by rememberSaveable { mutableStateOf(original?.chatTitle ?: "") }
    var text by rememberSaveable { mutableStateOf(original?.text ?: "") }
    var label by rememberSaveable { mutableStateOf(original?.label ?: "") }
    var icon by rememberSaveable { mutableStateOf(original?.icon ?: QuickIcon.Car) }
    var location by rememberSaveable { mutableStateOf(original?.location ?: false) }
    val askPosition = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}
    fun setLocation(on: Boolean) {
        location = on
        if (on && icon == QuickIcon.Car) icon = QuickIcon.Place
        if (on && !Position.permitted(context)) {
            askPosition.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }
    var picking by rememberSaveable { mutableStateOf(false) }
    var dialog by rememberSaveable { mutableStateOf(Dialog.None) }
    var sending by remember { mutableStateOf(false) }

    val chats by Telegram.chats.collectAsStateWithLifecycle()
    val me by Telegram.account.collectAsStateWithLifecycle()
    val chat = remember(chats, chatId) { chats.firstOrNull { it.id == chatId } }
    // The chat's name as Telegram has it now; the saved one while the chats load.
    val title = chat?.let { chatTitle(it, me) } ?: chatName

    val edited = QuickMessage(
        id,
        if (pickInCar) QuickMessage.PICK_IN_CAR else chatId,
        if (pickInCar) "" else title,
        text.trim(),
        // A place with no text and no name still needs one in the car.
        label.trim().ifEmpty { if (location && text.isBlank()) resources.getString(R.string.content_location) else "" },
        icon,
        location,
    )
    val canSave = (edited.text.isNotEmpty() || location) && (pickInCar || chatId != 0L)
    val changed = if (original == null) chatId != 0L || pickInCar || location || text.isNotBlank() || label.isNotBlank() else edited != original

    fun save() {
        Messages.save(edited)
        onClose()
    }

    // A send that went through: the button turns the theme color with a check for a moment.
    var sentAt by remember { mutableLongStateOf(0L) }
    val justSent = sentAt != 0L
    LaunchedEffect(sentAt) {
        if (sentAt != 0L) {
            delay(1800)
            sentAt = 0L
        }
    }
    val sendColor by animateColorAsState(
        if (justSent) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        tween(if (justSent) 160 else 600),
        label = "sent",
    )
    val sendPop by animateFloatAsState(
        if (justSent) 1f else 0f,
        if (justSent) spring(dampingRatio = 0.45f, stiffness = 500f) else tween(300),
        label = "pop",
    )

    fun sendNow() {
        sending = true
        val to = edited.chatTitle
        Sender.launch {
            val result = Sender.send(edited, fromCar = false)
            sending = false
            if (result == Telegram.SendResult.Sent) sentAt = System.currentTimeMillis()
            val message = when (result) {
                Telegram.SendResult.Sent -> resources.getString(R.string.sent_to, to)
                is Telegram.SendResult.Pending -> resources.getString(R.string.sent_pending)
                Telegram.SendResult.NotLinked -> resources.getString(R.string.car_not_linked)
                is Telegram.SendResult.Failed -> resources.getString(R.string.sent_failed, result.message)
            }
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    BackHandler { if (changed) dialog = Dialog.Discard else onClose() }

    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        TopBar(
            stringResource(if (original == null) R.string.editor_new else R.string.editor_edit),
            onBack = { if (changed) dialog = Dialog.Discard else onClose() },
        ) {
            Button(onClick = ::save, enabled = canSave) { Text(stringResource(R.string.editor_save)) }
        }
        Column(
            Modifier.weight(1f).fadeTop(0.dp, ListFade, BottomFade).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Spacer(Modifier.height(ListFade - 8.dp))
            FieldLabel(stringResource(R.string.editor_to))
            TwoWay(pickInCar, R.string.editor_fixed_chat, R.string.editor_pick_in_car) { pickInCar = it }
            // The row under the choice follows the pill: the old one goes first, then the new one comes in from
            // the side the pill went to; never both at once, so nothing shows through.
            AnimatedContent(
                pickInCar,
                transitionSpec = {
                    val side = if (targetState) 1 else -1
                    (slideInHorizontally(tween(320, 90, SpringEasing)) { side * it / 10 } + fadeIn(tween(200, 90)))
                        .togetherWith(fadeOut(tween(90)))
                        .using(SizeTransform(clip = false))
                },
                label = "recipient",
            ) { inCar ->
                if (inCar) FavoritesRow() else RecipientRow(title, chat) { picking = true }
            }

            Spacer(Modifier.height(12.dp))
            FieldLabel(stringResource(R.string.editor_what))
            TwoWay(location, R.string.editor_text, R.string.content_location, ::setLocation)

            Spacer(Modifier.height(12.dp))
            AnimatedContent(
                location,
                transitionSpec = { fadeIn(tween(200, 90)).togetherWith(fadeOut(tween(90))) },
                label = "textLabel",
            ) {
                FieldLabel(stringResource(if (it) R.string.editor_text_after else R.string.editor_text))
            }
            PrestoTextField(
                text,
                { text = it.take(4000) },
                Modifier.fillMaxWidth(),
                singleLine = false,
                minLines = 3,
                capitalization = KeyboardCapitalization.Sentences,
            )

            Spacer(Modifier.height(12.dp))
            FieldLabel(stringResource(R.string.editor_label))
            PrestoTextField(
                label,
                { label = it.take(40) },
                Modifier.fillMaxWidth(),
                placeholder = text.trim().take(40).ifEmpty { if (location) stringResource(R.string.content_location) else null },
                capitalization = KeyboardCapitalization.Sentences,
            )

            Spacer(Modifier.height(12.dp))
            FieldLabel(stringResource(R.string.editor_icon))
            IconGrid(icon) { icon = it }
            Spacer(Modifier.height(BottomFade))
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                onClick = { dialog = Dialog.Send },
                enabled = canSave && !pickInCar && !sending && !justSent,
                modifier = Modifier.weight(1f).height(52.dp).graphicsLayer {
                    scaleX = 1f + sendPop * 0.03f
                    scaleY = 1f + sendPop * 0.03f
                },
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = sendColor,
                    disabledContainerColor = sendColor,
                    disabledContentColor = if (justSent) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                ),
            ) {
                if (justSent) {
                    Icon(Icons.Done, null, Modifier.size(20.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(stringResource(R.string.car_sent), fontSize = 15.sp)
                } else if (sending) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Send, null, Modifier.size(20.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(stringResource(R.string.editor_send_now), fontSize = 15.sp)
                }
            }
            if (original != null) {
                FilledTonalIconButton(
                    onClick = { dialog = Dialog.Delete },
                    modifier = Modifier.size(52.dp),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) {
                    Icon(Icons.Trash, stringResource(R.string.editor_delete), Modifier.size(22.dp))
                }
            }
        }
    }

    when (dialog) {
        Dialog.None -> {}
        Dialog.Send -> ConfirmDialog(
            title = stringResource(R.string.editor_send_title, title),
            text = if (location) listOf(stringResource(R.string.content_location), edited.text).filter { it.isNotBlank() }.joinToString(" · ") else edited.text,
            confirm = stringResource(R.string.editor_send),
            onConfirm = ::sendNow,
            onDismiss = { dialog = Dialog.None },
        )
        Dialog.Delete -> ConfirmDialog(
            title = stringResource(R.string.editor_delete_title),
            confirm = stringResource(R.string.editor_delete),
            onConfirm = {
                Messages.delete(id)
                onClose()
            },
            onDismiss = { dialog = Dialog.None },
        )
        Dialog.Discard -> ConfirmDialog(
            title = stringResource(R.string.editor_discard_title),
            confirm = stringResource(R.string.editor_discard),
            onConfirm = onClose,
            onDismiss = { dialog = Dialog.None },
        )
    }

    PageOverlay(picking) {
        ChatPicker(
            onPick = {
                chatId = it.id
                chatName = it.title
                picking = false
            },
            onBack = { picking = false },
        )
    }
}

private enum class Dialog { None, Send, Delete, Discard }

@Composable
private fun ConfirmDialog(title: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit, text: String? = null) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = text?.let { { Text(it) } },
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                onConfirm()
            }) { Text(confirm) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun RecipientRow(title: String, chat: Telegram.ChatInfo?, onClick: () -> Unit) {
    val press = rememberPress()
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).pressScale(press).clip(RowShape).background(MaterialTheme.colorScheme.surfaceContainerLow)
            .pressClick(press, onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (title.isEmpty()) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Plus, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(20.dp))
            }
            Text(
                stringResource(R.string.editor_pick_chat),
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )
        } else {
            ChatAvatar(title, chat?.photo, chat?.id ?: 0)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    title,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (chat != null) Text(stringResource(kindName(chat.kind)), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
            }
        }
        Icon(Icons.Chevron, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
    }
}

/**
 * Two choices ("Fixed chat" or "Choose in the car"; text or place): two halves of a pill, the chosen one filled.
 * The fill slides across; each half takes its color, and its check opens, as the fill passes under it.
 */
@Composable
private fun TwoWay(second: Boolean, @StringRes first: Int, @StringRes other: Int, onChange: (Boolean) -> Unit) {
    val names = listOf(first, other)
    val on = MaterialTheme.colorScheme.onSecondaryContainer
    val off = MaterialTheme.colorScheme.onSurfaceVariant
    PillChoices(
        count = 2,
        selected = if (second) 1 else 0,
        pill = MaterialTheme.colorScheme.secondaryContainer,
        pillShape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow).padding(4.dp),
        fill = true,
    ) { index, place, cover ->
        val selected = (index == 1) == second
        val color = ColorProducer { lerp(off, on, cover()) }
        Row(
            // No ripple: the sliding fill is the feedback, as in the bottom bar.
            place.weight(1f).height(44.dp)
                .selectable(selected, interactionSource = null, indication = null, role = Role.RadioButton, onClick = { onChange(index == 1) }),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // The check and its gap, as wide as the fill is over this half.
            Box(
                Modifier
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        val shown = (placeable.width * cover()).roundToInt()
                        layout(shown, placeable.height) { placeable.place(0, 0) }
                    }
                    .graphicsLayer {
                        val c = cover()
                        alpha = c
                        scaleX = 0.4f + 0.6f * c
                        scaleY = 0.4f + 0.6f * c
                    }
                    .padding(end = 8.dp),
            ) {
                Icon(Icons.of(QuickIcon.Ok), null, Modifier.size(18.dp), tint = on)
            }
            BasicText(
                stringResource(names[index]),
                style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium),
                color = color,
                maxLines = 1,
            )
        }
    }
}

/** The favorites the car offers first, their photos overlapping. */
@Composable
private fun FavoritesRow() {
    val favorites by Favorites.list.collectAsStateWithLifecycle()
    val chats by Telegram.chats.collectAsStateWithLifecycle()
    val byId = remember(chats) { chats.associateBy { it.id } }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RowShape).background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (favorites.isEmpty()) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Star, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(20.dp))
            }
        } else {
            Box {
                favorites.take(4).forEachIndexed { index, favorite ->
                    val chat = byId[favorite.chatId]
                    Box(
                        Modifier.padding(start = (index * 26).dp).border(2.dp, MaterialTheme.colorScheme.surfaceContainerLow, CircleShape),
                    ) {
                        ChatAvatar(favorite.title, chat?.photo, favorite.chatId, size = 36.dp)
                    }
                }
            }
        }
        Text(
            stringResource(R.string.chats_favorites) + if (favorites.isEmpty()) "" else " · ${favorites.size}",
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
    }
}

/** The icons, six a row; the chosen one outlined in the accent color. */
@Composable
private fun IconGrid(current: QuickIcon, onPick: (QuickIcon) -> Unit) {
    val names = stringArrayIcons()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        QuickIcon.entries.chunked(6).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { icon ->
                    val selected = icon == current
                    val shape = RoundedCornerShape(14.dp)
                    // The new one fills in and its icon pops; the old one fades back.
                    val background by animateColorAsState(
                        if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                        tween(250),
                        label = "iconCell",
                    )
                    val outline by animateColorAsState(
                        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primary.copy(alpha = 0f),
                        tween(250),
                        label = "iconOutline",
                    )
                    val tint by animateColorAsState(
                        if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        tween(250),
                        label = "iconTint",
                    )
                    val pop by animateFloatAsState(
                        if (selected) 1.15f else 1f,
                        if (selected) spring(dampingRatio = 0.45f, stiffness = 500f) else tween(200),
                        label = "iconPop",
                    )
                    val press = rememberPress(0.92f)
                    Box(
                        Modifier.weight(1f).height(52.dp).pressScale(press).clip(shape)
                            .background(background)
                            .border(2.dp, outline, shape)
                            .selectable(selected, press.source, press.indication, role = Role.RadioButton, onClick = { onPick(icon) })
                            .semantics { contentDescription = names.getValue(icon) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.of(icon),
                            null,
                            tint = tint,
                            modifier = Modifier.size(22.dp).graphicsLayer {
                                scaleX = pop
                                scaleY = pop
                            },
                        )
                    }
                }
            }
        }
    }
}

/** The icons' names, for TalkBack. */
@Composable
private fun stringArrayIcons(): Map<QuickIcon, String> = mapOf(
    QuickIcon.Car to stringResource(R.string.icon_car),
    QuickIcon.Go to stringResource(R.string.icon_go),
    QuickIcon.Late to stringResource(R.string.icon_late),
    QuickIcon.Home to stringResource(R.string.icon_home),
    QuickIcon.Flag to stringResource(R.string.icon_flag),
    QuickIcon.Place to stringResource(R.string.icon_place),
    QuickIcon.Work to stringResource(R.string.icon_work),
    QuickIcon.Heart to stringResource(R.string.icon_heart),
    QuickIcon.Phone to stringResource(R.string.icon_phone),
    QuickIcon.Shop to stringResource(R.string.icon_shop),
    QuickIcon.Ok to stringResource(R.string.icon_ok),
    QuickIcon.Chat to stringResource(R.string.icon_chat),
)
