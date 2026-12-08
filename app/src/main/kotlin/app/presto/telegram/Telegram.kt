package app.presto.telegram

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.util.Log
import app.presto.BuildConfig
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.TdlResult
import dev.g000sha256.tdl.dto.AuthenticationCodeType
import dev.g000sha256.tdl.dto.AuthenticationCodeTypeCall
import dev.g000sha256.tdl.dto.AuthenticationCodeTypeFlashCall
import dev.g000sha256.tdl.dto.AuthenticationCodeTypeMissedCall
import dev.g000sha256.tdl.dto.AuthenticationCodeTypeSms
import dev.g000sha256.tdl.dto.AuthenticationCodeTypeSmsPhrase
import dev.g000sha256.tdl.dto.AuthenticationCodeTypeSmsWord
import dev.g000sha256.tdl.dto.AuthenticationCodeTypeTelegramMessage
import dev.g000sha256.tdl.dto.AuthorizationState
import dev.g000sha256.tdl.dto.AuthorizationStateClosed
import dev.g000sha256.tdl.dto.AuthorizationStateLoggingOut
import dev.g000sha256.tdl.dto.AuthorizationStateReady
import dev.g000sha256.tdl.dto.AuthorizationStateWaitCode
import dev.g000sha256.tdl.dto.AuthorizationStateWaitEmailAddress
import dev.g000sha256.tdl.dto.AuthorizationStateWaitEmailCode
import dev.g000sha256.tdl.dto.AuthorizationStateWaitOtherDeviceConfirmation
import dev.g000sha256.tdl.dto.AuthorizationStateWaitPassword
import dev.g000sha256.tdl.dto.AuthorizationStateWaitPhoneNumber
import dev.g000sha256.tdl.dto.AuthorizationStateWaitPremiumPurchase
import dev.g000sha256.tdl.dto.AuthorizationStateWaitRegistration
import dev.g000sha256.tdl.dto.AuthorizationStateWaitTdlibParameters
import dev.g000sha256.tdl.dto.Chat
import dev.g000sha256.tdl.dto.ChatListMain
import dev.g000sha256.tdl.dto.ChatPosition
import dev.g000sha256.tdl.dto.ChatTypeBasicGroup
import dev.g000sha256.tdl.dto.ChatTypePrivate
import dev.g000sha256.tdl.dto.ChatTypeSecret
import dev.g000sha256.tdl.dto.ChatTypeSupergroup
import dev.g000sha256.tdl.dto.EmailAddressAuthenticationCode
import dev.g000sha256.tdl.dto.FormattedText
import dev.g000sha256.tdl.dto.InputMessageContent
import dev.g000sha256.tdl.dto.InputMessageLocation
import dev.g000sha256.tdl.dto.InputMessageText
import dev.g000sha256.tdl.dto.Location
import dev.g000sha256.tdl.dto.ConnectionStateReady
import dev.g000sha256.tdl.dto.Message
import dev.g000sha256.tdl.dto.NetworkType
import dev.g000sha256.tdl.dto.NetworkTypeMobile
import dev.g000sha256.tdl.dto.NetworkTypeMobileRoaming
import dev.g000sha256.tdl.dto.NetworkTypeNone
import dev.g000sha256.tdl.dto.NetworkTypeOther
import dev.g000sha256.tdl.dto.NetworkTypeWiFi
import dev.g000sha256.tdl.dto.UpdateConnectionState
import dev.g000sha256.tdl.dto.MessageAnimation
import dev.g000sha256.tdl.dto.MessageAudio
import dev.g000sha256.tdl.dto.MessageCall
import dev.g000sha256.tdl.dto.MessageContact
import dev.g000sha256.tdl.dto.MessageContent
import dev.g000sha256.tdl.dto.MessageDocument
import dev.g000sha256.tdl.dto.MessageLocation
import dev.g000sha256.tdl.dto.MessagePhoto
import dev.g000sha256.tdl.dto.MessagePoll
import dev.g000sha256.tdl.dto.MessageSender
import dev.g000sha256.tdl.dto.MessageSenderChat
import dev.g000sha256.tdl.dto.MessageSenderUser
import dev.g000sha256.tdl.dto.MessageSourceChatHistory
import dev.g000sha256.tdl.dto.MessageSticker
import dev.g000sha256.tdl.dto.MessageText
import dev.g000sha256.tdl.dto.MessageVideo
import dev.g000sha256.tdl.dto.MessageVideoNote
import dev.g000sha256.tdl.dto.MessageVoiceNote
import dev.g000sha256.tdl.dto.UpdateChatNotificationSettings
import dev.g000sha256.tdl.dto.UpdateChatReadInbox
import dev.g000sha256.tdl.dto.File as TdFile
import dev.g000sha256.tdl.dto.Update
import dev.g000sha256.tdl.dto.UpdateAuthorizationState
import dev.g000sha256.tdl.dto.UpdateChatDraftMessage
import dev.g000sha256.tdl.dto.UpdateChatLastMessage
import dev.g000sha256.tdl.dto.UpdateChatPhoto
import dev.g000sha256.tdl.dto.UpdateChatPosition
import dev.g000sha256.tdl.dto.UpdateChatTitle
import dev.g000sha256.tdl.dto.UpdateMessageSendFailed
import dev.g000sha256.tdl.dto.UpdateMessageSendSucceeded
import dev.g000sha256.tdl.dto.UpdateNewChat
import dev.g000sha256.tdl.dto.UpdateUser
import dev.g000sha256.tdl.dto.User
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * The one TDLib client of the app, shared by the phone's screens and Android Auto. It starts with the
 * process ([start], from [app.presto.PrestoApp]) and turns TDLib's updates into state flows: where the
 * login is, who is linked, the chats of the main list.
 */
