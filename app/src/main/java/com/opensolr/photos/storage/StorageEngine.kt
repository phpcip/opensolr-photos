package com.opensolr.photos.storage

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.opensolr.photos.AppText
import com.opensolr.photos.R
import com.opensolr.photos.auth.AuthFlow
import com.opensolr.photos.data.AppPrefs
import com.opensolr.photos.data.PhotoCache
import com.opensolr.photos.data.StorageConfig
import com.opensolr.photos.data.StorageReport
import com.opensolr.photos.media.LocalPhoto
import com.opensolr.photos.media.MediaScanner
import com.opensolr.photos.media.PhotoReader
import com.opensolr.photos.net.OpensolrApi
import com.opensolr.photos.net.SignInRequiredException
import com.opensolr.photos.ui.Actions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.io.File
import java.security.DigestInputStream
import java.security.MessageDigest

/**
 * One run against the index's storage backend: the manifests read, the photos only the backend has brought
 * down as 720 px copies, then the indexed photos on this phone that the backend lacks sent up (the full-size
 * copy or the original, plus the 720 px copy), the manifest of this phone rewritten on the way.
 */
class StorageEngine(private val context: Context) {

    data class Progress(val phase: String, val done: Int, val total: Int, val detail: String = "")

    private val prefs = AppPrefs(context)
    private val api = OpensolrApi()
    private val cache = PhotoCache.of(context)

    private class StoppedException : Exception()
    private class LowBatteryException : Exception()
    private class MeteredException : Exception()

    // gives a waiting sync its turn and comes back when it is done
    private var giveTurn: suspend () -> Unit = {}

