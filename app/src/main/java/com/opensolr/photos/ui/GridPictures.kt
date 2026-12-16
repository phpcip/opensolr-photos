package com.opensolr.photos.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.unit.IntSize
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.opensolr.photos.search.PhotoHit
import com.opensolr.photos.storage.CloudFiles
import com.opensolr.photos.ui.screens.GridMotion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/**
 * The pictures of the list: square, at the very size of its cells, so many screens of them stay in memory and one seen
 * is not read again. What is not in memory is read from the small picture on disk by a few threads, the last one asked
 * for first, and a cell that has left takes its request with it.
 */
object GridPictures {

    private const val READERS = 4

    @Volatile private var cache: LruCache<String, Bitmap>? = null

    private fun cache(context: Context): LruCache<String, Bitmap> = cache ?: synchronized(this) {
        cache ?: run {
            val memory = android.app.ActivityManager.MemoryInfo().also { (context.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager).getMemoryInfo(it) }.totalMem
            // a fortieth of the device's memory: some ten screens on a tablet, more on a phone
            object : LruCache<String, Bitmap>((memory / 40).coerceIn(48L shl 20, 320L shl 20).toInt()) {
                override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
            }.also { cache = it }
        }
    }

    /** The app left the screen: most of the pictures go, they are read again in a moment. */
    fun trim() { cache?.let { it.trimToSize(it.maxSize() / 4) } }

    private val main = Handler(Looper.getMainLooper())
    private val heavy = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    class Ask(val key: String, val hit: PhotoHit, val stamp: Long, val edge: Int, val onPicture: (Bitmap?) -> Unit) {
        @Volatile var gone = false
        internal var job: Job? = null
    }

    fun key(hit: PhotoHit, stamp: Long, edge: Int): String =
        hit.id + (if (CloudFiles.has(hit.id)) "c" else "f") + hit.mediaId + "." + hit.sizeBytes + "." + stamp + "." + edge

    fun inMemory(context: Context, key: String): Bitmap? = cache(context).get(key)

    private val waiting = java.util.concurrent.LinkedBlockingDeque<Ask>()
    @Volatile private var app: Context? = null

    fun ask(context: Context, ask: Ask) {
        if (app == null) synchronized(this) { if (app == null) { app = context.applicationContext; repeat(READERS) { n -> Thread({ read() }, "grid-pictures-$n").apply { isDaemon = true; priority = Thread.NORM_PRIORITY - 1 }.start() } } }
        waiting.offerLast(ask)
    }

    fun cancel(ask: Ask) {
        ask.gone = true
        waiting.removeLastOccurrence(ask)
        ask.job?.cancel()
    }

    private fun read() {
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND / 2)
        while (true) {
            val ask = waiting.takeLast()
            if (ask.gone) continue
            val context = app ?: continue
            val light = runCatching { light(context, ask) }.getOrNull()
            if (light != null) answer(context, ask, light)
            else if (!ask.gone) ask.job = heavy.launch {
                // a file that has to be opened, a page drawn, a clip's frame taken: once the list stands still
                if (!ready(context, ask)) snapshotFlow { GridMotion.moving }.first { !it }
                answer(context, ask, runCatching { whole(context, ask) }.getOrNull())
            }
        }
    }

    private fun answer(context: Context, ask: Ask, picture: Bitmap?) {
        if (picture != null) { picture.prepareToDraw(); cache(context).put(ask.key, picture) }
        if (!ask.gone) main.post { if (!ask.gone) ask.onPicture(picture) }
    }

    private fun ready(context: Context, ask: Ask): Boolean = Images.readyNow(context, ask.hit, ask.stamp, Thumbs.LIST_EDGE)

    /** From the small picture on disk, or the small copy of a photo the backend holds; null: the file itself is needed. */
    private fun light(context: Context, ask: Ask): Bitmap? {
        val hit = ask.hit
        if (CloudFiles.has(hit.id)) return Thumbs.ofCopy(context, hit.id)?.let { square(it, ask.edge) }
        if (hit.isVideo || hit.isPdfPage) return null
        return Thumbs.kept(context, "i", hit.uri, hit.sizeBytes, ask.stamp, Thumbs.LIST_EDGE)?.let { square(it, ask.edge) }
            ?: runBlocking { Thumbs.get(context, "i", hit.uri, hit.sizeBytes, ask.stamp, Thumbs.LIST_EDGE) {
                if (android.os.Build.VERSION.SDK_INT < 29) null
                else runCatching { context.contentResolver.loadThumbnail(hit.uri, android.util.Size(Thumbs.LIST_EDGE, Thumbs.LIST_EDGE), null) }.getOrNull()
            } }?.let { square(it, ask.edge) }
    }

    private suspend fun whole(context: Context, ask: Ask): Bitmap? {
        val model = Images.small(context, ask.hit)
        val made = context.imageLoader.execute(
            ImageRequest.Builder(context).data(model).size(Thumbs.LIST_EDGE).allowHardware(false).memoryCachePolicy(CachePolicy.DISABLED).build()
        ).drawable ?: return null
        return square(made.toBitmap(), ask.edge, ours = false)
    }

    /** The middle of [from] at [edge] by [edge]. [ours]: nothing else holds it, so it goes at once. */
    private fun square(from: Bitmap, edge: Int, ours: Boolean = true): Bitmap {
        val side = minOf(from.width, from.height)
        val to = minOf(edge, side)
        val source = if (from.config == Bitmap.Config.HARDWARE) from.copy(Bitmap.Config.ARGB_8888, false) else from
        val out = Bitmap.createBitmap(to, to, Bitmap.Config.ARGB_8888)
        val x = (from.width - side) / 2
        val y = (from.height - side) / 2
        Canvas(out).drawBitmap(source, Rect(x, y, x + side, y + side), Rect(0, 0, to, to), Paint(Paint.FILTER_BITMAP_FLAG))
        if (source !== from) source.recycle()
        if (ours) from.recycle()
        return out
    }
}

