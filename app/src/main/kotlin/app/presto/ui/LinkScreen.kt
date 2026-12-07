package app.presto.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.presto.R
import app.presto.telegram.ApiKeys
import app.presto.telegram.Telegram
import app.presto.telegram.Telegram.State
import kotlinx.coroutines.launch
import java.util.Locale

private enum class Step { Wait, Welcome, Keys, Phone, Code, Email, EmailCode, Password, Unsupported, Failed }

/**
 * Linking Telegram, one step a page: welcome → (keys) → number → code → (email) → (password).
 * TDLib decides the steps ([Telegram.state]); this screen only adds the welcome page, going back to
 * the number, and the custom keys.
 */
@Composable
fun LinkScreen(state: State) {
    var started by rememberSaveable { mutableStateOf(false) }
    var editKeys by rememberSaveable { mutableStateOf(false) }
    var changeNumber by rememberSaveable { mutableStateOf(false) }

    val step = when {
        state == State.Starting || state == State.LoggingOut -> Step.Wait
        editKeys -> Step.Keys
        state is State.Failed -> Step.Failed
        state == State.NeedKeys -> if (started) Step.Keys else Step.Welcome
        state == State.WaitPhone -> if (started) Step.Phone else Step.Welcome
        changeNumber -> Step.Phone
        state is State.WaitCode -> Step.Code
        state == State.WaitEmail -> Step.Email
        state is State.WaitEmailCode -> Step.EmailCode
        state is State.WaitPassword -> Step.Password
        state is State.Unsupported -> Step.Unsupported
        else -> Step.Wait
    }

    BackHandler(enabled = editKeys || changeNumber) {
        editKeys = false
        changeNumber = false
    }
    BackHandler(enabled = !editKeys && !changeNumber && (step == Step.Phone || step == Step.Keys)) { started = false }

    // Each page fades out with the state it was drawn with.
    AnimatedContent(
        step to state,
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(220)) },
        label = "step",
        contentKey = { it.first },
    ) { (current, shown) ->
        when (current) {
            Step.Wait -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            Step.Welcome -> WelcomeStep { started = true }
            Step.Keys -> KeysStep(forced = shown == State.NeedKeys, onClose = { editKeys = false })
            Step.Phone -> PhoneStep(
                onSent = { changeNumber = false },
                onKeys = { editKeys = true },
                onBack = if (changeNumber) ({ changeNumber = false }) else null,
            )
            Step.Code -> CodeStep(shown as? State.WaitCode ?: State.WaitCode("", Telegram.CodeVia.Other, false)) { changeNumber = true }
            Step.Email -> EmailStep { changeNumber = true }
            Step.EmailCode -> EmailCodeStep((shown as? State.WaitEmailCode)?.pattern ?: "") { changeNumber = true }
            Step.Password -> PasswordStep((shown as? State.WaitPassword)?.hint ?: "") { changeNumber = true }
            Step.Unsupported -> UnsupportedStep((shown as? State.Unsupported)?.why ?: Telegram.Why.Other) { changeNumber = true }
            Step.Failed -> FailedStep((shown as? State.Failed)?.message ?: "", onKeys = { editKeys = true })
        }
    }
}

private const val STEPS = 4