    suspend fun run(turn: suspend () -> Unit = {}, onProgress: suspend (Progress) -> Unit): StorageReport {
        giveTurn = turn
        val session = prefs.session ?: return report("sign_in_required")
        val indexName = prefs.connection?.indexName ?: return report("no_index")
        var uploaded = 0
        var restored = 0
        var failed = 0
        var downloaded = 0
        var backend: Backend? = null
        try {
            val config = resolveConfig(session, indexName) ?: return report("no_backend")
            if (!networkAllowed()) throw MeteredException()
            checkBattery()
            onProgress(Progress(AppText.s(R.string.stg_connecting), 0, 0))
            val device = AuthFlow.deviceId(context)
            val layout = Layout(config, indexName)
            backend = Backend.open(config).also { it.connect() }
            val local = MediaScanner.scan(context, prefs.folders, cache.aliases(), com.opensolr.photos.media.ScanOptions.of(context))
                ?: return report("failed", message = AppText.s(R.string.sy_cannot_read))
            val localIds = local.keys

            // what the other phones sent: their manifests are read again as soon as one changed size, so a file another
            // phone backed up is known here on the next run, not a day later
            kotlin.run {
                val sp = context.getSharedPreferences("opensolr_photos", Context.MODE_PRIVATE)
                val known = runCatching { JSONObject(sp.getString("manifest_sizes", "{}") ?: "{}") }.getOrDefault(JSONObject())
                // once: rows earlier versions kept after another device's manifest stopped listing them are swept
                if (!sp.getBoolean("manifest_sweep_3350", false)) {
                    prefs.manifestsReadAt = 0L
                    sp.edit().putBoolean("manifest_sweep_3350", true).apply()
                }
                // one listing gives every manifest with its size
                val sizes = backend.listSizes(layout.home).filterKeys { it.startsWith("manifest-") && it.endsWith(".jsonl") }
                val names = sizes.keys.toList()
                val full = prefs.manifestsReadAt == 0L || System.currentTimeMillis() - prefs.manifestsReadAt > MANIFEST_MAX_AGE_MS
                val own = "manifest-$device.jsonl"
                val changed = if (full) names else names.filter { it != own && sizes[it] != known.optLong(it, -2L) }
                if (changed.isNotEmpty()) {
                    onProgress(Progress(AppText.s(R.string.stg_reading_manifests), 0, 0))
                    readManifests(backend, layout, changed, device) { done, all -> onProgress(Progress(AppText.s(R.string.stg_reading_manifests), done, all)) }
                    sp.edit().putString("manifest_sizes", JSONObject(sizes as Map<*, *>).toString()).apply()
                    if (full) prefs.manifestsReadAt = System.currentTimeMillis()
                }
            }

            // once: the clone read before 3.23.3 lacked the kind of each document (video, PDF page): read again
            val sp = context.getSharedPreferences("opensolr_photos", Context.MODE_PRIVATE)
            if (!sp.getBoolean("clone_kinds_3233", false)) {
                runCatching { com.opensolr.photos.search.EditRepository(context).readDocsIntoCache(cache.cloudIds().toList()) }
                    .onSuccess { sp.edit().putBoolean("clone_kinds_3233", true).apply() }
            }

            // what another phone indexed after this one read the index: its documents into the clone first
            cache.remoteWithoutDoc().takeIf { it.isNotEmpty() }?.let { ids ->
                onProgress(Progress(AppText.s(R.string.stg_reading_manifests), 0, 0))
                runCatching { com.opensolr.photos.search.EditRepository(context).readDocsIntoCache(ids) { done, all -> onProgress(Progress(AppText.s(R.string.stg_reading_manifests), done, all)) } }
            }

            removeDeletedFiles(backend, layout, device, onProgress)

            // a run cut short (reinstall, killed app) can leave a half-written file pending in MediaStore: it goes
            onProgress(Progress(AppText.s(R.string.stg_checking), 0, 0))
            dropPendingWrites()
            dropOwnDuplicates()
            dropBackedUpCopies()
            // whatever runs cut short left behind on this phone
            Residue.sweep(context)

            // videos and PDF pages an older version brought back as pictures come back as their files
            // a file comes down on its own only where this phone can tell whether it is already here: a PDF another
            // app (or an earlier install) wrote is hidden without access to every file, a clip without the clips
            // permission. Where it cannot tell, the item stays a 720 px copy and Download brings the file when asked.
            val clipFiles = anyFolder() || seesClips()
            val pageFiles = anyFolder()
            val oldCopies = cache.cloudVideosAndPages(clipFiles, pageFiles)
            oldCopies.forEach { id -> cache.removeCloud(id); CloudFiles.remove(context, id) }

            // the whole backed-up library is this phone's, whatever folders it syncs: hidden photos come back
            if (cache.unparkBackedUp() > 0) prefs.cloneComplete = true

            // originals asked for in bulk (before a change or a clear) come down first
            if (prefs.downloadAllOriginals) {
                val left = cache.cloudOnlyTotals().first.toInt()
                // the count goes on from the runs before this one: so many asked for, so many here
                val total = maxOf(prefs.downloadTotal, left)
                prefs.downloadTotal = total
                val here = total - left
                var done = 0
                var notThere = 0
                onProgress(Progress(AppText.s(R.string.stg_downloading_originals), here, total))
                var after = ""
                while (true) {
                    val batch = cache.cloudOnlyIds(BATCH, after)
                    if (batch.isEmpty()) break
                    after = batch.last()
                    // the pages of one PDF share their file: they go down in one lane, the file once
                    inLanes(batch, { cache.remote(it)?.path ?: it }) { id ->
                        guard()
                        onProgress(Progress(AppText.s(R.string.stg_downloading_originals), here + done, total, cache.remote(id)?.path.orEmpty().substringAfterLast('/')))
                        val ok = try {
                            patiently { downloadOriginal(backend, layout, id, ofRun = true) }
                            true
                        } catch (e: NotFoundException) {
                            // the full copy is not up there: the 720p copy stays, nothing is removed on a miss
                            false
                        }
                        tally.withLock {
                            if (ok) { done++; downloaded++ } else { notThere++; failed++ }
                            prefs.downloadDone = here + done
                            onProgress(Progress(AppText.s(R.string.stg_downloading_originals), here + done, total))
                        }
                    }
                    if (batch.size < BATCH) break
                }
                // a run cut short (Wi-Fi, battery) leaves the request on, Stop takes it off: the next run carries on. It is over only
                // when every one of them is here, but for those the backend turned out not to have.
                val stillOut = cache.cloudOnlyTotals().first.toInt()
                prefs.downloadDone = total - minOf(stillOut, total)
                if (stillOut <= notThere) prefs.downloadAllOriginals = false
            }

            // restore: the photos in the backend that this phone has no file for
            val cloudDir = CloudFiles.dir(context)
            // which documents have their file here, in whatever folder an earlier run wrote it: never brought twice
            LocalFiles.refresh(context, local)
            val toRestore = cache.restorePendingCount { id -> id !in localIds && !LocalFiles.has(id) }
            // walked by date with a cursor, so files already here never hold back the ones after them
            var afterTaken = Long.MAX_VALUE
            var afterId = "\uffff"
            while (true) {
                val page = cache.restoreCandidates(BATCH, afterTaken, afterId)
                if (page.isEmpty()) break
                afterTaken = page.last().second
                afterId = page.last().first.id
                // several at once: the same requests, one per photo, made side by side; a PDF's pages share one lane
                inLanes(page.map { it.first }, { it.path.ifBlank { it.id } }) { remote ->
                    // on this phone already, or a page of a PDF whose file just came down with an earlier page
                    // a clip brought back earlier without its picture: the backend's picture is fetched, nothing drawn here
                    if (remote.id !in localIds && LocalFiles.has(remote.id) && !ClipThumbs.has(context, remote.id) &&
                        cache.doc(remote.id)?.json?.let { runCatching { JSONObject(it).optString("kind_s") }.getOrNull() } == "video") {
                        guard()
                        runCatching {
                            val out = java.io.ByteArrayOutputStream()
                            backend.get(layout.restoreCopy(remote.id), out)
                            if (out.size() > 0) ClipThumbs.save(context, remote.id, out.toByteArray())
                        }
                    }
                    if (remote.id in localIds || remote.id in missing || LocalFiles.has(remote.id)) return@inLanes
                    guard()
                    onProgress(Progress(AppText.s(R.string.stg_restoring), restored + failed, maxOf(toRestore, restored + failed), remote.path.substringAfterLast('/')))
                    // videos and PDFs come back as the original file; photos as 720 px copies
                    val doc = cache.doc(remote.id)?.json?.let { runCatching { JSONObject(it) }.getOrNull() }
                    val kind = doc?.optString("kind_s").orEmpty()
                    if ((kind == "video" && clipFiles) || (kind == "pdf_page" && pageFiles)) {
                        val ok = try {
                            downloadOriginal(backend, layout, remote.id, ofRun = true)
                            true
                        } catch (e: NotFoundException) {
                            missing += remote.id
                            false
                        }
                        tally.withLock {
                            if (ok) restored++ else failed++
                            onProgress(Progress(AppText.s(R.string.stg_restoring), restored + failed, maxOf(toRestore, restored + failed)))
                        }
                        return@inLanes
                    }
                    val target = File(cloudDir, remote.id + ".jpg")
                    val tmp = File(cloudDir, remote.id + ".part")
                    val ok = try {
                        tmp.outputStream().use { backend.get(layout.restoreCopy(remote.id), it) }
                        if (!tmp.renameTo(target)) throw BackendException("cannot write")
                        cache.putCloud(remote.id, remote.bytes)
                        // its small picture for the list, so no scroll has to open the copy
                        com.opensolr.photos.ui.Thumbs.dropCopy(context, remote.id)
                        com.opensolr.photos.ui.Thumbs.ofCopy(context, remote.id)?.recycle()
                        CloudFiles.add(remote.id)
                        true
                    } catch (e: NotFoundException) {
                        tmp.delete()
                        // no 720 px copy up there (an older backup): the full copy stands in for it
                        try {
                            tmp.outputStream().use { backend.get(layout.main(remote.path.substringBeforeLast('/', ""), remote.path.substringAfterLast('/')), it) }
                            val shrunk = shrink(tmp, target, RESTORE_EDGE)
                            tmp.delete()
                            if (!shrunk) throw NotFoundException(remote.id)
                            cache.putCloud(remote.id, remote.bytes)
                            CloudFiles.add(remote.id)
                            true
                        } catch (e2: NotFoundException) {
                            tmp.delete()
                            missing += remote.id
                            false
                        }
                    } catch (e: BackendException) {
                        tmp.delete()
                        throw e
                    }
                    tally.withLock {
                        if (ok) restored++ else failed++
                        onProgress(Progress(AppText.s(R.string.stg_restoring), restored + failed, maxOf(toRestore, restored + failed)))
                    }
                }
                if (page.size < BATCH) break
            }

            // photos of this phone already in the backend are not opened again by the backup: the ones the list has no small
            // picture for get it here, the newest first, so no scroll has to open a photo
            val bare = cache.remoteIds().let { held -> local.values.filter { it.kind == com.opensolr.photos.media.Kind.PHOTO && it.id in held && !com.opensolr.photos.ui.Thumbs.hasList(context, it.uri, it.sizeBytes) } }
                .sortedByDescending { it.dateTakenMs.takeIf { ms -> ms > 0 } ?: it.fileDateMs }
            if (bare.isNotEmpty()) {
                val drawing = AppText.s(R.string.stg_small_pictures)
                var drawn = 0
                inLanes(bare, { it.id }) { photo ->
                    guard()
                    com.opensolr.photos.sync.Quiet.heavy {
                        PhotoReader.uprightBitmap(context, photo.uri, 720)?.let { com.opensolr.photos.ui.Thumbs.keep(context, photo.uri, photo.sizeBytes, it); it.recycle() }
                    }
                    tally.withLock { onProgress(Progress(drawing, ++drawn, bare.size, photo.fileName)) }
                }
            }

            // the same for the copies an earlier version brought down
            val plain = cache.cloudIds().filter { !com.opensolr.photos.ui.Thumbs.hasCopy(context, it) }
            if (plain.isNotEmpty()) {
                val drawing = AppText.s(R.string.stg_small_pictures)
                var drawn = 0
                inLanes(plain, { it }) { id ->
                    guard()
                    com.opensolr.photos.sync.Quiet.heavy { com.opensolr.photos.ui.Thumbs.ofCopy(context, id)?.recycle() }
                    tally.withLock { onProgress(Progress(drawing, ++drawn, plain.size)) }
                }
            }

            resendOverwritten(backend, layout, localIds)

            // backup: what is indexed and on this phone but not in the backend yet
            val quality = config.quality
            var toSend = -1
            var sinceManifest = 0
            while (true) {
                val batch = cache.backupCandidates(localIds, BATCH).filter { it.id !in unreadable }
                if (batch.isEmpty()) break
                if (toSend < 0) toSend = cache.backupPendingCount(localIds)
                // several at once; the pages of one PDF share their file and go up in one lane, the file once
                inLanes(batch, { it.folder.trim('/') + "/" + it.fileName }) { item ->
                    guard()
                    val photo = local[item.id] ?: return@inLanes
                    onProgress(Progress(AppText.s(R.string.stg_backing_up), uploaded + failed, maxOf(toSend, uploaded + failed), item.fileName))
                    val ok = try {
                        val changed = Changed.has(context, item.id)
                        val place = backendPath(photo, item)
                        val sent = upload(backend, layout, photo, place, quality, changed)
                        if (changed) {
                            runCatching { backend.delete(layout.webThumb(item.id)) }
                            Changed.done(context, item.id)
                        }
                        cache.putRemote(listOf(PhotoCache.Remote(item.id, device, sent.first, sent.second, place, sent.third, System.currentTimeMillis(), photo.modifiedSec)))
                        Changed.manifestOwed(context, true)
                        true
                    } catch (e: UnreadableException) {
                        unreadable += item.id
                        false
                    }
                    tally.withLock {
                        if (ok) {
                            uploaded++
                            sinceManifest++
                        } else failed++
                        if (sinceManifest >= MANIFEST_EVERY) {
                            writeManifest(backend, layout, device)
                            sinceManifest = 0
                        }
                        onProgress(Progress(AppText.s(R.string.stg_backing_up), uploaded + failed, maxOf(toSend, uploaded + failed)))
                    }
                }
            }
            if (sinceManifest > 0 || Changed.manifestOwed(context)) writeManifest(backend, layout, device)
            // what was moved is up under its new name now: the old one goes
            removeDeletedFiles(backend, layout, device, onProgress)
            return report("ok", uploaded, restored, failed, "", downloaded)
        } catch (e: CancellationException) {
            throw e
        } catch (e: StoppedException) {
            return report("stopped", uploaded, restored, failed, "", downloaded)
        } catch (e: LowBatteryException) {
            return report("waiting_battery", uploaded, restored, failed, "", downloaded)
        } catch (e: MeteredException) {
            return report("waiting_wifi", uploaded, restored, failed, "", downloaded)
        } catch (e: SignInRequiredException) {
            return report("sign_in_required", uploaded, restored, failed, e.message ?: "", downloaded)
        } catch (e: NotFoundException) {
            return report("failed", uploaded, restored, failed, e.message ?: "", downloaded)
        } catch (e: BackendException) {
            return report("failed", uploaded, restored, failed, e.message ?: "", downloaded)
        } catch (e: Exception) {
            return report("failed", uploaded, restored, failed, e.message ?: e.javaClass.simpleName, downloaded)
        } finally {
            runCatching { backend?.close() }
        }
    }

