package com.opensolr.photos.ui

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.withResumed
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.opensolr.photos.AppText
import com.opensolr.photos.R
import com.opensolr.photos.data.AppPrefs
import com.opensolr.photos.data.PhotoCache
import com.opensolr.photos.media.Kind
import com.opensolr.photos.media.MediaScanner
import com.opensolr.photos.media.PhotoReader
import com.opensolr.photos.search.PhotoHit
import com.opensolr.photos.storage.Backend
import com.opensolr.photos.storage.CloudFiles
import com.opensolr.photos.storage.Layout
import com.opensolr.photos.storage.NotFoundException
import com.opensolr.photos.ui.screens.absentHere
import com.opensolr.photos.ui.theme.LocalPalette
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.util.concurrent.atomic.AtomicInteger

/** Where one item of a share stands. */
internal enum class ShareState { WAIT, FETCH, MAKE, DONE, FAIL }

/** What the dialog draws of one item, taken from its [ShareItem] a few times a second. */
internal data class ShareSnap(val state: ShareState, val got: Long, val total: Long, val attempt: Int, val pausing: Boolean, val why: String)

/** One item on its way to being shared; written off the main thread, read through [snap]. */
internal class ShareItem(val hit: PhotoHit) {
    @Volatile var state = ShareState.WAIT
    @Volatile var got = 0L
    @Volatile var total = 0L
    @Volatile var attempt = 0
    @Volatile var pausing = false
    @Volatile var movedAt = 0L
    @Volatile var why = ""
    @Volatile var uri: Uri? = null
    /** The file on this phone, when it is here. */
    var local: Uri? = null
    /** Its row in the backup, when only the backup has it. */
    var remote: PhotoCache.Remote? = null
    /** Something had to be done for it: it counts in the overall progress. */
    var work = false

    fun snap() = ShareSnap(state, got, total, attempt, pausing, why)
}

/**
 * The files of a share made ready: one on this phone goes as it is, one only the backup has is brought from there
 * at full size, and with [small] every photo becomes a 1024 px copy. Everything made is in the app's cache.
 */
internal class SharePrep(private val context: Context, hits: List<PhotoHit>, val small: Boolean) {

    val items: List<ShareItem> = hits.map { ShareItem(it) }
    private val dir = File(context.cacheDir, Actions.SHARE_DIR)
    private val authority = context.packageName + ".share"

    private fun shrinks(item: ShareItem) = small && item.hit.mediaKind == Kind.PHOTO

    /** Where each file is. True when every one is at hand and nothing has to be made or brought. */
    suspend fun locate(): Boolean = withContext(Dispatchers.IO) {
        val prefs = AppPrefs(context)
        val cache = PhotoCache.of(context)
        val here = items.filter { !CloudFiles.has(it.hit.id) && !absentHere(it.hit) }
        val uris = Actions.contentUrisByHit(context, here.map { it.hit })
        for (item in items) {
            val hit = item.hit
            val uri = uris[hit.id]
            if (uri != null) {
                item.local = uri
                if (shrinks(item)) item.work = true
                else { item.uri = uri; item.total = hit.sizeBytes; item.got = hit.sizeBytes; item.state = ShareState.DONE }
                continue
            }
            item.work = true
            val held = if (prefs.storage == null) null else cache.remote(hit.id) ?: hit.parentId?.let { cache.remote(it) ?: cache.remote(MediaScanner.pageId(it, 1)) }
            if (held == null) fail(item, R.string.sp_not_found)
            else { item.remote = held; item.total = held.bytes.takeIf { it > 0 } ?: hit.sizeBytes }
        }
        val ready = items.all { it.state == ShareState.DONE }
        if (!ready) { dir.deleteRecursively(); dir.mkdirs() }
        ready
    }

    /** Every waiting item made ready, a few at a time; returns when none is left waiting. */
    suspend fun run() = coroutineScope {
        val next = AtomicInteger(0)
        repeat(AT_ONCE) {
            launch(Dispatchers.IO) {
                while (true) {
                    val i = next.getAndIncrement()
                    val item = items.getOrNull(i) ?: break
                    if (item.state == ShareState.WAIT) prepare(i, item)
                }
            }
        }
    }