/** A step's page: dots, icon, title and text, then the fields, then the buttons at the bottom. */
@Composable
private fun StepPage(
    dot: Int?,
    icon: ImageVector,
    title: String,
    text: String,
    primary: String,
    onPrimary: () -> Unit,
    primaryEnabled: Boolean = true,
    busy: Boolean = false,
    error: String? = null,
    secondary: List<Pair<String, () -> Unit>> = emptyList(),
    content: @Composable ColumnScope.() -> Unit = {},
) {
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 16.dp),
    ) {
        if (dot != null) {
            Row(Modifier.fillMaxWidth().height(24.dp), verticalAlignment = Alignment.CenterVertically) {
                StepDots(dot, STEPS)
                Spacer(Modifier.weight(1f))
                Text(stringResource(R.string.link_step, dot + 1, STEPS), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Spacer(Modifier.height(40.dp))
            Box(
                Modifier.size(72.dp).clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(36.dp))
            }
            Spacer(Modifier.height(24.dp))
            Text(title, color = MaterialTheme.colorScheme.onSurface, fontSize = 28.sp, fontWeight = FontWeight.Medium, lineHeight = 34.sp)
            Spacer(Modifier.height(12.dp))
            Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 15.sp, lineHeight = 22.sp)
            Spacer(Modifier.height(32.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
            if (error != null) {
                Spacer(Modifier.height(12.dp))
                Text(error, color = MaterialTheme.colorScheme.error, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 4.dp))
            }
            Spacer(Modifier.height(24.dp))
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Button(
                onClick = onPrimary,
                enabled = primaryEnabled && !busy,
                modifier = Modifier.fillMaxWidth().height(56.dp),
            ) {
                if (busy) {
                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
                } else {
                    Text(primary, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                }
            }
            secondary.forEach { (label, onClick) ->
                TextButton(onClick = onClick, enabled = !busy, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    Text(label, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

/** Runs one request of the login, with its spinner and its error. */
private class Request {
    var busy by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
}

@Composable
private fun rememberRequest() = remember { Request() }

@Composable
private fun Request.launcher(block: suspend () -> String?): () -> Unit {
    val scope = rememberCoroutineScope()
    return {
        if (!busy) scope.launch {
            busy = true
            error = null
            error = block()
            busy = false
        }
    }
}

@Composable
private fun WelcomeStep(onStart: () -> Unit) {
    StepPage(
        dot = 0,
        icon = Icons.Send,
        title = stringResource(R.string.link_welcome_title),
        text = stringResource(R.string.link_welcome_text),
        primary = stringResource(R.string.link_start),
        onPrimary = onStart,
    )
}

@Composable
private fun KeysStep(forced: Boolean, onClose: () -> Unit) {
    val context = LocalContext.current
    val custom = remember { ApiKeys.custom(context) }
    var id by rememberSaveable { mutableStateOf(custom?.id?.toString() ?: "") }
    var hash by rememberSaveable { mutableStateOf(custom?.hash ?: "") }
    val keys = ApiKeys.valid(id.toIntOrNull() ?: 0, hash)
    val request = rememberRequest()
    val save = request.launcher {
        Telegram.useKeys(keys)
        onClose()
        null
    }
    val reset = request.launcher {
        Telegram.useKeys(null)
        onClose()
        null
    }
    StepPage(
        dot = 1,
        icon = Icons.Key,
        title = stringResource(R.string.link_keys_title),
        text = stringResource(if (ApiKeys.builtIn == null) R.string.link_keys_text_needed else R.string.link_keys_text),
        primary = stringResource(R.string.link_keys_save),
        onPrimary = save,
        primaryEnabled = keys != null,
        busy = request.busy,
        secondary = buildList {
            if (!forced && ApiKeys.builtIn != null) {
                if (custom != null) add(stringResource(R.string.link_keys_reset) to reset)
                add(stringResource(R.string.link_back) to onClose)
            }
        },
    ) {
        FieldLabel(stringResource(R.string.link_keys_id))
        PrestoTextField(id, { id = it.filter(Char::isDigit) }, Modifier.fillMaxWidth(), keyboardType = KeyboardType.Number, imeAction = ImeAction.Next)
        Spacer(Modifier.height(8.dp))
        FieldLabel(stringResource(R.string.link_keys_hash))
        PrestoTextField(hash, { hash = it.trim() }, Modifier.fillMaxWidth(), keyboardType = KeyboardType.Ascii, onAction = { if (keys != null) save() })
    }
}

@Composable
private fun PhoneStep(onSent: () -> Unit, onKeys: () -> Unit, onBack: (() -> Unit)?) {
    var prefix by rememberSaveable { mutableStateOf(if (Locale.getDefault().country == "IT") "+39" else "+") }
    var number by rememberSaveable { mutableStateOf("") }
    val phone = "+" + prefix.filter(Char::isDigit) + number.filter(Char::isDigit)
    val ready = prefix.any(Char::isDigit) && number.count(Char::isDigit) >= 5
    val request = rememberRequest()
    val send = request.launcher { Telegram.sendPhone(phone).also { if (it == null) onSent() } }
    StepPage(
        dot = 1,
        icon = Icons.Phone,
        title = stringResource(R.string.link_phone_title),
        text = stringResource(R.string.link_phone_text),
        primary = stringResource(R.string.link_phone_send),
        onPrimary = send,
        primaryEnabled = ready,
        busy = request.busy,
        error = request.error?.let { linkError(it) },
        secondary = buildList {
            add(stringResource(R.string.link_custom_keys) to onKeys)
            if (onBack != null) add(stringResource(R.string.link_back) to onBack)
        },
    ) {
        FieldLabel(stringResource(R.string.link_phone_label))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PrestoTextField(
                prefix,
                { new -> prefix = "+" + new.filter(Char::isDigit).take(4) },
                Modifier.width(96.dp),
                keyboardType = KeyboardType.Phone,
                imeAction = ImeAction.Next,
            )
            PrestoTextField(
                number,
                { new -> number = new.filter { it.isDigit() || it == ' ' }.take(20) },
                Modifier.weight(1f),
                keyboardType = KeyboardType.Phone,
                onAction = { if (ready) send() },
                autoFocus = true,
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier.fillMaxWidth().clip(CardShape).background(MaterialTheme.colorScheme.surfaceContainerLow).padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(Icons.Lock, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            Text(stringResource(R.string.link_privacy), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp, lineHeight = 20.sp)
        }
    }
}

@Composable
private fun CodeStep(state: State.WaitCode, onChangeNumber: () -> Unit) {
    var code by rememberSaveable { mutableStateOf("") }
    val request = rememberRequest()
    val check = request.launcher { Telegram.sendCode(code) }
    val resend = request.launcher { Telegram.resendCode() }
    val phone = "+" + state.phone.trimStart('+')
    StepPage(
        dot = 2,
        icon = Icons.Code,
        title = stringResource(R.string.link_code_title),
        text = when (state.via) {
            Telegram.CodeVia.App -> stringResource(R.string.link_code_app, phone)
            Telegram.CodeVia.Sms -> stringResource(R.string.link_code_sms, phone)
            Telegram.CodeVia.Call -> stringResource(R.string.link_code_call, phone)
            Telegram.CodeVia.Other -> stringResource(R.string.link_code_other, phone)
        },
        primary = stringResource(R.string.link_continue),
        onPrimary = check,
        primaryEnabled = code.isNotBlank(),
        busy = request.busy,
        error = request.error?.let { linkError(it) },
        secondary = buildList {
            if (state.canResend) add(stringResource(R.string.link_code_resend) to resend)
            add(stringResource(R.string.link_change_number) to onChangeNumber)
        },
    ) {
        FieldLabel(stringResource(R.string.link_code_label))
        PrestoTextField(
            code,
            { code = it.trim().take(12) },
            Modifier.fillMaxWidth(),
            keyboardType = KeyboardType.Number,
            onAction = { if (code.isNotBlank()) check() },
            autoFocus = true,
        )
    }
}

@Composable
private fun EmailStep(onChangeNumber: () -> Unit) {
    var email by rememberSaveable { mutableStateOf("") }
    val request = rememberRequest()
    val send = request.launcher { Telegram.sendEmail(email.trim()) }
    StepPage(
        dot = 2,
        icon = Icons.Mail,
        title = stringResource(R.string.link_email_title),
        text = stringResource(R.string.link_email_text),
        primary = stringResource(R.string.link_continue),
        onPrimary = send,
        primaryEnabled = '@' in email,
        busy = request.busy,
        error = request.error?.let { linkError(it) },
        secondary = listOf(stringResource(R.string.link_change_number) to onChangeNumber),
    ) {
        FieldLabel(stringResource(R.string.link_email_label))
        PrestoTextField(email, { email = it }, Modifier.fillMaxWidth(), keyboardType = KeyboardType.Email, onAction = { if ('@' in email) send() }, autoFocus = true)
    }
}

@Composable
private fun EmailCodeStep(pattern: String, onChangeNumber: () -> Unit) {
    var code by rememberSaveable { mutableStateOf("") }
    val request = rememberRequest()
    val check = request.launcher { Telegram.sendEmailCode(code.trim()) }
    StepPage(
        dot = 2,
        icon = Icons.Mail,
        title = stringResource(R.string.link_email_code_title),
        text = stringResource(R.string.link_email_code_text, pattern),
        primary = stringResource(R.string.link_continue),
        onPrimary = check,
        primaryEnabled = code.isNotBlank(),
        busy = request.busy,
        error = request.error?.let { linkError(it) },
        secondary = listOf(stringResource(R.string.link_change_number) to onChangeNumber),
    ) {
        FieldLabel(stringResource(R.string.link_code_label))
        PrestoTextField(code, { code = it.trim().take(12) }, Modifier.fillMaxWidth(), keyboardType = KeyboardType.Number, onAction = { if (code.isNotBlank()) check() }, autoFocus = true)
    }
}

@Composable
private fun PasswordStep(hint: String, onChangeNumber: () -> Unit) {
    var password by rememberSaveable { mutableStateOf("") }
    val request = rememberRequest()
    val check = request.launcher { Telegram.sendPassword(password) }
    StepPage(
        dot = 3,
        icon = Icons.Lock,
        title = stringResource(R.string.link_password_title),
        text = stringResource(R.string.link_password_text),
        primary = stringResource(R.string.link_finish),
        onPrimary = check,
        primaryEnabled = password.isNotEmpty(),
        busy = request.busy,
        error = request.error?.let { linkError(it) },
        secondary = listOf(stringResource(R.string.link_change_number) to onChangeNumber),
    ) {
        FieldLabel(stringResource(R.string.link_password_label))
        PrestoTextField(
            password,
            { password = it },
            Modifier.fillMaxWidth(),
            placeholder = hint.takeIf { it.isNotBlank() }?.let { stringResource(R.string.link_password_hint, it) },
            keyboardType = KeyboardType.Password,
            onAction = { if (password.isNotEmpty()) check() },
            password = true,
            autoFocus = true,
        )
    }
}

@Composable
private fun UnsupportedStep(why: Telegram.Why, onChangeNumber: () -> Unit) {
    StepPage(
        dot = null,
        icon = Icons.Warning,
        title = stringResource(R.string.link_unsupported_title),
        text = stringResource(
            when (why) {
                Telegram.Why.NoAccount -> R.string.link_unsupported_no_account
                Telegram.Why.Premium -> R.string.link_unsupported_premium
                Telegram.Why.Other -> R.string.link_unsupported_other
            },
        ),
        primary = stringResource(R.string.link_other_number),
        onPrimary = onChangeNumber,
    )
}

@Composable
private fun FailedStep(message: String, onKeys: () -> Unit) {
    StepPage(
        dot = null,
        icon = Icons.Warning,
        title = stringResource(R.string.link_failed_title),
        text = stringResource(R.string.link_failed_text, message),
        primary = stringResource(R.string.link_retry),
        onPrimary = { Telegram.restart() },
        secondary = listOf(stringResource(R.string.link_custom_keys) to onKeys),
    )
}

/** TDLib's error, in words: the common ones translated, the others as TDLib says them. */
@Composable
private fun linkError(message: String): String {
    val upper = message.uppercase()
    val wait = Regex("(?:RETRY AFTER|FLOOD_WAIT_)\\s*(\\d+)").find(upper)?.groupValues?.get(1)?.toIntOrNull()
    return when {
        wait != null -> stringResource(R.string.link_error_flood, (wait + 59) / 60)
        "PHONE_NUMBER_INVALID" in upper -> stringResource(R.string.link_error_phone)
        "PHONE_NUMBER_BANNED" in upper -> stringResource(R.string.link_error_banned)
        "CODE_EXPIRED" in upper -> stringResource(R.string.link_error_code_expired)
        "CODE_INVALID" in upper || "CODE_EMPTY" in upper -> stringResource(R.string.link_error_code)
        "PASSWORD_HASH_INVALID" in upper -> stringResource(R.string.link_error_password)
        "EMAIL" in upper && "INVALID" in upper -> stringResource(R.string.link_error_email)
        "API_ID" in upper -> stringResource(R.string.link_error_keys)
        else -> stringResource(R.string.link_error_other, message)
    }
}
