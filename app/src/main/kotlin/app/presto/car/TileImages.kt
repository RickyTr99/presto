package app.presto.car

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.annotation.DrawableRes
import androidx.car.app.model.CarIcon
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.IconCompat
import app.presto.R
import app.presto.messages.QuickMessage
import app.presto.telegram.Telegram
import app.presto.ui.theme.darkColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.min

/**
 * The images of the quick messages' tiles in the car: the recipient's photo (or a colored circle with
 * the initial), round, and the message's icon in a badge at the bottom right. "To whom?" messages
 * show their icon alone. While sending, a ring around a smaller photo that fills as the send goes on ([progress],
 * 0 to 1); once sent, a check in the badge.
 * Android Auto takes a bitmap as it is, so Presto draws all of it.
 */
object TileImages {
    enum class State { Ready, Sending, Sent }

    private const val SIZE = 192
    private const val CENTER = 88f
    private const val FACE = 84f
    private const val FACE_SENDING = 70f
    private const val BADGE_X = 150f
    private const val BADGE_R = 38f
    private const val GAP = 7f

    private val images = ConcurrentHashMap<String, IconCompat>()
    private val photos = ConcurrentHashMap<Int, Bitmap>()
    private val loading = ConcurrentHashMap.newKeySet<Int>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    // Muted colors for chats without a photo, picked by chat id.
    private val faceColors = intArrayOf(
        0xFFC98A6B.toInt(), 0xFF6B9A7A.toInt(), 0xFF9A7BB8.toInt(), 0xFF6F8FBF.toInt(),
        0xFFB8A35C.toInt(), 0xFFB87479.toInt(), 0xFF5F9EA6.toInt(),
    )

    fun icon(context: Context, message: QuickMessage, state: State, onLoaded: () -> Unit, progress: Float = 0f): CarIcon {
        val chat = if (message.picksInCar) null else Telegram.chat(message.chatId)
        val photo = chat?.photo?.let { photos[it.fileId] }
        if (chat?.photo != null && photo == null) load(chat.photo, onLoaded)
        val colors = darkColors(context.applicationContext)
        val accent = colors.primary.toArgb()
        val onAccent = colors.onPrimary.toArgb()
        val key = "${message.chatId}:${chat?.photo?.fileId?.takeIf { photo != null }}:${message.icon}:${message.chatTitle}:$state:$accent"
        // The sending ring changes at every step: drawn each time, not kept.
        val image = if (state == State.Sending) {
            IconCompat.createWithBitmap(draw(context, message, photo, state, accent, onAccent, progress))
        } else {
            images.getOrPut(key) { IconCompat.createWithBitmap(draw(context, message, photo, state, accent, onAccent, 0f)) }
        }
        return CarIcon.Builder(image).build()
    }

    private fun load(photo: Telegram.Photo, onLoaded: () -> Unit) {
        if (!loading.add(photo.fileId)) return
        scope.launch {
            val path = Telegram.photoPath(photo)
            val bitmap = path?.let { withContext(Dispatchers.IO) { BitmapFactory.decodeFile(it) } }
            if (bitmap != null) {
                photos[photo.fileId] = bitmap
                onLoaded()
            }
            loading.remove(photo.fileId)
        }
    }

    private fun draw(context: Context, message: QuickMessage, photo: Bitmap?, state: State, accent: Int, onAccent: Int, progress: Float): Bitmap {
        val out = createBitmap(SIZE, SIZE)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val r = if (state == State.Sending) FACE_SENDING else FACE

        // The face: photo, initial or (to whom?) the icon.
        when {
            message.picksInCar -> {
                paint.color = 0xFF2B2D33.toInt()
                canvas.drawCircle(CENTER, CENTER, r, paint)
                drawIcon(context, canvas, message.icon.drawable, CENTER, r * 1.05f, 0xFFD7D9DF.toInt())
            }
            photo != null -> {
                val side = min(photo.width, photo.height).toFloat()
                val scale = 2 * r / side
                paint.shader = BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                    setLocalMatrix(Matrix().apply {
                        postTranslate(-(photo.width - side) / 2f, -(photo.height - side) / 2f)
                        postScale(scale, scale)
                        postTranslate(CENTER - r, CENTER - r)
                    })
                }
                canvas.drawCircle(CENTER, CENTER, r, paint)
                paint.shader = null
            }
            else -> {
                paint.color = faceColors[abs((message.chatId % faceColors.size).toInt())]
                canvas.drawCircle(CENTER, CENTER, r, paint)
                val initial = message.chatTitle.trim().codePoints().findFirst().orElse('?'.code)
                paint.color = 0xFFFFFFFF.toInt()
                paint.textSize = r * 0.9f
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                paint.textAlign = Paint.Align.CENTER
                val text = String(Character.toChars(initial)).uppercase()
                canvas.drawText(text, CENTER, CENTER - (paint.descent() + paint.ascent()) / 2, paint)
            }
        }

        if (state == State.Sending) {
            val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 7f
                strokeCap = Paint.Cap.ROUND
                color = 0xE6FFFFFF.toInt()
            }
            val rr = FACE - 1f
            val box = RectF(CENTER - rr, CENTER - rr, CENTER + rr, CENTER + rr)
            // The track, faint all round, and over it what is done so far in the theme color.
            canvas.drawArc(box, 0f, 360f, false, Paint(ring).apply { color = 0x33FFFFFF })
            ring.color = accent
            canvas.drawArc(box, -90f, 360f * progress.coerceIn(0.02f, 1f), false, ring)
        }

        // The badge: the message's icon, or the check once sent. "To whom?" has its icon in the face already.
        if (!message.picksInCar || state == State.Sent) {
            val clear = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
            canvas.drawCircle(BADGE_X, BADGE_X, BADGE_R + GAP, clear)
            paint.color = accent
            canvas.drawCircle(BADGE_X, BADGE_X, BADGE_R, paint)
            val icon = if (state == State.Sent) R.drawable.qi_ok else message.icon.drawable
            drawIcon(context, canvas, icon, BADGE_X, BADGE_R * 1.15f, onAccent)
        }
        return out
    }

    /** One of the 24-unit line icons, [size] wide, centered on ([c], [c]). */
    private fun drawIcon(context: Context, canvas: Canvas, @DrawableRes id: Int, c: Float, size: Float, color: Int) {
        val drawable = ContextCompat.getDrawable(context, id)?.mutate() ?: return
        drawable.setTint(color)
        val half = size / 2
        drawable.setBounds((c - half).toInt(), (c - half).toInt(), (c + half).toInt(), (c + half).toInt())
        drawable.draw(canvas)
    }
}
