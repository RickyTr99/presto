package app.presto.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import app.presto.chats.Favorites
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.presto.telegram.Telegram
import kotlinx.coroutines.launch
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.presto.BuildConfig
import app.presto.messages.Backup
import app.presto.messages.History
import app.presto.Updates
import app.presto.Installer
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.draw.shadow
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlin.math.roundToInt
import android.widget.Toast
import androidx.compose.material3.Button
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.pluralStringResource
import app.presto.R
import app.presto.Settings
import app.presto.ui.theme.FixedPalettes
import app.presto.ui.theme.ThemeColor

/** Whether this tab's page is the one showing: the hidden ones stay composed and must leave Back alone. */
val LocalTabShown = staticCompositionLocalOf { true }

/**
 * The tabs' pages, kept alive once built (the others are built just after the first frame), so a tap only moves
 * layers: nothing is composed again. Only the current page is placed, so the hidden ones neither draw nor take
 * touches. The new page fades in from the side the bar's pill is heading to; the old one fades out under it.
 */
@Composable
private fun TabPages(current: Int, count: Int, page: @Composable (Int) -> Unit) {
    val built = remember { mutableStateListOf(current) }
    // Only the page shown when the app opens has its rows rise in.
    val first = remember { current }
    val entrance = remember { Entrance() }
    if (current !in built) built += current
    LaunchedEffect(Unit) {
        withFrameNanos {}
        (0 until count).forEach { if (it !in built) built += it }
    }
    // The page being left and the progress of the switch, read only while placing and drawing.
    val state = remember { object { var from = current; var to = current } }
    var progress by remember { mutableFloatStateOf(1f) }
    if (state.to != current) {
        state.from = state.to
        state.to = current
        progress = 0f
    }
    LaunchedEffect(current) {
        animate(progress, 1f, animationSpec = tween(380, easing = SpringEasing)) { value, _ -> progress = value }
    }
    val shift = with(LocalDensity.current) { 28.dp.toPx() }
    // Their own box: the pages' z-index must stay among them, below the bar and the screens opened over them.
    Box(Modifier.fillMaxSize()) {
        built.forEach { index ->
            key(index) {
                Box(
                    Modifier.fillMaxSize().layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        layout(placeable.width, placeable.height) {
                            val p = progress
                            val entering = index == state.to
                            if (entering || (index == state.from && p < 1f)) {
                                placeable.placeWithLayer(0, 0, zIndex = if (entering) 1f else 0f) {
                                    if (entering) {
                                        alpha = (p / 0.6f).coerceAtMost(1f)
                                        translationX = (if (state.to > state.from) 1 else -1) * shift * (1f - p)
                                    } else {
                                        alpha = 1f - (p / 0.3f).coerceAtMost(1f)
                                    }
                                }
                            }
                        }
                    },
                ) {
                    CompositionLocalProvider(
                        LocalTabShown provides (index == current),
                        LocalEntrance provides entrance.takeIf { index == first },
                    ) { page(index) }
                }
            }
        }
    }
}