    private val missing: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    private val unreadable: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    // the counts and the progress line, shared by the lanes
    private val tally = kotlinx.coroutines.sync.Mutex()

    /**
     * [items] worked on [LANES] at a time, on the IO threads; those with the same [key] in one lane, one after
     * another, in their order. The first error stops every lane and is thrown here. A sync that waits gets its turn as
     * soon as the files in hand are done, and what is left goes on after it.
     */
    private suspend fun <T> inLanes(items: List<T>, key: (T) -> String, work: suspend (T) -> Unit) {
        var lanes = items.groupBy(key).values.toList()
        while (lanes.isNotEmpty()) {
            val now = lanes
            val next = java.util.concurrent.atomic.AtomicInteger(0)
            val left = java.util.concurrent.ConcurrentLinkedQueue<List<T>>()
            kotlinx.coroutines.coroutineScope {
                repeat(minOf(LANES, now.size)) {
                    launch(com.opensolr.photos.sync.Quiet.io) {
                        while (true) {
                            val lane = now.getOrNull(next.getAndIncrement()) ?: break
                            var at = 0
                            while (at < lane.size && !StorageWorker.yieldRequested.get()) {
                                ensureActive()
                                work(lane[at++])
                            }
                            if (at < lane.size) left += lane.subList(at, lane.size)
                        }
                    }
                }
            }
            lanes = left.toList()
            if (StorageWorker.yieldRequested.get()) giveTurn()
        }
    }

    /** A line that drops for a moment does not end a run of thousands of files: the same file is asked for again, twice. */
    private suspend fun patiently(work: () -> Unit) {
        for (wait in listOf(2_000L, 8_000L)) {
            try { return work() } catch (e: NotFoundException) { throw e } catch (e: BackendException) {
                guard()
                kotlinx.coroutines.delay(wait)
            }
        }
        work()
    }

    private class UnreadableException : Exception()

    /** The backend of this index: what this phone holds, else what the account holds (asked at most hourly). */
    private suspend fun resolveConfig(session: com.opensolr.photos.data.Session, indexName: String): StorageConfig? {
        val held = prefs.storage
        if (held != null) {
            if (!prefs.storageSynced) {
                runCatching { api.photosStorageSave(session, indexName, held) }.onSuccess { prefs.storageSynced = true }
            } else {
                // the account decides, every run: another phone changed the backend, or forgot it
                // (a failed question changes nothing; only a clear answer does)
                runCatching { api.photosStorageGet(session, indexName) }.onSuccess { answer ->
                    prefs.storageAskedAt = System.currentTimeMillis()
                    val theirs = answer.first
                    when {
                        theirs == null -> {
                            // forgotten on another phone: forgotten here too; files on this phone stay as they are
                            prefs.storage = null
                            prefs.manifestsReadAt = 0L
                            cache.clearRemote()
                            context.getSharedPreferences("opensolr_photos", Context.MODE_PRIVATE).edit().remove("manifest_sizes").apply()
                        }
                        theirs.updated > held.updated -> {
                            // another backend: what the old one held no longer applies here
                            if (theirs.kind != held.kind || theirs.host != held.host || theirs.fields != held.fields) {
                                cache.clearRemote()
                                prefs.manifestsReadAt = 0L
                                context.getSharedPreferences("opensolr_photos", Context.MODE_PRIVATE).edit().remove("manifest_sizes").apply()
                            }
                            prefs.storage = theirs
                        }
                    }
                }
            }
            return prefs.storage
        }
        val answer = api.photosStorageGet(session, indexName)
        prefs.storageAskedAt = System.currentTimeMillis()
        answer.first?.let {
            prefs.storage = it
            prefs.storageSynced = true
            prefs.manifestsReadAt = 0L
        }
        return answer.first
    }

