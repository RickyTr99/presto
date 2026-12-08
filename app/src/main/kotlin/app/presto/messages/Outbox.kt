package app.presto.messages

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.util.Log
import app.presto.telegram.Telegram
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The sends left pending without network. TDLib keeps them in its database and sends them again on its own, but
 * only while Presto's process lives: if Android closes it, nothing would start it again until Presto or the car
 * is opened. So a pending send also schedules [OutboxJob], which Android runs once there is network (after a
 * reboot too): it starts the process, so TDLib, and waits for the queue to empty. The [History] says how each ended.
 */
object Outbox {
    private const val TAG = "Presto/Outbox"
    private const val JOB_ID = 1
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    fun start(context: Context) {
        scope.launch {
            Telegram.sendOutcomes.collect { (messageId, result) ->
                when (result) {
                    Telegram.SendResult.Sent -> History.settle(messageId, SentEntry.Outcome.Sent)
                    is Telegram.SendResult.Failed -> History.settle(messageId, SentEntry.Outcome.Failed, result.message)
                    else -> {}
                }
            }
        }
        if (History.pending().isNotEmpty()) schedule(context)
    }

    /** Has Android run [OutboxJob] once there is network. */
    fun schedule(context: Context) {
        val job = JobInfo.Builder(JOB_ID, ComponentName(context, OutboxJob::class.java))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPersisted(true)
            .build()
        runCatching { context.getSystemService(JobScheduler::class.java)?.schedule(job) }
            .onFailure { Log.w(TAG, "schedule", it) }
    }

    /** With network: waits (3 minutes at most) for the pending sends to go. True when none is left. */
    suspend fun flush(): Boolean {
        if (History.pending().isEmpty()) return true
        if (!Telegram.awaitReady()) return History.pending().isEmpty()
        Telegram.reconnect()
        withTimeoutOrNull(3 * 60_000L) {
            while (History.pending().isNotEmpty()) {
                // One TDLib no longer has as pending went while nobody listened (an earlier run): sent.
                History.pending().forEach { entry ->
                    if (Telegram.isPending(entry.chatId, entry.messageId) == false) History.settle(entry.messageId, SentEntry.Outcome.Sent)
                }
                delay(5_000)
            }
        }
        return History.pending().isEmpty()
    }
}

/** Runs [Outbox.flush] when Android has network for it; asks to run again if something is still pending. */
class OutboxJob : JobService() {
    private var work: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        work = CoroutineScope(Dispatchers.Main.immediate).launch {
            val done = Outbox.flush()
            jobFinished(params, !done)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        work?.cancel()
        return History.pending().isNotEmpty()
    }
}
