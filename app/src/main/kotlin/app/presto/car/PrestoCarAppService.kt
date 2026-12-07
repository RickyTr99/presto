package app.presto.car

import android.content.Intent
import android.content.pm.ApplicationInfo
import androidx.car.app.CarAppService
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.constraints.ConstraintManager
import androidx.car.app.model.Action
import androidx.car.app.model.CarColor
import androidx.car.app.model.CarIcon
import androidx.car.app.model.GridItem
import androidx.car.app.model.GridTemplate
import androidx.car.app.model.ItemList
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.Template
import androidx.car.app.validation.HostValidator
import androidx.car.app.versioning.CarAppApiLevels
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.presto.R
import app.presto.Settings
import app.presto.messages.Messages
import app.presto.messages.QuickMessage
import app.presto.messages.Sender
import app.presto.telegram.Telegram
import app.presto.ui.theme.darkColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Android Auto's entry point (category IOT, see the manifest). */
class PrestoCarAppService : CarAppService() {
    override fun createHostValidator(): HostValidator =
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            // Debug builds: any host, the Desktop Head Unit included.
            HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
        } else {
            HostValidator.Builder(applicationContext)
                .addAllowedHosts(androidx.car.app.R.array.hosts_allowlist_sample)
                .build()
        }

    override fun onCreateSession(): Session = PrestoSession()
}

class PrestoSession : Session() {
    override fun onCreateScreen(intent: Intent): Screen = GridScreen(carContext)
}

/** The quick messages as a grid: one tap sends (two, with the confirmation on), then a toast says how it went. */
class GridScreen(carContext: CarContext) : Screen(carContext) {
    private enum class Mode { Loading, NotLinked, Ready }

    private var mode = mode(Telegram.state.value)
    private var messages = Messages.list.value
    private var sendingId: Long? = null
    private var armedId: Long? = null
    private var disarm: Job? = null

    init {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    Telegram.state.map(::mode).distinctUntilChanged().collect {
                        if (it != mode) {
                            mode = it
                            invalidate()
                        }
                    }
                }
                launch {
                    Messages.list.collect {
                        if (it != messages) {
                            messages = it
                            invalidate()
                        }
                    }
                }
            }
        }
    }

    private fun mode(state: Telegram.State) = when (state) {
        Telegram.State.Ready -> Mode.Ready
        Telegram.State.Starting, Telegram.State.LoggingOut -> Mode.Loading
        else -> Mode.NotLinked
    }

    private fun text(id: Int, vararg args: Any) = carContext.getString(id, *args)

    override fun onGetTemplate(): Template = when {
        mode == Mode.Loading -> GridTemplate.Builder()
            .setTitle(text(R.string.app_name))
            .setHeaderAction(Action.APP_ICON)
            .setLoading(true)
            .build()
        mode == Mode.NotLinked -> notice(R.string.car_not_linked)
        messages.isEmpty() -> notice(R.string.car_empty)
        else -> grid()
    }

    private fun notice(id: Int) = MessageTemplate.Builder(text(id))
        .setTitle(text(R.string.app_name))
        .setHeaderAction(Action.APP_ICON)
        .build()

    private fun grid(): Template {
        val accent = darkColors(carContext.applicationContext).primary.toArgb()
        val tint = CarColor.createCustom(accent, accent)
        val items = ItemList.Builder()
        messages.take(gridLimit()).forEach { message ->
            val item = GridItem.Builder().setTitle(message.chatTitle.ifBlank { "…" })
            if (message.id == sendingId) {
                // A loading tile has no image.
                item.setLoading(true).setText(message.carLabel)
            } else {
                val icon = CarIcon.Builder(IconCompat.createWithResource(carContext, message.icon.drawable)).setTint(tint).build()
                item.setImage(icon, GridItem.IMAGE_TYPE_LARGE)
                    .setText(if (message.id == armedId) text(R.string.car_tap_again) else message.carLabel)
                    .setOnClickListener { onTap(message) }
            }
            items.addItem(item.build())
        }
        return GridTemplate.Builder()
            .setTitle(text(R.string.app_name))
            .setHeaderAction(Action.APP_ICON)
            .setSingleList(items.build())
            .build()
    }

    /** How many tiles this car shows. */
    private fun gridLimit(): Int =
        if (carContext.carAppApiLevel >= CarAppApiLevels.LEVEL_2) {
            carContext.getCarService(ConstraintManager::class.java).getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_GRID)
        } else {
            6
        }

    private fun onTap(message: QuickMessage) {
        if (sendingId != null) return
        if (Settings.load(carContext).confirmInCar && armedId != message.id) {
            armedId = message.id
            disarm?.cancel()
            disarm = lifecycleScope.launch {
                delay(5_000)
                armedId = null
                invalidate()
            }
            invalidate()
            return
        }
        disarm?.cancel()
        armedId = null
        sendingId = message.id
        invalidate()
        // The send goes on even if the screen closes; only the toast needs it.
        Sender.launch {
            val result = Sender.send(message, fromCar = true)
            sendingId = null
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.CREATED)) {
                invalidate()
                val toast = when (result) {
                    Telegram.SendResult.Sent -> text(R.string.sent_to, message.chatTitle)
                    Telegram.SendResult.Pending -> text(R.string.sent_pending)
                    Telegram.SendResult.NotLinked -> text(R.string.car_not_linked)
                    is Telegram.SendResult.Failed -> text(R.string.sent_failed, result.message)
                }
                runCatching { CarToast.makeText(carContext, toast, CarToast.LENGTH_LONG).show() }
            }
        }
    }
}