    private suspend fun prepare(index: Int, item: ShareItem) {
        try {
            val source = item.local ?: Uri.fromFile(bring(index, item) ?: return)
            if (!shrinks(item)) {
                item.uri = androidx.core.content.FileProvider.getUriForFile(context, authority, File(source.path!!))
            } else {
                item.state = ShareState.MAKE
                val copy = File(dir, "photo_" + (index + 1) + ".jpg")
                val made = PhotoReader.shareCopy(context, source, copy, Actions.SHARE_EDGE_PX)
                if (item.local == null) source.path?.let { File(it).delete() }
                if (!made) { fail(item, R.string.sp_unreadable); return }
                item.uri = androidx.core.content.FileProvider.getUriForFile(context, authority, copy)
                item.total = copy.length()
                item.got = item.total
            }
            item.state = ShareState.DONE
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            item.why = e.message ?: e.javaClass.simpleName
            item.state = ShareState.FAIL
        }
    }

    /** The full copy from the backup, in the cache under its own name; null when it could not be had ([ShareItem.why]). */
    private suspend fun bring(index: Int, item: ShareItem): File? {
        val held = item.remote ?: return null
        val prefs = AppPrefs(context)
        val config = prefs.storage
        val home = prefs.connection?.indexName
        if (config == null || home == null) { fail(item, R.string.sp_not_found); return null }
        val path = Layout(config, home).main(held.path.substringBeforeLast('/', "").trim('/'), held.path.substringAfterLast('/'))
        val folder = File(dir, (index + 1).toString()).apply { mkdirs() }
        val file = File(folder, held.path.substringAfterLast('/').ifBlank { item.hit.id })
        for (attempt in 1..TRIES) {
            if (item.total > 0 && dir.usableSpace < item.total + SPARE_BYTES) { fail(item, R.string.sp_no_space); return null }
            item.got = 0; item.attempt = attempt; item.pausing = false
            item.movedAt = android.os.SystemClock.elapsedRealtime()
            item.state = ShareState.FETCH
            val part = File(folder, ".part$attempt")
            val sink = CountingSink(part, item)
            // on its own: a read that hangs is left behind, never waited for
            val read = attempts.async {
                try {
                    sink.use { out -> Backend.open(config).use { it.get(path, out) } }
                } finally {
                    if (sink.dead) part.delete()
                }
            }
            try {
                while (read.isActive) {
                    withTimeoutOrNull(1000) { read.join() }
                    if (read.isActive && android.os.SystemClock.elapsedRealtime() - item.movedAt > STALL_MS) throw StalledException()
                }
                read.await()
                if (part.length() <= 0L) throw IOException(AppText.s(R.string.sp_dropped))
                if (!part.renameTo(file)) throw IOException(AppText.s(R.string.sp_unreadable))
                item.total = file.length(); item.got = item.total
                return file
            } catch (e: CancellationException) {
                sink.dead = true
                part.delete()
                throw e
            } catch (e: Exception) {
                sink.dead = true
                part.delete()
                if (e is NotFoundException) { fail(item, R.string.sp_not_found); return null }
                item.got = 0
                item.why = when (e) {
                    is StalledException -> AppText.s(R.string.sp_stalled)
                    is IOException -> AppText.s(R.string.sp_dropped)
                    else -> e.message ?: e.javaClass.simpleName
                }
                if (attempt == TRIES) { item.state = ShareState.FAIL; return null }
                item.pausing = true
                delay(1500L * attempt)
            }
        }
        return null
    }

    private fun fail(item: ShareItem, why: Int) {
        item.why = AppText.s(why)
        item.state = ShareState.FAIL
    }

    /** The items that failed wait again. */
    fun again() = items.filter { it.state == ShareState.FAIL && (it.remote != null || it.local != null) }.forEach { it.got = 0; it.pausing = false; it.attempt = 0; it.state = ShareState.WAIT }

    /** The 720 px copies this phone keeps of the ones that failed. */
    fun copiesOfFailed(): List<ShareItem> = items.filter { it.state == ShareState.FAIL && it.hit.mediaKind == Kind.PHOTO && CloudFiles.model(context, it.hit.id)?.isFile == true }

    fun useCopies() = copiesOfFailed().forEach { item ->
        val file = CloudFiles.file(context, item.hit.id)
        item.uri = androidx.core.content.FileProvider.getUriForFile(context, authority, file)
        item.total = file.length(); item.got = item.total
        item.state = ShareState.DONE
    }