    /** Every manifest in the index's folder read into the clone, line by line. */
    /** Items deleted on any device: their files in the backend go, and this phone's manifest stops listing them. */
    private suspend fun removeDeletedFiles(backend: Backend, layout: Layout, device: String, onProgress: suspend (Progress) -> Unit) {
        var ownGone = false
        var removed = 0
        while (true) {
            val listed = cache.deletedInRemote(BATCH)
            if (listed.isEmpty()) break
            // a name saved again after its deletion is a new item: its files stay
            val alive = Deletions.revive(context, cache.deletedAmong(listed.map { it.id }))
            val gone = listed.filter { it.id !in alive }
            guard()
            onProgress(Progress(AppText.s(R.string.stg_removing), removed, 0))
            // the batch's small copies and web pictures go together: one request where the backend takes many
            runCatching { backend.deleteMany(gone.flatMap { listOf(layout.restoreCopy(it.id), layout.webThumb(it.id)) }) }
            removed += gone.size
            cache.removeRemote(gone.map { it.id })
            // a PDF's file goes with its last page
            gone.map { it.path }.distinct().filter { !cache.remotePathInUse(it) }
                .map { path -> layout.main(path.substringBeforeLast('/', ""), path.substringAfterLast('/')) }
                .takeIf { it.isNotEmpty() }?.let { paths -> runCatching { backend.deleteMany(paths) } }
            if (gone.any { it.device == device }) ownGone = true
            if (listed.size < BATCH) break
        }
        if (ownGone) writeManifest(backend, layout, device)
    }

    private suspend fun readManifests(backend: Backend, layout: Layout, names: List<String>, own: String, onCount: suspend (Int, Int) -> Unit) {
        val tmp = File.createTempFile("manifest", ".jsonl", context.cacheDir)
        try {
            for ((n, name) in names.withIndex()) {
                onCount(n, names.size)
                val device = name.removePrefix("manifest-").removeSuffix(".jsonl")
                tmp.outputStream().use { backend.get(layout.home + "/" + name, it) }
                val rows = ArrayList<PhotoCache.Remote>(500)
                val listed = HashSet<String>()
                tmp.bufferedReader().useLines { lines ->
                    for (line in lines) {
                        val row = parseLine(line, device) ?: continue
                        rows += row
                        listed += row.id
                        if (rows.size >= 500) {
                            putLive(rows)
                            rows.clear()
                        }
                    }
                }
                putLive(rows)
                // read whole: what another device's manifest stopped listing is no longer held by the backend.
                // This phone's own rows are the source of its manifest, never the other way round.
                if (device != own) cache.keepRemoteOfDevice(device, listed)
            }
        } finally {
            tmp.delete()
        }
    }

    /** Manifest rows; those of deleted items are kept too, so this run removes their files from the backend. */
    private fun putLive(rows: List<PhotoCache.Remote>) {
        if (rows.isNotEmpty()) cache.putRemote(rows)
    }

    private fun parseLine(line: String, device: String): PhotoCache.Remote? {
        val json = runCatching { JSONObject(line) }.getOrNull() ?: return null
        val id = json.optString("id")
        val path = json.optString("path")
        if (!Regex("^[a-f0-9]{32}$").matches(id) || path.isBlank()) return null
        return PhotoCache.Remote(id, device, json.optString("kind").ifBlank { StorageConfig.QUALITY_ORIGINAL }, json.optLong("bytes"), path, json.optString("md5").ifBlank { null }, json.optLong("at"), json.optLong("mod"))
    }

    /** This phone's manifest, rewritten whole from the clone: one line per photo it sent. */
    private fun writeManifest(backend: Backend, layout: Layout, device: String) {
        val tmp = File.createTempFile("manifest", ".jsonl", context.cacheDir)
        // cleared before the rows are read: a row another lane adds meanwhile marks it owed again
        Changed.manifestOwed(context, false)
        try {
            tmp.bufferedWriter().use { out ->
                cache.forEachRemoteOfDevice(device) { r ->
                    out.write(JSONObject().put("id", r.id).put("path", r.path).put("kind", r.kind).put("bytes", r.bytes).put("md5", r.md5 ?: "").put("at", r.at).put("mod", r.modified).toString())
                    out.newLine()
                }
            }
            backend.put(layout.manifest(device), tmp.length()) { tmp.inputStream() }
        } catch (e: Exception) {
            Changed.manifestOwed(context, true)
            throw e
        } finally {
            tmp.delete()
        }
    }

    /** The photo sent up: (kind, bytes of the full copy, md5 of it). */
    // the files sent up in this run: the pages of one PDF share their file, which goes up once
    private val sentFiles = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, String?>>()

    private val placeOf = java.util.concurrent.ConcurrentHashMap<String, String>()

    /**
     * Where a file goes in the backend: its own folder and name. When another item of the library already has them
     * (two phones, two different photos, one name) its name gets the start of its id, so neither is written over the other.
     */
    private fun backendPath(photo: LocalPhoto, item: PhotoCache.ToBackup): String {
        val fileId = photo.parentId ?: photo.id
        return placeOf.getOrPut(fileId) {
            val folder = item.folder.trim('/')
            val own = "$folder/${item.fileName}"
            val named = MediaScanner.photoId(MediaScanner.folderKey(folder) + item.fileName)
            if ((named != fileId && cache.hasItemOf(named)) || heldByAnother(own, photo, fileId)) "$folder/${markedName(item.fileName, fileId)}" else own
        }
    }

    /** Whether the backend keeps at [path] a file that is not [photo]'s: another item, with other bytes. */
    private fun heldByAnother(path: String, photo: LocalPhoto, fileId: String): Boolean {
        var others = cache.remoteAt(path).filter { it.id != photo.id }
        if (others.isEmpty()) return false
        if (photo.kind == com.opensolr.photos.media.Kind.PDF) {
            // the pages of one PDF share its file, the ones it has no more too
            val pages = HashSet<String>()
            for (n in 1..maxOf(photo.pages, PDF_PAGES_LOOKED)) pages += MediaScanner.pageId(fileId, n)
            others = others.filter { it.id !in pages }
            if (others.isEmpty()) return false
        }
        if (others.any { it.bytes != photo.sizeBytes || it.md5 == null }) return true
        val mine = if (photo.kind == com.opensolr.photos.media.Kind.PDF) PhotoReader.fileMd5(context, photo) else PhotoReader.fileMd5(context, photo.uri)
        return others.any { it.md5 != mine }
    }

    /**
     * Two photos an earlier version sent under one name: the backend holds one of them. The other, when its file is on
     * this phone, is taken off the list, so this run sends it again, under a name of its own.
     */
    private fun resendOverwritten(backend: Backend, layout: Layout, localIds: Set<String>) {
        val rows = cache.remoteOverwritten()
        if (rows.isEmpty()) return
        for ((path, held) in rows.groupBy { it.path }) {
            if (held.none { it.id in localIds }) continue
            guard()
            val there = backend.stat(layout.main(path.substringBeforeLast('/', ""), path.substringAfterLast('/'))) ?: 0L
            cache.removeRemote(held.filter { it.bytes != there && it.id in localIds }.map { it.id })
        }
    }

