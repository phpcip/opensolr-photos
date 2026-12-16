package com.opensolr.photos.sync

import android.app.Notification
import android.content.Context
import com.opensolr.photos.AppText
import com.opensolr.photos.R
import com.opensolr.photos.ui.Actions
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The one notification of all the app does by itself: the step at work with its true count and its bar, and under the
 * bar the file in hand and every step so far, the newest first. Sync, backup and faces write into the same one, so
 * there is never a second. The step and the file are kept on disk too: a run that died says where, at the next one.
 */
object RunBoard {

    private class Line(val at: Long, var text: String)

    private class Run(val title: String) {
        var name = ""
        var detail = ""
        var done = 0
        var total = 0
        var held = false
    }

    private val clock = SimpleDateFormat("HH:mm:ss", Locale.US)
    private val lines = ArrayDeque<Line>()
    private val runs = LinkedHashMap<String, Run>()
    private var quiet: Line? = null
    private var shownAt = 0L
    private var since = System.currentTimeMillis()

    val busy: Boolean @Synchronized get() = runs.isNotEmpty()

    @Synchronized
    fun begin(context: Context, title: String) {
        val now = System.currentTimeMillis()
        if (runs.isEmpty()) {
            since = now
            if (lines.isNotEmpty() && now - lines.last().at > FORGET_MS) lines.clear()
            val left = now(context)
            runCatching { if (left.exists()) { add(AppText.s(R.string.run_cut, left.readText())); left.delete() } }
        }
        runs.remove(title)
        runs[title] = Run(title)
        add(title)
    }

    /** True when the notification is to be shown again now: a new step at once, a count at most once a second. */
    @Synchronized
    fun step(context: Context, title: String, name: String, done: Int, total: Int, detail: String): Boolean {
        val run = runs.getOrPut(title) { Run(title) }
        val fresh = run.name != name || run.held
        run.held = false
        run.name = name
        run.done = done
        run.total = total
        // the file in hand stays on its line until the next one takes its place: the line never comes and goes
        if (detail.isNotEmpty() || fresh) run.detail = detail
        quiet = null
        val said = "$title · $name" + (if (total > 0) " " + count(done, total) else "") + (if (detail.isNotEmpty()) " · $detail" else "")
        runCatching { now(context).writeText(said) }
        val text = if (total > 0) "$name  " + count(done, total) else name
        if (fresh || lines.isEmpty()) add(text) else lines.lastOrNull { it.text.startsWith(name) }?.text = text
        if (front() !== run) return false
        val at = System.currentTimeMillis()
        if (!fresh && at - shownAt < SHOW_MS) return false
        shownAt = at
        return true
    }

    /** The run gave its turn away: it says nothing until it is at work again. */
    @Synchronized
    fun hold(title: String) { runs[title]?.held = true }

    /** A word among the steps. */
    @Synchronized
    fun note(text: String) { add(text) }

    /** Nothing moved for a while: one line among the steps, kept up to date, the count and the bar left as they are. */
    @Synchronized
    fun still(title: String, minutes: Long): Boolean {
        val run = runs[title] ?: return false
        if (run.held || front() !== run) return false
        val text = AppText.s(R.string.run_quiet, minutes.toString(), run.detail.ifBlank { run.name.ifBlank { title } })
        val line = quiet
        if (line == null) { add(text); quiet = lines.last() } else line.text = text
        return true
    }

    @Synchronized
    fun end(context: Context, title: String) {
        runs.remove(title)
        quiet = null
        if (runs.isEmpty()) runCatching { now(context).delete() }
    }

    /** Whether [title] is the run on show: faces only while nothing else is at work. */
    @Synchronized
    fun leads(title: String): Boolean = front()?.title == title

    @Synchronized
    fun notification(context: Context, destination: String): Notification {
        val run = front()
        val name = run?.name?.ifBlank { null } ?: AppText.s(R.string.stg_preparing)
        val total = run?.total ?: 0
        val done = minOf(run?.done ?: 0, total)
        // the count first: it is what a narrow line keeps
        val line = if (total > 0) count(done, total) + " · " + (done * 100L / total) + "%  " + name else name
        val steps = lines.takeLast(SHOWN).reversed().map { clock.format(Date(it.at)) + "  " + it.text }
        return Notifier.board(context, run?.title ?: AppText.s(R.string.app_name), line, if (total > 0) (done * 1000L / total).toInt() else 0, run?.detail.orEmpty(), steps, since, destination)
    }

    private fun front(): Run? = runs.values.lastOrNull { !it.held && it.title != AppText.s(R.string.run_faces) } ?: runs.values.lastOrNull { !it.held }

    private fun count(done: Int, total: Int) = AppText.s(R.string.run_of, Actions.formatCount(done.toLong()), Actions.formatCount(total.toLong()))

    private fun add(text: String) {
        lines.addLast(Line(System.currentTimeMillis(), text))
        while (lines.size > KEPT) lines.removeFirst()
    }

    private fun now(context: Context) = File(context.filesDir, "run_now")

    private const val KEPT = 60
    private const val SHOWN = 8
    private const val SHOW_MS = 1000L
    private const val FORGET_MS = 10 * 60 * 1000L
}
