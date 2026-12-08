package app.presto.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlin.random.Random

/**
 * The room behind the tabs, from MyShelf's Stage: two beams from the top edge as from a projector, a warm one in the
 * accent color on the left and a cold blue one on the right, a dark gap between them, both fading into the dark
 * halfway down; a low glow in the bottom corner; a faint grain over it all against the banding of large gradients.
 * Still, as MyShelf keeps it on touch screens.
 */
@Composable
fun StageBackground(modifier: Modifier = Modifier) {
    val accent = MaterialTheme.colorScheme.primary
    val background = MaterialTheme.colorScheme.background
    val grain = remember { ShaderBrush(ImageShader(noise(), TileMode.Repeated, TileMode.Repeated)) }
    Canvas(modifier.fillMaxSize()) {
        drawRect(background)
        val w = size.width
        // Warm: a slanted ellipse leaning in from the top left.
        beam(Offset(w * 0.1f, -w * 0.05f), w * 0.42f, w * 1.05f, -24f, accent.copy(alpha = 0.30f))
        // Cold: wider and deeper, from the top right.
        beam(Offset(w * 0.98f, -w * 0.12f), w * 0.6f, w * 1.2f, 18f, Color(0xFF0A46AA).copy(alpha = 0.42f))
        // The beams end in the dark: nothing of them past the middle of the screen.
        drawRect(Brush.verticalGradient(0f to Color.Transparent, 1f to background, startY = size.height * 0.3f, endY = size.height * 0.56f), topLeft = Offset(0f, size.height * 0.3f))
        // Low glow in the bottom left corner.
        beam(Offset(-w * 0.05f, size.height + w * 0.1f), w * 0.75f, w * 0.75f, 0f, Color(0xFF4B3C9E).copy(alpha = 0.2f))
        drawRect(grain, alpha = 0.05f, blendMode = BlendMode.Overlay)
    }
}

/** A soft ellipse of [color], [rx]×[ry] around [center], turned by [degrees]. */
private fun DrawScope.beam(center: Offset, rx: Float, ry: Float, degrees: Float, color: Color) {
    withTransform({
        rotate(degrees, center)
        scale(1f, ry / rx, center)
    }) {
        drawCircle(
            Brush.radialGradient(
                0f to color,
                0.45f to color.copy(alpha = color.alpha * 0.45f),
                1f to Color.Transparent,
                center = center,
                radius = rx,
            ),
            radius = rx,
            center = center,
        )
    }
}

/** A tile of white noise, tiled as the grain. */
private fun noise(): ImageBitmap {
    val side = 128
    val random = Random(7)
    val pixels = IntArray(side * side) {
        val v = random.nextInt(256)
        (0xFF shl 24) or (v shl 16) or (v shl 8) or v
    }
    return android.graphics.Bitmap.createBitmap(pixels, side, side, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
}