    /** The share sheet with everything that is ready; false when Android refused that many files at once. */
    fun send(): Boolean {
        val ready = items.filter { it.state == ShareState.DONE && it.uri != null }
        return Actions.shareReady(context, ready.map { it.hit }, ready.mapNotNull { it.uri })
    }

    private class StalledException : Exception()

    private class CountingSink(file: File, private val item: ShareItem) : OutputStream() {
        private val out = java.io.FileOutputStream(file)
        @Volatile var dead = false

        override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)

        override fun write(b: ByteArray, off: Int, len: Int) {
            if (dead) throw IOException("left")
            out.write(b, off, len)
            item.got += len
            item.movedAt = android.os.SystemClock.elapsedRealtime()
        }

        override fun flush() = out.flush()
        override fun close() = out.close()
    }

    companion object {
        const val TRIES = 3
        private const val AT_ONCE = 3
        private const val STALL_MS = 30_000L
        private const val SPARE_BYTES = 50L * 1024 * 1024
        private val attempts = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}

private enum class SharePhase { PREPARING, HANDING, PARTIAL, REFUSED }

/** The overall progress of a share and how fast it goes. */
private data class ShareTotals(val percent: Int, val done: Int, val failed: Int, val got: Long, val total: Long)

private fun totalsOf(items: List<ShareItem>, snaps: List<ShareSnap>, small: Boolean): ShareTotals {
    var weight = 0.0
    var part = 0.0
    var got = 0L
    var total = 0L
    items.forEachIndexed { i, item ->
        val s = snaps[i]
        if (!item.work || s.state == ShareState.FAIL) return@forEachIndexed
        val fetched = item.remote != null
        val size = if (fetched) (item.remote?.bytes ?: 0L).coerceAtLeast(MADE_WEIGHT) else MADE_WEIGHT
        weight += size
        part += size * when (s.state) {
            ShareState.DONE -> 1.0
            ShareState.MAKE -> if (fetched) 0.95 else 0.4
            ShareState.FETCH -> if (s.total > 0) (s.got.toDouble() / s.total).coerceIn(0.0, 1.0) * (if (small) 0.95 else 1.0) else 0.0
            else -> 0.0
        }
        if (fetched && !small) { got += s.got; total += s.total }
    }
    val done = snaps.count { it.state == ShareState.DONE }
    val failed = snaps.count { it.state == ShareState.FAIL }
    val percent = when {
        weight <= 0.0 -> if (done > 0) 100 else 0
        done + failed == snaps.size -> 100
        else -> (part / weight * 100).toInt().coerceIn(0, 99)
    }
    return ShareTotals(percent, done, failed, got, total)
}

private const val MADE_WEIGHT = 1_000_000L

