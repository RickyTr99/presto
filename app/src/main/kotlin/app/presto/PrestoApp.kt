package app.presto

import android.app.Application
import app.presto.telegram.Telegram

/** Starts Telegram with the process, so the phone's screens and Android Auto share one client. */
class PrestoApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Telegram.start(this)
    }
}
