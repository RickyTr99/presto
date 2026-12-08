package app.presto.car

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Shader
import androidx.annotation.DrawableRes
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.constraints.ConstraintManager
import androidx.car.app.model.CarColor
import androidx.car.app.model.CarIcon
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.drawable.IconCompat
import androidx.core.graphics.createBitmap
import androidx.lifecycle.Lifecycle
import app.presto.R
import app.presto.messages.Sender
import app.presto.telegram.Telegram
import app.presto.ui.theme.darkColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.min

/** The theme's accent, which tints Presto's icons in the car. */
fun CarContext.accent(): CarColor {
    val argb = darkColors(applicationContext).primary.toArgb()
    return CarColor.createCustom(argb, argb)
}

/** One of Presto's line icons, in the accent color. */
fun CarContext.lineIcon(@DrawableRes id: Int): CarIcon =
    CarIcon.Builder(IconCompat.createWithResource(this, id)).setTint(accent()).build()

/** How many rows (or tiles) this car shows in a list (or grid). */
fun CarContext.limit(type: Int): Int =
    runCatching { getCarService(ConstraintManager::class.java).getContentLimit(type) }.getOrDefault(6)

/**
 * Sends [text] to a chat from the car and says how it went in a toast. The send goes on even if
 * [screen] closes; [onDone] gets the result, only while it is there.
 */
fun sendFromCar(
    screen: Screen,
    chatId: Long,
    title: String,
    text: String,
    location: Boolean = false,
    onDone: (Telegram.SendResult) -> Unit = {},
) {
    val context = screen.carContext
    Sender.launch {
        val result = Sender.send(chatId, title, text, fromCar = true, location = location)
        if (!screen.lifecycle.currentState.isAtLeast(Lifecycle.State.CREATED)) return@launch
        onDone(result)
        val toast = when (result) {
            Telegram.SendResult.Sent -> context.getString(R.string.sent_to, title)
            is Telegram.SendResult.Pending -> context.getString(R.string.sent_pending)
            Telegram.SendResult.NotLinked -> context.getString(R.string.car_not_linked)
            is Telegram.SendResult.Failed -> context.getString(R.string.sent_failed, result.message)
        }
        runCatching { CarToast.makeText(context, toast, CarToast.LENGTH_LONG).show() }
    }
}

/**
 * Chat photos for the car, round, loaded in the background: [icon] gives the person icon until the
 * photo is there, then calls back so the screen draws again.
 */
object CarAvatars {
    private val icons = ConcurrentHashMap<Int, IconCompat>()
    private val loading = ConcurrentHashMap.newKeySet<Int>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    fun icon(context: CarContext, photo: Telegram.Photo?, onLoaded: () -> Unit): CarIcon {
        val icon = photo?.let { icons[it.fileId] }
        if (icon != null) return CarIcon.Builder(icon).build()
        if (photo != null && loading.add(photo.fileId)) {
            scope.launch {
                val path = Telegram.photoPath(photo)
                val bitmap = path?.let { withContext(Dispatchers.IO) { BitmapFactory.decodeFile(it)?.let(::round) } }
                if (bitmap != null) {
                    icons[photo.fileId] = IconCompat.createWithBitmap(bitmap)
                    onLoaded()
                }
                loading.remove(photo.fileId)
            }
        }
        return context.lineIcon(R.drawable.ic_person)
    }

    private fun round(source: Bitmap): Bitmap {
        val size = min(source.width, source.height)
        val out = createBitmap(size, size)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setLocalMatrix(android.graphics.Matrix().apply {
                    setTranslate(-(source.width - size) / 2f, -(source.height - size) / 2f)
                })
            }
        }
        Canvas(out).drawCircle(size / 2f, size / 2f, size / 2f, paint)
        return out
    }
}
