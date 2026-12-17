package com.opensolr.photos.sync

import com.opensolr.photos.R
import com.opensolr.photos.AppText
import android.content.Context
import com.opensolr.photos.data.AppPrefs
import com.opensolr.photos.data.IndexConnection
import com.opensolr.photos.data.PhotoCache
import com.opensolr.photos.data.Session
import com.opensolr.photos.data.SyncReport
import com.opensolr.photos.index.IndexManager
import com.opensolr.photos.media.LocalPhoto
import com.opensolr.photos.media.MediaScanner
import com.opensolr.photos.media.PhotoReader
import com.opensolr.photos.net.IngestItem
import com.opensolr.photos.net.OpensolrApi
import com.opensolr.photos.net.OpensolrException
import com.opensolr.photos.net.friendlyMessage
import com.opensolr.photos.net.PhotoRejectedException
import com.opensolr.photos.net.ServiceException
import com.opensolr.photos.net.PlanLimitException
import com.opensolr.photos.net.QuotaExceededException
import com.opensolr.photos.net.RateLimitedException
import com.opensolr.photos.net.RetryLaterException
import com.opensolr.photos.net.SignInRequiredException
import com.opensolr.photos.net.SolrAuthException
import com.opensolr.photos.net.SolrClient
import com.opensolr.photos.ui.Actions
import com.opensolr.photos.net.VectorNotAllowedException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.Date
import java.util.TimeZone

class SyncEngine(private val context: Context) {

    private val callTimes = ArrayDeque<Long>()

    data class Progress(val phase: String, val done: Int, val total: Int, val detail: String = "")

    private val prefs = AppPrefs(context)
    private val api = OpensolrApi()
    private val cache = PhotoCache.of(context)
    private val indexes = IndexManager(context, prefs, api)
    private val edits = com.opensolr.photos.search.EditRepository(context)

    /** After a "retry_later": when the service has room for this account again. */
    var retryAfterMs = 0L
        private set

    private var quotaHit = false

    private var withoutWords = 0

    private var shortAllowance = ""

    private var runFix: android.location.Location? = null
    private var runFixAsked = false

    private suspend fun newPhotoPlaces(batch: List<LocalPhoto>, already: Set<String>): Map<String, PhotoCache.SetPlace> {
        val since = prefs.autoPlaceSince
        if (since <= 0L) return emptyMap()

        val wanted = batch.filter { it.id !in already && it.addedSec * 1000L >= since }
            .filter { PhotoReader.gpsState(context, it.uri) == PhotoReader.GpsState.MISSING }
            .associateWith { photo ->
                val real = photo.dateTakenMs.takeIf { t -> t > 0 } ?: (photo.addedSec * 1000L)
                real to listOfNotNull(real, PhotoReader.takenAsIndexed(context, photo.uri)).distinct()
            }
        if (wanted.isEmpty()) return emptyMap()
        val readings = wanted.values.flatMap { it.second }
        val near = cache.positionsBetween(readings.min() - NEAR_PHOTO_MS, readings.max() + NEAR_PHOTO_MS)
        val now = System.currentTimeMillis()
        val out = HashMap<String, PhotoCache.SetPlace>()
        for ((photo, times) in wanted) {
            val (moment, tries) = times
            val fromPhoto = near.map { at -> at to tries.minOf { kotlin.math.abs(at.first - it) } }
                .filter { it.second <= NEAR_PHOTO_MS }
                .minByOrNull { it.second }
                ?.first?.let { it.second to it.third }
            val position = fromPhoto ?: if (now - moment in 0..DEVICE_WINDOW_MS) {
                if (!runFixAsked) {
                    runFixAsked = true
                    runFix = com.opensolr.photos.media.DevicePlace.now(context)
                }
                runFix?.let { it.latitude to it.longitude }
            } else null
            position ?: continue
            out[photo.id] = PhotoCache.SetPlace(photo.id, position.first, position.second, owner = false, written = false)
        }
        if (out.isNotEmpty()) cache.inTransaction { out.values.forEach { cache.putSetPlace(it) } }
        return out
    }

    private class LowBatteryException(val photos: Int) : Exception()

    private class SyncStoppedException : Exception()

    // A sync right after a full index check skips it; if the quick run cannot write, it runs again with the check.
    suspend fun run(onProgress: suspend (Progress) -> Unit): SyncReport {
        // a run in the background takes what another phone of the account changed in the settings first
        runCatching { com.opensolr.photos.data.AccountSettings.sync(context) }
        val quick = indexRecentlyChecked()
        val report = runOnce(onProgress, quick)
        if (quick && (report.status == "failed" || (report.failed > 0 && report.added == 0))) {
            prefs.indexChecked = null
            return runOnce(onProgress, false)
        }
        return report
    }

    private fun indexRecentlyChecked(): Boolean {
        val connection = prefs.connection ?: return false
        if (prefs.rebuildApproved || prefs.chosenIndexName == null) return false
        val parts = prefs.indexChecked?.split('|') ?: return false
        if (parts.size != 3 || parts[0] != connection.indexName || parts[0] != indexes.indexName) return false
        if (parts[1] != IndexManager.CONFIG_VERSION.toString()) return false
        val at = parts[2].toLongOrNull() ?: return false
        return System.currentTimeMillis() - at in 0..QUICK_CHECK_MS
    }

    private fun noteIndexChecked(connection: IndexConnection) {
        prefs.indexChecked = "${connection.indexName}|${IndexManager.CONFIG_VERSION}|${System.currentTimeMillis()}"
    }

    /** The id a clone document gets under the path-inside-the-volume rule, from what the document says of its file. */
    private fun relativeId(json: String): String? = runCatching {
        val doc = JSONObject(json)
        val folder = doc.optString("folder")
        val name = doc.optString("file_name")
        // only an id made the old way (from the folder as Android wrote it) is moved: a PDF page, another phone's
        // own copy of a name and a file sent from the web have ids of their own, and stay as they are
        if (name.isBlank() || doc.optString("id") != MediaScanner.photoId(folder + name)) null
        else MediaScanner.photoId(MediaScanner.folderKey(folder) + name)
    }.getOrNull()

    /** The clone moved to the path-inside-the-volume ids: once for what the phone holds, and after every read of an index. */
    private fun migrateIds() {
        cache.migrateIds(::relativeId)
        prefs.idsRelative = true
    }

    /** The md5 of each of [photos], several files read side by side; [onFile] before each one. A stop asked for is heard at the next file. */
    private suspend fun weigh(photos: List<LocalPhoto>, onFile: suspend (Int, LocalPhoto) -> Unit): Map<String, String> {
        val out = java.util.concurrent.ConcurrentHashMap<String, String>()
        val next = java.util.concurrent.atomic.AtomicInteger(0)
        val say = kotlinx.coroutines.sync.Mutex()
        kotlinx.coroutines.coroutineScope {
            repeat(minOf(WEIGH_LANES, photos.size)) {
                launch(Quiet.io) {
                    while (true) {
                        val n = next.getAndIncrement()
                        val photo = photos.getOrNull(n) ?: break
                        if (SyncWorker.stopRequested.get()) throw SyncStoppedException()
                        say.withLock { onFile(n, photo) }
                        Quiet.heavy { PhotoReader.fileMd5(context, photo) }?.let { out[photo.id] = it }
                    }
                }
            }
        }
        return out
    }

    /** [photo] is the file [doc] describes; a clip's document can hold its full md5 (written by a download). */
    private fun sameFile(doc: PhotoCache.Doc, photo: LocalPhoto, read: String? = null): Boolean {
        if (SyncWorker.stopRequested.get()) throw SyncStoppedException()
        val hash = doc.fileHash ?: return doc.sizeBytes == photo.sizeBytes
        if (hash == (read ?: PhotoReader.fileMd5(context, photo))) return true
        return photo.kind == com.opensolr.photos.media.Kind.VIDEO && doc.sizeBytes == photo.sizeBytes &&
            hash == PhotoReader.fileMd5(context, photo.uri)
    }

    /**
     * Files of this phone that got an id of their own as if another phone's file had their name, although the
     * first item is this very file of this phone (the same place, the same id on the phone, the same moment taken):
     * the camera wrote its final picture over the first one after it was sent. The second item leaves the index,
     * the backend and the other phones; the alias goes; the file is this phone's own first item again, and the
     * comparison that follows sends it again with the picture it has now. True when any was undone.
     */
    private suspend fun dropFalseOwnAliases(local: Map<String, LocalPhoto>, solr: SolrClient): Boolean {
        val aliases = cache.aliases().filter { (aliasId, ownId) -> aliasId != ownId }
        if (aliases.isEmpty()) return false
        val device = com.opensolr.photos.auth.AuthFlow.deviceId(context)
        val firsts = cache.docFilesOf(aliases.keys)
        val wrong = aliases.mapNotNull { (aliasId, ownId) ->
            val photo = local[ownId]?.takeIf { it.parentId == null && it.page <= 1 } ?: return@mapNotNull null
            // only the id the name rule gives this phone's file: a copy or a restored file stands for another item
            if (ownId != MediaScanner.photoId(MediaScanner.folderKey(photo.folder) + photo.fileName + "@" + device)) return@mapNotNull null
            val first = firsts[aliasId] ?: return@mapNotNull null
            if (first.mediaId <= 0 || first.mediaId != photo.mediaId || first.path != photo.absolutePath) return@mapNotNull null
            val takenFirst = cache.doc(aliasId)?.takenAt?.let { Actions.solrDateMillis(it) } ?: return@mapNotNull null
            // the moment as Android tells it, or as the file's own time was read when it was sent
            val sameMoment = (photo.dateTakenMs > 0 && kotlin.math.abs(takenFirst - photo.dateTakenMs) < 1000L) ||
                (PhotoReader.takenAsIndexed(context, photo.uri)?.let { kotlin.math.abs(takenFirst - it) < 1000L } ?: false)
            if (!sameMoment) return@mapNotNull null
            aliasId to ownId
        }
        if (wrong.isEmpty()) return false
        val second = wrong.map { it.second }.filter { cache.doc(it) != null }
        if (second.isNotEmpty()) solr.delete(second, now = true)
        cache.removeAliases(wrong.map { it.first })
        cache.addSeen(wrong.map { it.first })
        if (second.isNotEmpty()) {
            // told to the account: the other phones drop it and its 720 px copy, the backup removes its files
            cache.markDeleted(second, System.currentTimeMillis(), sent = false)
            cache.dropDeleted(second)
            second.forEach { id ->
                com.opensolr.photos.storage.ClipThumbs.remove(context, id)
                com.opensolr.photos.storage.CloudFiles.remove(context, id)
                com.opensolr.photos.storage.LocalFiles.remove(id)
            }
        }
        return true
    }