/** The phone's three tabs, the quick messages, the chats and the settings, and the pages they open. */
@Composable
fun HomeScreen() {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val tabs = listOf(
        BarTab(stringResource(R.string.tab_messages), Icons.Messages, Icons.MessagesFilled),
        BarTab(stringResource(R.string.tab_chats), Icons.Presto, Icons.PrestoFilled),
        BarTab(stringResource(R.string.tab_settings), Icons.Settings, Icons.SettingsFilled),
    )
    // The message open in the editor: 0 = a new one, null = none.
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    var history by rememberSaveable { mutableStateOf(false) }
    var addFavorite by rememberSaveable { mutableStateOf(false) }
    // Back from the other tabs goes to the first one; registered first, so the pages' own handlers win.
    BackHandler(enabled = tab != 0) { tab = 0 }
    val context = LocalContext.current
    LaunchedEffect(Unit) { Updates.check(context) }
    // An install happens outside the app: on every return, see how Presto is installed now, and go on with
    // an install that waited for the permission.
    val scope = rememberCoroutineScope()
    LifecycleResumeEffect(Unit) {
        Installer.refresh(context)
        scope.launch { Installer.resume(context) }
        onPauseOrDispose {}
    }
    val fromPlayStore by Installer.fromPlayStore.collectAsStateWithLifecycle()
    val background = MaterialTheme.colorScheme.background
    Box(Modifier.fillMaxSize()) {
        StageBackground()
        TabPages(tab, tabs.size) { page ->
            when (page) {
                0 -> MessagesPage(onOpen = { editing = it }, onNew = { editing = 0L })
                1 -> ChatsPage(onAdd = { addFavorite = true })
                else -> SettingsPage(onHistory = { history = true })
            }
        }
        // What scrolls under the bar fades into the background instead of showing around it.
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Brush.verticalGradient(0f to Color.Transparent, 0.6f to background))
                .windowInsetsPadding(WindowInsets.navigationBars)
                .height(84.dp),
        )
        BottomBar(
            tabs,
            tab,
            Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = 16.dp),
        ) { tab = it }
        AnimatedVisibility(
            !fromPlayStore,
            Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars)
                .padding(start = 12.dp, end = 12.dp, bottom = 88.dp),
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
        ) { ActivateNotice() }
        PageOverlay(editing) { id -> EditorScreen(id, onClose = { editing = null }) }
        PageOverlay(history) { HistoryScreen(onBack = { history = false }) }
        PageOverlay(addFavorite) {
            ChatPicker(
                onPick = { chat ->
                    if (!Favorites.contains(chat.id)) Favorites.toggle(chat.id, chat.title)
                    addFavorite = false
                },
                onBack = { addFavorite = false },
            )
        }
    }
}

/** Floats over the bar on every tab until Presto counts as installed by the Play Store (Installer.kt). */
@Composable
private fun ActivateNotice() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val shape = RoundedCornerShape(24.dp)
    Row(
        Modifier.widthIn(max = 480.dp).fillMaxWidth()
            .shadow(12.dp, shape)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(1.dp, Color.White.copy(alpha = 0.08f), shape)
            .padding(start = 10.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier.size(34.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Car, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(20.dp))
        }
        Text(
            stringResource(R.string.activate_notice),
            Modifier.weight(1f),
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Button(onClick = {
            scope.launch {
                if (!Installer.activate(context)) Toast.makeText(context, R.string.activate_failed, Toast.LENGTH_SHORT).show()
            }
        }) { Text(stringResource(R.string.activate)) }
    }
}

private const val SOURCE_URL = "https://github.com/RickyTr99/presto"

