package app.presto.ui

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Indication
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.delay
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import kotlinx.coroutines.launch

/**
 * A page opened over the tabs (editor, history, chat picker): it comes in from the right, a short way, fading in,
 * and leaves the same way. Only its content moves: the stage behind it, the same as the tabs', just fades, so no
 * edge of the page shows while it slides. [value] null = closed; the last one stays drawn while it leaves.
 */
@Composable
fun <T : Any> PageOverlay(value: T?, content: @Composable (T) -> Unit) {
    val last = remember { object { var value: T? = null } }
    if (value != null) last.value = value
    AnimatedVisibility(
        visible = value != null,
        enter = fadeIn(tween(220)),
        exit = fadeOut(tween(200)),
    ) {
        Box(Modifier.fillMaxSize()) {
            StageBackground()
            Box(
                Modifier.fillMaxSize().animateEnterExit(
                    enter = slideInHorizontally(tween(380, easing = SpringEasing)) { it / 5 },
                    exit = slideOutHorizontally(tween(260, easing = SpringEasing)) { it / 5 },
                ),
            ) {
                last.value?.let { content(it) }
            }
        }
    }
}

/**
 * Choices side by side with a pill behind the chosen one, which slides (and stretches to its width) to the next
 * one picked, like the bottom bar's. [item] draws choice i: the modifier it gets must go on the choice, so the pill
 * knows where it is, and `cover()` says how much of it the pill covers now (0 to 1), to be read only while drawing
 * or placing, so a choice changes color exactly as the pill passes under it instead of fading on its own.
 */
@Composable
fun PillChoices(
    count: Int,
    selected: Int,
    pill: Color,
    pillShape: Shape,
    modifier: Modifier = Modifier,
    spacing: Dp = 0.dp,
    // The choices share the whole width (each with its weight), instead of keeping to their own.
    fill: Boolean = false,
    item: @Composable RowScope.(index: Int, place: Modifier, cover: () -> Float) -> Unit,
) {
    // Where each choice is, left edge and width, in pixels.
    val spots = remember { mutableStateMapOf<Int, Pair<Float, Float>>() }
    val x = remember { Animatable(0f) }
    val width = remember { Animatable(0f) }
    val target = spots[selected]
    val chosen by rememberUpdatedState(selected)
    LaunchedEffect(target) {
        val (toX, toWidth) = target ?: return@LaunchedEffect
        if (width.value == 0f) {
            x.snapTo(toX)
            width.snapTo(toWidth)
        } else {
            launch { x.animateTo(toX, tween(380, easing = SpringEasing)) }
            width.animateTo(toWidth, tween(380, easing = SpringEasing))
        }
    }
    Box(modifier) {
        Box(
            Modifier.matchParentSize().drawBehind {
                if (width.value > 0f) {
                    translate(left = x.value) {
                        drawOutline(pillShape.createOutline(Size(width.value, size.height), layoutDirection, this), pill)
                    }
                }
            },
        )
        Row(if (fill) Modifier.fillMaxWidth() else Modifier, horizontalArrangement = Arrangement.spacedBy(spacing)) {
            repeat(count) { index ->
                val cover = remember(index) {
                    {
                        val (left, w) = spots[index] ?: (0f to 0f)
                        if (width.value <= 0f || w <= 0f) {
                            if (index == chosen) 1f else 0f
                        } else {
                            val overlap = minOf(left + w, x.value + width.value) - maxOf(left, x.value)
                            (overlap / w).coerceIn(0f, 1f)
                        }
                    }
                }
                item(index, Modifier.onPlaced { spots[index] = it.positionInParent().x to it.size.width.toFloat() }, cover)
            }
        }
    }
}

/** The same for a page that is just open or not. */
@Composable
fun PageOverlay(visible: Boolean, content: @Composable () -> Unit) =
    PageOverlay(if (visible) Unit else null) { content() }

/**
 * Fades what scrolls out of the top: transparent above [start], solid from [start] + [length]; and, with
 * [bottom], out of the bottom edge the same way. It fades the content itself, so the stage light behind shows through.
 */
fun Modifier.fadeTop(start: Dp, length: Dp, bottom: Dp = 0.dp): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        val from = start.toPx()
        drawRect(
            Brush.verticalGradient(listOf(Color.Transparent, Color.Black), startY = from, endY = from + length.toPx()),
            blendMode = BlendMode.DstIn,
        )
        if (bottom > 0.dp) {
            drawRect(
                Brush.verticalGradient(listOf(Color.Black, Color.Transparent), startY = size.height - bottom.toPx(), endY = size.height),
                blendMode = BlendMode.DstIn,
            )
        }
    }

/** The status bar's height, for the tab pages whose lists scroll under it. */
@Composable
fun statusTop(): Dp = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()

/** A tab page's list: it scrolls up under the status bar and fades out there, as it does under the bottom bar. */
@Composable
fun Modifier.tabList(): Modifier =
    fillMaxSize()
        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
        .fadeTop(statusTop(), TopFade)

/** How long the fade at a list's top is: under the status bar, and under a full page's top bar. */
val TopFade = 24.dp
val ListFade = 14.dp

/** How long the fade at the bottom of a full page's list is (the tabs have theirs under the bar). */
val BottomFade = 24.dp

/** A pressable thing's touch: its interactions, its ripple, and how far it sinks while held. */
class Press(val source: MutableInteractionSource, val indication: Indication?, scale: State<Float>) {
    val scale by scale
}

/** Like the bottom bar's tabs: a quick sink while pressed, a soft spring back. Rows sink less than small things. */
@Composable
fun rememberPress(sink: Float = 0.97f): Press {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale = animateFloatAsState(if (pressed) sink else 1f, tween(if (pressed) 80 else 300, easing = SpringEasing), label = "press")
    val indication = LocalIndication.current
    return remember(source, indication) { Press(source, indication, scale) }
}

/** Goes before the clip, so the shape sinks with what is in it. */
fun Modifier.pressScale(press: Press): Modifier = graphicsLayer {
    scaleX = press.scale
    scaleY = press.scale
}

/** Goes after the clip, so the ripple keeps to the shape. */
fun Modifier.pressClick(press: Press, onClick: () -> Unit): Modifier =
    clickable(press.source, press.indication, onClick = onClick)

/** The first page shown when the app opens: its rows rise into place one after another. */
class Entrance {
    val start = SystemClock.uptimeMillis()
    var next = 0
}

/** Set by the tab pages for the page shown first; null elsewhere, where nothing rises. */
val LocalEntrance = staticCompositionLocalOf<Entrance?> { null }

/**
 * Rises 20 dp and fades in, a little after the row before it. Only what is built in the page's first moments:
 * a row scrolled into view later is just there.
 */
@Composable
fun Modifier.entrance(): Modifier {
    val entrance = LocalEntrance.current
    val order = remember { if (entrance != null && SystemClock.uptimeMillis() - entrance.start < 600) entrance.next++ else -1 }
    val shown = remember { Animatable(if (order >= 0) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (order < 0) return@LaunchedEffect
        delay((order * 40L).coerceAtMost(360L))
        shown.animateTo(1f, tween(480, easing = SpringEasing))
    }
    if (order < 0) return this
    return graphicsLayer {
        alpha = shown.value
        translationY = (1f - shown.value) * 20.dp.toPx()
    }
}