    /**
     * Files a restore wrote into this phone's folders, whose name Android extended ("IMG_0158.MOV" became
     * "IMG_0158.MOV.mp4"), that an install did not know as the item's own file and sent as new items. Byte for byte
     * the item's file, in the folder a restore writes it to: the new item leaves the index, the backend and the other
     * phones, and the file is known by the item's id again. True when any was undone.
     */
    private suspend fun dropRestoredCopiesSentAsNew(local: Map<String, LocalPhoto>, solr: SolrClient): Boolean {
        val candidates = local.values.filter { it.parentId == null && it.page <= 1 && MediaScanner.beforeAddedExtension(it.fileName) != null }
            .filter { cache.doc(it.id) != null }
        if (candidates.isEmpty()) return false
        val bySize = cache.docsOfSizes(candidates.map { it.sizeBytes })
        if (bySize.isEmpty()) return false
        val root = com.opensolr.photos.storage.StorageEngine.sharedRoot + "/"
        val found = ArrayList<Pair<String, String>>()
        for (photo in candidates) {
            val before = MediaScanner.beforeAddedExtension(photo.fileName) ?: continue
            val here = MediaScanner.folderKey(photo.folder)
            for ((rowId, path) in bySize[photo.sizeBytes] ?: continue) {
                if (rowId == photo.id || rowId in local || path.substringAfterLast('/') != before) continue
                val folder = MediaScanner.folderKey(path.removePrefix(root).substringBeforeLast('/', ""))
                val placed = folder == here || com.opensolr.photos.storage.StorageEngine.isKeptElsewhere(folder, before, here)
                if (!placed) continue
                val doc = cache.doc(rowId) ?: continue
                if (!sameFile(doc, photo)) continue
                found += photo.id to rowId
                break
            }
        }
        return takeBack(found, solr)
    }

    /**
     * Two items for one file, where one is in the backup and the file lies where a restore writes that one's file: it is
     * the original, with its words, people and backup, and it stays. The other was made of the same file before the
     * sync knew whose it is, and goes. True when any was undone.
     */
    private suspend fun dropSecondsOfRestored(local: Map<String, LocalPhoto>, solr: SolrClient): Boolean {
        val own = local.values.filter { it.parentId == null && it.page <= 1 && it.kind != com.opensolr.photos.media.Kind.PDF }
        val atPaths = cache.docIdsAtPaths(own.map { it.absolutePath }).filterValues { it.size > 1 }
        if (atPaths.isEmpty()) return false
        val found = ArrayList<Pair<String, String>>()
        for (photo in own) {
            for (id in atPaths[photo.absolutePath] ?: continue) {
                if (id == photo.id || id in local) continue
                if (!isOriginalOf(photo, id)) continue
                val doc = cache.doc(id) ?: continue
                if (!sameFile(doc, photo)) continue
                found += photo.id to id
                break
            }
        }
        return takeBack(found, solr)
    }

    /** Whether the backup holds [id] as a file whose place on this phone, when brought back, is where [photo] lies. */
    private fun isOriginalOf(photo: LocalPhoto, id: String): Boolean {
        val path = cache.remote(id)?.path ?: return false
        val folder = path.substringBeforeLast('/', "")
        val name = path.substringAfterLast('/')
        if (name != photo.fileName && name != MediaScanner.beforeAddedExtension(photo.fileName)) return false
        return com.opensolr.photos.storage.StorageEngine.isKeptElsewhere(folder, name, MediaScanner.folderKey(photo.folder))
    }

    /** Each pair: the item made of a file by mistake, and the one the file belongs to. The first goes everywhere, the file is the second's again. */
    private suspend fun takeBack(found: List<Pair<String, String>>, solr: SolrClient): Boolean {
        if (found.isEmpty()) return false
        val second = found.map { it.first }
        solr.delete(second, now = true)
        // told to the account: the other phones drop it and its 720 px copy, the backup removes what was sent of it
        cache.markDeleted(second, System.currentTimeMillis(), sent = false)
        cache.dropDeleted(second)
        second.forEach { id ->
            com.opensolr.photos.storage.ClipThumbs.remove(context, id)
            com.opensolr.photos.storage.CloudFiles.remove(context, id)
            com.opensolr.photos.storage.LocalFiles.remove(id)
        }
        found.forEach { (fileId, itemId) -> cache.putAlias(fileId, itemId) }
        return true
    }

    /**
     * Other items of this phone's own files: the same place, the same id on the phone, byte for byte the same file,
     * under an id this install does not give it (an earlier install of the app, signed otherwise, named this phone
     * differently). They leave the index, the backend and the other phones. Returns how many went.
     */
    private suspend fun dropOldItemsOfOwnFiles(local: Map<String, LocalPhoto>, solr: SolrClient): Int {
        val own = local.values.filter { it.parentId == null && it.page <= 1 && it.kind != com.opensolr.photos.media.Kind.PDF }
        if (own.isEmpty()) return 0
        val atPaths = cache.docIdsAtPaths(own.map { it.absolutePath })
        if (atPaths.values.none { ids -> ids.size > 1 }) return 0
        val files = cache.docFilesOf(atPaths.values.flatten())
        val extra = ArrayList<String>()
        for (photo in own) {
            val ids = atPaths[photo.absolutePath]?.takeIf { it.size > 1 } ?: continue
            for (id in ids) {
                if (id == photo.id || id in local) continue
                // the original of a restored file is never the one that goes
                if (isOriginalOf(photo, id)) continue
                val file = files[id] ?: continue
                if (file.mediaId <= 0 || file.mediaId != photo.mediaId) continue
                val doc = cache.doc(id) ?: continue
                if (doc.fileHash == null || !sameFile(doc, photo)) continue
                extra += id
            }
        }
        if (extra.isEmpty()) return 0
        solr.delete(extra, now = true)
        cache.markDeleted(extra, System.currentTimeMillis(), sent = false)
        cache.dropDeleted(extra)
        extra.forEach { id ->
            com.opensolr.photos.storage.ClipThumbs.remove(context, id)
            com.opensolr.photos.storage.CloudFiles.remove(context, id)
            com.opensolr.photos.storage.LocalFiles.remove(id)
        }
        return extra.size
    }

    /**
     * Clips that got an id of their own although they are the very file of another phone's document: the alias
     * goes, and the second document leaves the index and this phone. Nothing is told to the other phones: their
     * own file has the same name.
     */
    private suspend fun dropFalseClipAliases(local: Map<String, LocalPhoto>, solr: SolrClient): Boolean {
        val wrong = cache.aliases().mapNotNull { (aliasId, ownId) ->
            val photo = local[ownId]?.takeIf { it.kind == com.opensolr.photos.media.Kind.VIDEO } ?: return@mapNotNull null
            val doc = cache.doc(aliasId) ?: return@mapNotNull null
            if (sameFile(doc, photo)) Triple(aliasId, ownId, photo) else null
        }
        if (wrong.isEmpty()) return false
        val second = wrong.map { it.second }.filter { cache.doc(it) != null }
        if (second.isNotEmpty()) solr.delete(second, now = true)
        cache.removeAliases(wrong.map { it.first })
        wrong.forEach { (aliasId, _, photo) -> cache.updateDocSize(aliasId, photo.sizeBytes, photo.modifiedSec, PhotoReader.fileMd5(context, photo)) }
        if (second.isNotEmpty()) {
            cache.markDeleted(second, System.currentTimeMillis(), sent = true)
            cache.dropDeleted(second)
            second.forEach { id ->
                com.opensolr.photos.storage.ClipThumbs.remove(context, id)
                com.opensolr.photos.storage.CloudFiles.remove(context, id)
                com.opensolr.photos.storage.LocalFiles.remove(id)
            }
        }
        return true
    }

