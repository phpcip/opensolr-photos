package com.opensolr.photos.storage

import android.content.Context
import android.provider.MediaStore
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import com.opensolr.photos.data.PhotoCache
import com.opensolr.photos.media.LocalPhoto
import com.opensolr.photos.media.MediaScanner
import com.opensolr.photos.media.ScanOptions

/**
 * Which documents of the index have their file on this phone, and under which MediaStore id right now. The id
 * is asked of the phone by the file's path every time, never trusted from what was written earlier: another
 * phone's id, or the id of a copy that is gone, must never be opened. Rebuilt at start, after a sync and before
 * and after a storage run.
 */
object LocalFiles {

    /** document id -> this phone's MediaStore id of its file */
    val ids = mutableStateMapOf<String, Long>()

    /** False until the first build: nothing is called absent before the phone was looked at. */
    val ready = mutableStateOf(false)

    private val lock = Any()

    // what the last full build was made from; null: build again
    @Volatile private var builtFrom: Long? = null

    /** The clone's files and this phone's files as the last full build saw them: the same number, nothing for the backup to do. */
    @Volatile var stateStamp: Long = 0L
        private set

    fun has(id: String): Boolean = ids.containsKey(id)

    fun mediaId(id: String): Long? = ids[id]

    fun add(found: Map<String, Long>) {
        builtFrom = null
        found.forEach { (k, v) -> ids[k] = v }
    }

    fun remove(id: String) {
        builtFrom = null
        ids.remove(id)
    }

    private val copySuffix = Regex("^(.*) \\(\\d+\\)(\\.[^./]+)$")

    private fun mix(value: Long): Long {
        var z = value + -7046029254386353131L
        z = (z xor (z ushr 30)) * -4658895280553007687L
        z = (z xor (z ushr 27)) * -7723592293110705685L
        return z xor (z ushr 31)
    }

    private fun stampOf(id: String, vararg parts: Long): Long {
        var h = mix(id.hashCode().toLong())
        parts.forEach { h = mix(h xor it) }
        return h
    }

