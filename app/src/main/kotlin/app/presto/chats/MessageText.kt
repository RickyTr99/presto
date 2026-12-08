package app.presto.chats

import android.content.res.Resources
import app.presto.R
import app.presto.Settings
import app.presto.telegram.Telegram

/** A message in words: its text, or what it holds ("Photo") and its caption. */
fun describe(resources: Resources, content: Telegram.Content, text: String): String {
    val kind = when (content) {
        Telegram.Content.Text -> return text
        Telegram.Content.Photo -> R.string.content_photo
        Telegram.Content.Video -> R.string.content_video
        Telegram.Content.Voice -> R.string.content_voice
        Telegram.Content.VideoNote -> R.string.content_video_note
        Telegram.Content.Sticker -> R.string.content_sticker
        Telegram.Content.Gif -> R.string.content_gif
        Telegram.Content.File -> R.string.content_file
        Telegram.Content.Audio -> R.string.content_audio
        Telegram.Content.Location -> R.string.content_location
        Telegram.Content.Contact -> R.string.content_contact
        Telegram.Content.Poll -> R.string.content_poll
        Telegram.Content.Call -> R.string.content_call
        Telegram.Content.Other -> R.string.content_other
    }
    val name = resources.getString(kind)
    return if (text.isBlank()) name else "$name · $text"
}

fun describe(resources: Resources, message: Telegram.Msg) = describe(resources, message.content, message.text)

/** The name to show for [chat]: the chat with oneself is "Saved Messages", as in Telegram. */
fun chatName(resources: Resources, chat: Telegram.ChatInfo, me: Telegram.Account?): String =
    if (chat.kind == Telegram.Kind.Private && me != null && chat.userId == me.id) resources.getString(R.string.chat_saved_messages)
    else chat.title.ifBlank { resources.getString(R.string.chat_deleted) }

/**
 * The chats for the car: [favorites] first, in their order, then the latest others as [settings] say (how many,
 * muted ones or not); never channels. At most [limit] in all, the car's own limit.
 */
fun carChats(
    chats: List<Telegram.ChatInfo>,
    favorites: List<Favorite>,
    settings: Settings,
    limit: Int,
): Pair<List<Telegram.ChatInfo>, List<Telegram.ChatInfo>> {
    val byId = chats.associateBy { it.id }
    val favs = favorites.mapNotNull { byId[it.chatId] }.take(limit)
    val favIds = favs.map { it.id }.toSet()
    val recent = chats
        .filter { it.id !in favIds && it.kind != Telegram.Kind.Channel && !(settings.hideMuted && it.muted) }
        .take(settings.carRecent.coerceAtMost((limit - favs.size).coerceAtLeast(0)))
    return favs to recent
}
