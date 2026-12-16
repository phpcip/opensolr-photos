package com.opensolr.photos.sync

import com.opensolr.photos.AppText
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.opensolr.photos.MainActivity
import com.opensolr.photos.R

object Notifier {

    const val CHANNEL_SYNC = "sync"
    const val CHANNEL_ALERTS = "alerts"
    /** Everything the app does by itself: one notification, whatever runs. */
    const val RUN_ID = 1001
    /** While nothing runs: why it waits, or why it ended early. Never beside [RUN_ID]. */
    private const val STATE_ID = 1004
    private const val ALERT_SIGN_IN = 2001
    private const val ALERT_LIMIT = 2002
    private const val ACCOUNT_URL = "https://opensolr.com/admin/solr_manager/dashboard"

    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_SYNC, context.getString(R.string.channel_sync_name), NotificationManager.IMPORTANCE_LOW)
                .apply { description = context.getString(R.string.channel_sync_description) }
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ALERTS, context.getString(R.string.channel_alerts_name), NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = context.getString(R.string.channel_alerts_description) }
        )
    }

    private val STEPS = intArrayOf(R.id.notice_step_1, R.id.notice_step_2, R.id.notice_step_3, R.id.notice_step_4, R.id.notice_step_5, R.id.notice_step_6, R.id.notice_step_7, R.id.notice_step_8)

    /** The run at work: its line, its bar ([permille] of it full, never one that only moves) and, under it, the file in hand and the steps. */
    fun board(context: Context, title: String, line: String, permille: Int, detail: String, steps: List<String>, since: Long, destination: String): Notification {
        fun view(layout: Int) = android.widget.RemoteViews(context.packageName, layout).apply {
            setTextViewText(R.id.notice_line, line)
            setProgressBar(R.id.notice_bar, 1000, permille, false)
        }
        val big = view(R.layout.notice_big).apply {
            // every line is always there, one row high, filled or not: nothing moves as the counts grow
            setTextViewText(R.id.notice_detail, detail.ifEmpty { " " })
            STEPS.forEachIndexed { i, id -> setTextViewText(id, steps.getOrNull(i) ?: " ") }
        }
        return NotificationCompat.Builder(context, CHANNEL_SYNC)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(line)
            .setSubText(title)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(view(R.layout.notice_small))
            .setCustomBigContentView(big)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setSilent(true)
            // the time it began, not of its last word: it keeps its place among the others
            .setWhen(since)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openApp(context, destination))
            .build()
    }

    fun show(context: Context, notification: Notification) = post(context, RUN_ID, notification)

    fun clearRun(context: Context) = NotificationManagerCompat.from(context).cancel(RUN_ID)

    /** Nothing runs: why it waits, why it was stopped, or that it was left alone. While something runs it is a line among the steps. */
    fun state(context: Context, title: String, text: String, destination: String = MainActivity.DESTINATION_SYNC, forMs: Long = 0L) {
        if (RunBoard.busy) { RunBoard.note("$title: $text"); return }
        post(
            context, STATE_ID,
            NotificationCompat.Builder(context, CHANNEL_SYNC)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setAutoCancel(true)
                .setContentIntent(openApp(context, destination))
                .apply { if (forMs > 0) setTimeoutAfter(forMs) }
                .build()
        )
    }

    fun clearState(context: Context) = NotificationManagerCompat.from(context).cancel(STATE_ID)

    fun waitingWifi(context: Context) = state(context, AppText.s(R.string.stg_wait_wifi), AppText.s(R.string.stg_wait_wifi_text), MainActivity.DESTINATION_BACKUP)

    fun signInRequired(context: Context) = post(
        context, ALERT_SIGN_IN,
        NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(AppText.s(R.string.nt_signin_title))
            .setContentText(AppText.s(R.string.nt_signin_text))
            .setAutoCancel(true)
            .setContentIntent(openApp(context, null))
            .build()
    )

    fun planLimit(context: Context, title: String, text: String, key: String = "") = post(

        context, if (key.isEmpty()) ALERT_LIMIT else ALERT_LIMIT + 1 + (key.hashCode() and 0x7fff),
        NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(openAccount(context))
            .build()
    )

    private fun post(context: Context, id: Int, notification: Notification) {
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (e: SecurityException) {
        }
    }

    private fun openApp(context: Context, destination: String?): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            destination?.let { putExtra(MainActivity.EXTRA_DESTINATION, it) }
        }
        return PendingIntent.getActivity(context, destination.hashCode(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun openAccount(context: Context): PendingIntent {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(ACCOUNT_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return PendingIntent.getActivity(context, 7, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }
}
