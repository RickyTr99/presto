package app.presto.chats

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import app.presto.MainActivity
import app.presto.R
import app.presto.Settings
import app.presto.messages.Sender
import app.presto.telegram.Telegram
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Notifications of incoming messages, made for Android Auto (MessagingStyle, reply and mark as read):
 * the car reads them aloud and takes a spoken reply. Off by default, since the Telegram app notifies
 * too; and only while Presto's process runs (no push service), as it does in the car.
 */
object Notifier {
    private const val CHANNEL = "messages"
    private const val KEEP = 5
    const val KEY_REPLY = "reply"
    const val EXTRA_CHAT = "chat"
    const val ACTION_REPLY = "app.presto.REPLY"
    const val ACTION_READ = "app.presto.READ"

    private lateinit var appContext: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    // The last messages notified, by chat: a notification shows them all.
    private val recent = HashMap<Long, MutableList<Telegram.Msg>>()

    /** The chat open on the phone, which needs no notification. */
    @Volatile
    var openOnPhone: Long? = null

    fun start(context: Context) {
        if (::appContext.isInitialized) return
        appContext = context.applicationContext
        val manager = appContext.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, appContext.getString(R.string.notify_channel), NotificationManager.IMPORTANCE_DEFAULT),
        )
        scope.launch {
            Telegram.messageEvents.collect { event ->
                if (event is Telegram.MessageEvent.New) onMessage(event.message)
            }
        }
        // Read somewhere else (the phone, Telegram's app): its notification goes.
        scope.launch {
            Telegram.chats.collect { chats ->
                val read = recent.keys.filter { id -> chats.firstOrNull { it.id == id }?.unread == 0 }
                read.forEach(::clear)
            }
        }
    }

    fun canNotify(context: Context) = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun onMessage(message: Telegram.Msg) {
        if (message.outgoing || message.chatId == openOnPhone) return
        // What comes in after a long time offline is old news, not a notification each.
        if (System.currentTimeMillis() / 1000 - message.date > 120) return
        if (!Settings.load(appContext).notifyMessages || !canNotify(appContext)) return
        val chat = Telegram.chat(message.chatId) ?: return
        if (chat.muted || chat.kind == Telegram.Kind.Channel) return
        val list = recent.getOrPut(chat.id) { ArrayList() }
        list += message
        while (list.size > KEEP) list.removeAt(0)
        post(chat, list)
    }

    /** After a reply from the car: the reply joins the conversation, which is then read. */
    fun replied(chatId: Long, text: String) {
        val chat = Telegram.chat(chatId)
        val list = recent[chatId]
        if (chat == null || list == null) return
        list += Telegram.Msg(0, chatId, true, "", 0, Telegram.Content.Text, text, (System.currentTimeMillis() / 1000).toInt(), false)
        post(chat, list, silent = true)
    }

    fun clear(chatId: Long) {
        recent.remove(chatId)
        NotificationManagerCompat.from(appContext).cancel(chatId.hashCode())
    }

    private fun post(chat: Telegram.ChatInfo, messages: List<Telegram.Msg>, silent: Boolean = false) {
        val res = appContext.resources
        val me = Person.Builder().setName(Telegram.account.value?.name?.ifBlank { null } ?: res.getString(R.string.notify_me)).setKey("me").build()
        val style = NotificationCompat.MessagingStyle(me).setGroupConversation(chat.isGroup)
        if (chat.isGroup) style.setConversationTitle(chat.title)
        messages.forEach { m ->
            val sender = if (m.outgoing) null else Person.Builder()
                .setName(m.sender.ifBlank { chat.title }).setKey(m.senderId.toString()).build()
            style.addMessage(describe(res, m), m.date * 1000L, sender)
        }
        val id = chat.id.hashCode()
        val reply = NotificationCompat.Action.Builder(R.drawable.qi_chat, res.getString(R.string.notify_reply), intent(ACTION_REPLY, chat.id, mutable = true))
            .addRemoteInput(RemoteInput.Builder(KEY_REPLY).setLabel(res.getString(R.string.notify_reply)).build())
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
            .setShowsUserInterface(false)
            .build()
        val read = NotificationCompat.Action.Builder(R.drawable.qi_ok, res.getString(R.string.notify_read), intent(ACTION_READ, chat.id, mutable = false))
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ)
            .setShowsUserInterface(false)
            .build()
        val open = PendingIntent.getActivity(
            appContext,
            0,
            Intent(appContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(appContext, CHANNEL)
            .setSmallIcon(R.drawable.qi_chat)
            .setStyle(style)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setContentIntent(open)
            .addAction(reply)
            .addInvisibleAction(read)
            .setOnlyAlertOnce(silent)
            .setSilent(silent)
            .setAutoCancel(true)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        NotificationManagerCompat.from(appContext).notify(id, notification)
    }

    private fun intent(action: String, chatId: Long, mutable: Boolean): PendingIntent = PendingIntent.getBroadcast(
        appContext,
        (action.hashCode() * 31) + chatId.hashCode(),
        Intent(appContext, NotificationReceiver::class.java).setAction(action).putExtra(EXTRA_CHAT, chatId),
        PendingIntent.FLAG_UPDATE_CURRENT or (if (mutable) PendingIntent.FLAG_MUTABLE else PendingIntent.FLAG_IMMUTABLE),
    )
}

/** The notifications' reply and mark-as-read, from the phone or from the car. */
class NotificationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val chatId = intent.getLongExtra(Notifier.EXTRA_CHAT, 0)
        if (chatId == 0L) return
        val pending = goAsync()
        Sender.launch {
            try {
                when (intent.action) {
                    Notifier.ACTION_REPLY -> {
                        val text = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(Notifier.KEY_REPLY)?.toString()?.trim()
                        if (!text.isNullOrEmpty()) {
                            val title = Telegram.chat(chatId)?.title ?: ""
                            Sender.send(chatId, title, text, fromCar = true)
                            Notifier.replied(chatId, text)
                            Telegram.markRead(chatId)
                        }
                    }
                    Notifier.ACTION_READ -> {
                        Telegram.markRead(chatId)
                        Notifier.clear(chatId)
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }
}
