package app.presto.ui

import android.content.Context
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
import app.presto.R
import app.presto.Settings
import app.presto.ui.theme.FixedPalettes
import app.presto.ui.theme.ThemeColor

/** The phone's two tabs: the quick messages and the settings. */
@Composable
fun HomeScreen() {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val tabs = listOf(
        BarTab(stringResource(R.string.tab_messages), Icons.Messages, Icons.MessagesFilled),
        BarTab(stringResource(R.string.tab_settings), Icons.Settings, Icons.SettingsFilled),
    )
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        when (tab) {
            0 -> MessagesPage()
            else -> SettingsPage()
        }
        BottomBar(
            tabs,
            tab,
            Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = 20.dp),
        ) { tab = it }
    }
}

// Room for the floating bar under a page's last row.
private val BarSpace = 112.dp

@Composable
private fun PageTitle(title: String, subtitle: String? = null) {
    Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, color = MaterialTheme.colorScheme.onSurface, fontSize = 32.sp, fontWeight = FontWeight.Medium)
        if (subtitle != null) Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
    }
}

/** Phase 1: the page and its empty state. The list, its order and the editor come in phase 3. */
@Composable
private fun MessagesPage() {
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(start = 16.dp, end = 16.dp, top = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            PageTitle(stringResource(R.string.messages_title), stringResource(R.string.messages_subtitle))
            Column(
                Modifier.fillMaxWidth().clip(CardShape).background(MaterialTheme.colorScheme.surfaceContainerLow).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    Modifier.size(56.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Send, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(28.dp))
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.messages_empty_title),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                )
                Text(stringResource(R.string.messages_empty_text), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
            }
        }
        ExtendedFloatingActionButton(
            onClick = { /* The editor, phase 3. */ },
            icon = { Icon(Icons.Plus, null) },
            text = { Text(stringResource(R.string.messages_new)) },
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.align(Alignment.BottomEnd).windowInsetsPadding(WindowInsets.navigationBars)
                .padding(end = 20.dp, bottom = BarSpace),
        )
    }
}

@Composable
private fun SettingsPage() {
    val context = LocalContext.current
    var settings by remember { mutableStateOf(Settings.load(context)) }
    fun update(new: Settings) {
        settings = new
        new.save(context)
    }
    val color = ThemeColor.picked ?: ThemeColor.resolve(settings.themeColor)
    LazyColumn(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 24.dp, bottom = BarSpace),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { PageTitle(stringResource(R.string.settings_title)) }
        item { Spacer(Modifier.height(10.dp)) }

        item { SectionHeader(stringResource(R.string.settings_appearance)) }
        item {
            Column(
                Modifier.fillMaxWidth().clip(RowShape).background(MaterialTheme.colorScheme.surfaceContainerLow).padding(16.dp),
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
                text = stringResource(if (settings.confirmInCar) R.string.settings_confirm_on else R.string.settings_confirm_off),
                icon = Icons.Shield,
                onClick = { update(settings.copy(confirmInCar = !settings.confirmInCar)) },
            ) {
                Switch(checked = settings.confirmInCar, onCheckedChange = { update(settings.copy(confirmInCar = it)) })
            }
        }
        item { Spacer(Modifier.height(10.dp)) }

        item { SectionHeader(stringResource(R.string.settings_about)) }
        item {
            InfoRow(
                stringResource(R.string.settings_version, BuildConfig.VERSION_NAME),
                text = stringResource(R.string.settings_license),
                icon = Icons.About,
            )
        }
    }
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
