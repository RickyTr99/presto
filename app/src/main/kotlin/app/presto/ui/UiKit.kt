package app.presto.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.res.stringResource
import app.presto.R
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin

// DroidNux's (MoonVibe's) shapes: rows 12 dp, cards 20 dp, dialogs 28 dp.
val RowShape = RoundedCornerShape(12.dp)
val CardShape = RoundedCornerShape(20.dp)

/** Section title: upper case, accent color, 12 sp. */
@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        modifier = modifier.padding(horizontal = 4.dp),
        color = MaterialTheme.colorScheme.primary,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 1.sp,
    )
}

/** A list row: icon, title and text, then whatever [trailing] adds (a switch, a button). */
@Composable
fun InfoRow(
    title: String,
    modifier: Modifier = Modifier,
    text: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val background by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        label = "row",
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(RowShape)
            .background(background)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(26.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            if (text != null) Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
        }
        trailing()
    }
}

/** Page dots of the first-run steps: the current one is a longer bar. */
@Composable
fun StepDots(current: Int, count: Int, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(count) { index ->
            val width by animateDpAsState(if (index == current) 24.dp else 8.dp, label = "dot")
            val color by animateColorAsState(
                if (index == current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                label = "dotColor",
            )
            Box(Modifier.size(width = width, height = 8.dp).clip(RoundedCornerShape(4.dp)).background(color))
        }
    }
}

/** A tab of [BottomBar]: its name, and its icon outlined or (when chosen) filled. */
class BarTab(val label: String, val icon: ImageVector, val selectedIcon: ImageVector)

/** Settles quickly without overshooting: MyShelf's `--ease-spring`, for the bar's blob and the pages. */
val SpringEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

/**
 * The floating bar (MyShelf's, with HairStudio's tonal pill): each tab is its icon over its name, and a pill in the
 * accent color sits behind the current one. On a change the pill slides to the new tab and stretches a little
 * halfway, more the farther it goes; it moves in the draw layer only, so the bar never lays out again.
 */
@Composable
fun BottomBar(tabs: List<BarTab>, current: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    val height = 56.dp
    val gap = 4.dp
    val pillShape = RoundedCornerShape(18.dp)
    // Where the pill is, in tabs, and where its slide started: the stretch peaks halfway between the two.
    val position = remember { Animatable(current.toFloat()) }
    var from by remember { mutableFloatStateOf(current.toFloat()) }
    LaunchedEffect(current) {
        from = position.value
        position.animateTo(current.toFloat(), tween(420, easing = SpringEasing))
    }
    Box(
        modifier.widthIn(max = 380.dp).fillMaxWidth().padding(horizontal = 12.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            // A key's edge: a hairline brighter on top, instead of a shadow.
            .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.04f))), RoundedCornerShape(24.dp))
            .padding(6.dp),
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val item = (maxWidth - gap * (tabs.size - 1)) / tabs.size
            val step = with(LocalDensity.current) { (item + gap).toPx() }
            Box(
                Modifier.size(item, height)
                    .graphicsLayer {
                        val distance = abs(current - from)
                        val progress = if (distance == 0f) 1f else (abs(position.value - from) / distance).coerceIn(0f, 1f)
                        translationX = position.value * step
                        scaleX = 1f + min(0.3f, distance * 0.1f) * sin(PI.toFloat() * progress)
                    }
                    .clip(pillShape)
                    .background(Brush.verticalGradient(listOf(accent.copy(alpha = 0.32f), accent.copy(alpha = 0.2f))))
                    .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.16f), Color.Transparent)), pillShape),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                tabs.forEachIndexed { index, tab -> BarItem(tab, index == current, Modifier.size(item, height)) { onSelect(index) } }
            }
        }
    }
}

/** One tab of [BottomBar]: no ripple (the pill is the feedback), it just sinks a little while pressed. */
@Composable
private fun BarItem(tab: BarTab, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.9f else 1f, tween(if (pressed) 80 else 300, easing = SpringEasing), label = "press")
    val color by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        tween(300),
        label = "tab",
    )
    Column(
        modifier.selectable(selected, interactionSource = press, indication = null, role = Role.Tab, onClick = onClick)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
    ) {
        Icon(if (selected) tab.selectedIcon else tab.icon, null, tint = color, modifier = Modifier.size(24.dp))
        Text(
            tab.label,
            color = color,
            fontSize = 11.sp,
            letterSpacing = 0.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** A field's label: like [SectionHeader], over the field. */
@Composable
fun FieldLabel(text: String, modifier: Modifier = Modifier) = SectionHeader(text, modifier)

/** A text field as in the mockups: filled like a row, outlined in the accent color while typing. */
@Composable
fun PrestoTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Done,
    onAction: () -> Unit = {},
    password: Boolean = false,
    autoFocus: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
    singleLine: Boolean = true,
    minLines: Int = 1,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.None,
) {
    val focus = remember { FocusRequester() }
    if (autoFocus) LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.heightIn(min = 56.dp).focusRequester(focus),
        textStyle = TextStyle(fontSize = 17.sp),
        placeholder = placeholder?.let { { Text(it, fontSize = 17.sp) } },
        leadingIcon = leading,
        singleLine = singleLine,
        minLines = minLines,
        maxLines = if (singleLine) 1 else 6,
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(
            capitalization = capitalization,
            autoCorrectEnabled = capitalization != KeyboardCapitalization.None,
            keyboardType = keyboardType,
            imeAction = if (singleLine) imeAction else ImeAction.Default,
        ),
        keyboardActions = if (singleLine) KeyboardActions(onAny = { onAction() }) else KeyboardActions.Default,
        shape = RowShape,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = Color.Transparent,
        ),
    )
}

/** A full-screen page's top: back, title, then [actions]. */
@Composable
fun TopBar(title: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Back, stringResource(R.string.back), tint = MaterialTheme.colorScheme.onSurface)
        }
        Text(
            title,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 22.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = 4.dp),
        )
        actions()
    }
}
