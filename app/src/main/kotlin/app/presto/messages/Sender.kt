package app.presto.messages

import android.content.Context
import app.presto.R
import app.presto.telegram.Telegram
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Sends a quick message (its text, or where the phone is) and writes how it went in the [History]. */
object Sender {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var appContext: Context

    fun start(context: Context) {
        appContext = context.applicationContext
    }

    /** Runs [block] for the process, not for a screen: a send started is never cut halfway. */
    fun launch(block: suspend CoroutineScope.() -> Unit) = scope.launch(block = block)

    /** Sends [text] to [chatId]; with [location], where the phone is first, then [text] if there is one. */
    suspend fun send(chatId: Long, chatTitle: String, text: String, fromCar: Boolean, location: Boolean = false): Telegram.SendResult {
        val result = if (location) sendPlace(chatId, text) else Telegram.sendText(chatId, text)
        val pending = result as? Telegram.SendResult.Pending
        History.add(
            SentEntry(
                time = System.currentTimeMillis(),
                chatTitle = chatTitle,
                text = if (location) listOf(appContext.getString(R.string.content_location), text).filter { it.isNotBlank() }.joinToString(" · ") else text,
                fromCar = fromCar,
                outcome = when (result) {
                    Telegram.SendResult.Sent -> SentEntry.Outcome.Sent
                    is Telegram.SendResult.Pending -> SentEntry.Outcome.Pending
                    else -> SentEntry.Outcome.Failed
                },
                error = when (result) {
                    is Telegram.SendResult.Failed -> result.message
                    Telegram.SendResult.NotLinked -> appContext.getString(R.string.car_not_linked)
                    else -> ""
                },
                chatId = pending?.chatId ?: 0,
                messageId = pending?.messageId ?: 0,
            ),
        )
        if (pending != null) Outbox.schedule(appContext)
        return result
    }

    suspend fun send(message: QuickMessage, fromCar: Boolean) =
        send(message.chatId, message.chatTitle, message.text, fromCar, message.location)

    private suspend fun sendPlace(chatId: Long, text: String): Telegram.SendResult {
        val here = Position.current(appContext)
            ?: return Telegram.SendResult.Failed(
                appContext.getString(if (Position.permitted(appContext)) R.string.position_none else R.string.position_denied),
            )
        val result = Telegram.sendLocation(chatId, here.latitude, here.longitude, here.accuracy.toDouble())
        // The text follows the place only once the place is on its way.
        if (text.isBlank() || result is Telegram.SendResult.Failed || result == Telegram.SendResult.NotLinked) return result
        return Telegram.sendText(chatId, text)
    }
}