    private fun upload(backend: Backend, layout: Layout, photo: LocalPhoto, place: String, quality: String, changed: Boolean): Triple<String, Long, String?> {
        val mainPath = layout.main(place.substringBeforeLast('/', ""), place.substringAfterLast('/'))
        val resolver = context.contentResolver
        val small = File.createTempFile("restore", ".jpg", context.cacheDir)
        val big = File.createTempFile("main", ".jpg", context.cacheDir)
        try {
            // the restore copy: the photo, a clip's first frame or the page itself, at 720 px
            // a file whose picture cannot be drawn still goes up; its restore copy is the stand-in
            // a clip's kept picture goes up as it is; one made now is kept too
            val isClip = photo.kind == com.opensolr.photos.media.Kind.VIDEO
            val kept = if (isClip && ClipThumbs.has(context, photo.id)) runCatching { ClipThumbs.file(context, photo.id).readBytes() }.getOrNull() else null
            val made = kept ?: PhotoReader.representativeJpeg(context, photo, RESTORE_EDGE)?.also { if (isClip) runCatching { ClipThumbs.save(context, photo.id, it) } }
            val smallBytes = made ?: PhotoReader.placeholderJpeg(photo.kind, 1280)
            small.writeBytes(smallBytes)
            // the picture is at hand: the list's small one is made of it, when this phone has none yet
            if (made != null && photo.kind == com.opensolr.photos.media.Kind.PHOTO && !com.opensolr.photos.ui.Thumbs.hasList(context, photo.uri, photo.sizeBytes)) {
                android.graphics.BitmapFactory.decodeByteArray(made, 0, made.size, android.graphics.BitmapFactory.Options().apply { inSampleSize = 2 })
                    ?.let { picture -> com.opensolr.photos.ui.Thumbs.keep(context, photo.uri, photo.sizeBytes, picture); picture.recycle() }
            }
            val result: Triple<String, Long, String?>
            var held = false
            val already = sentFiles[mainPath]
            if (already != null) {
                result = Triple(StorageConfig.QUALITY_ORIGINAL, already.first, already.second)
            } else if (quality == StorageConfig.QUALITY_1080 && photo.kind == com.opensolr.photos.media.Kind.PHOTO) {
                if (!PhotoReader.shareCopy(context, photo.uri, big, FULL_HD_EDGE)) throw UnreadableException()
                backend.put(mainPath, big.length()) { big.inputStream() }
                result = Triple(StorageConfig.QUALITY_1080, big.length(), md5Of(big))
            } else {
                val size = resolver.openFileDescriptor(photo.uri, "r")?.use { it.statSize } ?: throw UnreadableException()
                if (size <= 0) throw UnreadableException()
                // a file another page of it, an earlier run or another phone holding the very same file already put
                // there, whole, is not sent again; a file that changed on this phone always is
                if (!changed && backend.stat(mainPath) == size) {
                    val md5 = if (photo.kind == com.opensolr.photos.media.Kind.PDF) PhotoReader.fileMd5(context, photo) else PhotoReader.fileMd5(context, photo.uri)
                    result = Triple(StorageConfig.QUALITY_ORIGINAL, size, md5)
                    held = true
                } else {
                    var digest: MessageDigest? = null
                    backend.put(mainPath, size) {
                        val stream = resolver.openInputStream(photo.uri) ?: throw UnreadableException()
                        MessageDigest.getInstance("MD5").let { d -> digest = d; DigestInputStream(stream, d) }
                    }
                    result = Triple(StorageConfig.QUALITY_ORIGINAL, size, digest?.digest()?.joinToString("") { "%02x".format(it) })
                }
                sentFiles[mainPath] = result.second to result.third
            }
            // the 720 px copy too, when the full file was already there with it
            if (!held || (backend.stat(layout.restoreCopy(photo.id)) ?: 0L) <= 0L) backend.put(layout.restoreCopy(photo.id), small.length()) { small.inputStream() }
            return result
        } finally {
            small.delete()
            big.delete()
        }
    }

