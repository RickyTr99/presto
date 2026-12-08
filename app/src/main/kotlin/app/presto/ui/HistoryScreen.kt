package app.presto.ui

import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.presto.R
import app.presto.messages.History
import app.presto.messages.SentEntry

/** The last sends, newest first. */
@Composable
fun HistoryScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val history by History.list.collectAsStateWithLifecycle()
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).windowInsetsPadding(WindowInsets.safeDrawing)) {
        TopBar(stringResource(R.string.history_title), onBack) {
            if (history.isNotEmpty()) TextButton(onClick = { confirm = true }) { Text(stringResource(R.string.history_clear)) }
        }
        LazyColumn(
            Modifier.fadeTop(0.dp, ListFade, BottomFade),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = ListFade, bottom = BottomFade),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (history.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.history_empty),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 15.sp,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 16.dp),
                    )
                }
            }
            items(history) { HistoryRow(it) }
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(stringResource(R.string.history_clear_title)) },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    History.clear()
                }) { Text(stringResource(R.string.history_clear)) }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** One send: how it went, to whom, what, when and from where. */
@Composable
fun HistoryRow(entry: SentEntry) {
    val context = LocalContext.current
    val (icon, tint) = when (entry.outcome) {
        SentEntry.Outcome.Sent -> Icons.Done to MaterialTheme.colorScheme.primary
        SentEntry.Outcome.Pending -> Icons.Clock to MaterialTheme.colorScheme.onSurfaceVariant
        SentEntry.Outcome.Failed -> Icons.Warning to MaterialTheme.colorScheme.error
    }
    val time = remember(entry.time) {
        val flags = if (DateUtils.isToday(entry.time)) DateUtils.FORMAT_SHOW_TIME
        else DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH
        DateUtils.formatDateTime(context, entry.time, flags)
    }
    val where = stringResource(if (entry.fromCar) R.string.history_from_car else R.string.history_from_phone)
    Row(
        Modifier.entrance().fillMaxWidth().heightIn(min = 64.dp).clip(RowShape).background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(26.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                stringResource(
                    when (entry.outcome) {
                        SentEntry.Outcome.Sent -> R.string.history_sent
                        SentEntry.Outcome.Pending -> R.string.history_pending
                        SentEntry.Outcome.Failed -> R.string.history_failed
                    },
                    entry.chatTitle,
                ),
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "«${entry.text}» · $time · $where",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 14.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (entry.error.isNotEmpty()) {
                Text(entry.error, color = MaterialTheme.colorScheme.error, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