    /** [scanned]: the synced folders when the caller has just read them. */
    fun refresh(context: Context, scanned: Map<String, LocalPhoto>? = null) {
        synchronized(lock) {
            val cache = PhotoCache.of(context)
            val prefs = com.opensolr.photos.data.AppPrefs(context)
            val generation = MediaScanner.generation(context)
            val present = HashMap<String, Long>()
            val synced = scanned ?: MediaScanner.scan(context, prefs.folders, cache.aliases(), ScanOptions.of(context))
            synced?.values?.forEach { present[it.id] = it.mediaId }
            val all = cache.docFiles()
            // asked of Android once for the whole walk, never once per document
            val anyFolder = StorageEngine.anyFolder()
            // the inputs of the build, order-free: when none changed since the last build, its answer stands
            var inputs = mix(generation) xor mix(prefs.folders.sorted().joinToString("\u0001").hashCode().toLong()) xor (if (anyFolder) 1L else 2L)
            var inputSum = 0L
            present.forEach { (id, mid) -> inputSum += stampOf(id, 1L, mid) }
            all.forEach { (id, d) -> inputSum += stampOf(id, 2L, d.mediaId, d.path.hashCode().toLong(), d.size, d.remotePath?.hashCode()?.toLong() ?: -1L, d.remoteBytes) }
            inputs = mix(inputs xor inputSum xor all.size.toLong() xor (present.size.toLong() shl 32))
            if (generation >= 0 && synced != null && ready.value && builtFrom == inputs) return
            val docs = all.filterKeys { it !in present }
            // where the file can be: the path the clone has, the same without a " (n)", and where a restore writes it
            fun places(d: PhotoCache.DocFile): List<String> {
                val out = ArrayList<String>(3)
                if (d.path.isNotEmpty() && !d.path.contains("/files/cloud/")) {
                    out += d.path
                    copySuffix.matchEntire(d.path)?.let { m -> out += m.groupValues[1] + m.groupValues[2] }
                }
                d.remotePath?.let { out += StorageEngine.placedPaths(it, anyFolder) }
                return out
            }
            val placesOf = HashMap<String, List<String>>(docs.size * 2)
            val wanted = HashSet<String>()
            docs.forEach { (id, d) -> places(d).also { placesOf[id] = it; wanted += it } }
            val (files, whole) = filesByPath(context, wanted)
            val fixes = ArrayList<Triple<String, Long, String>>()
            val restored = ArrayList<Triple<String, String, String>>()
            docs.forEach { (id, d) ->
                // the same file: a path it can be at, and its size (a different photo of the same name is not it)
                val found = placesOf[id].orEmpty().firstNotNullOfOrNull { path ->
                    files[path]?.takeIf { f -> d.size <= 0 || f.second == d.size || f.second == d.remoteBytes }?.let { path to it.first }
                } ?: return@forEach
                present[id] = found.second
                // found where a restore writes it: the file is this item's from now on for the sync too, never a new photo
                if (found.first != d.path && d.remotePath != null && placesOf[id].orEmpty().indexOf(found.first) >= 0) restored += Triple(id, found.first, d.remotePath)
                // the clone follows the file it really is now
                if (found.second != d.mediaId || found.first != d.path) fixes += Triple(id, found.second, found.first)
            }
            var fixed = true
            restored.forEach { (id, path, own) ->
                val here = path.removePrefix(StorageEngine.sharedRoot + "/")
                val fileId = MediaScanner.photoId(MediaScanner.folderKey(here.substringBeforeLast('/', "")) + here.substringAfterLast('/'))
                // a photo or a clip is known by its own path; the pages of a PDF are settled by the sync
                val ownId = MediaScanner.photoId(MediaScanner.folderKey(own.substringBeforeLast('/', "")) + own.substringAfterLast('/'))
                val size = files[path]?.second ?: 0L
                if ((ownId == id || StorageEngine.isMarkedFor(own.substringAfterLast('/'), id)) && fileId != id && fileId !in all && size > 0 && size == all[id]?.remoteBytes) runCatching { cache.putAlias(fileId, id) }
            }
            fixes.forEach { (id, mid, path) -> if (runCatching { cache.relocateDoc(id, mid, path) }.isFailure) fixed = false }
            // only what changed, added in one write: a write per file into the screen's state costs seconds on a big library
            ids.keys.filter { it !in present }.forEach { ids.remove(it) }
            val changed = present.filter { (k, v) -> ids[k] != v }
            if (changed.isNotEmpty()) ids.putAll(changed)
            ready.value = true
            // the stamp of what this build leaves: the clone with its fixes written, and every file found here
            var after = 0L
            val fixOf = fixes.associateBy { it.first }
            all.forEach { (id, d) ->
                val fix = fixOf[id]
                after += stampOf(id, 2L, fix?.second ?: d.mediaId, (fix?.third ?: d.path).hashCode().toLong(), d.size, d.remotePath?.hashCode()?.toLong() ?: -1L, d.remoteBytes)
            }
            var found = 0L
            present.forEach { (id, mid) -> found += stampOf(id, 3L, mid) }
            stateStamp = mix(after xor found xor all.size.toLong() xor (present.size.toLong() shl 32))
            // the next call is answered from here only when the clone it reads is the one this build left; never after a failed read
            builtFrom = if (generation >= 0 && synced != null && whole && fixed && fixes.isEmpty()) inputs else null
        }
    }

    /** path -> (current MediaStore id, size), for every kind of file, in chunks. */
    @Suppress("DEPRECATION")
    private fun filesByPath(context: Context, paths: Collection<String>): Pair<Map<String, Pair<Long, Long>>, Boolean> {
        val out = HashMap<String, Pair<Long, Long>>()
        var whole = true
        paths.chunked(400).forEach { batch ->
            val marks = batch.joinToString(",") { "?" }
            val answered = runCatching {
                context.contentResolver.query(MediaStore.Files.getContentUri("external"), arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DATA, MediaStore.MediaColumns.SIZE),
                    "${MediaStore.MediaColumns.DATA} IN ($marks)", batch.toTypedArray(), null)?.use { c ->
                    while (c.moveToNext()) out[c.getString(1)] = c.getLong(0) to c.getLong(2)
                } != null
            }.getOrDefault(false)
            if (!answered) whole = false
        }
        return out to whole
    }
}
