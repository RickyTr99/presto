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
    /** How many recent chats the car shows under the favorites; 0 = none. */
    val carRecent: Int = 5,
    /** How many of a chat's last messages the car reads. */
    val carMessages: Int = 5,
    /** Muted chats left out of the car's recent ones. */
    val hideMuted: Boolean = false,
) {
    fun save(context: Context) = prefs(context).edit {
        putString(KEY_THEME_COLOR, themeColor)
        putBoolean(KEY_CONFIRM_IN_CAR, confirmInCar)
        putInt(KEY_CAR_RECENT, carRecent)
        putInt(KEY_CAR_MESSAGES, carMessages)
        putBoolean(KEY_HIDE_MUTED, hideMuted)
    }

    companion object {
        private const val FILE = "settings"
        private const val KEY_THEME_COLOR = "theme_color"
        private const val KEY_CONFIRM_IN_CAR = "confirm_in_car"
        private const val KEY_CAR_RECENT = "car_recent"
        private const val KEY_CAR_MESSAGES = "car_messages"
        private const val KEY_HIDE_MUTED = "hide_muted"

        val RECENT_CHOICES = listOf(0, 5, 10, 20)
        val MESSAGES_CHOICES = listOf(3, 5, 10)

        private fun prefs(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

        fun load(context: Context): Settings = prefs(context).let {
            Settings(
                themeColor = it.getString(KEY_THEME_COLOR, "") ?: "",
                confirmInCar = it.getBoolean(KEY_CONFIRM_IN_CAR, false),
                carRecent = it.getInt(KEY_CAR_RECENT, 5),
                carMessages = it.getInt(KEY_CAR_MESSAGES, 5),
                hideMuted = it.getBoolean(KEY_HIDE_MUTED, false),
            )
        }
    }
}
