package app.presto

import android.content.Context
import androidx.core.content.edit

/**
 * The app's settings, small and read at start (the theme must be known before the first frame),
 * so plain SharedPreferences. The quick messages have their own file ([app.presto.messages.Messages]).
 */
data class Settings(
    /** "dynamic" or a palette of [app.presto.ui.theme.FixedPalettes]; empty = the default. */
    val themeColor: String = "",
    /** In the car, a second tap sends the message. Off: the first one does. */
    val confirmInCar: Boolean = false,
    /** Notifications of incoming messages, for the car to read and answer. */
    val notifyMessages: Boolean = false,
) {
    fun save(context: Context) = prefs(context).edit {
        putString(KEY_THEME_COLOR, themeColor)
        putBoolean(KEY_CONFIRM_IN_CAR, confirmInCar)
        putBoolean(KEY_NOTIFY_MESSAGES, notifyMessages)
    }

    companion object {
        private const val FILE = "settings"
        private const val KEY_THEME_COLOR = "theme_color"
        private const val KEY_CONFIRM_IN_CAR = "confirm_in_car"
        private const val KEY_NOTIFY_MESSAGES = "notify_messages"

        private fun prefs(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

        fun load(context: Context): Settings = prefs(context).let {
            Settings(
                themeColor = it.getString(KEY_THEME_COLOR, "") ?: "",
                confirmInCar = it.getBoolean(KEY_CONFIRM_IN_CAR, false),
                notifyMessages = it.getBoolean(KEY_NOTIFY_MESSAGES, false),
            )
        }
    }
}