object Telegram {

    /** Where the link to Telegram is. */
    sealed interface State {
        /** TDLib is opening its database (or closing, to start again). */
        data object Starting : State
        /** This build has no api_id/api_hash: the user must type some. */
        data object NeedKeys : State
        data object WaitPhone : State
        data class WaitCode(val phone: String, val via: CodeVia, val canResend: Boolean) : State
        data object WaitEmail : State
        data class WaitEmailCode(val pattern: String) : State
        data class WaitPassword(val hint: String) : State
        /** A step Presto can't do: the user can only try another number. */
        data class Unsupported(val why: Why) : State
        data object Ready : State
        data object LoggingOut : State
        /** TDLib refused to start; [message] is its own. */
        data class Failed(val message: String) : State
    }

    enum class CodeVia { App, Sms, Call, Other }

    enum class Why { NoAccount, Premium, Other }

    /** A chat or profile photo: TDLib's file id, and its path once it is on the phone. */
    data class Photo(val fileId: Int, val path: String?)

    data class Account(val id: Long, val name: String, val phone: String, val photo: Photo?)

    enum class Kind { Private, Group, Channel, Secret }

    data class ChatInfo(
        val id: Long,
        val title: String,
        val kind: Kind,
        /** The other user of a private or secret chat, else 0. */
        val userId: Long,
        val photo: Photo?,
        /** Its place in the main chat list (higher first); 0 when it isn't there. */
        val order: Long,
        val last: Msg? = null,
        val unread: Int = 0,
        /** The last incoming message read: the ones after it are unread. */
        val lastReadInbox: Long = 0,
        /** Notifications off for this chat. */
        val muted: Boolean = false,
    ) {
        val isGroup get() = kind == Kind.Group || kind == Kind.Channel
    }

    /** What a message holds, for its text: only [Text] is all words, the others may add a caption. */
    enum class Content { Text, Photo, Video, Voice, VideoNote, Sticker, Gif, File, Audio, Location, Contact, Poll, Call, Other }

    /** A message as Presto shows it: words only, media by their [content] kind. */
    data class Msg(
        val id: Long,
        val chatId: Long,
        val outgoing: Boolean,
        /** Who wrote it, for groups; empty when unknown. */
        val sender: String,
        val senderId: Long,
        val content: Content,
        /** The text, the caption or the sticker's emoji; may be empty. */
        val text: String,
        /** Unix time, in seconds. */
        val date: Int,
        /** Still on its way to Telegram's servers. */
        val sending: Boolean,
    )

    private const val TAG = "Telegram"

    private lateinit var appContext: Context