/**
 * The files being made ready: the overall progress on top, every item with its own below, then the share sheet
 * opens by itself. What failed says why and can be tried again, left out, or sent as a link ([onLink]).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SharePrepareDialog(prep: SharePrep, fullScreen: Boolean, onLink: (() -> Unit)?, onDismiss: () -> Unit) {
    val p = LocalPalette.current
    val scope = rememberCoroutineScope()
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    var phase by remember { mutableStateOf(SharePhase.PREPARING) }
    var round by remember { mutableIntStateOf(0) }
    var snaps by remember { mutableStateOf(prep.items.map { it.snap() }) }
    var pace by remember { mutableStateOf(0L) }
    var top by remember { mutableIntStateOf(0) }
    val totals = remember(snaps) { totalsOf(prep.items, snaps, prep.small) }

    suspend fun hand() {
        phase = SharePhase.HANDING
        // the share sheet opens only over an app in front: left meanwhile, it opens on the return
        lifecycle.withResumed { }
        val sent = withContext(Dispatchers.IO) { prep.send() }
        if (sent) onDismiss() else phase = SharePhase.REFUSED
    }

    LaunchedEffect(round) {
        phase = SharePhase.PREPARING
        val ticker = launch {
            val samples = ArrayDeque<Pair<Long, Long>>()
            while (true) {
                snaps = prep.items.map { it.snap() }
                val now = android.os.SystemClock.elapsedRealtime()
                val got = totalsOf(prep.items, snaps, small = false).got
                if (samples.isNotEmpty() && got < samples.last().second) samples.clear()
                samples.addLast(now to got)
                while (samples.size > 1 && now - samples.first().first > PACE_MS) samples.removeFirst()
                val span = now - samples.first().first
                pace = if (span >= 1000) (got - samples.first().second) * 1000 / span else 0L
                delay(200)
            }
        }
        prep.run()
        ticker.cancel()
        snaps = prep.items.map { it.snap() }
        if (snaps.any { it.state == ShareState.FAIL }) phase = SharePhase.PARTIAL else hand()
    }
    LaunchedEffect(totals.percent) { top = maxOf(top, totals.percent) }

    val busy = phase == SharePhase.PREPARING || phase == SharePhase.HANDING
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)) {
        KeyboardBack()
        if (fullScreen) HideStatusBar()
        // the screen stays on while files are on their way
        val view = LocalView.current
        DisposableEffect(view, busy) {
            view.keepScreenOn = busy
            onDispose { view.keepScreenOn = false }
        }
        Column(
            Modifier
                .padding(16.dp)
                .widthIn(max = 680.dp)
                .fillMaxWidth()
                .heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.88f).dp)
                .clip(PanelCorner)
                .background(p.paper)
                .border(1.dp, p.hairline, PanelCorner)
                .padding(20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(when (phase) {
                        SharePhase.PREPARING -> R.string.sp_title
                        SharePhase.HANDING -> R.string.sp_ready_title
                        SharePhase.PARTIAL -> R.string.sp_partial_title
                        SharePhase.REFUSED -> R.string.sp_refused_title
                    }),
                    style = MaterialTheme.typography.titleLarge, color = p.ink, modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(12.dp))
                Text("$top%", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = p.accent, maxLines = 1, softWrap = false)
            }
            Spacer(Modifier.height(10.dp))
            Bar(top / 100f, 12)
            Spacer(Modifier.height(8.dp))
            Text(factsOf(totals, prep.items.size, if (phase == SharePhase.PREPARING) pace else 0L), style = MaterialTheme.typography.bodyMedium, color = p.muted)
            if (phase == SharePhase.REFUSED) {
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.sp_refused_text), style = MaterialTheme.typography.bodyMedium, color = p.ink)
            }
            Spacer(Modifier.height(14.dp))
            ShareRows(prep.items, snaps, Modifier.weight(1f, fill = false))
            Spacer(Modifier.height(16.dp))
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GhostButton(stringResource(R.string.cancel), onClick = onDismiss)
                if (onLink != null && phase != SharePhase.HANDING) GhostButton(stringResource(R.string.sl_copy_link), onClick = onLink)
                if (phase == SharePhase.PARTIAL) {
                    if (prep.items.any { it.state == ShareState.FAIL && (it.remote != null || it.local != null) }) {
                        GhostButton(stringResource(R.string.sp_retry), onClick = { prep.again(); top = 0; round++ })
                    }
                    val copies = remember(snaps) { prep.copiesOfFailed().size }
                    if (copies > 0) GhostButton(stringResource(R.string.sp_send_copies), onClick = {
                        scope.launch {
                            withContext(Dispatchers.IO) { prep.useCopies() }
                            snaps = prep.items.map { it.snap() }
                            hand()
                        }
                    })
                    if (totals.done > 0) AccentButton(stringResource(R.string.sp_send_ready, Actions.formatCount(totals.done.toLong())), onClick = { scope.launch { hand() } })
                }
            }
        }
    }
}

@Composable
private fun factsOf(t: ShareTotals, count: Int, pace: Long): String {
    val parts = ArrayList<String>()
    parts += stringResource(R.string.sp_count, Actions.formatCount(t.done.toLong()), Actions.formatCount(count.toLong()))
    if (t.failed > 0) parts += stringResource(R.string.sp_failed, Actions.formatCount(t.failed.toLong()))
    if (t.total > 0 && t.got > 0) parts += stringResource(R.string.sp_of, Actions.formatFileSize(t.got), Actions.formatFileSize(t.total))
    if (pace > 0) {
        parts += Actions.formatFileSize(pace) + "/s"
        val seconds = (t.total - t.got) / pace
        if (t.total > t.got) parts += stringResource(R.string.sp_left, if (seconds < 60) "${seconds + 1} s" else "${(seconds + 59) / 60} min")
    }
    return parts.joinToString("  ·  ")
}

@Composable
private fun ShareRows(items: List<ShareItem>, snaps: List<ShareSnap>, modifier: Modifier) {
    val p = LocalPalette.current
    val list = rememberLazyListState()
    val dragged by list.interactionSource.collectIsDraggedAsState()
    var touched by remember { mutableStateOf(false) }
    LaunchedEffect(dragged) { if (dragged) touched = true }
    // the list follows the work until it is moved by hand
    val current = snaps.indexOfFirst { it.state == ShareState.FETCH || it.state == ShareState.MAKE }
    LaunchedEffect(current) { if (current >= 0 && !touched) list.animateScrollToItem(current) }
    LazyColumn(modifier.fillMaxWidth().clip(PanelCorner).border(1.dp, p.hairline, PanelCorner), state = list) {
        itemsIndexed(items, key = { _, item -> item.hit.id }) { i, item ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(p.hairline))
            ShareRow(item, snaps[i])
        }
    }
}

@Composable
private fun ShareRow(item: ShareItem, s: ShareSnap) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val hit = item.hit
    val part = if (s.total > 0) (s.got.toFloat() / s.total).coerceIn(0f, 1f) else 0f
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (s.state == ShareState.FETCH || s.state == ShareState.MAKE) p.band else p.paper)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(52.dp).clip(PanelCorner).background(p.chip), contentAlignment = Alignment.Center) {
            if (absentHere(hit)) {
                Icon(painterResource(if (hit.isVideo) R.drawable.ic_play else if (hit.isPdfPage) R.drawable.ic_pdf else R.drawable.ic_cloud), contentDescription = null, tint = p.muted, modifier = Modifier.size(24.dp))
            } else {
                val request = remember(hit.id) { ImageRequest.Builder(context).data(Images.model(context, hit)).size(160).setParameter("bytes", hit.sizeBytes).build() }
                AsyncImage(model = request, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(hit.fileName.ifBlank { hit.id }, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = p.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            when {
                s.state == ShareState.MAKE || (s.state == ShareState.FETCH && (s.got == 0L || s.total <= 0L)) ->
                    LinearProgressIndicator(Modifier.fillMaxWidth().height(5.dp).clip(PanelCorner), color = p.accentFill, trackColor = p.chip)
                else -> Bar(if (s.state == ShareState.DONE) 1f else if (s.state == ShareState.FETCH) part else 0f, 5)
            }
            Text(
                when (s.state) {
                    ShareState.WAIT -> stringResource(R.string.sp_waiting)
                    ShareState.FETCH -> when {
                        s.pausing -> s.why + ". " + stringResource(R.string.sp_again, s.attempt + 1, SharePrep.TRIES)
                        s.got == 0L -> stringResource(R.string.sp_asking)
                        s.total > 0 -> stringResource(R.string.sp_of, Actions.formatFileSize(s.got), Actions.formatFileSize(s.total))
                        else -> Actions.formatFileSize(s.got)
                    }
                    ShareState.MAKE -> stringResource(R.string.sp_making)
                    ShareState.DONE -> listOf(stringResource(R.string.sp_ready), Actions.formatFileSize(s.total)).filter { it.isNotBlank() }.joinToString("  ·  ")
                    ShareState.FAIL -> s.why
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (s.state == ShareState.FAIL) p.ink else p.muted,
            )
        }
        Spacer(Modifier.width(10.dp))
        Box(Modifier.widthIn(min = 40.dp), contentAlignment = Alignment.CenterEnd) {
            when (s.state) {
                ShareState.DONE -> Icon(Icons.Filled.Check, contentDescription = null, tint = p.accent, modifier = Modifier.size(22.dp))
                ShareState.FAIL -> Icon(Icons.Filled.Close, contentDescription = null, tint = p.accent, modifier = Modifier.size(22.dp))
                ShareState.FETCH -> if (s.got > 0 && s.total > 0) Text("${(part * 100).toInt()}%", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = p.accent, textAlign = TextAlign.End, maxLines = 1, softWrap = false)
                else -> Unit
            }
        }
    }
}

@Composable
private fun Bar(part: Float, tall: Int) {
    val p = LocalPalette.current
    Box(Modifier.fillMaxWidth().height(tall.dp).clip(PanelCorner).background(p.chip)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(part.coerceIn(0f, 1f)).background(p.accentFill))
    }
}

private val PanelCorner = RoundedCornerShape(2.dp)
private const val PACE_MS = 5_000L