    private suspend fun runOnce(onProgress: suspend (Progress) -> Unit, quick: Boolean): SyncReport {
        val session = prefs.session ?: return report("sign_in_required", message = AppText.s(R.string.sy_sign_in))
        if (!prefs.idsRelative) migrateIds()
        var localCount = 0
        var indexCount = 0
        var added = 0
        var deleted = 0
        var failed = 0
        var recreated = false

        val weighed = HashMap<String, String>()
        quotaHit = false
        withoutWords = 0
        shortAllowance = ""
        runFix = null
        runFixAsked = false
        var onPhone: Set<String>? = null

        try {
            val checked = if (quick) prefs.connection else null
            if (checked == null) onProgress(Progress(AppText.s(R.string.sy_checking), 0, 0))
            val prefetched = if (checked != null) null else try {
                api.syncInfo(session, indexes.indexName, prefs.account)
            } catch (e: CancellationException) {
                throw e
            } catch (e: SignInRequiredException) {
                throw e
            } catch (e: Exception) {
                null
            }
            val (initialConnection, outcome) = if (checked != null) checked to IndexManager.Outcome.EXISTING
                else indexes.ensure(session, prefetched) { onProgress(Progress(it, 0, 0)) }
            if (checked == null && outcome in setOf(IndexManager.Outcome.EXISTING, IndexManager.Outcome.CREATED, IndexManager.Outcome.RECREATED)) {
                noteIndexChecked(initialConnection)
            }
            recreated = outcome == IndexManager.Outcome.RECREATED
            var connection = initialConnection
            var solr = SolrClient(connection)

            if (outcome == IndexManager.Outcome.CONFIG_NEWER) {
                return report("update_app", message = AppText.s(R.string.sy_newer))
            }
            val rebuild = outcome == IndexManager.Outcome.NEEDS_REBUILD
            if (rebuild && !prefs.rebuildApproved) {
                return report("rebuild_required", message = AppText.s(R.string.sy_rebuild))
            }

            // the library is read before the files are weighed: a file an earlier install brought down is then known as its item
            if (edits.cloneMissing()) {
                onProgress(Progress(AppText.s(R.string.sy_reading_once), 0, 0))
                withFreshPassword(session, { connection = it; solr = SolrClient(it) }) { edits.readIndexIntoCache { n, all -> onProgress(Progress(AppText.s(R.string.sy_reading_once), n, all)) } }
                migrateIds()
            }

            onProgress(Progress(AppText.s(R.string.sy_looking), 0, 0))

            val foldersBefore = MediaScanner.folderStamp(context, prefs.folders)
            var local = settledFiles(solr, onProgress) ?: return report("failed", message = AppText.s(R.string.sy_cannot_read))
            localCount = local.size
            onPhone = local.keys

            val prefetchedAccount = prefetched?.accountFor(connection.indexName)
            if (prefetchedAccount != null) {
                prefs.account = prefetchedAccount
                PlanWatch.notifyNew(context, prefs, prefetchedAccount)
            } else if (checked == null || prefs.account == null) {
                refreshAccount(session, connection)
            }
            val limits = prefs.account
            var vectorAllowed = limits?.vectorAllowed ?: false

            val aiAvailable = vectorAllowed && (limits == null || limits.maxAiRequests <= 0 || limits.aiRequestsUsed < limits.maxAiRequests)
            if (!aiAvailable) quotaHit = true

            // The local clone is the source of truth: an index emptied for a new configuration (or by Reset,
            // prefs.restoreFromClone) is filled again from it, and no photo is sent again.
            var refill = false
            if (rebuild) {
                val emptied = emptyForRebuild(session, connection, onProgress)
                connection = emptied.first
                solr = SolrClient(connection)
                refill = emptied.second
            }
            if (prefs.restoreFromClone) refill = true
            if (refill) {
                // until every document is back, the next sync starts the refill again (a rewrite is harmless)
                prefs.restoreFromClone = true
                withFreshPassword(session, { connection = it; solr = SolrClient(it) }) { restoreFromClone(session, connection, onProgress) }
                prefs.restoreFromClone = false
                prefs.cloneComplete = true
            }
            val rebuilt = rebuild && !refill

            retryOnce()
            val forced = prefs.resyncIds
            val wordingReset = prefs.wordingResetIds
            forced.forEach { cache.clearWordRetry(it); cache.clearSkipped(it) }
            val skippedSizes = cache.skippedSizes()
            val rereadSince = prefs.rereadAllSince
            val phase = if (rebuilt) AppText.s(R.string.sy_rebuilding) else AppText.s(R.string.sy_indexing)

            val sent = HashSet<String>()
            val pending = ArrayList<LocalPhoto>(READ_BATCH)
            var total = 0

            var expected = 0
            // several files are read side by side and several batches are on the way to the service at once: the counts and
            // what the screens are told go through one door
            val books = kotlinx.coroutines.sync.Mutex()
            val said = kotlinx.coroutines.sync.Mutex()
            val reading = kotlinx.coroutines.sync.Semaphore(readLanes())
            val sending = kotlinx.coroutines.sync.Semaphore(SEND_LANES)
            val textDoor = kotlinx.coroutines.sync.Mutex()
            var onWay: kotlinx.coroutines.CoroutineScope? = null
            suspend fun progress(phase: String, file: String = "") = said.withLock { onProgress(Progress(phase, added + failed, maxOf(total, expected), file)) }
            // what Opensolr answered for photos and pages goes into the clone, each with its document
            suspend fun keep(results: List<Pair<LocalPhoto, com.opensolr.photos.net.IngestResult?>>, placed: Set<String>, since: Long) = books.withLock {
                val stored = ArrayList<String>(results.size)
                cache.inTransaction {
                    results.forEach { (photo, result) ->
                        if (result == null) {
                            failed++
                            return@forEach
                        }
                        added++
                        stored += photo.id
                        cache.clearSkipped(photo.id)

                        if (photo.id in placed) cache.markPlacesSynced(listOf(photo.id))
                        cache.settleAction(photo.id, since)
                        result.doc?.let { edits.storeDoc(photo.id, it, ownPlace = true, read = true) }
                        cache.removeIncoming(listOf(photo.id))
                        if (result.words) {
                            cache.clearWordRetry(photo.id)
                        } else {
                            withoutWords++
                            if (aiAvailable) cache.noteWordsMissing(photo.id, System.currentTimeMillis())
                        }
                    }
                }
                // this phone's own from now on: a camera that writes its final picture a moment later changes this item, never makes another
                cache.addSeen(stored)
                Resyncing.done(prefs, stored)
            }
            suspend fun ingest(all: List<LocalPhoto>) {
                val started = System.currentTimeMillis()
                // the very same file may have reached another phone too, and been indexed there a moment ago:
                // its document is taken as it is, and nothing is read or sent a second time
                val taken = takeFromIndex(solr, all)
                // a file of this phone is known as this phone's from the moment its item is in the index
                cache.addSeen(taken)
                if (taken.isNotEmpty()) Resyncing.done(prefs, taken)
                val batch = if (taken.isEmpty()) all else all.filter { it.id !in taken }

                if (batteryPercent() < BATTERY_PAUSE_PERCENT) {
                    throw LowBatteryException((maxOf(expected, total) - added).coerceAtLeast(0))
                }

                if (SyncWorker.stopRequested.get()) {
                    throw SyncStoppedException()
                }
                val placed = cache.setPlaces(batch.map { it.id })
                val guessed = newPhotoPlaces(batch, placed.keys)
                val people = com.opensolr.photos.search.FaceMatcher.people(cache)
                suspend fun readOne(photo: LocalPhoto): IngestItem? {
                    if (SyncWorker.stopRequested.get()) throw SyncStoppedException()
                    progress(phase, photo.fileName)
                    // the file is read once: its bytes give the md5, one decode gives the copy for the server,
                    // the picture hash and the image the face finder reads
                    val read = try {
                        PhotoReader.readForIngest(context, photo, placed[photo.id] ?: guessed[photo.id])
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        null
                    }
                    val jpeg = read?.jpeg
                    if (jpeg == null || read == null) {
                        // a file that is gone from the disk but still listed by Android (a stale MediaStore row)
                        // is not a photo to keep: the row is dropped, and the next sync takes it out of the index
                        if (!PhotoReader.fileExists(context, photo)) {
                            android.media.MediaScannerConnection.scanFile(context, arrayOf(photo.absolutePath), null, null)
                            cache.removeIncoming(listOf(photo.id))
                            return null
                        }
                        cache.markSkipped(photo, PhotoReader.unreadableReason(context, photo))
                        cache.removeIncoming(listOf(photo.id))
                        books.withLock { failed++ }
                        return null
                    }
                    val edits = cache.getEdits(photo.id)

                    val xmp = if (edits?.tags != null && edits.meaning != null && edits.persons != null) null
                        else PhotoReader.xmpWordsIn(context, photo)
                    val tags = edits?.tags ?: xmp?.tags

                    // "" = the owner reset their wording: neither theirs nor the file's is sent any more
                    val cleared = edits?.meaning == ""
                    val meaning = if (cleared) null else edits?.meaning ?: xmp?.meaning
                    var names = edits?.persons ?: xmp?.persons?.let { named -> val off = cache.takenOff(photo.id); named.filter { it.lowercase() !in off } } ?: emptyList()
                    // the faces, read once here for a new or changed picture, go up with it and stay in the index
                    // a page of a document is not a photo of people: no faces are looked for in it
                    // the printed text, read here from the picture itself when the owner chose so; the server then reads it no more
                    // on every plan: only the reading made by Opensolr depends on the plan
                    // a plan without AI has nothing read by Opensolr: there it stays with the phone
                    val ocrPhone = (prefs.readOnPhone || !vectorAllowed) && !read.noRead && read.upright != null
                    // a page that carries its own text is not read from its picture: the text is taken as written
                    val written = if (photo.kind == com.opensolr.photos.media.Kind.PDF && !read.noRead) com.opensolr.photos.media.PdfPages.text(context, photo.uri, photo.page) else null
                    var sure = 0f
                    val ocrText = if (written != null) written else if (ocrPhone) try { textDoor.withLock { textReader().read(read.upright!!) }.let { sure = it.sure; it.text } } catch (e: CancellationException) { throw e } catch (e: Throwable) { android.util.Log.w("SyncEngine", "text not read", e); null } else null
                    val faces = try { if (photo.kind == com.opensolr.photos.media.Kind.PDF) null else readFaces(photo, people, read.upright) } finally { read.upright?.recycle() }
                    if (faces != null && edits == null && names.isEmpty()) {
                        names = cache.facesOf(photo.id).mapNotNull { it.person }.distinctBy { it.lowercase() }
                    }
                    // a clip Android could not measure gets its length from the file's own boxes
                    val measured = if (photo.kind == com.opensolr.photos.media.Kind.VIDEO && photo.durationMs <= 0)
                        com.opensolr.photos.media.Mp4Info.read(context, photo.uri)?.durationMs?.takeIf { it > 0 }?.let { photo.copy(durationMs = it) } ?: photo
                        else photo
                    return IngestItem(
                        measured, jpeg, tags, meaning, weighed[photo.id] ?: read.md5, names, resetWording = cleared || photo.id in wordingReset,
                        ownerTags = edits != null, ownerPersons = edits?.persons != null, ownerMeaning = !edits?.meaning.isNullOrEmpty(),
                        faces = faces, pixelHash = read.pixelHash, noRead = read.noRead,
                        // a reading that failed on the phone leaves the photo to the server, as before
                        ocrPhone = ocrText != null, ocrText = ocrText.orEmpty(), textLayer = written != null, ocrSure = sure,
                    )
                }
                val items = kotlinx.coroutines.coroutineScope {
                    batch.map { photo -> async(Quiet.io) { reading.withPermit { Quiet.heavy { readOne(photo) } } } }.awaitAll()
                }.filterNotNull()
                val readIn = System.currentTimeMillis() - started
                // the batch goes up while the next one is read
                sending.acquire()
                val scope = onWay
                suspend fun send() {
                    if (items.isNotEmpty()) {
                        val asked = System.currentTimeMillis()
                        val results = try {
                            retrying { api.photosIngest(session, connection.indexName, items) }
                        } catch (e: PhotoRejectedException) {
                            books.withLock { failed += items.size }
                            null
                        } catch (e: ServiceException) {
                            books.withLock { failed += items.size }
                            null
                        }
                        val answered = System.currentTimeMillis()
                        if (results != null) keep(items.mapIndexed { k, item -> item.photo to results.getOrNull(k) }, placed.keys, started)
                        android.util.Log.i("OpensolrSync", "batch of ${items.size}: read ${readIn} ms, sent and answered ${answered - asked} ms, kept ${System.currentTimeMillis() - answered} ms")

                    }
                    progress(phase)
                }
                if (scope == null) { try { send() } finally { sending.release() } }
                else scope.launch(Quiet.io) { try { send() } finally { sending.release() } }
            }
            // PDFs go whole: no page is drawn or read here, the file is read from the disk into the request once
            val pdfMax = limits?.pdfMaxBytes ?: 0L
            fun goesWhole(photo: LocalPhoto) = photo.kind == com.opensolr.photos.media.Kind.PDF && photo.parentId != null &&
                !prefs.readOnPhone && vectorAllowed && photo.sizeBytes in 1..pdfMax
            val whole = LinkedHashMap<String, ArrayList<LocalPhoto>>()

            /** One request of up to ten files; the pages Opensolr could not read are read here, as they are with PDFs kept on the phone. */
            suspend fun sendWhole(files: List<List<LocalPhoto>>): List<LocalPhoto> {
                var left = files
                var here = ArrayList<LocalPhoto>()
                var silent = 0
                repeat(PDF_ROUNDS) {
                    if (SyncWorker.stopRequested.get()) throw SyncStoppedException()
                    val pages = HashMap<String, LinkedHashMap<String, LocalPhoto>>()
                    val since = System.currentTimeMillis()
                    val items = left.mapNotNull { all ->
                        // another phone may have had the very same file indexed a moment ago
                        val taken = takeFromIndex(solr, all)
                        cache.addSeen(taken)
                        val mine = all.filter { it.id !in taken }
                        val first = mine.firstOrNull() ?: return@mapNotNull null
                        val parent = first.parentId!!
                        val bytes = runCatching { context.contentResolver.openFileDescriptor(first.uri, "r")?.use { it.statSize } }.getOrNull() ?: -1L
                        if (bytes !in 1..pdfMax) { here += mine; return@mapNotNull null }
                        pages[parent] = mine.associateByTo(LinkedHashMap()) { it.id }
                        val words = HashMap<Int, com.opensolr.photos.net.PageWords>()
                        mine.forEach { page ->
                            val own = cache.getEdits(page.id)
                            val reset = own?.meaning == "" || page.id in wordingReset
                            if (own != null || reset) words[page.page] = com.opensolr.photos.net.PageWords(
                                own?.tags, own?.persons, own?.meaning?.ifEmpty { null }, reset,
                                ownerTags = own != null, ownerPersons = own?.persons != null, ownerMeaning = !own?.meaning.isNullOrEmpty(),
                            )
                        }
                        com.opensolr.photos.net.PdfItem(
                            first, parent, weighed[first.id] ?: PhotoReader.fileMd5(context, first), bytes, mine.map { it.page }, words,
                        ) { context.contentResolver.openInputStream(first.uri) ?: throw java.io.IOException("the file is gone") }
                    }
                    if (items.isEmpty()) return here
                    progress(phase, items[0].file.fileName)
                    val asked = System.currentTimeMillis()
                    var answered = 0
                    var cutShort = false
                    try {
                        retrying(again = false) {
                            api.photosPdfs(session, connection.indexName, items, onPages = { item, results ->
                                val waiting = pages[item.parentId] ?: HashMap()
                                val got = results.mapNotNull { r -> r?.doc?.optString("id")?.let { id -> waiting.remove(id)?.let { it to r } } }
                                answered += got.size
                                keep(got, emptySet(), since)
                                progress(phase, item.file.fileName)
                                if (SyncWorker.stopRequested.get()) throw SyncStoppedException()
                            }, onRefused = { item, why ->
                                android.util.Log.w("OpensolrSync", "a PDF of ${item.wanted.size} pages was not read there: $why")
                                here += pages.remove(item.parentId)?.values.orEmpty()
                            })
                        }
                    } catch (e: PhotoRejectedException) {
                        here += pages.values.flatMap { it.values }
                        return here
                    } catch (e: ServiceException) {
                        // cut short: the pages already answered are kept, the rest is asked again
                        cutShort = true
                        android.util.Log.w("OpensolrSync", "PDFs cut short: ${e.message}")
                    } catch (e: java.io.IOException) {
                        if (answered == 0) throw e
                    }
                    android.util.Log.i("OpensolrSync", "${items.size} PDFs sent whole: $answered pages in ${System.currentTimeMillis() - asked} ms")
                    left = pages.values.map { it.values.toList() }.filter { it.isNotEmpty() }
                    if (left.isEmpty()) return here
                    if (answered == 0) {
                        if (!cutShort || silent >= ASK_AGAIN_MS.size) { here += left.flatten(); return here }
                        delay(ASK_AGAIN_MS[silent++])
                    }
                }
                here += left.flatten()
                return here
            }

            suspend fun sendWholePdfs() {
                if (whole.isEmpty()) return
                if (batteryPercent() < BATTERY_PAUSE_PERCENT) throw LowBatteryException((maxOf(expected, total) - added).coerceAtLeast(0))
                // ten files a request at most, the light ones together and a heavy one by itself
                val requests = ArrayList<ArrayList<List<LocalPhoto>>>()
                var bytes = 0L
                var pages = 0
                // a few files are shared out over the requests that go at once; many fill each one
                val fill = (whole.values.sumOf { it.size } / SEND_LANES + 1).coerceIn(READ_BATCH, PDF_REQUEST_PAGES)
                whole.values.sortedBy { it[0].sizeBytes }.forEach { file ->
                    val last = requests.lastOrNull()
                    if (last == null || last.size >= READ_BATCH || bytes + file[0].sizeBytes > PDF_REQUEST_BYTES || pages >= fill || pages + file.size > PDF_REQUEST_PAGES) {
                        requests += arrayListOf<List<LocalPhoto>>(file)
                        bytes = 0L
                        pages = 0
                    } else last += file
                    bytes += file[0].sizeBytes
                    pages += file.size
                }
                whole.clear()
                val scope = onWay
                requests.forEach { files ->
                    if (SyncWorker.stopRequested.get()) throw SyncStoppedException()
                    sending.acquire()
                    suspend fun send() {
                        val here = try { sendWhole(files) } finally { sending.release() }
                        here.chunked(READ_BATCH).forEach { ingest(it) }
                    }
                    if (scope == null) send() else scope.launch(Quiet.io) { send() }
                }
            }

            suspend fun sendPendingEdits() {
                if (edits.pendingCount() == 0) return
                try {
                    edits.sendWords()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                }
            }

            // A photo the owner asked to be read again while this sync is running does not wait for
            // the next one, nor behind the thousands still queued: it goes up with the next batch.
            suspend fun readNow() {
                val waiting = (prefs.resyncIds - sent).mapNotNull { local[it] }
                if (waiting.isEmpty()) return
                waiting.forEach { sent += it.id; total++ }
                waiting.filter { goesWhole(it) }.forEach { whole.getOrPut(it.parentId!!) { ArrayList() } += it }
                waiting.filterNot { goesWhole(it) }.chunked(READ_BATCH).forEach { ingest(it) }
                sendWholePdfs()
            }

            suspend fun queue(photo: LocalPhoto) {
                if (skippedSizes[photo.id] == photo.sizeBytes) return
                if (!sent.add(photo.id)) return
                total++
                if (goesWhole(photo)) { whole.getOrPut(photo.parentId!!) { ArrayList() } += photo; return }
                pending += photo
                if (pending.size >= READ_BATCH) {
                    val batch = pending.toList()
                    pending.clear()
                    ingest(batch)
                    // Between batches, whatever the owner touched goes up first: their edits, and
                    // the photos they asked to have read again.
                    sendPendingEdits()
                    readNow()
                }
            }

            val toDelete = ArrayList<String>(500)
            var movedAway = false
            var indexedIds: Set<String> = emptySet()
            var indexShort = ""
            if (!rebuilt) {
                val checkedIndex = indexAgainstClone(session, connection, local.keys, onProgress)
                connection = checkedIndex.first
                solr = SolrClient(connection)
                indexShort = checkedIndex.second
                val compared = compare(solr, local, aiAvailable, rereadSince, forced, weighed, onProgress)
                indexedIds = compared.known
                indexCount = compared.known.size
                toDelete += compared.gone
                if (compared.moved > 0) { movedAway = true; deleted += compared.moved }
            } else {
                indexCount = 0

                cache.clearDocs()
                prefs.cloneComplete = true
                cache.queueActions(local.keys, PhotoCache.ACTION_INDEX)
            }

            if (toDelete.isNotEmpty()) {
                // a photo moved or renamed is the same file under a new name: what the owner put on it moves with it
                carryOver(toDelete, local.values.filter { it.id !in indexedIds })
                toDelete.chunked(500).forEach { batch ->
                    solr.delete(batch)
                    cache.removeDocs(batch)
                    cache.clearActions(batch)
                    deleted += batch.size
                }
                toDelete.clear()
            }

            val queued = cache.actions(PhotoCache.ACTION_INDEX).mapNotNull { local[it] }
            expected = queued.size
            // new photos show in the list at once, marked as syncing, until their document comes back
            val arriving = queued.filter { it.id !in indexedIds && skippedSizes[it.id] != it.sizeBytes }
            if (arriving.isNotEmpty()) {
                val exact = arriving.size <= EXACT_TAKEN_MAX
                cache.putIncoming(arriving) { takenForList(it, exact) }
                progress(phase)
            }
            // ends when the last batch on the way is answered; what stops one of them stops them all
            kotlinx.coroutines.coroutineScope {
                onWay = this
                for (photo in queued) queue(photo)
                if (pending.isNotEmpty()) {
                    val batch = pending.toList()
                    pending.clear()
                    ingest(batch)
                }
                sendWholePdfs()
            }
            onWay = null

            solr.commit()
            if (movedAway) runCatching { com.opensolr.photos.storage.Deletions.push(context) }

            try {
                val sentWords = edits.sendWords { done, all ->
                    onProgress(Progress(AppText.s(R.string.sy_saving_words, Actions.formatCount(done.toLong()), Actions.formatCount(all.toLong())), done, all))
                }
                // searchable and counted at once, here and on the other devices
                if (sentWords > 0) { solr.commit(); prefs.facetsJson = null }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {

            }
            if (rebuild) prefs.rebuildApproved = false
            // only what this run actually sent: anything asked for in the meantime stays queued
            // and what is not on this phone any more cannot be read here: it is not waited for without end
            val here = com.opensolr.photos.storage.LocalFiles
            val gone = if (here.ready.value) forced.filter { it !in sent && it !in local && !here.has(it) } else emptyList()
            if (forced.isNotEmpty() || sent.isNotEmpty()) Resyncing.done(prefs, sent + gone)
            if (wordingReset.isNotEmpty()) prefs.wordingResetIds = prefs.wordingResetIds - wordingReset
            if (rereadSince > 0) prefs.rereadAllSince = 0L
            cache.removeAllExcept(local.keys)
            cache.keepSkippedOnly(local.keys)
            refreshAccount(session, connection)
            val message = endMessage(indexShort, vectorAllowed)
            val indexAfter = cache.docCount()
            cache.addSeen(local.keys)
            prefs.folderStamp = foldersBefore
            return report("ok", added, deleted, failed, localCount, indexCount, message, recreated, indexAfter)
        } catch (e: CancellationException) {
            throw e
        } catch (e: SyncStoppedException) {

            commitQuietly()
            return report("stopped", added, deleted, failed, localCount, indexCount,
                AppText.p(R.plurals.sy_stopped_after, added, Actions.formatCount(added.toLong())), recreated)
        } catch (e: LowBatteryException) {
            commitQuietly()
            return report("waiting_battery", added, deleted, failed, localCount, indexCount,
                AppText.s(R.string.sy_battery, batteryPercent().toString(), Actions.formatCount(added.toLong()), Actions.formatCount(e.photos.toLong())), recreated)
        } catch (e: RestoreRefusedException) {
            commitQuietly()
            return report("failed", added, deleted, failed, localCount, indexCount, AppText.s(R.string.sy_restore_refused, Actions.formatCount(e.refused.toLong())), recreated)
        } catch (e: RetryLaterException) {
            retryAfterMs = (e.afterSeconds * 1000L).coerceIn(60_000L, HOUR_MS)
            commitQuietly()
            return report("retry_later", added, deleted, failed, localCount, indexCount, e.message ?: "", recreated)
        } catch (e: SignInRequiredException) {
            prefs.pendingNotice = AppText.s(R.string.sy_signin_notice)
            Notifier.signInRequired(context)
            return report("sign_in_required", added, deleted, failed, localCount, indexCount, e.message ?: "", recreated)
        } catch (e: QuotaExceededException) {
            commitQuietly()
            val reset = e.resetsAt?.takeIf { it.isNotBlank() }?.let { AppText.s(R.string.sy_resets_on, it.substringBefore(' ')) } ?: ""
            Notifier.planLimit(
                context, AppText.s(R.string.sy_quota_title),
                AppText.s(R.string.sy_quota_text, Actions.formatCount(added.toLong()), reset)
            )
            return report("stopped_quota", added, deleted, failed, localCount, indexCount, AppText.s(R.string.sy_quota_report, reset), recreated)
        } catch (e: PlanLimitException) {
            Notifier.planLimit(
                context, AppText.s(R.string.sy_full_title),
                AppText.s(R.string.sy_full_text)
            )
            return report("stopped_plan_limit", added, deleted, failed, localCount, indexCount, e.message ?: "", recreated)
        } catch (e: OpensolrException) {
            commitQuietly()
            return report("failed", added, deleted, failed, localCount, indexCount, friendlyMessage(e, AppText.s(R.string.sy_failed)), recreated)
        } catch (e: Exception) {
            commitQuietly()
            return report("failed", added, deleted, failed, localCount, indexCount, AppText.s(R.string.sy_stopped_err, friendlyMessage(e, AppText.s(R.string.sy_try_later))), recreated)
        } finally {
            try {
                cache.pruneIncoming(onPhone)
            } catch (e: Exception) {
            }
            runCatching { reader?.close() }
            reader = null
        }
    }

    /**
     * The files of the chosen folders, with what settles which item each one is: a clip once given an id of its own,
     * a copy of an item the library holds, a file that only shares its name with another phone's, and the files of
     * items deleted elsewhere. Null when Android does not answer.
     */
    private suspend fun settledFiles(solr: SolrClient, onProgress: suspend (Progress) -> Unit): Map<String, LocalPhoto>? {
        // Android not answering is not "no photos": nothing is compared, nothing is removed
        var local = MediaScanner.scan(context, prefs.folders, cache.aliases(), com.opensolr.photos.media.ScanOptions.of(context))
            ?: return null
        // Another phone's file under the same folder and name (WhatsApp, screenshots) is a different photo:
        // this phone's file gets an id of its own, so neither replaces the other in the index or the backup.
        // a clip brought down from the backup once got an id of its own here, as if it were another clip
        if (!prefs.clipAliasesChecked) {
            if (dropFalseClipAliases(local, solr)) {
                local = MediaScanner.scan(context, prefs.folders, cache.aliases(), com.opensolr.photos.media.ScanOptions.of(context))
                    ?: return null
            }
            prefs.clipAliasesChecked = true
        }
        // this phone's own file, rewritten by the camera after it was first sent, once got an id of its own as if another
        // phone's: the second item goes everywhere and the file takes its own item back, sent again as it is now
        if (dropFalseOwnAliases(local, solr)) {
            local = MediaScanner.scan(context, prefs.folders, cache.aliases(), com.opensolr.photos.media.ScanOptions.of(context))
                ?: return null
        }
        // a file a restore wrote (Android added an extension to its name) that an install did not know as the item's own
        // file and sent as a new item: the new item goes everywhere and the file is the item's own again
        if (dropRestoredCopiesSentAsNew(local, solr)) {
            local = MediaScanner.scan(context, prefs.folders, cache.aliases(), com.opensolr.photos.media.ScanOptions.of(context))
                ?: return null
        }
        // the original's file, brought back and sent as a new photo before it was known as the original's: the original stays
        if (dropSecondsOfRestored(local, solr)) {
            local = MediaScanner.scan(context, prefs.folders, cache.aliases(), com.opensolr.photos.media.ScanOptions.of(context))
                ?: return null
        }
        // items an earlier install of this app made for this phone's own files, under an id this install does not give them
        dropOldItemsOfOwnFiles(local, solr)
        val seenBefore = cache.seenIds()
        // files keep arriving while the first ones are read: each new list is looked at too, until one brings nothing unread
        val examined = HashSet<String>()
        while (adoptCopies(local, seenBefore, examined, onProgress)) {
            local = MediaScanner.scan(context, prefs.folders, cache.aliases(), com.opensolr.photos.media.ScanOptions.of(context))
                ?: return null
        }
        val clashes = clashesAmong(local.values.filter { it.id !in seenBefore && it.page <= 1 }, onProgress)
        if (clashes.isNotEmpty()) {
            val device = com.opensolr.photos.auth.AuthFlow.deviceId(context)
            for (photo in clashes) {
                val fileId = photo.parentId ?: photo.id
                val ownFile = MediaScanner.photoId(MediaScanner.folderKey(photo.folder) + photo.fileName + "@" + device)
                if (photo.parentId == null) cache.putAlias(photo.id, ownFile)
                else for (n in 1..photo.pages) cache.putAlias(MediaScanner.pageId(fileId, n), MediaScanner.pageId(ownFile, n))
            }
            val before = local.keys + clashes.map { MediaScanner.photoId(MediaScanner.folderKey(it.folder) + it.fileName + "@" + device) }
            val known = cache.docSizes()
            // what arrived after the last look waits for the next sync, where it is looked at like the rest
            local = (MediaScanner.scan(context, prefs.folders, cache.aliases(), com.opensolr.photos.media.ScanOptions.of(context)) ?: return null)
                .filter { (id, photo) -> id in before || id in known || photo.parentId != null }
        }
        // items deleted on any device: a file of theirs still here (waiting for the owner's yes) is never indexed
        // again; a file of that name written well after the deletion is a new item
        val dead = cache.deletedAmong(local.keys)
        if (dead.isNotEmpty()) {
            val renewed = dead.filter { (id, at) -> (local[id]?.modifiedSec ?: 0L) * 1000L > at + 60_000L }.keys
            if (renewed.isNotEmpty()) cache.forgetDeleted(renewed)
            local = local.filterKeys { it !in dead || it in renewed }
        }
        return local
    }

    /**
     * Of the files this phone never had before, those that only share a name with an item. The same size and date is the item's
     * own file, as everywhere else in the comparison; the others are read. What is settled is kept at once: a run cut short reads nothing twice.
     */
    private suspend fun clashesAmong(unsure: List<LocalPhoto>, onProgress: suspend (Progress) -> Unit): List<LocalPhoto> {
        if (unsure.isEmpty()) return emptyList()
        val known = cache.docSizes()
        val (same, toRead) = unsure.filter { it.id in known }.partition { p -> known[p.id]!!.let { it.first == p.sizeBytes && it.second > 0 && it.second == p.modifiedSec } }
        cache.addSeen(same.map { it.id })
        val clashes = ArrayList<LocalPhoto>()
        toRead.chunked(WEIGH_BATCH).forEachIndexed { n, batch ->
            val read = weigh(batch) { i, p -> onProgress(Progress(AppText.s(R.string.sy_recognising), n * WEIGH_BATCH + i, toRead.size, p.fileName)) }
            val (own, other) = batch.partition { p -> cache.doc(p.id)?.let { sameFile(it, p, read[p.id]) } ?: true }
            cache.addSeen(own.map { it.id })
            clashes += other
        }
        return clashes
    }

    // What an earlier version could not read is tried once again, once.
    private fun retryOnce() {
        // 3.23.0 reads more kinds of clips: what an earlier version could not read is tried once again
        val sp = context.getSharedPreferences("opensolr_photos", Context.MODE_PRIVATE)
        if (!sp.getBoolean("skipped_retry_3232", false)) {
            cache.skipped().forEach { cache.clearSkipped(it.id) }
            sp.edit().putBoolean("skipped_retry_3232", true).apply()
        }
        // clips indexed without picture, length or date (Android could not read them) are read once more:
        // the app now reads such files itself
        if (!sp.getBoolean("noread_retry_3240", false)) {
            val unread = cache.docIdsWhere("json LIKE '%\"no_picture_b\":true%'")
            if (unread.isNotEmpty()) Resyncing.ask(prefs, unread)
            sp.edit().putBoolean("noread_retry_3240", true).apply()
        }
    }

    private fun endMessage(indexShort: String, vectorAllowed: Boolean): String = when {
        indexShort.isNotEmpty() -> indexShort
        shortAllowance.isNotEmpty() -> shortAllowance
        withoutWords > 0 -> {
            val n = AppText.p(R.plurals.sy_n_photos, withoutWords, Actions.formatCount(withoutWords.toLong()))
            if (!vectorAllowed) AppText.s(R.string.sy_no_recognition, n) else AppText.s(R.string.sy_no_words, n)
        }
        else -> ""
    }

    /** A rebuild: the clone is read first when it is missing, then the index is emptied and given its configuration. The connection in use, and whether the clone has documents to put back. */
    private suspend fun emptyForRebuild(session: Session, from: IndexConnection, onProgress: suspend (Progress) -> Unit): Pair<IndexConnection, Boolean> {
        var connection = from
        var solr = SolrClient(connection)
        // the clone is read before the index goes, so the index comes back from it and nothing is sent again
        if (edits.cloneMissing()) {
            onProgress(Progress(AppText.s(R.string.sy_reading_once), 0, 0))
            withFreshPassword(session, { connection = it; solr = SolrClient(it) }) { edits.readIndexIntoCache { n, all -> onProgress(Progress(AppText.s(R.string.sy_reading_once), n, all)) } }
            migrateIds()
        }
        onProgress(Progress(AppText.s(R.string.sy_resetting), 0, 0))
        // everything the index holds must be here before it goes: what other phones sent, and what is hidden on this one
        if (cache.docCount() + cache.parkedCount() < withFreshPassword(session, { connection = it; solr = SolrClient(it) }) { solr.count() }) edits.readIndexIntoCache { n, all -> onProgress(Progress(AppText.s(R.string.sy_reading_once), n, all)) }
        cache.unparkAll()
        solr.deleteAll()
        prefs.restoreAfter = ""
        indexes.applyConfig(session, connection) { onProgress(Progress(it, 0, 0)) }
        noteIndexChecked(connection)
        prefs.rebuildApproved = false
        return connection to (cache.docCount() > 0)
    }

    /** The index against the clone: an emptied index is filled back from the clone, a short one is reported. The connection in use, and what to say when the index is short. */
    private suspend fun indexAgainstClone(session: Session, from: IndexConnection, onPhone: Set<String>, onProgress: suspend (Progress) -> Unit): Pair<IndexConnection, String> {
        var connection = from
        var solr = SolrClient(connection)
        var indexShort = ""
        if (edits.cloneMissing()) {
            onProgress(Progress(AppText.s(R.string.sy_reading_once), 0, 0))
            withFreshPassword(session, { connection = it; solr = SolrClient(it) }) { edits.readIndexIntoCache { n, all -> onProgress(Progress(AppText.s(R.string.sy_reading_once), n, all)) } }
            migrateIds()
        }
        val inClone = cache.docCount() + cache.parkedCount() - cache.deletedDocCount()
        val inIndex = withFreshPassword(session, { connection = it; solr = SolrClient(it) }) { solr.count() }
        if (inIndex == 0L && inClone > 0) {
            prefs.restoreFromClone = true
            prefs.restoreAfter = ""
            withFreshPassword(session, { connection = it; solr = SolrClient(it) }) { restoreFromClone(session, connection, onProgress) }
            prefs.restoreFromClone = false
        } else if (inIndex < inClone) {
            val held = idsInIndex(solr)
            val back = if (held == null) 0 else withFreshPassword(session, { connection = it; solr = SolrClient(it) }) { putBack(session, connection, held, onProgress) }
            if (back > 0) solr.commit()
            val left = inClone - (if (held == null) 0 else dropGhosts(held, onPhone))
            if (inIndex + back < left) indexShort = AppText.s(R.string.sy_index_short, Actions.formatCount(inIndex + back), Actions.formatCount(left.toLong()))
        }
        return connection to indexShort
    }

    private class Compared(val known: Set<String>, val gone: List<String>, val moved: Int)

    /**
     * The files against what the index holds: what is gone from this phone, what moved to a new name (taken out as a
     * deletion, its words carried over), and what is new or changed, queued to be read.
     */
    private suspend fun compare(
        solr: SolrClient, local: Map<String, LocalPhoto>, aiAvailable: Boolean, rereadSince: Long, forced: Set<String>,
        weighed: MutableMap<String, String>, onProgress: suspend (Progress) -> Unit,
    ): Compared {
        val gone = ArrayList<String>()
        var movedCount = 0
        // a folder added back brings its kept photos back as they were: nothing is read again
        val roots = com.opensolr.photos.media.EditedHere.keptRoots(context, prefs.folders)
        cache.unparkInside(roots)
        cache.parkOutside(roots)
        dropGoneParked(solr)
        val known = cache.docSizes()
        
        val comparing = AppText.s(R.string.sy_comparing)
        onProgress(Progress(comparing, 0, 0))

        // many photos gone at once is a phone that cannot see them, not an owner who deleted them:
        // they stay in the index until the owner says otherwise on the Sync screen
        // a photo the storage backend holds (restored as a 720 px copy, or about to be) is not missing
        val cloud = cache.cloudIds() + cache.remoteIds()
        // only a file this phone once had can be missing here; what other phones indexed is theirs
        val seen = cache.seenIds()
        val missing = known.keys.filter { it !in local && it !in cloud && it in seen }
        if (missing.size * 2 > known.size && !prefs.removeMissingApproved) {
            prefs.missingHeld = missing.size
            shortAllowance = AppText.s(R.string.sy_missing_many, Actions.formatCount(missing.size.toLong()))
        } else {
            prefs.missingHeld = 0
            prefs.removeMissingApproved = false
            gone += missing
        }

        // a backed-up photo moved or renamed on this phone: the very same file (same md5) under a new name.
        // The old entry goes everywhere, as a deletion (index, backend, the other phones), and what the owner
        // put on it goes to the new name, which is read and backed up as a new photo: no duplicate is left.
        val keptHere = cache.cloudIds()
        val strays = known.keys.filter { it !in local && it in cloud && it in seen && it !in keptHere }
        if (strays.isNotEmpty()) {
            val moved = movedTo(strays, local.values.filter { it.id !in known }) { done, all -> onProgress(Progress(comparing, done, all)) }
            if (moved.isNotEmpty()) {
                carryOver(moved, local.values.filter { it.id !in known })
                moved.chunked(500).forEach { batch -> solr.delete(batch) }
                // the other phones hear of it only once the new name is in the index, so each keeps its
                // own file of the item under that name
                com.opensolr.photos.storage.Deletions.deletedHere(context, moved, tell = false)
                movedCount += moved.size
            }
        }

        val waiting = cache.wordRetriesWaiting(System.currentTimeMillis())

        val toIndex = ArrayList<String>()
        val needWords = if (!aiAvailable) emptySet() else cache.docsWithoutWords().toSet() - waiting
        val reread = if (rereadSince > 0) cache.docsIndexedBefore(rereadSince).toSet() else emptySet()
        // a known photo whose clone entry points at another phone's file (or an old MediaStore row) takes
        // this phone's id and path, in the clone only: the shared index is never rewritten for it
        val where = cache.docMedia()
        val remoteNow = cache.remoteIds()

        fun touched(photo: LocalPhoto): Boolean = known[photo.id].let { it == null || it.first != photo.sizeBytes || (it.second > 0 && it.second != photo.modifiedSec) }
        // only the files that differ from what the library knows are opened: those are the ones counted
        val toOpen = local.values.filter { it.id in known && touched(it) }
        val ahead = HashMap<String, String>()
        var opened = 0
        local.values.forEach { photo ->
            val stamp = known[photo.id]
            if (stamp != null) {
                val was = where[photo.id]
                if (was != null && (was.first != photo.mediaId || was.second != photo.absolutePath)) {
                    cache.relocateDoc(photo.id, photo.mediaId, photo.absolutePath)
                }
            }

            val changed = touched(photo)
            if (changed && stamp != null) {
                if (opened % WEIGH_BATCH == 0) {
                    val from = opened
                    ahead.clear()
                    ahead += weigh(toOpen.subList(from, minOf(from + WEIGH_BATCH, toOpen.size))) { i, p -> onProgress(Progress(comparing, from + i, toOpen.size, p.fileName)) }
                }
                opened++
                // the file changed: the same picture (its pixels) means only the metadata did, and a photo
                // is sent again only when the picture itself changed
                val now = ahead[photo.id] ?: PhotoReader.fileMd5(context, photo)
                if (now != null) weighed[photo.id] = now
                // byte for byte the file the library knows: its picture needs no look, and its words were taken when it was read
                val sameFile = now != null && cache.docFileHash(photo.id) == now
                val wasPixels = if (sameFile) null else cache.doc(photo.id)?.json?.let { runCatching { org.json.JSONObject(it).optString("pixel_hash") }.getOrNull() }?.ifBlank { null }
                val nowPixels = if (wasPixels == null) null else PhotoReader.pixelHash(context, photo.uri)
                val samePicture = sameFile || (wasPixels != null && wasPixels == nowPixels)
                if (samePicture) {
                    cache.updateDocSize(photo.id, photo.sizeBytes, photo.modifiedSec, now)
                    if (wasPixels != null) takeWordsFromFile(photo)
                    if (photo.id !in forced && photo.id !in needWords && photo.id !in reread) return@forEach
                } else if (photo.id in remoteNow) {
                    // the picture itself changed (an edit): the backup's full copy and 720 px copy are sent again
                    com.opensolr.photos.storage.Changed.mark(context, listOf(photo.id))
                    cache.removeRemote(listOf(photo.id))
                }
            }
            if (changed || photo.id in forced || photo.id in needWords || photo.id in reread) {
                toIndex += photo.id
            }
        }

        if (toOpen.isNotEmpty()) onProgress(Progress(comparing, toOpen.size, toOpen.size))
        cache.queueActions(toIndex, PhotoCache.ACTION_INDEX)
        return Compared(known.keys, gone, movedCount)
    }

    // the text reader of this run, loaded on the first photo that needs it
    private var reader: com.opensolr.photos.media.TextReader? = null
    private fun textReader(): com.opensolr.photos.media.TextReader = reader ?: com.opensolr.photos.media.TextReader(context).also { reader = it }

    private fun takenForList(photo: LocalPhoto, exact: Boolean): Long =
        (if (exact) PhotoReader.takenAsIndexed(context, photo.uri) else null)
            ?: photo.dateTakenMs.takeIf { it > 0 }
            ?: photo.fileDateMs

    private val paceDoor = kotlinx.coroutines.sync.Mutex()

    /** Files read side by side: as many as this phone has room for. */
    private fun readLanes(): Int {
        val low = context.getSystemService(android.app.ActivityManager::class.java)?.isLowRamDevice == true
        return if (low) 1 else (Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 4)
    }

    @Volatile private var serviceDown = false

    /** A failed answer is asked for [again], a few times with a pause between: a restart of the service takes a second or two. */
    private suspend fun <T> retrying(again: Boolean = true, block: suspend () -> T): T {
        var asked = 0
        while (true) {
            paceDoor.withLock { pace() }
            try {
                return block().also { serviceDown = false }
            } catch (e: RateLimitedException) {
                throw RetryLaterException(e.retryAfterSeconds)
            } catch (e: ServiceException) {
                // still failing after every pause: the next ones are asked once, until one is answered
                if (!again || serviceDown || asked >= ASK_AGAIN_MS.size) { if (again) serviceDown = true; throw e }
                android.util.Log.w("OpensolrSync", "asked again: ${e.message}")
                delay(ASK_AGAIN_MS[asked++])
            }
        }
    }

    private suspend fun pace() {
        val limits = prefs.account ?: return
        val now = System.currentTimeMillis()
        while (callTimes.isNotEmpty() && now - callTimes.first() > HOUR_MS) callTimes.removeFirst()
        val lastMinute = callTimes.count { now - it <= MINUTE_MS }
        var waitMs = 0L
        if (lastMinute >= (limits.maxPerMinute * PACE_SHARE).toInt().coerceAtLeast(1)) {
            val oldestInMinute = callTimes.first { now - it <= MINUTE_MS }
            waitMs = maxOf(waitMs, MINUTE_MS - (now - oldestInMinute) + 500)
        }
        if (callTimes.size >= (limits.maxPerHour * PACE_SHARE).toInt().coerceAtLeast(1)) {
            waitMs = maxOf(waitMs, HOUR_MS - (now - callTimes.first()) + 500)
        }

        if (waitMs > MINUTE_MS) throw RetryLaterException(waitMs / 1000)
        if (waitMs > 0) delay(waitMs)
        callTimes.addLast(System.currentTimeMillis())
    }

    /** Kept photos of removed folders that were deleted from the phone meanwhile leave the index too. */
    private suspend fun dropGoneParked(solr: SolrClient) {
        val gone = ArrayList<String>()
        cache.forEachParkedMedia { rows ->
            val alive = MediaScanner.existing(context, rows.map { it.second }.filter { it > 0 })
            val missing = rows.filter { it.second <= 0 || it.second !in alive }
            // a MediaStore id can change on a rescan: the file itself is looked for before anything is dropped
            val onDisk = MediaScanner.existingPaths(context, missing.map { it.third }.filter { it.isNotEmpty() })
            missing.forEach { (id, _, path) -> if (path !in onDisk) gone += id }
        }
        // only files this phone once had; another phone's photos are never dropped from here
        val seen = cache.seenIds()
        gone.retainAll { it in seen }
        val parked = cache.parkedCount()
        if (parked > 0 && gone.size * 2 > parked) return
        gone.chunked(500).forEach { batch ->
            solr.delete(batch)
            cache.dropParked(batch)
        }
    }

    /**
     * Photos about to leave the index whose file is still on the phone under another name (same md5): their tags,
     * people, wording and place are given to the new name before it is read, so they are sent and written again.
     */
    /** Of [leaving], those whose file is on the phone under another name: same size and same md5 as one of [arriving]. */
    /**
     * Of [batch], the new files another phone has indexed already (asked of the index as it is this instant): the
     * same id and the same bytes. Their documents go into the clone with this phone's place of the file. An index
     * that does not answer changes nothing: the files are read and sent as usual.
     */
    private suspend fun takeFromIndex(solr: SolrClient, batch: List<LocalPhoto>): Set<String> {
        val fresh = batch.filter { cache.doc(it.id) == null }
        if (fresh.isEmpty()) return emptySet()
        val docs = try {
            solr.byIds(fresh.map { it.id }, com.opensolr.photos.search.EditRepository.CLONE_FIELDS)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return emptySet()
        }
        if (docs.isEmpty()) return emptySet()
        val byId = fresh.associateBy { it.id }
        val hashes = HashMap<String, String?>()
        val out = HashSet<String>()
        for (d in docs) {
            val photo = byId[d.optString("id")] ?: continue
            if (d.optLong("size_bytes") != photo.sizeBytes) continue
            val theirs = d.optString("file_hash")
            if (theirs.isBlank()) continue
            val ours = hashes.getOrPut(photo.absolutePath) { PhotoReader.fileMd5(context, photo) }
            val same = theirs == ours || (photo.kind == com.opensolr.photos.media.Kind.VIDEO && theirs == PhotoReader.fileMd5(context, photo.uri))
            if (!same) continue
            edits.storeDoc(photo.id, d, indexedAt = Actions.solrDateMillis(d.optString("indexed_at")) ?: System.currentTimeMillis(), read = true)
            cache.relocateDoc(photo.id, photo.mediaId, photo.absolutePath)
            cache.clearActions(listOf(photo.id))
            cache.removeIncoming(listOf(photo.id))
            out += photo.id
        }
        if (out.isNotEmpty()) com.opensolr.photos.data.CloneChanges.changed()
        return out
    }

    /**
     * A file here that is, byte for byte, an item the library already holds under another name or folder (a copy an
     * earlier install brought down, "name (1)" beside "name", the same file kept where Android allowed it) is that
     * item on this phone: it takes the item's id, so it is never indexed or backed up a second time. A file this
     * phone itself once had under the item's own name is left to the moved-file rule. True when any was taken.
     */
    private suspend fun adoptCopies(local: Map<String, LocalPhoto>, seen: Set<String>, examined: MutableSet<String>, onProgress: suspend (Progress) -> Unit): Boolean {
        val known = cache.docSizes()
        val strangers = local.values.filter { it.page <= 1 && it.id !in known && it.id !in examined }
        if (strangers.isEmpty()) return false
        val bySize = cache.docsOfSizes(strangers.map { it.sizeBytes })
        if (bySize.isEmpty()) return false
        @Suppress("DEPRECATION")
        val root = android.os.Environment.getExternalStorageDirectory().absolutePath.trimEnd('/') + "/"
        var taken = false
        examined += strangers.map { it.id }
        // only a file of a size the library knows is opened; each batch is settled before the next one is read, so a run cut short loses nothing
        val look = strangers.filter { it.sizeBytes in bySize }
        var weighed: Map<String, String> = emptyMap()
        for ((n, photo) in look.withIndex()) {
            if (n % WEIGH_BATCH == 0) weighed = weigh(look.subList(n, minOf(n + WEIGH_BATCH, look.size))) { i, p -> onProgress(Progress(AppText.s(R.string.sy_recognising), n + i, look.size, p.fileName)) }
            val rows = bySize[photo.sizeBytes] ?: continue
            // its own name, the names it can be a copy of, and the name it had before Android added an extension when a restore wrote it
            val names = HashSet<String>().apply {
                add(photo.fileName)
                addAll(MediaScanner.copyOrigins(photo.fileName))
                MediaScanner.beforeAddedExtension(photo.fileName)?.let { add(it) }
            }
            val isPdf = photo.kind == com.opensolr.photos.media.Kind.PDF
            val tried = HashSet<String>()
            for ((rowId, path) in rows) {
                val name = path.substringAfterLast('/')
                // the name a restore gives it here when another item has its own
                val marked = !isPdf && photo.fileName == com.opensolr.photos.storage.StorageEngine.markedName(name, rowId)
                if ((name !in names && !marked) || !tried.add(path)) continue
                val folder = MediaScanner.folderKey(path.removePrefix(root).substringBeforeLast('/', ""))
                // the item's own id: a page's file is known by the id of its first page
                val fileId = if (isPdf) MediaScanner.photoId(folder + name) else rowId
                val itemId = if (isPdf) MediaScanner.pageId(fileId, 1) else rowId
                if (itemId == photo.id) continue
                val doc = cache.doc(itemId) ?: continue
                val here = itemId in local
                // where a restore writes the item's file when Android keeps its kind out of the item's folder: the item's own file, brought back
                val restored = name == photo.fileName && com.opensolr.photos.storage.StorageEngine.isKeptElsewhere(folder, name, MediaScanner.folderKey(photo.folder))
                // the item's own file was on this phone and is gone: a move or a rename, handled as such
                if (!here && !restored && itemId in seen) continue
                // the item's own file is here too: only a copy of it in its own folder is the same item
                if (here && !restored && (name == photo.fileName || folder != MediaScanner.folderKey(photo.folder))) continue
                if (!sameFile(doc, photo, weighed[photo.id])) continue
                if (isPdf) {
                    val own = photo.parentId ?: continue
                    cache.putAlias(own, fileId)
                    for (n in 1..photo.pages) cache.putAlias(MediaScanner.pageId(own, n), MediaScanner.pageId(fileId, n))
                } else {
                    cache.putAlias(photo.id, itemId)
                    // read whole just now: the comparison after this has nothing to read of it again
                    cache.updateDocSize(itemId, photo.sizeBytes, photo.modifiedSec)
                }
                taken = true
                break
            }
        }
        return taken
    }

    /** Every id the index holds; null when it could not be walked whole, or holds none: nothing is decided on that. */
    private suspend fun idsInIndex(solr: SolrClient): Set<String>? {
        val ids = HashSet<String>()
        try {
            solr.forEachDoc("id", pageSize = 10000) { d -> d.optString("id").takeIf { it.isNotEmpty() }?.let { ids += it } }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return null
        }
        return ids.ifEmpty { null }
    }

    /**
     * Items the index lost although nobody deleted them: the backup holds them, the account has no deletion of them and
     * this phone still has their documents whole. They go back as they were, words, people and tags included, from
     * whichever phone has them, and no picture is read again. Returns how many went back.
     */
    private suspend fun putBack(session: Session, connection: IndexConnection, inIndex: Set<String>, onProgress: suspend (Progress) -> Unit): Int {
        // a deletion not heard of yet would be undone: without the account's list nothing is put back
        try {
            com.opensolr.photos.storage.Deletions.push(context)
            com.opensolr.photos.storage.Deletions.pull(context)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return 0
        }
        val backed = cache.remoteIds()
        val lost = cache.docSizes().keys.filter { it !in inIndex && it in backed }
        if (lost.isEmpty()) return 0
        val gone = cache.deletedAmong(lost).keys
        val ids = lost.filter { it !in gone }.sorted()
        var done = 0
        ids.chunked(RESTORE_BATCH).forEach { batch ->
            if (SyncWorker.stopRequested.get()) throw SyncStoppedException()
            val docs = batch.mapNotNull { id ->
                cache.doc(id)?.json?.let { json -> runCatching { JSONObject(json).apply { PhotoCache.ANSWER_KEYS.forEach { remove(it) } }.toString() }.getOrNull() }
            }
            if (docs.isNotEmpty()) done += restoreBatch(session, connection, docs).count { it }
            onProgress(Progress(AppText.s(R.string.sy_restoring), done, ids.size))
        }
        return done
    }

    /**
     * Clone entries of items that are nowhere any more: not in the index, not a file of this phone, not held by
     * the backend, nothing of the owner's waiting on them. Only the clone entry goes. An index that cannot be
     * walked whole changes nothing. Returns how many went.
     */
    private fun dropGhosts(inIndex: Set<String>, onPhone: Set<String>): Int {
        val parkedGone = cache.parkedIds().filter { it !in inIndex }
        parkedGone.chunked(500).forEach { cache.dropParked(it) }
        val backed = cache.remoteIds()
        val absent = cache.docSizes().keys.filter { it !in inIndex && it !in onPhone && it !in backed }
        if (absent.isEmpty()) return parkedGone.size
        val waiting = cache.pendingAmong(absent)
        val ghosts = absent.filter { it !in waiting }
        ghosts.chunked(500).forEach { cache.removeDocs(it) }
        if (ghosts.isNotEmpty()) com.opensolr.photos.data.CloneChanges.changed()
        return ghosts.size + parkedGone.size
    }

    private suspend fun movedTo(leaving: Collection<String>, arriving: List<LocalPhoto>, count: suspend (Int, Int) -> Unit): List<String> {
        if (arriving.isEmpty()) return emptyList()
        val byHash = HashMap<String, String>()
        leaving.forEach { id -> cache.docFileHash(id)?.let { byHash[it] = id } }
        if (byHash.isEmpty()) return emptyList()
        // only files of a size one of the leaving photos had are hashed, so a big import costs nothing extra
        val sizes = leaving.mapNotNull { cache.doc(it)?.sizeBytes }.toHashSet()
        val out = LinkedHashSet<String>()
        val look = arriving.filter { it.sizeBytes in sizes }
        for ((n, photo) in look.withIndex()) {
            count(n, look.size)
            val hash = PhotoReader.fileMd5(context, photo) ?: continue
            byHash[hash]?.let { out += it }
        }
        return out.toList()
    }

    private fun carryOver(leaving: Collection<String>, arriving: List<LocalPhoto>) {
        if (arriving.isEmpty()) return
        val byHash = HashMap<String, String>()
        leaving.forEach { id -> cache.docFileHash(id)?.let { byHash[it] = id } }
        if (byHash.isEmpty()) return
        // only files of a size one of the leaving photos had are hashed, so a big import costs nothing extra
        val sizes = leaving.mapNotNull { cache.doc(it)?.sizeBytes }.toHashSet()
        for (photo in arriving) {
            if (photo.sizeBytes !in sizes) continue
            val hash = PhotoReader.fileMd5(context, photo) ?: continue
            val from = byHash[hash] ?: continue
            val doc = cache.doc(from) ?: continue
            val own = cache.getEdits(from)
            // the owner's wording: theirs on this phone, else a meaning that is not just the model's labels joined
            val labels = runCatching { org.json.JSONObject(doc.json ?: "{}").optJSONArray("labels") }.getOrNull()
                ?.let { a -> (0 until a.length()).joinToString(", ") { a.optString(it) } }.orEmpty()
            val wording = own?.meaning ?: doc.meaning?.takeIf { it.isNotBlank() && it != labels }
            cache.putEdits(photo.id, PhotoCache.Edits(own?.tags ?: doc.tags, wording, own?.persons ?: doc.persons))
            val place = cache.setPlaces(listOf(from))[from]
                ?: com.opensolr.photos.search.parseLatLon(runCatching { org.json.JSONObject(doc.json ?: "{}").optString("location") }.getOrNull())
                    ?.let { PhotoCache.SetPlace(photo.id, it.first, it.second, owner = true, written = false) }
            place?.let { cache.putSetPlace(it.copy(id = photo.id, written = false, synced = false)) }
        }
    }

    /**
     * The faces of a photo about to go up: read now unless this phone already has them for this file, the names
     * the file carries put on them, then the people already known matched. As one string for the index.
     */
    private fun readFaces(photo: LocalPhoto, people: Map<String, List<FloatArray>>, upright: android.graphics.Bitmap?): String? {
        cache.adoptFaces(photo.id, photo.mediaId)
        if (!cache.faceScanned(photo.id, photo.sizeBytes)) {
            val bitmap = upright ?: return null
            val found = try { com.opensolr.photos.media.FaceEngine.of(context).analyze(bitmap) } catch (e: Exception) { return null }
            com.opensolr.photos.search.FaceMatcher.fromFile(context, cache, photo.uri, cache.putFaces(photo.id, photo.mediaId, photo.sizeBytes, found))
            com.opensolr.photos.search.FaceMatcher.fromOriginal(context, cache, photo.id)
            com.opensolr.photos.search.FaceMatcher.nameOnlyFace(cache, photo.id)
            val stored = cache.facesWithVectors(photo.id)
            com.opensolr.photos.search.FaceMatcher.autoName(cache, edits, photo.id, stored.map { it.first }, stored.map { it.second }, people, queueWords = false)
        }
        return cache.facesForIndex(photo.id, photo.sizeBytes)
    }

    /** A file whose picture did not change but whose metadata did (tags, people, a place put in by another app): the index takes what is new. */
    private fun takeWordsFromFile(photo: LocalPhoto) {
        val doc = cache.doc(photo.id) ?: return
        val file = runCatching { PhotoReader.xmpWordsIn(context, photo) }.getOrNull() ?: return
        val had = cache.getEdits(photo.id)
        val tags = ((had?.tags ?: doc.tags) + file.tags.orEmpty()).distinctBy { it.lowercase() }
        val off = cache.takenOff(photo.id)
        val persons = ((had?.persons ?: doc.persons) + file.persons.filter { it.lowercase() !in off }).distinctBy { it.lowercase() }
        val meaning = had?.meaning ?: file.meaning?.takeIf { doc.meaning.isNullOrBlank() }
        val what = (if (tags.size != (had?.tags ?: doc.tags).size) PhotoCache.TAGS else 0) or
            (if (persons.size != (had?.persons ?: doc.persons).size) PhotoCache.PERSONS else 0) or
            (if (meaning != null && meaning != had?.meaning) PhotoCache.MEANING else 0)
        if (what != 0) {
            cache.putEdits(photo.id, PhotoCache.Edits(tags, meaning, persons))
            cache.queueAction(photo.id, PhotoCache.ACTION_WORDS, what)
        }
        if (cache.setPlaces(listOf(photo.id)).isEmpty() && doc.json?.contains("\"location\"") != true) {
            PhotoReader.readMetadata(context, photo).let { m ->
                if (m.latitude != null && m.longitude != null) {
                    cache.putSetPlace(PhotoCache.SetPlace(photo.id, m.latitude, m.longitude, owner = true, written = true, synced = false))
                    cache.queueAction(photo.id, PhotoCache.ACTION_WORDS)
                }
            }
        }
    }

    /** The emptied index filled again from the local clone, in batches; the server makes the search vector and the place names again. */
    private suspend fun restoreFromClone(session: Session, connection: IndexConnection, onProgress: suspend (Progress) -> Unit) {
        val total = cache.docCount()
        // it goes on from where an earlier run stopped (a refused batch, a lost connection, a stop); a batch is
        // tried again a few times before the run gives up, and the run is retried at the next sync
        val from = prefs.restoreAfter
        var done = if (from.isEmpty()) 0 else cache.docCountUpTo(from)
        cache.forEachDocJson(RESTORE_BATCH, from) { batch, lastId ->
            if (SyncWorker.stopRequested.get()) throw SyncStoppedException()
            // the clone keeps a document as the server answered it, answer keys included: those are not fields
            val docs = batch.map { json ->
                runCatching { org.json.JSONObject(json).apply { PhotoCache.ANSWER_KEYS.forEach { remove(it) } }.toString() }.getOrDefault(json)
            }
            val written = restoreBatch(session, connection, docs)
            val refused = written.count { !it } + (docs.size - written.size).coerceAtLeast(0)
            if (refused > 0) throw RestoreRefusedException(refused)
            prefs.restoreAfter = lastId
            done += batch.size
            onProgress(Progress(AppText.s(R.string.sy_restoring), done, total))
        }
        prefs.restoreAfter = ""
    }

    /** One batch written back, tried again a few times when the service or the network fails for a moment. */
    private suspend fun restoreBatch(session: Session, connection: IndexConnection, docs: List<String>): List<Boolean> {
        var attempt = 0
        while (true) {
            try {
                return api.photosRestore(session, connection.indexName, docs)
            } catch (e: ServiceException) {
                if (++attempt >= RESTORE_TRIES) throw e
            } catch (e: java.io.IOException) {
                if (++attempt >= RESTORE_TRIES) throw e
            }
            delay(RESTORE_RETRY_MS)
        }
    }

    private class RestoreRefusedException(val refused: Int) : Exception()

    private fun batteryPercent(): Int {
        val intent = context.registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED)) ?: return 100
        val level = intent.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, -1)
        return if (level < 0 || scale <= 0) 100 else (level * 100 / scale)
    }

    private suspend fun <T> withFreshPassword(session: Session, onRefreshed: (IndexConnection) -> Unit, block: suspend () -> T): T =
        try {
            block()
        } catch (e: SolrAuthException) {
            onRefreshed(indexes.refreshConnection(session))
            block()
        }

    private suspend fun refreshAccount(session: Session, connection: IndexConnection) {
        try {
            val limits = api.accountSummary(session, connection.indexName, prefs.account)
            prefs.account = limits

            PlanWatch.notifyNew(context, prefs, limits)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
        }
    }

    private suspend fun commitQuietly() {
        try {
            prefs.connection?.let { SolrClient(it).commit() }
        } catch (e: Exception) {
        }
    }

    private fun report(
        status: String,
        added: Int = 0,
        deleted: Int = 0,
        failed: Int = 0,
        localCount: Int = 0,
        indexCount: Int = 0,
        message: String = "",
        recreated: Boolean = false,
        indexAfter: Int = indexCount,
    ) = SyncReport(System.currentTimeMillis(), status, added, deleted, failed, localCount, indexCount, message, recreated, indexAfter)

    private fun warnShortAllowance(left: Int, toRead: Int): String {
        val month = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
        val text = AppText.s(R.string.sy_short_text, Actions.formatCount(left.toLong()), Actions.formatCount(toRead.toLong()))
        val key = "ai_short_$month"
        if (key !in prefs.warnedKeys) {
            Notifier.planLimit(context, AppText.s(R.string.sy_short_title, Actions.formatCount(left.toLong())), text, key)
            prefs.warnedKeys = prefs.warnedKeys + key
        }
        return text
    }

    private fun isoUtc(millis: Long): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(millis)

    companion object {
        private const val WEIGH_LANES = 4
        private const val WEIGH_BATCH = 40
        private const val RESTORE_BATCH = 50
        private const val RESTORE_TRIES = 4
        private const val RESTORE_RETRY_MS = 8_000L

        private const val NEAR_PHOTO_MS = 30 * 60 * 1000L

        private const val DEVICE_WINDOW_MS = 2 * 60 * 60 * 1000L

        private const val READ_BATCH = 10
        private const val SEND_LANES = 3

        /** What one request of whole PDFs carries at most, a single heavier file aside; and how often the pages left over are asked again. */
        private const val PDF_REQUEST_BYTES = 32L * 1024 * 1024
        private const val PDF_REQUEST_PAGES = 300
        private const val PDF_ROUNDS = 4
        private val ASK_AGAIN_MS = longArrayOf(2_000, 8_000)

        private const val QUICK_CHECK_MS = 24 * 60 * 60 * 1000L

        private const val EXACT_TAKEN_MAX = 200

        private const val BATTERY_PAUSE_PERCENT = 10

        private const val PACE_SHARE = 0.8
        private const val MINUTE_MS = 60 * 1000L
        private const val HOUR_MS = 60 * 60 * 1000L
    }
}
