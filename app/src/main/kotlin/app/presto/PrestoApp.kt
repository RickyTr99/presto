package app.presto

import android.app.Application
import app.presto.chats.Favorites
import app.presto.messages.History
import app.presto.messages.Messages
import app.presto.messages.Outbox
import app.presto.messages.Sender
import app.presto.telegram.Telegram

/**
 * Starts Telegram and loads the quick messages and favorites with the process, so the phone's screens and
 * Android Auto share one client and one list.
 */
class PrestoApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Messages.start(this)
        History.start(this)
        Favorites.start(this)
        Telegram.start(this)
        Sender.start(this)
        Outbox.start(this)
    }
}