/** Draws the picture of [hit] over the whole of what it is on; [onState] is told when there is none to be had, or there is again. */
fun Modifier.gridPicture(hit: PhotoHit, stamp: Long, onState: (failed: Boolean) -> Unit): Modifier = this then GridPictureElement(hit, stamp, onState)

private class GridPictureElement(val hit: PhotoHit, val stamp: Long, val onState: (Boolean) -> Unit) : ModifierNodeElement<GridPictureNode>() {
    private fun same(o: GridPictureElement) = hit.id == o.hit.id && hit.mediaId == o.hit.mediaId && hit.sizeBytes == o.hit.sizeBytes && stamp == o.stamp
    override fun create() = GridPictureNode(hit, stamp, onState)
    override fun update(node: GridPictureNode) = node.become(hit, stamp, onState)
    override fun equals(other: Any?) = other is GridPictureElement && same(other) && onState === other.onState
    override fun hashCode() = hit.id.hashCode()
}

private class GridPictureNode(private var hit: PhotoHit, private var stamp: Long, private var onState: (Boolean) -> Unit) :
    Modifier.Node(), DrawModifierNode, LayoutAwareModifierNode, androidx.compose.ui.node.CompositionLocalConsumerModifierNode {

    private var edge = 0
    private var key: String? = null
    private var picture: androidx.compose.ui.graphics.ImageBitmap? = null
    private var ask: GridPictures.Ask? = null
    private var shownAt = 0L

    fun become(hit: PhotoHit, stamp: Long, onState: (Boolean) -> Unit) {
        this.hit = hit
        this.stamp = stamp
        this.onState = onState
        if (isAttached && edge > 0) load()
    }

    override fun onRemeasured(size: IntSize) {
        val wanted = size.width.coerceIn(1, Thumbs.LIST_EDGE)
        if (wanted == edge && ask == null && picture != null) return
        edge = wanted
        load()
    }

    private fun load() {
        val context = currentValueOf(androidx.compose.ui.platform.LocalContext)
        val wanted = GridPictures.key(hit, stamp, edge)
        if (wanted == key && (picture != null || ask != null)) return
        drop()
        key = wanted
        shownAt = 0L
        GridPictures.inMemory(context, wanted)?.let { picture = it.asImageBitmap(); invalidateDraw(); return }
        picture = null
        invalidateDraw()
        ask = GridPictures.Ask(wanted, hit, stamp, edge) { bitmap ->
            ask = null
            if (!isAttached) return@Ask
            if (bitmap != null) {
                picture = bitmap.asImageBitmap()
                if (!GridMotion.moving) shownAt = System.nanoTime()
                invalidateDraw()
            }
            onState(bitmap == null)
        }.also { GridPictures.ask(context, it) }
    }

    private fun drop() {
        ask?.let { GridPictures.cancel(it) }
        ask = null
    }

    override fun onAttach() { if (edge > 0) load() }

    override fun onDetach() {
        drop()
        picture = null
        key = null
    }

    override fun ContentDrawScope.draw() {
        picture?.let { p ->
            val alpha = if (shownAt == 0L) 1f else ((System.nanoTime() - shownAt) / FADE_NANOS).coerceIn(0f, 1f)
            drawImage(p, srcSize = IntSize(p.width, p.height), dstSize = IntSize(size.width.toInt(), size.height.toInt()), alpha = alpha, filterQuality = FilterQuality.Low)
            if (alpha < 1f) invalidateNext() else shownAt = 0L
        }
        drawContent()
    }

    private fun invalidateNext() {
        android.view.Choreographer.getInstance().postFrameCallback { if (isAttached) invalidateDraw() }
    }

    private companion object { const val FADE_NANOS = 110_000_000f }
}