@Composable
private fun SettingsPage(onHistory: () -> Unit) {
    val history by History.list.collectAsStateWithLifecycle()
    val uri = LocalUriHandler.current
    val context = LocalContext.current
    var settings by remember { mutableStateOf(Settings.load(context)) }
    fun update(new: Settings) {
        settings = new
        new.save(context)
    }
    val color = ThemeColor.picked ?: ThemeColor.resolve(settings.themeColor)
    val update by Updates.available.collectAsStateWithLifecycle()
    val downloading by Installer.download.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var restoring by remember { mutableStateOf<Backup.Contents?>(null) }
    fun toast(text: Int) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    val exportTo = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch { toast(if (Backup.export(context, uri)) R.string.backup_saved else R.string.backup_failed) }
    }
    val importFrom = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch { Backup.read(context, uri)?.let { restoring = it } ?: toast(R.string.backup_unreadable) }
    }
    LazyColumn(
        Modifier.tabList(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = statusTop() + TopFade, bottom = barSpace()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { PageTitle(stringResource(R.string.settings_title)) }
        item { Spacer(Modifier.height(10.dp)) }

        update?.let { release ->
            item {
                InfoRow(
                    stringResource(R.string.update_title, release.version),
                    icon = Icons.Download,
                    iconTint = MaterialTheme.colorScheme.primary,
                    selected = true,
                    onClick = { uri.openUri(release.page) },
                ) {
                    val progress = downloading
                    if (progress != null) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            LinearProgressIndicator(progress = { progress }, Modifier.width(56.dp))
                            Text(
                                "${(progress * 100).roundToInt()}%",
                                color = MaterialTheme.colorScheme.primary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    } else {
                        Button(onClick = {
                            val apk = release.apk
                            if (apk == null) {
                                uri.openUri(release.page)
                            } else {
                                scope.launch { if (!Installer.update(context, apk)) toast(R.string.update_failed) }
                            }
                        }) { Text(stringResource(R.string.update_get)) }
                    }
                }
            }
            item { Spacer(Modifier.height(10.dp)) }
        }

        item { SectionHeader(stringResource(R.string.settings_account)) }
        item { AccountRow() }
        item { Spacer(Modifier.height(10.dp)) }

        item { SectionHeader(stringResource(R.string.settings_appearance)) }
        item {
            Column(
                Modifier.entrance().fillMaxWidth().clip(RowShape).background(MaterialTheme.colorScheme.surfaceContainerLow).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        stringResource(R.string.settings_theme_color),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(stringResource(colorName(color)), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                }
                ThemeSwatches(color) { picked ->
                    ThemeColor.picked = picked
                    update(settings.copy(themeColor = picked))
                }
            }
        }
        item { Spacer(Modifier.height(10.dp)) }

        item { SectionHeader(stringResource(R.string.settings_in_car)) }
        item {
            InfoRow(
                stringResource(R.string.settings_confirm),
                icon = Icons.Shield,
                onClick = { update(settings.copy(confirmInCar = !settings.confirmInCar)) },
            ) {
                Switch(checked = settings.confirmInCar, onCheckedChange = { update(settings.copy(confirmInCar = it)) })
            }
        }
        item {
            InfoRow(
                stringResource(R.string.settings_history),
                text = if (history.isEmpty()) stringResource(R.string.history_empty)
                else pluralStringResource(R.plurals.settings_history_count, history.size, history.size),
                icon = Icons.History,
                onClick = onHistory,
            ) {
                Icon(Icons.Chevron, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
            }
        }
        item { Spacer(Modifier.height(10.dp)) }

        item { SectionHeader(stringResource(R.string.backup_title)) }
        item {
            InfoRow(stringResource(R.string.backup_export), icon = Icons.Upload, onClick = { exportTo.launch("presto.json") })
        }
        item {
            InfoRow(
                stringResource(R.string.backup_import),
                icon = Icons.Download,
                onClick = { importFrom.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) },
            )
        }
        item { Spacer(Modifier.height(10.dp)) }

        item { SectionHeader(stringResource(R.string.settings_about)) }
        item {
            InfoRow(
                stringResource(R.string.settings_version, BuildConfig.VERSION_NAME),
                text = stringResource(R.string.settings_license),
                icon = Icons.About,
                onClick = { shareLog(context) },
            ) {
                TextButton(onClick = { uri.openUri(SOURCE_URL) }) { Text(stringResource(R.string.settings_source)) }
            }
        }
    }
    restoring?.let { RestoreDialog(it) { restoring = null } }
}

@Composable
private fun RestoreDialog(contents: Backup.Contents, onDone: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(stringResource(R.string.backup_restore_title)) },
        text = {
            Text(
                pluralStringResource(R.plurals.backup_messages, contents.messages.size, contents.messages.size) + " · " +
                    pluralStringResource(R.plurals.backup_favorites, contents.favorites.size, contents.favorites.size),
            )
        },
        confirmButton = {
            TextButton(onClick = {
                Backup.restore(contents)
                onDone()
            }) { Text(stringResource(R.string.backup_restore)) }
        },
        dismissButton = { TextButton(onClick = onDone) { Text(stringResource(R.string.cancel)) } },
    )
}

