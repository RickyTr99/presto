package app.presto.messages

import app.presto.telegram.Telegram
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Sends a quick message's text and writes how it went in the [History]. */
object Sender {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** Runs [block] for the process, not for a screen: a send started is never cut halfway. */
    fun launch(block: suspend CoroutineScope.() -> Unit) = scope.launch(block = block)

    suspend fun send(chatId: Long, chatTitle: String, text: String, fromCar: Boolean): Telegram.SendResult {
        val result = Telegram.sendText(chatId, text)
        val outcome = when (result) {
            Telegram.SendResult.Sent -> SentEntry.Outcome.Sent
            Telegram.SendResult.Pending -> SentEntry.Outcome.Pending
            else -> SentEntry.Outcome.Failed
        }
        History.add(
            SentEntry(
                time = System.currentTimeMillis(),
                chatTitle = chatTitle,
                text = text,
                fromCar = fromCar,
                outcome = outcome,
                error = (result as? Telegram.SendResult.Failed)?.message ?: "",
            ),
        )
        return result
    }

    suspend fun send(message: QuickMessage, fromCar: Boolean) = send(message.chatId, message.chatTitle, message.text, fromCar)
}