    private fun md5Of(file: File): String {
        val digest = MessageDigest.getInstance("MD5")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun shrink(source: File, target: File, edge: Int): Boolean =
        runCatching { PhotoReader.shareCopy(context, Uri.fromFile(source), target, edge) }.getOrDefault(false)

    /**
     * The full copy of [id] brought into the phone's photo folders, into the photo's own folder where Android
     * allows it (DCIM, Pictures), else under Pictures with the folder's name; the photo keeps its id either way.
     */
    /** [ofRun]: one of the many a backup run brings down, whose file starts no sync of its own. */
    fun downloadOriginal(backend: Backend, layout: Layout, id: String, ofRun: Boolean = false) {
        val remote = cache.remote(id) ?: throw NotFoundException(id)
        val folder = remote.path.substringBeforeLast('/', "").trim('/')
        val name = remote.path.substringAfterLast('/')
        val mainPath = layout.main(folder, name)
        // one the index no longer lists has no document to say what it is: its name does
        val isClip = cache.doc(id)?.json?.let { runCatching { org.json.JSONObject(it).optString("kind_s") }.getOrNull() }?.let { it == "video" }
            ?: mimeOf(name).startsWith("video/")
        // the size the backend holds: the file already on the phone at that size is used as it is, nothing comes down
        val size = remote.bytes.takeIf { it > 0 } ?: backend.stat(mainPath) ?: throw NotFoundException(mainPath)
        // the md5 is worked out as the bytes come down (a clip is known by its partial hash, read after)
        val digest = if (isClip) null else MessageDigest.getInstance("MD5")
        val written = writeIntoFolders(folder, name, size, ofRun, ownDateOf(remote)) { out ->
            backend.get(mainPath, digest?.let { java.security.DigestOutputStream(out, it) } ?: out)
        }
        // the file's identity as the sync reads it: a clip's partial hash, the md5 of anything else
        val md5 = when {
            isClip -> com.opensolr.photos.media.PartialHash.of(context, written.uri)
            written.fetched && digest != null -> digest.digest().joinToString("") { "%02x".format(it) }
            else -> PhotoReader.fileMd5(context, written.uri)
        }
        val doc = cache.doc(id)?.json?.let { runCatching { JSONObject(it) }.getOrNull() }
        // the item this file is: a page's document, the photo itself; by its name only when the index no longer lists it
        val fileId = doc?.let { it.optString("parent_s").ifBlank { id } } ?: MediaScanner.photoId(MediaScanner.folderKey(folder) + name)
        val newFileId = MediaScanner.photoId(MediaScanner.folderKey(written.folder) + written.name)
        // a PDF: every page of it is back with the file; a photo or clip: the one document
        val pages = if (id != fileId) cache.docIdsOfParent(fileId).ifEmpty { listOf(id) } else listOf(id)
        if (newFileId != fileId) {
            cache.putAlias(newFileId, fileId)
            for (pageId in pages) {
                val n = cache.doc(pageId)?.json?.let { runCatching { org.json.JSONObject(it).optInt("page_i") }.getOrNull() } ?: continue
                if (n > 0) cache.putAlias(MediaScanner.pageId(newFileId, n), pageId)
            }
        }
        LocalFiles.add(pages.associateWith { written.mediaId })
        // a clip keeps the picture the backend holds for it: the grid shows that one, nothing is drawn here
        if (isClip && !ClipThumbs.has(context, id)) {
            runCatching {
                val out = java.io.ByteArrayOutputStream()
                backend.get(layout.restoreCopy(id), out)
                if (out.size() > 0) ClipThumbs.save(context, id, out.toByteArray())
            }
        }
        for (docId in pages) {
            // the file on the phone is now the one the index knows: its size and hash, so the sync reads nothing
            cache.updateDocSize(docId, written.bytes, 0L, md5)
            cache.relocateDoc(docId, written.mediaId, written.absolutePath)
            cache.putPlaced(docId)
            cache.removeCloud(docId)
            CloudFiles.remove(context, docId)
        }
    }

    /**
     * Copies an earlier version wrote twice ("name (1).ext" next to "name.ext", same size, written by this app) are
     * removed: they are the same file. Only this app's own files, never anything else.
     */
    private fun dropOwnDuplicates() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        val resolver = context.contentResolver
        val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        data class Row(val id: Long, val folder: String, val name: String, val size: Long)
        val rows = ArrayList<Row>()
        runCatching {
            resolver.query(collection, arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.RELATIVE_PATH, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.SIZE),
                "${MediaStore.MediaColumns.OWNER_PACKAGE_NAME} = ?", arrayOf(context.packageName), null)?.use { c ->
                while (c.moveToNext()) rows += Row(c.getLong(0), c.getString(1).orEmpty(), c.getString(2).orEmpty(), c.getLong(3))
            }
        }
        val byKey = rows.associateBy { it.folder + "\u0000" + it.name }
        val suffix = Regex("^(.*) \\((\\d+)\\)(\\.[^.]+)?$")
        for (r in rows) {
            val m = suffix.matchEntire(r.name) ?: continue
            val base = m.groupValues[1] + m.groupValues[3]
            val original = byKey[r.folder + "\u0000" + base] ?: continue
            if (original.size == r.size && r.size > 0) runCatching { resolver.delete(android.content.ContentUris.withAppendedId(collection, r.id), null, null) }
        }
        // the same file written into two folders (the folder rule changed between runs): the copy no document
        // points at goes, only when one document's copy is there and both are byte for byte the same
        @Suppress("DEPRECATION")
        val root = android.os.Environment.getExternalStorageDirectory().absolutePath + "/"
        fun pathOf(r: Row) = root + r.folder.trimEnd('/') + "/" + r.name
        val groups = rows.filter { it.size > 0 }.groupBy { it.name to it.size }.values.filter { g -> g.map { it.folder }.distinct().size > 1 }
        if (groups.isEmpty()) return
        val known = cache.docPathsAmong(groups.flatten().map { pathOf(it) })
        for (g in groups) {
            if (g.all { pathOf(it) in known }) continue
            val kept = g.firstOrNull { pathOf(it) in known } ?: continue
            val keptMd5 = PhotoReader.fileMd5(context, android.content.ContentUris.withAppendedId(collection, kept.id)) ?: continue
            for (r in g) {
                if (r === kept || pathOf(r) in known) continue
                val uri = android.content.ContentUris.withAppendedId(collection, r.id)
                if (PhotoReader.fileMd5(context, uri) == keptMd5) runCatching { resolver.delete(uri, null, null) }
            }
        }
    }

    /**
     * "name (1).ext" beside "name.ext", whoever wrote it (an earlier install of this app is another owner to
     * Android): removed when it is byte for byte the file the backend holds for "name.ext" and that file is here.
     * Only where every file can be seen; nothing that is an item of its own is touched.
     */
    private fun dropBackedUpCopies() {
        if (!anyFolder() || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        val resolver = context.contentResolver
        @Suppress("DEPRECATION")
        val root = android.os.Environment.getExternalStorageDirectory().absolutePath.trimEnd('/') + "/"
        data class Row(val folder: String, val name: String, val size: Long)
        val rows = ArrayList<Row>()
        runCatching {
            resolver.query(MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
                arrayOf(MediaStore.MediaColumns.RELATIVE_PATH, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.SIZE),
                "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?", arrayOf("% (%)%"), null)?.use { c ->
                while (c.moveToNext()) rows += Row(c.getString(0).orEmpty(), c.getString(1).orEmpty(), c.getLong(2))
            }
        }
        for (r in rows) {
            if (r.size <= 0) continue
            val folder = MediaScanner.folderKey(r.folder)
            val own = MediaScanner.photoId(folder + r.name)
            // an item of its own (indexed or backed up under this very name) is never a copy
            if (cache.remote(own) != null || cache.remote(MediaScanner.pageId(own, 1)) != null || cache.doc(own) != null || cache.doc(MediaScanner.pageId(own, 1)) != null) continue
            for (origin in MediaScanner.copyOrigins(r.name)) {
                val fileId = MediaScanner.photoId(folder + origin)
                val held = cache.remote(fileId) ?: cache.remote(MediaScanner.pageId(fileId, 1)) ?: continue
                val md5 = held.md5
                if (held.bytes != r.size || md5.isNullOrBlank()) break
                val original = File(root + folder + origin)
                val copy = File(root + folder + r.name)
                if (!original.isFile || original.length() != r.size || !copy.isFile) break
                if (runCatching { md5Of(copy) }.getOrNull() == md5 && runCatching { md5Of(original) }.getOrNull() == md5) {
                    if (copy.delete()) android.media.MediaScannerConnection.scanFile(context, arrayOf(copy.absolutePath), null, null)
                }
                break
            }
        }
    }

    /** This app's files still marked pending in MediaStore (a write cut short) are removed before new ones are written. */
    private fun dropPendingWrites() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val resolver = context.contentResolver
        val args = android.os.Bundle().apply {
            putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_ONLY)
            putString(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION, "${MediaStore.MediaColumns.OWNER_PACKAGE_NAME} = ?")
            putStringArray(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, arrayOf(context.packageName))
        }
        val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        runCatching {
            resolver.query(collection, arrayOf(MediaStore.MediaColumns._ID), args, null)?.use { c ->
                while (c.moveToNext()) runCatching { resolver.delete(android.content.ContentUris.withAppendedId(collection, c.getLong(0)), null, null) }
            }
        }
    }

    /** Where the file landed; [fetched]: it came down in this call (false: the same file was already there). */
    private data class Written(val folder: String, val name: String, val mediaId: Long, val absolutePath: String, val bytes: Long, val fetched: Boolean, val uri: Uri)

    /**
     * The file of [folder]/[name], [size] bytes, in the phone's folders: the same file already there is used as it
     * is; else [fill] writes it, straight into its place where Android hands one out.
     */
    /** When the file was last written on the phone it came from, in ms; 0 when nobody knows. */
    private fun ownDateOf(remote: PhotoCache.Remote): Long =
        if (remote.modified > 0) remote.modified * 1000L
        else cache.doc(remote.id)?.json?.let { runCatching { JSONObject(it).optString("modified_at") }.getOrNull() }?.ifBlank { null }
            ?.let { com.opensolr.photos.ui.Actions.solrDateMillis(it) } ?: 0L

    /**
     * Straight into its folder, by its path: the name stays as it is whatever the kind, and the file keeps its own
     * date. Written under a hidden name first, so nothing half-written is ever among the photos. Null where Android
     * does not let this app write there: the other way is tried then.
     */
    private fun writeByPath(target: String, name: String, mime: String, ofRun: Boolean, dateMs: Long, fill: (java.io.OutputStream) -> Unit): Written? {
        val dir = File(sharedRoot, target)
        if (!dir.isDirectory && !dir.mkdirs() && !dir.isDirectory) return null
        val ext = name.substringAfterLast('.', "").let { if (it.isEmpty()) "" else ".$it" }
        val part = File(dir, ".opensolr-" + MediaScanner.photoId(target + name) + ext)
        val stream = try { java.io.FileOutputStream(part) } catch (e: java.io.IOException) { return null }
        try {
            stream.use { fill(it) }
            var out = File(dir, name)
            var n = 1
            while (out.exists()) out = File(dir, name.removeSuffix(ext) + " (" + n++ + ")" + ext)
            if (!part.renameTo(out)) return null
            if (dateMs > 0) out.setLastModified(dateMs)
            val mediaId = scanNow(out.absolutePath, mime)
            if (mediaId <= 0) { out.delete(); return null }
            if (ofRun) OwnWrites.add(mediaId)
            return Written(target, out.name, mediaId, out.absolutePath, out.length(), true, android.content.ContentUris.withAppendedId(MediaStore.Files.getContentUri("external"), mediaId))
        } catch (e: NotFoundException) {
            throw e
        } catch (e: BackendException) {
            throw e
        } catch (e: java.io.IOException) {
            throw BackendException(e.message ?: "cannot write")
        } finally {
            part.delete()
        }
    }

    private fun writeIntoFolders(folder: String, name: String, size: Long, ofRun: Boolean, dateMs: Long, fill: (java.io.OutputStream) -> Unit): Written {
        val mime = mimeOf(name)
        val target = placedFolder(folder, name)
        val resolver = context.contentResolver
        if (anyFolder()) {
            @Suppress("DEPRECATION")
            val root = android.os.Environment.getExternalStorageDirectory()
            val dir = File(root, target).apply { mkdirs() }
            // the same file already there (an earlier run, or the phone had it, under the name Android may have extended): used as it is, never written twice
            (listOf(name) + addedExtensionNames(name)).map { File(dir, it) }.firstOrNull { it.exists() && it.length() == size }?.let { same ->
                val found = MediaScanner.findByPath(context, same.absolutePath)
                if (found != null) return Written(target, same.name, found.mediaId, same.absolutePath, same.length(), false, Uri.fromFile(same))
            }
            // brought into the app's own space first: a run cut short leaves nothing half-written among the photos
            val tmp = File.createTempFile("original", ".bin", context.cacheDir)
            try {
                tmp.outputStream().use { fill(it) }
                var out = File(dir, name)
                var n = 1
                while (out.exists()) out = File(dir, name.substringBeforeLast('.') + " (" + n++ + ")" + name.substringAfterLast('.', "").let { if (it.isEmpty()) "" else ".$it" })
                tmp.copyTo(out, overwrite = false)
                if (dateMs > 0) out.setLastModified(dateMs)
                // Android is told of the file and its id is known before the run goes on
                val mediaId = scanNow(out.absolutePath, mime)
                if (ofRun) OwnWrites.add(mediaId)
                return Written(target, out.name, mediaId, out.absolutePath, out.length(), true, Uri.fromFile(out))
            } finally {
                tmp.delete()
            }
        }
        val collection = when {
            mime.startsWith("video/") -> MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            mime == "application/pdf" -> MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            else -> MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, target)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        // the same file already there (written by an earlier run, under the name Android may have extended): used as it is, never written twice
        for (shown in listOf(name) + addedExtensionNames(name)) {
            resolver.query(collection, arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.DATA),
                "${MediaStore.MediaColumns.RELATIVE_PATH} = ? AND ${MediaStore.MediaColumns.DISPLAY_NAME} = ?", arrayOf(target, shown), null)?.use { c ->
                if (c.moveToFirst() && c.getLong(1) == size) {
                    @Suppress("DEPRECATION")
                    return Written(target, shown, c.getLong(0), c.getString(2).orEmpty(), size, false, android.content.ContentUris.withAppendedId(collection, c.getLong(0)))
                }
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) writeByPath(target, name, mime, ofRun, dateMs, fill)?.let { return it }
        // written straight into the pending item: a run cut short leaves it pending, and the next run removes it
        val created = resolver.insert(collection, values) ?: throw BackendException("cannot write into $target")
        if (ofRun) OwnWrites.add(android.content.ContentUris.parseId(created))
        var bytes = 0L
        try {
            val out = resolver.openOutputStream(created, "w") ?: throw java.io.IOException("no output stream")
            val counted = object : java.io.FilterOutputStream(out) {
                override fun write(b: Int) { out.write(b); bytes++ }
                override fun write(b: ByteArray, off: Int, len: Int) { out.write(b, off, len); bytes += len }
            }
            counted.use { fill(it) }
            resolver.update(created, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        } catch (e: NotFoundException) {
            runCatching { resolver.delete(created, null, null) }
            throw e
        } catch (e: BackendException) {
            runCatching { resolver.delete(created, null, null) }
            throw e
        } catch (e: Exception) {
            runCatching { resolver.delete(created, null, null) }
            throw BackendException(e.message ?: "cannot write")
        }
        var shownName = name
        var shownFolder = target
        var absolute = ""
        @Suppress("DEPRECATION")
        resolver.query(created, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.RELATIVE_PATH, MediaStore.MediaColumns.DATA), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                c.getString(0)?.let { shownName = it }
                c.getString(1)?.let { shownFolder = it }
                c.getString(2)?.let { absolute = it }
            }
        }
        if (dateMs > 0 && absolute.isNotEmpty() && runCatching { File(absolute).setLastModified(dateMs) }.getOrDefault(false)) scanNow(absolute, mime)
        return Written(shownFolder, shownName, android.content.ContentUris.parseId(created), absolute, bytes, true, created)
    }

    /** The file at [path] added to Android's media list now; its id (0 when Android did not answer within a few seconds). */
    private fun scanNow(path: String, mime: String): Long {
        val latch = java.util.concurrent.CountDownLatch(1)
        var id = 0L
        android.media.MediaScannerConnection.scanFile(context, arrayOf(path), arrayOf(mime)) { _, uri ->
            id = uri?.let { runCatching { android.content.ContentUris.parseId(it) }.getOrNull() } ?: 0L
            latch.countDown()
        }
        latch.await(10, java.util.concurrent.TimeUnit.SECONDS)
        return if (id > 0) id else MediaScanner.findByPath(context, path)?.mediaId ?: 0L
    }

    private fun seesClips(): Boolean {
        val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) android.Manifest.permission.READ_MEDIA_VIDEO else android.Manifest.permission.READ_EXTERNAL_STORAGE
        return androidx.core.content.ContextCompat.checkSelfPermission(context, permission) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }

    @Volatile private var checkedAt = 0L

    // the stop is seen at once; the battery and the network are asked of the system every few seconds, not per file
    private fun guard() {
        if (StorageWorker.stopRequested.get()) throw StoppedException()
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - checkedAt < GUARD_EVERY_MS) return
        checkBattery()
        if (!networkAllowed()) throw MeteredException()
        checkedAt = now
    }

    private fun checkBattery() {
        if (Actions.batteryPercent(context) < BATTERY_PAUSE_PERCENT) throw LowBatteryException()
    }

    private fun networkAllowed(): Boolean = prefs.useMobileData || !Actions.onMeteredNetwork(context)

    private fun report(status: String, uploaded: Int = 0, restored: Int = 0, failed: Int = 0, message: String = "", downloaded: Int = 0) =
        StorageReport(System.currentTimeMillis(), status, uploaded, restored, failed, message, downloaded)

    companion object {

        /** The name a file has in the backend when another item has its own: the start of its id is added. */
        fun markedName(name: String, fileId: String): String {
            val ext = name.substringAfterLast('.', "").let { if (it.isEmpty()) "" else ".$it" }
            return name.removeSuffix(ext) + "-" + fileId.take(8) + ext
        }

        /** Whether [name] is one [markedName] gave to the item [fileId]. */
        fun isMarkedFor(name: String, fileId: String): Boolean = name.substringBeforeLast('.').endsWith("-" + fileId.take(8))

        fun mimeOf(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
            "png" -> "image/png"
            "webp" -> "image/webp"
            "heic", "heif" -> "image/heic"
            "gif" -> "image/gif"
            "mp4", "m4v" -> "video/mp4"
            "mov" -> "video/quicktime"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "3gp" -> "video/3gpp"
            "pdf" -> "application/pdf"
            else -> "image/jpeg"
        }

        /**
         * With All files access (or before Android 10) a file can go into any folder: the very one it had on the other phone.
         * Each call is a question to Android (a slow one on some phones): a loop asks once and passes the answer on.
         */
        fun anyFolder(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && android.os.Environment.isExternalStorageManager())

        /** The folder a file of the backend is written into: its own where Android allows the kind there, else one of the same name under Movies, Documents or Pictures. */
        fun placedFolder(folder: String, name: String, any: Boolean = anyFolder()): String {
            if (folder.isNotBlank() && (any || ownFolderAllowed(folder, name))) return folder.trim('/') + "/"
            return keptFolder(folder, name)
        }

        /** From Android 11 an app writes by path, with no permission, anywhere under Documents and Download, and each kind in its own folders. */
        private fun ownFolderAllowed(folder: String, name: String): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
            val mime = mimeOf(name)
            val tops = listOf("Documents", "Download") + when {
                mime.startsWith("video/") -> listOf("DCIM", "Movies", "Pictures")
                mime == "application/pdf" -> emptyList()
                else -> listOf("DCIM", "Pictures")
            }
            return tops.any { folder.equals(it, true) || folder.startsWith("$it/", true) }
        }

        /** Where the file is written without access to every folder: its own where Android allows the kind there, else under Movies, Documents or Pictures. */
        private fun keptFolder(folder: String, name: String): String {
            val mime = mimeOf(name)
            fun under(vararg tops: String) = tops.any { folder.equals(it, true) || folder.startsWith("$it/", true) }
            val (allowed, fallback) = when {
                mime.startsWith("video/") -> under("DCIM", "Movies", "Pictures") to "Movies/"
                mime == "application/pdf" -> under("Download", "Documents") to "Documents/"
                else -> under("DCIM", "Pictures") to "Pictures/"
            }
            return (if (allowed) folder else fallback + folder).trim('/') + "/"
        }

        /** Whether [placed] is the folder a file of [folder] is written into without access to every folder, away from its own. */
        fun isKeptElsewhere(folder: String, name: String, placed: String): Boolean {
            val own = folder.trim('/') + "/"
            val kept = keptFolder(folder, name)
            return !kept.equals(own, ignoreCase = true) && kept.equals(placed.trim('/') + "/", ignoreCase = true)
        }

        /** The full path on this phone where the backend's file at [remotePath] is written. */
        @Suppress("DEPRECATION")
        fun placedPath(remotePath: String): String {
            val folder = remotePath.substringBeforeLast('/', "").trim('/')
            val name = remotePath.substringAfterLast('/')
            return sharedRoot + "/" + placedFolder(folder, name) + name
        }


        /** The phone's shared storage (/storage/emulated/0), asked of Android once: every ask is a call into the system, slow on some phones. */
        @Suppress("DEPRECATION")
        val sharedRoot: String by lazy { android.os.Environment.getExternalStorageDirectory().absolutePath.trimEnd('/') }

        /** The other phones' manifests are read whole at least once a day. */
        fun manifestsDue(prefs: AppPrefs): Boolean =
            prefs.manifestsReadAt == 0L || System.currentTimeMillis() - prefs.manifestsReadAt > MANIFEST_MAX_AGE_MS

        /** Every path an earlier run may have written the file to: with access to every folder and without it. [any]: [anyFolder], asked once by a caller that walks many. */
        @Suppress("DEPRECATION")
        fun placedPaths(remotePath: String, any: Boolean = anyFolder()): List<String> {
            val folder = remotePath.substringBeforeLast('/', "").trim('/')
            val name = remotePath.substringAfterLast('/')
            val root = "$sharedRoot/"
            val paths = listOfNotNull(
                root + placedFolder(folder, name, any) + name,
                folder.takeIf { it.isNotBlank() }?.let { root + it + "/" + name },
                root + keptFolder(folder, name) + name,
            ).distinct()
            // where Android gave the written file an extension of its own ("IMG_0158.MOV.mp4")
            return paths + addedExtensionNames(name).flatMap { extended -> paths.map { it.removeSuffix(name) + extended } }
        }

        /** The names Android may have given a file written as [name]: a clip that is not an mp4 gets ".mp4" added. */
        fun addedExtensionNames(name: String): List<String> =
            if (mimeOf(name).startsWith("video/") && !name.endsWith(".mp4", ignoreCase = true)) listOf("$name.mp4") else emptyList()

        const val RESTORE_EDGE = 1280
        const val FULL_HD_EDGE = 1920
        const val BATTERY_PAUSE_PERCENT = 10
        private const val BATCH = 200

        // files moved at once: enough to fill the line on small files, few enough not to crowd the phone
        private const val LANES = 4
        // how many pages of a PDF are looked for among the files the backend lists at its path
        private const val PDF_PAGES_LOOKED = 2000
        private const val GUARD_EVERY_MS = 3_000L
        private const val MANIFEST_EVERY = 200
        private const val MANIFEST_MAX_AGE_MS = 24 * 60 * 60 * 1000L
        private const val CONFIG_MAX_AGE_MS = 24 * 60 * 60 * 1000L
        private const val CONFIG_ASK_MS = 60 * 60 * 1000L

        /**
         * The backend as typed, tried for real: connect, the index's folder made, a small file written, read back
         * and removed. Throws [BackendException].
         */
        fun test(config: StorageConfig, indexName: String): StorageConfig {
            val backend = Backend.open(config)
            try {
                backend.connect()
                val layout = Layout(config, indexName)
                backend.mkdirs(layout.home)
                val bytes = "opensolr-photos".toByteArray()
                backend.put(layout.probe, bytes.size.toLong()) { bytes.inputStream() }
                val size = backend.stat(layout.probe)
                if (size != bytes.size.toLong()) throw BackendException("The test file could not be read back")
                backend.delete(layout.probe)
            } finally {
                backend.close()
            }
            return config
        }
    }
}