    // One thread for the state: updates and their bookkeeping never race.
    private val thread = Dispatchers.Default.limitedParallelism(1)
    private val scope = CoroutineScope(SupervisorJob() + thread)

    private var client: TdlClient? = null
    private var updatesJob: Job? = null
    private var databaseRetried = false

    private val _state = MutableStateFlow<State>(State.Starting)
    val state: StateFlow<State> = _state.asStateFlow()

    private val _account = MutableStateFlow<Account?>(null)
    val account: StateFlow<Account?> = _account.asStateFlow()

    private val chatMap = HashMap<Long, ChatInfo>()
    private var chatsEmit: Job? = null
    private val _chats = MutableStateFlow<List<ChatInfo>>(emptyList())

    /** The chats of the main list, in Telegram's order. */
    val chats: StateFlow<List<ChatInfo>> = _chats.asStateFlow()

    private val photoPaths = ConcurrentHashMap<Int, String>()

    // Users' names, for who wrote what in groups.
    private val userNames = ConcurrentHashMap<Long, String>()


    private val databaseDirectory get() = File(appContext.filesDir, "tdlib")

    fun start(context: Context) {
        if (::appContext.isInitialized) return
        appContext = context.applicationContext
        scope.launch { newClient() }
        watchNetwork()
    }

    // The network. TDLib can't see it change: leaving the home Wi-Fi for mobile data, it went on waiting
    // on the old connection until the app was opened again. Android tells, and Presto passes it on.

    private var networkType: NetworkType = NetworkTypeOther()

    /** Telegram's servers are reachable. */
    @Volatile private var connected = false

