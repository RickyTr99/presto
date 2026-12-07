package app.presto.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import app.presto.messages.QuickIcon

/** The app's line icons (24 dp grid, 1.9 dp strokes, as in DroidNux), tinted by Icon(). */
object Icons {
    private const val CHAT = "M4 5.5A2.5 2.5 0 0 1 6.5 3h11A2.5 2.5 0 0 1 20 5.5v8a2.5 2.5 0 0 1-2.5 2.5H10l-4.2 3.6c-.5.4-1.3.1-1.3-.6V16.9A2.5 2.5 0 0 1 4 14.5z"
    private const val SETTINGS_KNOB_1 = "M14 7a2 2 0 1 0 4 0a2 2 0 1 0-4 0"
    private const val SETTINGS_KNOB_2 = "M8 17a2 2 0 1 0 4 0a2 2 0 1 0-4 0"
    private const val SETTINGS_LINES = "M4 7h10M18 7h2M4 17h4M12 17h8"

    val Messages = stroke(CHAT)
    val MessagesFilled = solid(CHAT)
    val Settings = stroke(SETTINGS_LINES, SETTINGS_KNOB_1, SETTINGS_KNOB_2)
    val SettingsFilled = solid(SETTINGS_KNOB_1, SETTINGS_KNOB_2, lines = SETTINGS_LINES)

    val Plus = stroke("M12 5v14M5 12h14", width = 2.2f)
    val Send = stroke("M21 3L10 14M21 3l-7 18-4-7-7-4z")
    val Shield = stroke("M12 3l8 3v6c0 4.5-3.4 8-8 9-4.6-1-8-4.5-8-9V6z", "M8.5 12l2.5 2.5 4.5-5")
    val Palette = stroke("M12 3a9 9 0 0 0 0 18c1.1 0 1.5-.8 1.5-1.5 0-1.2-1-1.5-1-2.5s.7-1.5 1.7-1.5H17a4 4 0 0 0 4-4c0-4.7-4-8.5-9-8.5z", "M7.5 11.5h.01M10 7.5h.01M15 7.5h.01")
    val About = stroke("M3 12a9 9 0 1 0 18 0a9 9 0 1 0-18 0", "M12 11v5M12 8v.01")

    // The link to Telegram.
    val Phone = stroke("M9 2.5h6a2.5 2.5 0 0 1 2.5 2.5v14a2.5 2.5 0 0 1-2.5 2.5H9A2.5 2.5 0 0 1 6.5 19V5A2.5 2.5 0 0 1 9 2.5z", "M10.5 18.5h3")
    val Lock = stroke("M7 10.5h10a2 2 0 0 1 2 2v6a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2v-6a2 2 0 0 1 2-2z", "M8 10.5V7.5a4 4 0 0 1 8 0v3")
    val Key = stroke("M3.5 12a4 4 0 1 0 8 0a4 4 0 1 0-8 0", "M11.5 12h9M17.5 12v3M20.5 12v2.5")
    val Mail = stroke("M5 5.5h14a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-9a2 2 0 0 1 2-2z", "M3.5 7l8.5 6 8.5-6")
    val Code = stroke("M4 5h16v11H9l-5 4z", "M8.5 10.5h.01M12 10.5h.01M15.5 10.5h.01")
    val Warning = stroke("M12 3.5l9 16H3z", "M12 10v4M12 17v.01")

    // Messages.
    val Drag = stroke("M9 6h.01M15 6h.01M9 12h.01M15 12h.01M9 18h.01M15 18h.01", width = 3.4f)
    val Trash = stroke("M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13")
    val Chevron = stroke("M9 6l6 6-6 6", width = 2f)
    val History = stroke("M3 12a9 9 0 1 0 3-6.7L3 8M3 3v5h5M12 7v5l3 2")
    val Done = stroke("M3 12a9 9 0 1 0 18 0a9 9 0 1 0-18 0", "M8 12.5l2.6 2.5L16 9.5")
    val Clock = stroke("M3 12a9 9 0 1 0 18 0a9 9 0 1 0-18 0", "M12 7v5l3 2")

    private val quick = QuickIcon.entries.associateWith { stroke(it.path) }

    /** A quick message's icon, as the car shows it. */
    fun of(icon: QuickIcon): ImageVector = quick.getValue(icon)

    // Chats.
    private const val CHATS_FRONT = "M2.5 5A2.5 2.5 0 0 1 5 2.5h9A2.5 2.5 0 0 1 16.5 5v6A2.5 2.5 0 0 1 14 13.5H8l-3.4 2.8c-.4.3-1.1.1-1.1-.5v-2.6A2.5 2.5 0 0 1 2.5 11z"
    private const val CHATS_BACK = "M19.5 9.2a2.5 2.5 0 0 1 2 2.4v5.1a2.5 2.5 0 0 1-1 2v2.1c0 .6-.7.9-1.1.5L16.6 19H11a2.5 2.5 0 0 1-2.4-1.9"
    private const val STAR = "M12 3.5l2.6 5.3 5.8.8-4.2 4.1 1 5.8L12 16.8l-5.2 2.7 1-5.8-4.2-4.1 5.8-.8z"
    val Chats = stroke(CHATS_FRONT, CHATS_BACK)
    val ChatsFilled = solid(CHATS_FRONT, lines = CHATS_BACK)
    val Star = stroke(STAR)
    val StarFilled = solid(STAR)
    val Mic = stroke("M9 6a3 3 0 0 1 6 0v5a3 3 0 0 1-6 0z", "M5.5 11a6.5 6.5 0 0 0 13 0M12 17.5V21")
    val People = stroke("M9 11a3.5 3.5 0 1 0 0-7a3.5 3.5 0 1 0 0 7z", "M2.5 20a6.5 6.5 0 0 1 13 0M16 4.3a3.5 3.5 0 0 1 0 6.4M18.5 14.2a6.5 6.5 0 0 1 3 5.8")

    val Search = stroke("M4 11a7 7 0 1 0 14 0a7 7 0 1 0-14 0", "M20 20l-4-4")
    val Back = stroke("M19 12H5M11 6l-6 6 6 6", width = 2f)

    private fun stroke(vararg paths: String, width: Float = 1.9f): ImageVector =
        ImageVector.Builder(paths.first().take(8), 24.dp, 24.dp, 24f, 24f).apply {
            for (path in paths) {
                addPath(
                    PathParser().parsePathString(path).toNodes(),
                    stroke = SolidColor(Color.White),
                    strokeLineWidth = width,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()

    /** [shapes] filled and outlined, [lines] only outlined: the selected tab's icons. */
    private fun solid(vararg shapes: String, lines: String? = null): ImageVector =
        ImageVector.Builder(shapes.first().take(8) + "-filled", 24.dp, 24.dp, 24f, 24f).apply {
            for (path in shapes.toList() + listOfNotNull(lines)) {
                addPath(
                    PathParser().parsePathString(path).toNodes(),
                    fill = if (path == lines) null else SolidColor(Color.White),
                    stroke = SolidColor(Color.White),
                    strokeLineWidth = 1.9f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()
}
