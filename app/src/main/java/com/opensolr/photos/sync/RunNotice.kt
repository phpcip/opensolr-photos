package com.opensolr.photos.sync

import android.content.pm.ServiceInfo
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkInfo
import com.opensolr.photos.AppText
import com.opensolr.photos.R
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** What one run writes on the app's one notification ([RunBoard]), and what it leaves said when it waits or ended early. */
class RunNotice(private val worker: CoroutineWorker, private val title: String, private val destination: String) {

    private val context get() = worker.applicationContext
    private var begun = false
    private var posted = false
    private var held = false
    private var after: String? = null
    private var afterMs = 0L
    private var phase = ""
    @Volatile private var movedAt = System.currentTimeMillis()

    fun info(): ForegroundInfo {
        val notification = RunBoard.notification(context, destination)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ForegroundInfo(Notifier.RUN_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else ForegroundInfo(Notifier.RUN_ID, notification)
    }

    /** The run begins: what waited or was left said before is gone. */
    fun began() {
        begun = true
        Notifier.clearState(context)
        RunBoard.begin(context, title)
    }

    /** The step at work, how many of how many are done, and the file in hand. */
    suspend fun step(name: String, done: Int = 0, total: Int = 0, detail: String = "") {
        movedAt = System.currentTimeMillis()
        phase = name
        if (RunBoard.step(context, title, name, done, total, detail)) show()
    }

    /** Its turn given away: another run is on the notification until this one goes on. */
    fun hold() = RunBoard.hold(title)

    private suspend fun show() {
        // it belongs to the run once; after that only its words change, in place
        if (held) { if (begun && !worker.isStopped) Notifier.show(context, RunBoard.notification(context, destination)); return }
        try {
            worker.setForeground(info())
            held = true
        } catch (e: IllegalStateException) {
            posted = true
            Notifier.show(context, RunBoard.notification(context, destination))
        }
    }

    /** Runs beside the work: when nothing has moved for a while, a line among the steps says so, with the file it stands at. */
    suspend fun watch() {
        while (true) {
            delay(WATCH_MS)
            val quiet = System.currentTimeMillis() - movedAt
            if (begun && quiet >= QUIET_MS && RunBoard.still(title, (quiet / 60000L).coerceAtLeast(1))) show()
        }
    }

    /** The run is over: off the notification, and whatever it has to leave said is said now. */
    fun ended() {
        if (!begun) return
        begun = false
        RunBoard.end(context, title)
        if ((posted || held) && !RunBoard.busy) Notifier.clearRun(context)
        after?.let { Notifier.state(context, title, it, forMs = afterMs) }
        after = null
        afterMs = 0L
    }

    private fun leave(text: String) {
        if (begun) after = text else Notifier.state(context, title, text)
    }

    /** The system ended the run before it was done: said, with the reason and the step it was at. */
    fun stopped() {
        val reason = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) worker.stopReason else WorkInfo.STOP_REASON_UNKNOWN
        leave(AppText.s(R.string.run_stopped, reasonText(reason), phase.ifBlank { title }))
    }

    /** Done, and what it did: gone by itself after [forMs], or kept until read when it is 0. */
    fun done(text: String, forMs: Long) {
        after = text
        afterMs = forMs
    }

    /** It could not finish and comes back by itself. */
    fun retrying(why: String) =
        leave(AppText.s(R.string.run_retry, why.ifBlank { AppText.s(R.string.why_other, "?") }, (worker.runAttemptCount + 1).toString(), MAX_TRIES.toString()))

    /** It waits for something, or stopped for good: said, with the reason. */
    fun waiting(why: String) = leave(why)

    /** It could not finish and comes back by itself at a time known now. */
    fun retryingIn(why: String, ms: Long) =
        leave(why.ifBlank { AppText.s(R.string.why_other, "?") } + "\n" + AppText.s(R.string.run_next_try, SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(System.currentTimeMillis() + ms))))

    /** Too many tries in a row: it is left alone, never round and round. */
    fun gaveUp() = leave(AppText.s(R.string.run_gave_up, MAX_TRIES.toString()))

    val triesUsedUp: Boolean get() = worker.runAttemptCount >= MAX_TRIES

    companion object {
        const val MAX_TRIES = 5
        private const val WATCH_MS = 20_000L
        private const val QUIET_MS = 60_000L

        fun reasonText(reason: Int): String = when (reason) {
            WorkInfo.STOP_REASON_CONSTRAINT_CONNECTIVITY -> AppText.s(R.string.why_net)
            WorkInfo.STOP_REASON_TIMEOUT -> AppText.s(R.string.why_time)
            WorkInfo.STOP_REASON_QUOTA -> AppText.s(R.string.why_quota)
            WorkInfo.STOP_REASON_BACKGROUND_RESTRICTION -> AppText.s(R.string.why_restricted)
            WorkInfo.STOP_REASON_APP_STANDBY -> AppText.s(R.string.why_standby)
            WorkInfo.STOP_REASON_DEVICE_STATE -> AppText.s(R.string.why_device)
            WorkInfo.STOP_REASON_FOREGROUND_SERVICE_TIMEOUT -> AppText.s(R.string.why_fgs)
            WorkInfo.STOP_REASON_CANCELLED_BY_APP -> AppText.s(R.string.why_replaced)
            else -> AppText.s(R.string.why_other, reason.toString())
        }
    }
}