/** One dot per theme color: the dynamic one shows the wallpaper's three accents. */
@Composable
private fun ThemeSwatches(current: String, onPick: (String) -> Unit) {
    val context = LocalContext.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        ThemeColor.choices.forEach { choice ->
            val selected = choice == current
            val name = stringResource(colorName(choice))
            Box(
                Modifier.weight(1f).aspectRatio(1f)
                    .then(
                        if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape).padding(4.dp)
                        else Modifier,
                    )
                    .clip(CircleShape)
                    .background(swatch(context, choice))
                    .selectable(selected, role = Role.RadioButton, onClick = { onPick(choice) })
                    .semantics { contentDescription = name },
            )
        }
    }
}

private fun swatch(context: Context, color: String): Brush =
    if (color == ThemeColor.DYNAMIC && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val first = Color(context.getColor(android.R.color.system_accent1_300))
        Brush.sweepGradient(
            listOf(
                first,
                Color(context.getColor(android.R.color.system_accent2_300)),
                Color(context.getColor(android.R.color.system_accent3_300)),
                first,
            ),
        )
    } else {
        SolidColor((FixedPalettes[color] ?: FixedPalettes.values.first()).primary)
    }

private fun colorName(color: String): Int = when (color) {
    ThemeColor.DYNAMIC -> R.string.color_dynamic
    "purple" -> R.string.color_purple
    "pink" -> R.string.color_pink
    "red" -> R.string.color_red
    "orange" -> R.string.color_orange
    "yellow" -> R.string.color_yellow
    "green" -> R.string.color_green
    "teal" -> R.string.color_teal
    "gray" -> R.string.color_gray
    else -> R.string.color_blue
}

/** The linked Telegram account: photo, name, number (mostly hidden) and the way out. */
@Composable
private fun AccountRow() {
    val account by Telegram.account.collectAsStateWithLifecycle()
    var confirm by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val name = account?.name ?: ""
    Row(
        Modifier.entrance().fillMaxWidth().heightIn(min = 64.dp).clip(RowShape).background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ChatAvatar(name, account?.photo, account?.id ?: 0)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                name.ifEmpty { "…" },
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            account?.phone?.takeIf { it.isNotEmpty() }?.let {
                Text(maskedPhone(it), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
            }
        }
        OutlinedButton(onClick = { confirm = true }, enabled = !busy) { Text(stringResource(R.string.settings_log_out)) }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(stringResource(R.string.settings_log_out_title)) },
            text = { Text(stringResource(R.string.settings_log_out_text)) },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    busy = true
                    scope.launch { Telegram.logOut() }
                }) { Text(stringResource(R.string.settings_log_out)) }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** "+39 ••• ••• 4567": enough to recognize the number, not to read it over a shoulder. */
private fun maskedPhone(phone: String): String {
    val digits = phone.filter(Char::isDigit)
    if (digits.length < 7) return "+$digits"
    return "+${digits.take(2)} ••• ••• ${digits.takeLast(4)}"
}

/**
 * Shares Presto's own recent warnings and errors (Android lets an app read only its own log): the way to
 * see why Android Auto failed without a computer. Opened by tapping the version.
 */
private fun shareLog(context: Context) {
    val log = runCatching {
        ProcessBuilder("logcat", "-d", "-v", "time", "-t", "300", "*:W").redirectErrorStream(true).start()
            .inputStream.bufferedReader().readText()
    }.getOrElse { it.toString() }
    val send = android.content.Intent(android.content.Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(android.content.Intent.EXTRA_TEXT, "Presto ${BuildConfig.VERSION_NAME}\n\n${log.takeLast(60_000)}")
    context.startActivity(android.content.Intent.createChooser(send, null))
}