    private fun watchNetwork() {
        val manager = appContext.getSystemService(ConnectivityManager::class.java) ?: return
        runCatching {
            manager.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) =
                    setNetwork(capabilities.toNetworkType())

                override fun onLost(network: Network) = setNetwork(NetworkTypeNone())
            })
        }.onFailure { Log.w(TAG, "No network callback", it) }
    }

    private fun NetworkCapabilities.toNetworkType(): NetworkType = when {
        hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkTypeWiFi()
        hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ->
            if (hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_ROAMING)) NetworkTypeMobile() else NetworkTypeMobileRoaming()
        else -> NetworkTypeOther()
    }

    private fun setNetwork(type: NetworkType) {
        scope.launch {
            // Capabilities change often (signal, bandwidth): tell TDLib only when the kind does.
            if (type::class == networkType::class) return@launch
            networkType = type
            client?.setNetworkType(type)
        }
    }

    /** Tells TDLib the network again, which makes it reconnect now instead of at its next retry. */
    private suspend fun kickNetwork() {
        val type = withContext(thread) { networkType }
        client?.setNetworkType(type)
    }

    private fun newClient() {
        updatesJob?.cancel()
        chatMap.clear()
        _chats.value = emptyList()
        _account.value = null
        photoPaths.clear()
        userNames.clear()
        val created = TdlClient.create()
        client = created
        // Updates have no replay: listen before the first request, which starts TDLib.
        updatesJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            created.allUpdates.collect { if (created === client) onUpdate(created, it) }
        }
        // Errors only in the log: more would print phone numbers and messages.
        scope.launch { created.setLogVerbosityLevel(newVerbosityLevel = 1) }
    }

    // Never wait for a request in here: TDLib's answers come from the same stream as the updates.
    private fun onUpdate(client: TdlClient, update: Update) {
        when (update) {
            is UpdateAuthorizationState -> onAuthorization(client, update.authorizationState)
            is UpdateNewChat -> putChat(update.chat)
            is UpdateChatTitle -> editChat(update.chatId) { it.copy(title = update.title) }
            is UpdateChatPhoto -> editChat(update.chatId) { it.copy(photo = update.photo?.small?.toPhoto()) }
            is UpdateChatPosition -> if (update.position.list is ChatListMain) {
                editChat(update.chatId) { it.copy(order = update.position.order) }
            }
            is UpdateChatLastMessage -> editChat(update.chatId) {
                it.copy(order = mainOrder(update.positions), last = update.lastMessage?.toMsg())
            }
            is UpdateChatReadInbox -> editChat(update.chatId) {
                it.copy(unread = update.unreadCount, lastReadInbox = update.lastReadInboxMessageId)
            }
            is UpdateChatNotificationSettings -> editChat(update.chatId) { it.copy(muted = update.notificationSettings.isMuted()) }
            is UpdateChatDraftMessage -> editChat(update.chatId) { it.copy(order = mainOrder(update.positions)) }
            is UpdateMessageSendSucceeded -> sendFinished(update.oldMessageId, SendResult.Sent)
            is UpdateMessageSendFailed -> sendFinished(update.oldMessageId, SendResult.Failed(update.error.message))
            is UpdateConnectionState -> connected = update.state is ConnectionStateReady
            is UpdateUser -> {
                userNames[update.user.id] = update.user.fullName()
                if (update.user.id == _account.value?.id) _account.value = update.user.toAccount()
            }
            else -> {}
        }
    }

    private fun onAuthorization(client: TdlClient, state: AuthorizationState) {
        when (state) {
            is AuthorizationStateWaitTdlibParameters -> scope.launch { sendParameters(client) }
            is AuthorizationStateWaitPhoneNumber -> _state.value = State.WaitPhone
            is AuthorizationStateWaitCode -> _state.value = State.WaitCode(
                phone = state.codeInfo.phoneNumber,
                via = state.codeInfo.type.via(),
                canResend = state.codeInfo.nextType != null,
            )
            is AuthorizationStateWaitEmailAddress -> _state.value = State.WaitEmail
            is AuthorizationStateWaitEmailCode -> _state.value = State.WaitEmailCode(state.codeInfo.emailAddressPattern)
            is AuthorizationStateWaitPassword -> _state.value = State.WaitPassword(state.passwordHint)
            is AuthorizationStateWaitRegistration -> _state.value = State.Unsupported(Why.NoAccount)
            is AuthorizationStateWaitPremiumPurchase -> _state.value = State.Unsupported(Why.Premium)
            is AuthorizationStateWaitOtherDeviceConfirmation -> _state.value = State.Unsupported(Why.Other)
            is AuthorizationStateReady -> {
                databaseRetried = false
                _state.value = State.Ready
                scope.launch { loadAccount(client) }
                scope.launch { loadChats(client) }
                val type = networkType
                scope.launch { client.setNetworkType(type) }
            }
            is AuthorizationStateLoggingOut -> _state.value = State.LoggingOut
            // After a log out or a restart: a closed client is done, a new one starts again.
            is AuthorizationStateClosed -> if (client === this.client) {
                _state.value = State.Starting
                newClient()
            }
            else -> {}
        }
    }

    private suspend fun sendParameters(client: TdlClient) {
        val keys = ApiKeys.current(appContext)
        if (keys == null) {
            _state.value = State.NeedKeys
            return
        }
        _state.value = State.Starting
        val directory = databaseDirectory
        val result = client.setTdlibParameters(
            useTestDc = false,
            databaseDirectory = directory.path,
            filesDirectory = "",
            databaseEncryptionKey = DatabaseKey.get(appContext, directory),
            useFileDatabase = true,
            useChatInfoDatabase = true,
            useMessageDatabase = true,
            useSecretChats = false,
            apiId = keys.id,
            apiHash = keys.hash,
            systemLanguageCode = Locale.getDefault().language.ifEmpty { "en" },
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
            systemVersion = "Android ${Build.VERSION.RELEASE}",
            applicationVersion = BuildConfig.VERSION_NAME,
        )
        if (result is TdlResult.Failure) {
            Log.e(TAG, "setTdlibParameters: ${result.code} ${result.message}")
            if (!databaseRetried && directory.exists()) {
                // A database this key can't open: once, it goes and TDLib starts clean.
                databaseRetried = true
                directory.deleteRecursively()
                restart()
            } else {
                _state.value = State.Failed(result.message)
            }
        }
    }

    private suspend fun loadAccount(client: TdlClient) {
        val me = client.getMe()
        if (me is TdlResult.Success && client === this.client) _account.value = me.result.toAccount()
    }

    /** Asks TDLib for the whole main list; the chats themselves come as updates. */
    private suspend fun loadChats(client: TdlClient) {
        repeat(50) {
            // 404 once the list is complete.
            if (client.loadChats(chatList = ChatListMain(), limit = 200) is TdlResult.Failure) return
        }
    }

    // The chat list.

    private fun putChat(chat: Chat) {
        val type = chat.type
        chatMap[chat.id] = ChatInfo(
            id = chat.id,
            title = chat.title,
            kind = when (type) {
                is ChatTypePrivate -> Kind.Private
                is ChatTypeSecret -> Kind.Secret
                is ChatTypeBasicGroup -> Kind.Group
                is ChatTypeSupergroup -> if (type.isChannel) Kind.Channel else Kind.Group
                else -> Kind.Group
            },
            userId = when (type) {
                is ChatTypePrivate -> type.userId
                is ChatTypeSecret -> type.userId
                else -> 0
            },
            photo = chat.photo?.small?.toPhoto(),
            order = mainOrder(chat.positions),
            last = chat.lastMessage?.toMsg(),
            unread = chat.unreadCount,
            lastReadInbox = chat.lastReadInboxMessageId,
            muted = chat.notificationSettings.isMuted(),
        )
        chatsChanged()
    }

    private inline fun editChat(id: Long, edit: (ChatInfo) -> ChatInfo) {
        val chat = chatMap[id] ?: return
        chatMap[id] = edit(chat)
        chatsChanged()
    }

    private fun mainOrder(positions: Array<ChatPosition>): Long = positions.firstOrNull { it.list is ChatListMain }?.order ?: 0

    // Hundreds of updates come at once while the list loads: one new list for each burst.
    private fun chatsChanged() {
        if (chatsEmit?.isActive == true) return
        chatsEmit = scope.launch {
            delay(150)
            _chats.value = chatMap.values.filter { it.order != 0L }.sortedByDescending { it.order }
        }
    }

    // Sending.

    sealed interface SendResult {
        data object Sent : SendResult
        /** Telegram has it, but not sent yet (no network): it goes when it can (see [app.presto.messages.Outbox]). */
        data class Pending(val chatId: Long, val messageId: Long) : SendResult
        data object NotLinked : SendResult
        data class Failed(val message: String) : SendResult
    }

    // Messages being sent, by their temporary id; and the results that came before anyone waited.
    private val sendWaiters = HashMap<Long, CompletableDeferred<SendResult>>()
    private val sendResults = LinkedHashMap<Long, SendResult>()

    private val _sendOutcomes = MutableSharedFlow<Pair<Long, SendResult>>(extraBufferCapacity = 64)

    /**
     * How each message sent ended, by its temporary id: also the ones nobody waits for any more, those still
     * pending when a send stopped waiting, and those TDLib sends again after a restart.
     */
    val sendOutcomes: SharedFlow<Pair<Long, SendResult>> = _sendOutcomes.asSharedFlow()

    private fun sendFinished(messageId: Long, result: SendResult) {
        _sendOutcomes.tryEmit(messageId to result)
        val waiter = sendWaiters.remove(messageId)
        if (waiter != null) {
            waiter.complete(result)
        } else {
            sendResults[messageId] = result
            // TDLib also reports messages left pending by an earlier run: nobody waits for those.
            while (sendResults.size > 50) sendResults.remove(sendResults.keys.first())
        }
    }

    /** Sends [text] to [chatId] and waits for Telegram's servers to take it, at most [timeoutMs]. */
    suspend fun sendText(chatId: Long, text: String, timeoutMs: Long = 20_000): SendResult =
        send(chatId, InputMessageText(text = FormattedText(text = text, entities = emptyArray()), linkPreviewOptions = null, clearDraft = false), timeoutMs)

    /** Sends a place (not live) to [chatId], as [sendText]. */
    suspend fun sendLocation(chatId: Long, latitude: Double, longitude: Double, accuracy: Double, timeoutMs: Long = 20_000): SendResult =
        send(chatId, InputMessageLocation(location = Location(latitude, longitude, accuracy)), timeoutMs)

    private suspend fun send(chatId: Long, content: InputMessageContent, timeoutMs: Long): SendResult {
        // Android Auto may have just started the process: TDLib needs a moment to open its database.
        val ready = awaitReady()
        val client = client
        if (!ready || client == null) return SendResult.NotLinked
        if (!connected) kickNetwork()
        // TDLib sends only to chats it has in memory.
        (client.getChat(chatId = chatId) as? TdlResult.Failure)?.let { return SendResult.Failed(it.message) }
        val sent = client.sendMessage(chatId = chatId, inputMessageContent = content)
        val message = when (sent) {
            is TdlResult.Failure -> return SendResult.Failed(sent.message)
            is TdlResult.Success -> sent.result
        }
        if (message.sendingState == null) return SendResult.Sent
        val waiter = withContext(thread) {
            sendResults.remove(message.id)?.let { return@withContext CompletableDeferred(it) }
            CompletableDeferred<SendResult>().also { sendWaiters[message.id] = it }
        }
        return withTimeoutOrNull(timeoutMs) { waiter.await() } ?: run {
            withContext(thread) { sendWaiters.remove(message.id) }
            SendResult.Pending(chatId, message.id)
        }
    }

    /** Waits (15 s at most) for TDLib to open its database; false if it isn't linked to an account. */
    suspend fun awaitReady(): Boolean = withTimeoutOrNull(15_000) {
        state.first { it != State.Starting && it != State.LoggingOut } == State.Ready
    } ?: false

    /** Whether [messageId] of [chatId] is still waiting to go; null if Telegram can't say (not linked, no chat). */
    suspend fun isPending(chatId: Long, messageId: Long): Boolean? {
        val client = client ?: return null
        if (client.getChat(chatId = chatId) is TdlResult.Failure) return null
        return when (val result = client.getMessage(chatId = chatId, messageId = messageId)) {
            is TdlResult.Success -> result.result.sendingState != null
            // Gone: sent (it has a new id now) or failed and dropped.
            is TdlResult.Failure -> false
        }
    }

    /** Wakes the connection up, if it's down: for the sends still pending. */
    suspend fun reconnect() {
        if (!connected) kickNetwork()
    }

    // Messages.

    /** The chat with [id], as the list has it; null before TDLib has told about it. */
    fun chat(id: Long): ChatInfo? = _chats.value.firstOrNull { it.id == id }

    /**
     * Up to [limit] messages of [chatId] older than [fromId] (0: the newest), oldest first. Fewer when the
     * chat has no more; TDLib gives what it has on the phone first, so this asks until it has enough.
     */
    suspend fun history(chatId: Long, fromId: Long = 0, limit: Int = 30): List<Msg> {
        val client = client ?: return emptyList()
        val found = ArrayList<Msg>()
        var from = fromId
        repeat(5) {
            val page = client.getChatHistory(chatId = chatId, fromMessageId = from, offset = 0, limit = limit - found.size, onlyLocal = false)
            // TDLib's array may hold nulls (messages it can't show).
            val messages = (page as? TdlResult.Success)?.result?.messages?.filterNotNull() ?: return found.asReversed()
            if (messages.isEmpty()) return found.asReversed()
            messages.mapTo(found) { it.toMsg() }
            from = messages.last().id
            if (found.size >= limit) return found.asReversed()
        }
        return found.asReversed()
    }

    /** Tells Telegram a chat is on screen (or no more): it then sends its updates and marks what is read. */
    /** Marks [chatId] read up to [upTo] (by default, its last message). */
    suspend fun markRead(chatId: Long, upTo: Long? = null) {
        val client = client ?: return
        val last = upTo ?: chat(chatId)?.last?.id ?: return
        client.viewMessages(chatId = chatId, messageIds = longArrayOf(last), source = MessageSourceChatHistory(), forceRead = true)
    }

    private fun Message.toMsg(): Msg {
        val (content, text) = content.describe()
        val from = senderId
        return Msg(
            id = id,
            chatId = chatId,
            outgoing = isOutgoing,
            sender = senderName(from),
            senderId = from.id(),
            content = content,
            text = text,
            date = date,
            sending = sendingState != null,
        )
    }

    private fun MessageSender.id(): Long = when (this) {
        is MessageSenderUser -> userId
        is MessageSenderChat -> chatId
    }

    private fun senderName(sender: MessageSender): String = when (sender) {
        is MessageSenderUser -> userNames[sender.userId] ?: ""
        is MessageSenderChat -> chatMap[sender.chatId]?.title ?: ""
    }

    private fun MessageContent.describe(): Pair<Content, String> = when (this) {
        is MessageText -> Content.Text to text.text
        is MessagePhoto -> Content.Photo to caption.text
        is MessageVideo -> Content.Video to caption.text
        is MessageVoiceNote -> Content.Voice to caption.text
        is MessageVideoNote -> Content.VideoNote to ""
        is MessageSticker -> Content.Sticker to sticker.emoji
        is MessageAnimation -> Content.Gif to caption.text
        is MessageDocument -> Content.File to caption.text
        is MessageAudio -> Content.Audio to caption.text
        is MessageLocation -> Content.Location to ""
        is MessageContact -> Content.Contact to ""
        is MessagePoll -> Content.Poll to ""
        is MessageCall -> Content.Call to ""
        else -> Content.Other to ""
    }

    private fun dev.g000sha256.tdl.dto.ChatNotificationSettings.isMuted() = !useDefaultMuteFor && muteFor > 0

    private fun User.fullName() = listOf(firstName, lastName).filter { it.isNotBlank() }.joinToString(" ")

    // Photos.

    /** The path of [photo] on the phone, downloading it first if needed; null if it can't be had. */
    suspend fun photoPath(photo: Photo): String? {
        photo.path?.let { return it }
        photoPaths[photo.fileId]?.let { return it }
        val client = client ?: return null
        val file = client.downloadFile(fileId = photo.fileId, priority = 1, offset = 0, limit = 0, synchronous = true)
        if (file !is TdlResult.Success || !file.result.local.isDownloadingCompleted) return null
        return file.result.local.path.also { photoPaths[photo.fileId] = it }
    }

    // The steps of the login. Each returns TDLib's error message, or null when it went through.

    /** Saves custom keys (null: Presto's again) and starts TDLib again with them. */
    suspend fun useKeys(keys: ApiKeys.Keys?) {
        withContext(Dispatchers.IO) { ApiKeys.saveCustom(appContext, keys) }
        scope.launch {
            val current = client
            if (_state.value == State.NeedKeys && current != null) sendParameters(current) else restart()
        }
    }

    suspend fun sendPhone(phone: String) = call { setAuthenticationPhoneNumber(phoneNumber = phone) }

    suspend fun sendCode(code: String) = call { checkAuthenticationCode(code = code) }

    suspend fun resendCode() = call { resendAuthenticationCode() }

    suspend fun sendEmail(email: String) = call { setAuthenticationEmailAddress(emailAddress = email) }

    suspend fun sendEmailCode(code: String) = call { checkAuthenticationEmailCode(code = EmailAddressAuthenticationCode(code = code)) }

    suspend fun sendPassword(password: String) = call { checkAuthenticationPassword(password = password) }

    /** Logs out: TDLib forgets the session and deletes its database, then a new client waits for a number. */
    suspend fun logOut() = call { this.logOut() }

    /** Closes TDLib, which then starts again (after a failure, or with new keys). */
    fun restart() {
        scope.launch {
            val current = client
            if (current == null) newClient() else if (current.close() is TdlResult.Failure) newClient()
        }
    }

    private suspend fun call(request: suspend TdlClient.() -> TdlResult<*>): String? {
        val client = client ?: return "Telegram is not ready"
        return (client.request() as? TdlResult.Failure)?.message
    }

    private fun AuthenticationCodeType.via(): CodeVia = when (this) {
        is AuthenticationCodeTypeTelegramMessage -> CodeVia.App
        is AuthenticationCodeTypeSms, is AuthenticationCodeTypeSmsWord, is AuthenticationCodeTypeSmsPhrase -> CodeVia.Sms
        is AuthenticationCodeTypeCall, is AuthenticationCodeTypeFlashCall, is AuthenticationCodeTypeMissedCall -> CodeVia.Call
        else -> CodeVia.Other
    }

    private fun TdFile.toPhoto() = Photo(id, local.path.takeIf { local.isDownloadingCompleted && it.isNotEmpty() })

    private fun User.toAccount() = Account(
        id = id,
        name = fullName(),
        phone = phoneNumber,
        photo = profilePhoto?.small?.toPhoto(),
    )
}
