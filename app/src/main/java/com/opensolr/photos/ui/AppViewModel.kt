package com.opensolr.photos.ui

import com.opensolr.photos.R
import com.opensolr.photos.AppText
import com.opensolr.photos.data.distinctWords

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.opensolr.photos.auth.AuthFlow
import com.opensolr.photos.data.AccountLimits
import com.opensolr.photos.data.AppPrefs
import com.opensolr.photos.data.PhotoCache
import com.opensolr.photos.data.SyncReport
import com.opensolr.photos.data.SyncSchedule
import com.opensolr.photos.index.IndexManager
import com.opensolr.photos.media.MediaScanner
import com.opensolr.photos.media.PhotoFolder
import com.opensolr.photos.media.PhotoReader
import com.opensolr.photos.net.AccountIndex
import com.opensolr.photos.net.IndexLimitException
import com.opensolr.photos.net.OpensolrApi
import com.opensolr.photos.net.UpdateCheck
import com.opensolr.photos.net.friendlyMessage
import com.opensolr.photos.net.SignInRequiredException
import com.opensolr.photos.search.FacetValue
import com.opensolr.photos.search.NearFilter
import com.opensolr.photos.search.PhotoPin
import com.opensolr.photos.search.PhotoHit
import com.opensolr.photos.search.EditRepository
import com.opensolr.photos.search.SearchFilters
import com.opensolr.photos.search.SearchRepository
import com.opensolr.photos.sync.PlanWatch
import com.opensolr.photos.sync.SyncScheduler
import com.opensolr.photos.sync.SyncStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.security.MessageDigest

data class FaceReview(val person: String, val faces: List<com.opensolr.photos.data.PhotoCache.FaceRow>)

enum class Screen { SignIn, Welcome, Permissions, Folders, Setup, Search, Sync, Account, Map, Albums, Stats, Storage }

/** What the backend holds and what is still to go, for the Storage screen. */
/** [done] of [total] photos: brought down as originals, brought back as copies, or held by the backup. */
data class StorageCount(val kind: Int, val done: Long, val total: Long) {
    companion object { const val DOWNLOADED = 0; const val RESTORED = 1; const val BACKED_UP = 2 }
}

data class StorageStats(val inBackend: Long, val bytesInBackend: Long, val pending: Int, val cloudOnly: Long, val cloudOnlyBytes: Long, val onPhone: Int = 0, val bytesOnPhone: Long = 0)

data class UiState(
    val screen: Screen,
    val busy: Boolean = false,
    val signInError: String? = null,
    val notice: String? = null,
    val email: String? = null,
    val account: AccountLimits? = null,
    val folders: List<PhotoFolder> = emptyList(),
    val selectedFolders: Set<String> = emptySet(),
    val foldersLoading: Boolean = false,
    val permissionError: String? = null,
    val setupStep: String = "",
    val setupError: String? = null,
    val setupNeedsUpgrade: Boolean = false,
    val query: String = "",

    val searchedQuery: String = "",
    val suggestions: List<String> = emptyList(),
    val didYouMean: String? = null,
    val filters: SearchFilters = SearchFilters(),
    val hits: List<PhotoHit> = emptyList(),
    val numFound: Long = 0,
    val facets: Map<String, List<FacetValue>> = emptyMap(),
    val searching: Boolean = false,
    val pulling: Boolean = false,
    val searchNotice: String? = null,
    val searchError: String? = null,
    val smart: Boolean = false,
    val endReached: Boolean = false,
    val schedule: SyncSchedule = SyncSchedule.WEEKLY,
    val includeVideos: Boolean = true,
    val includePdfs: Boolean = true,
    /** Android lets the app see the PDFs other apps saved; false: they are hidden from it. */
    val pdfAccess: Boolean = true,
    val askPdfAccess: Boolean = false,
    val pdfMaxPages: Int = AppPrefs.DEFAULT_PDF_MAX_PAGES,
    val lastReport: SyncReport? = null,
    /** Photos in the indexed folders right now, in the index right now, and kept from removed folders; null until read. */
    val liveFolderCount: Int? = null,
    val liveIndexCount: Int? = null,
    val parkedCount: Int = 0,
    /** Indexed photos a folder change would take out; the Folders screen asks what to do with them. */
    /** Faces that look like a person just named, waiting for the owner to confirm them. */
    val faceReview: FaceReview? = null,
    val indexName: String? = null,
    val sync: SyncStatus = SyncStatus(false, false, "", 0, 0),
    val showBusyDialog: Boolean = false,
    val accountRefreshing: Boolean = false,
    val accountError: String? = null,
    val foldersReturnTo: Screen = Screen.Setup,
    val pins: List<PhotoPin> = emptyList(),
    /** How many photos the piece of the world on screen really holds, pins drawn or not. */
    val pinsTotal: Int = 0,
    val pinsLoading: Boolean = false,
    val pinsError: String? = null,
    val mapFocus: MapFocus? = null,
    val selecting: Boolean = false,
    val selectedIds: Set<String> = emptySet(),

    val selectedOffscreen: Map<String, PhotoHit> = emptyMap(),

    val selectingGroup: Boolean = false,

    val selectedGroups: Map<String, Set<String>> = emptyMap(),

    val freshBias: Boolean = false,

    val wordsOnly: Boolean = false,

    val queryFacets: Map<String, List<FacetValue>> = emptyMap(),

    val duplicateGroups: List<Int> = emptyList(),

    val duplicateGroupsLoaded: Int = 0,

    val duplicateGroupsTotal: Int = 0,

    val duplicatesMode: Boolean = false,

    val skippedMode: Boolean = false,

    val skippedCount: Int = 0,

    val placesToWrite: Int = 0,

    val placesDeclined: Boolean = false,

    val autoPlace: Boolean = false,

    val autoPlaceLocation: Boolean = false,


    val duplicateLevel: Int = com.opensolr.photos.search.SearchRepository.DEFAULT_DUPLICATE_LEVEL,

    val similarToId: String? = null,

    val similarToHit: PhotoHit? = null,
    val rebuildRequired: Boolean = false,

    val searchGeneration: Int = 0,

    val resultsGeneration: Int = 0,

    val gridKey: String? = null,
    val gridIndex: Int = 0,
    val gridOffset: Int = 0,

    val collapsedHeadings: Set<String> = emptySet(),

    val skeleton: List<com.opensolr.photos.ui.DateGroup> = emptyList(),

    val meZonesOpen: Set<String> = emptySet(),
    val meFocus: String? = null,

    val statsOpen: Set<String> = emptySet(),

    val returnToStats: Boolean = false,

    val groupBy: GroupBy = GroupBy.RELEVANCE,

    val resultGroups: List<ResultGroup> = emptyList(),

    val loadingGroup: Boolean = false,

    val openFilterSections: Set<String> = emptySet(),

    val foldedAlbumSections: Set<String> = emptySet(),

    val restoreGeneration: Int = 0,
    val editSaving: Boolean = false,
    val editError: String? = null,

    val bulkTagging: Boolean = false,
    /** How many bulk changes (tags, a name replaced or removed) were saved since the app started. */
    val bulkTagSaved: Int = 0,

    val bulkTagDone: Int = 0,
    val bulkTagTotal: Int = 0,
    val bulkTagWriting: Boolean = false,

    val selectionPersons: List<FacetValue> = emptyList(),
    val selectionTags: List<FacetValue> = emptyList(),

    val selectionWordsLoading: Boolean = false,

    val bulkTagError: String? = null,

    val planWarnings: List<PlanWatch.Warning> = emptyList(),

    val update: UpdateCheck.Update? = null,

    val updateChecking: Boolean = false,

    val updateProgress: Int? = null,

    val updateInstallError: String? = null,

    val updateResult: String? = null,

    val cacheSeconds: Int = com.opensolr.photos.data.SearchCache.DEFAULT_SECONDS,

    val lexicalWeight: Float = AppPrefs.DEFAULT_LEXICAL_WEIGHT,
    val matchLevel: Int = AppPrefs.DEFAULT_MATCH_LEVEL,

    val hapticsEnabled: Boolean = true,

    val useMobileData: Boolean = false,
    val readOnPhone: Boolean = false,
    val storage: com.opensolr.photos.data.StorageConfig? = null,
    val storageReport: com.opensolr.photos.data.StorageReport? = null,
    val storageStatus: com.opensolr.photos.storage.StorageStatus = com.opensolr.photos.storage.StorageStatus(false, false, "", 0, 0),
    /** The photos counted on the backup screen: the last count stays on screen through every step that counts none. */
    val storageCount: StorageCount? = null,
    /** Every original was asked for and not all of them are here yet. */
    val downloadingAll: Boolean = false,
    val storageStats: StorageStats? = null,
    val storageEditing: Boolean = false,
    val storageTesting: Boolean = false,
    val storageTested: com.opensolr.photos.data.StorageConfig? = null,
    val storageTestResult: String? = null,
    val storageSaving: Boolean = false,
    val storageError: String? = null,
    val storageClearing: Boolean = false,
    /** What a clean-up would move: photos the backend already holds that still sit here at full size. */
    val spaceSaver: com.opensolr.photos.storage.SpaceSaver.Survey? = null,
    val spaceSaverBusy: Boolean = false,
    /** Of what is ticked right now, the ones that can be moved; empty hides the action. */
    val movable: Set<String> = emptySet(),
    val downloading: Set<String> = emptySet(),

    val cachedCount: Int = 0,

    /** Indexed photos the last sync found gone from the phone and kept, until the owner says to remove them. */
    val missingHeld: Int = 0,

    val stats: com.opensolr.photos.data.LibraryStats? = null,
    val statsLoading: Boolean = false,

    val statsPartial: Boolean = false,

    val albums: List<com.opensolr.photos.search.AlbumSection> = emptyList(),
    val albumsLoading: Boolean = false,
    val albumsError: String? = null,

    val selectedAlbums: Set<String> = emptySet(),

    val selectedSections: Set<String> = emptySet(),

    val albumsWorking: Boolean = false,

    val flash: String? = null,
) {
    // a new state is a change: comparing every field would walk the whole list of results on each update
    override fun equals(other: Any?): Boolean = this === other
    override fun hashCode(): Int = System.identityHashCode(this)
}

data class MapFocus(val lat: Double, val lon: Double, val zoom: Double)

class AppViewModel(application: Application) : AndroidViewModel(application) {

    private val context: Context get() = getApplication()
    private val prefs = AppPrefs(application)
    private val api = OpensolrApi()
    private val indexes = IndexManager(application, prefs, api)
    private val searches = SearchRepository(application)
    private val edits = EditRepository(application)
    private val photoCache = com.opensolr.photos.data.PhotoCache.of(application)

    private val _state = MutableStateFlow(initialState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var searchJob: Job? = null
    private var suggestJob: Job? = null
    private var facetsJob: Job? = null

    private val scrollPositions = HashMap<String, ScrollAt>()

    private val collapsedHeadings = HashMap<String, Set<String>>(prefs.collapsedHeadings)
        .also { com.opensolr.photos.ui.Haptics.enabled = prefs.hapticsEnabled }

    private var mediaChangeJob: Job? = null

    private val changedUris = LinkedHashSet<Uri>()

    private var mediaChangedDuringSync = false

    private val mediaObserver = object : android.database.ContentObserver(android.os.Handler(android.os.Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            onMediaChanged(listOfNotNull(uri))
        }

        override fun onChange(selfChange: Boolean, uris: Collection<Uri>, flags: Int) {
            onMediaChanged(uris)
        }
    }

    init {
        showResynced()
        // what another device changed or deleted reached this phone: the list on screen is read again
        viewModelScope.launch {
            com.opensolr.photos.data.CloneChanges.tick.drop(1).collect { refreshLocalQuietly(); refreshFacetsIfNeeded() }
        }
        // settings changed on another phone of the account reached this one: the screens take them
        viewModelScope.launch {
            com.opensolr.photos.data.AccountSettings.applied.drop(1).collect { settingsFromAccount() }
        }
        viewModelScope.launch {
            var wasBusy = false
            var lastStep = -1 to -1
            SyncScheduler.status(context).collect { status ->
                lastSync = status
                // the count goes to the screen that shows it; the others hear only that a sync began or ended
                _state.update { if (it.screen == Screen.Sync || !it.sync.sameBut(status)) it.copy(sync = status) else it }
                if (status.waiting) com.opensolr.photos.sync.Notifier.waitingWifi(context)
                sayWaiting(1, R.string.run_sync_waits, status.queued, status.running, status.attempt, status.nextAt)
                if (wasBusy && !status.busy) onSyncFinished()
                wasBusy = status.busy
                // every batch the sync sends shows up in the list as it lands, not at the end (at most every few seconds)
                val step = status.done to status.total
                if (status.running && status.total > 0 && step != lastStep) refreshDuringRun()
                lastStep = step
            }
        }
        viewModelScope.launch {
            var wasBusy = false
            var lastStep = -1 to -1
            com.opensolr.photos.storage.StorageScheduler.status(context).collect { status ->
                lastStorage = status
                _state.update { if (it.screen == Screen.Storage || it.storageStatus.busy != status.busy || it.storageStatus.running != status.running || it.storageStatus.waiting != status.waiting) withStorage(it, status) else it }
                sayWaiting(2, R.string.run_backup_waits, status.queued, status.running, status.attempt, status.nextAt)
                if (wasBusy && !status.busy) onStorageFinished()
                wasBusy = status.busy
                val step = status.done to status.total
                // photos coming back from the backend show in the list as they land (at most every few seconds); one going up changes nothing in it
                val landing = status.phase == AppText.s(R.string.stg_restoring) || status.phase == AppText.s(R.string.stg_downloading_originals)
                if (landing && status.running && status.total > 0 && step != lastStep) refreshDuringRun()
                lastStep = step
            }
        }
        if (_state.value.screen == Screen.Search) search(reset = true)
        if (_state.value.screen == Screen.Setup) runSetup()

        if (prefs.session != null && prefs.connection != null) {
            SyncScheduler.watchMedia(context)
            checkConfigVersion()
        }
        // A sign-in from before per-device keys moves to this phone's own key, once.
        prefs.session?.takeIf { !prefs.deviceKey }?.let { old ->
            viewModelScope.launch {
                try {
                    api.upgradeToDeviceKey(old, com.opensolr.photos.auth.AuthFlow.deviceId(context))?.let { prefs.session = it; prefs.deviceKey = true }
                } catch (e: SignInRequiredException) {
                    signedOut(AppText.s(R.string.vm_signed_out))
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                }
            }
        }
        checkForUpdate()
        refreshSkippedCount()
        refreshPlacesToWrite()
        ensureClone()
        context.contentResolver.registerContentObserver(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, mediaObserver)
    }

    override fun onCleared() {
        context.contentResolver.unregisterContentObserver(mediaObserver)
        super.onCleared()
    }

    private fun onMediaChanged(uris: Collection<Uri>) {
        // runs on the main thread for every change, thousands in a burst: only note it here; the account check
        // reads keys from the keystore, so it waits for the burst to settle and runs off the main thread
        changedUris.addAll(uris)
        mediaChangeJob?.cancel()
        mediaChangeJob = viewModelScope.launch {
            kotlinx.coroutines.delay(MEDIA_SETTLE_MS)
            if (withContext(Dispatchers.IO) { prefs.session == null || prefs.connection == null }) { changedUris.clear(); return@launch }
            val batch = changedUris.toList()
            changedUris.clear()
            // the backup's own files coming down are no new photos: one sync looks at them after the last of them
            val foreign = com.opensolr.photos.storage.OwnWrites.foreign(batch) ?: return@launch
            val relevant = withContext(Dispatchers.IO) { MediaScanner.touchesFolders(context, foreign, prefs.folders, prefs.folderStamp) }
            if (relevant) {
                noteIncoming()
                syncForChange()
            } else if (withContext(Dispatchers.IO) { photoCache.incomingIds().isNotEmpty() }) {
                // photos deleted before they were synced bring the folders back to where the last sync left them
                noteIncoming()
            }
        }
    }

    private val waitingSay = HashMap<Int, Job>()

    private val saidRunning = HashSet<Int>()

    // A run that waits longer than a moment says why in the notifications; one at work has its own, with every step.
    private fun sayWaiting(id: Int, title: Int, queued: Boolean, running: Boolean, attempt: Int, nextAt: Long) {
        waitingSay.remove(id)?.cancel()
        if (running) { if (saidRunning.add(id)) com.opensolr.photos.sync.Notifier.clearState(context); return }
        saidRunning.remove(id)
        if (!queued) return
        waitingSay[id] = viewModelScope.launch {
            kotlinx.coroutines.delay(2000)
            val text = when {
                !Actions.online(context) -> AppText.s(R.string.run_wait_net)
                attempt > 0 && nextAt > 0 -> AppText.s(R.string.run_wait_retry, attempt.toString(), java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(java.util.Date(nextAt)))
                else -> AppText.s(R.string.run_wait_start)
            }
            com.opensolr.photos.sync.Notifier.state(context, AppText.s(title), text)
        }
    }

    // New photos go in the list straight from the phone, marked as syncing, before the sync reaches them.
    private suspend fun noteIncoming() {
        val added = withContext(Dispatchers.IO) {
            try {
                // a photo deleted before the sync reached it leaves the list at once too
                val waiting = photoCache.incomingMedia()
                val present = MediaScanner.existing(context, waiting.values)
                val gone = waiting.filter { it.value !in present }.keys
                if (gone.isNotEmpty()) photoCache.removeIncoming(gone)
                val since = System.currentTimeMillis() / 1000 - INCOMING_WINDOW_S
                // a file known as an item the library already holds is not on its way to it
                val aliases = photoCache.aliases()
                val recent = MediaScanner.addedSince(context, prefs.folders, since).filter { it.id !in aliases }
                val indexed = if (recent.isEmpty()) emptySet() else photoCache.docIdsAmong(recent.map { it.id })
                val skipped = if (recent.isEmpty()) emptyMap() else photoCache.skippedSizes()
                val fresh = recent.filter { (it.id !in waiting || it.id in gone) && it.id !in indexed && skipped[it.id] != it.sizeBytes }
                if (fresh.isNotEmpty()) {
                    photoCache.putIncoming(fresh) { p ->
                        PhotoReader.takenAsIndexed(context, p.uri) ?: p.dateTakenMs.takeIf { it > 0 } ?: p.fileDateMs
                    }
                }
                fresh.isNotEmpty() || gone.isNotEmpty()
            } catch (e: Exception) {
                false
            }
        }
        if (added) refreshLocalQuietly()
    }

    private var quietRefreshJob: Job? = null
    private var quietRefreshAgain = false

    // The local list re-read in place: same position, no spinner.
    private var quietRefreshOwed = false

    private var runRefreshAt = 0L
    private var runRefreshJob: Job? = null

    /**
     * The list read again while a sync or a backup run moves: a run of thousands of photos would otherwise read the whole
     * list again for every one of them. At most once every few seconds, the last step always shown.
     */
    // the app on screen or not: a run in the background only marks the list as owed, read once the app is back
    @Volatile private var onScreen = false
    @Volatile private var listOwed = false

    fun onAppShown(shown: Boolean) {
        onScreen = shown
        com.opensolr.photos.sync.Quiet.onScreen = shown
    }

    private fun refreshDuringRun() {
        if (!onScreen || held) { listOwed = true; return }
        val wait = RUN_REFRESH_MS - (System.currentTimeMillis() - runRefreshAt)
        if (wait <= 0) { runRefreshAt = System.currentTimeMillis(); refreshLocalQuietly(landedOnly = true); return }
        if (runRefreshJob?.isActive == true) return
        runRefreshJob = viewModelScope.launch {
            kotlinx.coroutines.delay(wait)
            runRefreshAt = System.currentTimeMillis()
            if (held) listOwed = true else refreshLocalQuietly(landedOnly = true)
        }
    }

    // a photo is open over the list, or the list is being scrolled: what a run brings waits until that is over
    @Volatile private var held = false

    fun listHeld(now: Boolean) {
        held = now
        if (!now && listOwed && onScreen) { listOwed = false; refreshDuringRun() }
    }

    /** [landedOnly]: a run of this phone moved, so of the photos already in the list only those still waiting can have changed. */
    private fun refreshLocalQuietly(landedOnly: Boolean = false) {
        val s = _state.value
        // another screen is open: the list is read again as soon as it is back
        if (s.screen != Screen.Search) { quietRefreshOwed = true; return }
        quietRefreshOwed = false
        if (!browsingLocally()) return
        if (quietRefreshJob?.isActive == true) { quietRefreshAgain = true; return }
        quietRefreshJob = viewModelScope.launch {
            do {
                quietRefreshAgain = false
                // a list being built right now would overwrite this read with an older one: after it
                searchJob?.join()
                val generation = _state.value.searchGeneration
                val how = _state.value.groupBy
                val byValue = how == GroupBy.PLACE || how == GroupBy.PEOPLE || how == GroupBy.TAGS ||
                    how == GroupBy.FOLDER || how == GroupBy.CAMERA
                val shown = _state.value.hits
                val groups = withContext(Dispatchers.IO) { if (byValue) emptyList() else buildSkeleton(photoCache.takenTimes()) }
                val valueGroups = withContext(Dispatchers.IO) { if (!byValue) emptyList() else buildResultGroups(photoCache.groupingRows(), how) }
                val count = withContext(Dispatchers.IO) { photoCache.browseCount() }
                val asked = if (landedOnly && !quietRefreshAgain) shown.filter { it.pending }.mapTo(HashSet()) { it.id } else shown.mapTo(HashSet()) { it.id }
                val fresh = withContext(Dispatchers.IO) {
                    photoCache.docsByIds(asked).map { searches.hitOf(org.json.JSONObject(it)) }.associateBy { it.id }
                }
                if (_state.value.screen != Screen.Search || !browsingLocally()) return@launch
                if (_state.value.searchGeneration != generation || _state.value.groupBy != how || searchJob?.isActive == true) {
                    quietRefreshAgain = true
                    continue
                }
                _state.update { st -> st.copy(skeleton = groups, resultGroups = valueGroups, numFound = count.toLong(), hits = st.hits.mapNotNull { h -> fresh[h.id] ?: h.takeIf { it.id !in asked } }) }
                kotlinx.coroutines.delay(QUIET_REFRESH_GAP_MS)
            } while (quietRefreshAgain)
        }
    }

    // After a sync, only what it could not have seen justifies another one.
    private fun phoneAheadOfIndex(): Boolean {
        val local = MediaScanner.scan(context, prefs.folders, photoCache.aliases(), com.opensolr.photos.media.ScanOptions.of(context)) ?: return false
        val known = photoCache.docSizes()
        val skipped = photoCache.skippedSizes()
        val cloud = photoCache.cloudIds() + photoCache.remoteIds()
        val seen = photoCache.seenIds()
        if (known.keys.any { it !in local && it !in cloud && it in seen }) return true
        return local.values.any { photo ->
            val stamp = known[photo.id]
            skipped[photo.id] != photo.sizeBytes && (stamp == null || stamp.first != photo.sizeBytes)
        }
    }

    // ---------------- faces ----------------

    /** The faces of [hit]; a photo whose faces were not read yet is read now. */
    suspend fun facesFor(hit: PhotoHit): List<com.opensolr.photos.data.PhotoCache.FaceRow> = withContext(Dispatchers.IO) {
        // only this phone's own file is read: another phone's media id must never be opened
        val media = com.opensolr.photos.storage.LocalFiles.mediaId(hit.id)
            ?: hit.mediaId.takeIf { !com.opensolr.photos.storage.LocalFiles.ready.value && !com.opensolr.photos.storage.CloudFiles.has(hit.id) } ?: 0L
        if (photoCache.adoptFaces(hit.id, media)) { photoCache.queueAction(hit.id, com.opensolr.photos.data.PhotoCache.ACTION_WORDS, PhotoCache.FACES); SyncScheduler.runNow(context) }
        // faces another phone read come with the clone's document
        photoCache.importFacesFromClone(hit.id, media)
        if (!photoCache.faceScanned(hit.id, hit.sizeBytes) && media > 0) {
            val uri = android.content.ContentUris.withAppendedId(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, media)
            val bitmap = runCatching { PhotoReader.uprightBitmap(context, uri, com.opensolr.photos.media.FaceEngine.READ_EDGE) }.getOrNull()
            if (bitmap != null) {
                val faces = try { com.opensolr.photos.media.FaceEngine.of(context).analyze(bitmap) } finally { bitmap.recycle() }
                // a photo read here, before the background pass, is named the same way: the file's names, then the matcher
                com.opensolr.photos.search.FaceMatcher.fromFile(context, photoCache, uri, photoCache.putFaces(hit.id, media, hit.sizeBytes, faces))
                com.opensolr.photos.search.FaceMatcher.fromOriginal(context, photoCache, hit.id).takeIf { it.isNotEmpty() }?.let { edits.queueForAll(listOf(hit.id), null, false, it, false); SyncScheduler.runNow(context) }
                com.opensolr.photos.search.FaceMatcher.nameOnlyFace(photoCache, hit.id)
                val stored = photoCache.facesWithVectors(hit.id)
                val people = com.opensolr.photos.search.FaceMatcher.people(photoCache)
                if (com.opensolr.photos.search.FaceMatcher.autoName(photoCache, edits, hit.id, stored.map { it.first }, stored.map { it.second }, people)) SyncScheduler.runNow(context)
            }
        }
        com.opensolr.photos.search.FaceMatcher.nameOnlyFace(photoCache, hit.id)
        com.opensolr.photos.search.FaceMatcher.bindTagged(photoCache, hit.id)
        photoCache.facesOf(hit.id)
    }

    /**
     * Names one face ([name] null = takes the name away). The photo's people follow: the new name is added,
     * an old one leaves unless another face in the photo still carries it. Then the rest of the photos are
     * searched for the person and offered for review.
     */
    fun nameFace(hit: PhotoHit, face: com.opensolr.photos.data.PhotoCache.FaceRow, name: String?, onSaved: () -> Unit = {}) {
        val clean = name?.trim()?.takeIf { it.isNotEmpty() }
        viewModelScope.launch {
            val people = withContext(Dispatchers.IO) {
                photoCache.inTransaction {
                    if (clean != null) photoCache.freshName(clean)
                    val old = photoCache.facesOf(hit.id).firstOrNull { it.fid == face.fid }?.person ?: face.person
                    photoCache.setFacePerson(listOf(face.fid), clean)
                    // the owner says it is not them: recognition does not say otherwise again, on any phone
                    if (old != null && !old.equals(clean, ignoreCase = true)) photoCache.rejectFaces(listOf(face.fid), old)
                    val had = photoCache.doc(hit.id)?.persons ?: hit.persons.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                    val stillThere = old != null && photoCache.facesOf(hit.id).any { it.fid != face.fid && it.person.equals(old, ignoreCase = true) }
                    val next = (had.filterNot { old != null && !stillThere && it.equals(old, ignoreCase = true) } + listOfNotNull(clean))
                        .distinctBy { it.lowercase() }
                    edits.queueForAll(listOf(hit.id), null, false, next, true)
                    photoCache.queueAction(hit.id, PhotoCache.ACTION_WORDS, PhotoCache.FACES)
                    next
                }
            }
            onSaved()
            searches.clearCache()
            _state.update { s -> s.copy(hits = s.hits.map { if (it.id == hit.id) it.copy(persons = people.joinToString(", ")) else it }) }
            SyncScheduler.runNow(context)
            // the new name goes on that person's faces in every photo that already names them, in the background
            com.opensolr.photos.sync.FaceWorker.next(context)
            if (clean != null) reviewPerson(clean)
        }
    }

    /** Every other photo where [person] seems to be, for the owner to confirm. */
    fun reviewPerson(person: String) {
        viewModelScope.launch {
            // the panel opens over the viewer either way: with nothing found it says so where the owner is looking
            val found = com.opensolr.photos.search.FaceMatcher.candidates(photoCache, person)
            _state.update { it.copy(faceReview = FaceReview(person, found)) }
        }
    }

    /** The owner confirms: the photos the last sync found gone from the phone leave the index at the next sync. */
    fun removeMissingPhotos() {
        prefs.removeMissingApproved = true
        _state.update { it.copy(missingHeld = 0) }
        SyncScheduler.runNow(context)
    }

    /** The owner asked for every photo to be read for faces: runs in the background, stoppable. */
    fun startFaceScan() = com.opensolr.photos.sync.FaceWorker.scanAll(context)

    fun stopFaceScan() = com.opensolr.photos.sync.FaceWorker.stopScan(context)

    fun closeFaceReview() {
        _state.update { it.copy(faceReview = null) }
    }

    /** The ticked faces are the person, the others are not: those are never offered for them again. */
    fun confirmFaceReview(chosen: Set<Long>, onSaved: () -> Unit = {}) {
        val review = _state.value.faceReview ?: return
        _state.update { it.copy(faceReview = null) }
        viewModelScope.launch {
            val yes = review.faces.filter { it.fid in chosen }
            val no = review.faces.filter { it.fid !in chosen }
            withContext(Dispatchers.IO) {
                photoCache.setFacePerson(yes.map { it.fid }, review.person)
                photoCache.rejectFaces(no.map { it.fid }, review.person)
                if (yes.isNotEmpty()) edits.queueForAll(yes.map { it.photoId }.distinct(), null, false, listOf(review.person), false)
                photoCache.queueActions(yes.map { it.photoId }.distinct(), PhotoCache.ACTION_WORDS, PhotoCache.FACES)
            }
            onSaved()
            if (yes.isEmpty()) { if (no.isNotEmpty()) SyncScheduler.runNow(context); return@launch }
            searches.clearCache()
            val ids = yes.map { it.photoId }.toSet()
            _state.update { s ->
                s.copy(hits = s.hits.map { h ->
                    if (h.id in ids && h.persons.split(',').none { it.trim().equals(review.person, ignoreCase = true) })
                        h.copy(persons = (h.persons.split(',').map { it.trim() }.filter { it.isNotEmpty() } + review.person).joinToString(", "))
                    else h
                })
            }
            flash(AppText.p(R.plurals.fc_added, yes.size, review.person, Actions.formatCount(yes.size.toLong())))
            SyncScheduler.runNow(context)
        }
    }

    /** What the account's settings changed here, put on screen. */
    private fun settingsFromAccount() {
        val group = GroupBy.of(prefs.groupBy)
        val regroup = group != _state.value.groupBy
        _state.update {
            it.copy(
                schedule = prefs.schedule, includeVideos = prefs.includeVideos, includePdfs = prefs.includePdfs, pdfMaxPages = prefs.pdfMaxPages,
                groupBy = group, useMobileData = prefs.useMobileData, readOnPhone = prefs.readOnPhone, hapticsEnabled = prefs.hapticsEnabled,
                lexicalWeight = prefs.lexicalWeight, matchLevel = prefs.matchLevel, cacheSeconds = prefs.cacheSeconds, autoPlace = prefs.autoPlaceSince > 0,
            )
        }
        if (regroup && _state.value.screen == Screen.Search) search(reset = true)
    }

    private var learnedAt = 0L

    fun onAppResumed() {
        if (listOwed) { listOwed = false; refreshLocalQuietly() }
        if (prefs.session != null) viewModelScope.launch(Dispatchers.IO) { runCatching { com.opensolr.photos.data.AccountSettings.sync(context) } }
        if (prefs.session == null || prefs.connection == null) return
        // the people are learned from the newest tags; no photo is read here
        if (System.currentTimeMillis() - learnedAt > LEARN_EVERY_MS) { learnedAt = System.currentTimeMillis(); com.opensolr.photos.sync.FaceWorker.next(context) }
        // the folders differ from the last sync by the files the backup is bringing down now: they are synced after it
        if (com.opensolr.photos.storage.StorageWorker.running.get() && com.opensolr.photos.storage.OwnWrites.any) return
        viewModelScope.launch {
            val stamp = withContext(Dispatchers.IO) { MediaScanner.folderStamp(context, prefs.folders) }
            if (stamp != null && stamp != prefs.folderStamp) {
                noteIncoming()
                syncForChange()
            } else if (withContext(Dispatchers.IO) { photoCache.incomingIds().isNotEmpty() }) {
                noteIncoming()
            }
        }
    }

    private fun syncForChange() {
        if (_state.value.sync.running) mediaChangedDuringSync = true else SyncScheduler.runNow(context)
    }

    private fun ensureClone() {
        if (prefs.session == null || prefs.connection == null) return
        viewModelScope.launch {
            try {
                if (!withContext(Dispatchers.IO) { edits.cloneMissing() }) return@launch
                edits.readIndexIntoCache()

                if (_state.value.screen == Screen.Search) search(reset = true, keepPosition = true)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {

            }
        }
    }

    /** Nothing is written into the files any more: this only reads the auto place switches for the Me screen. */
    fun refreshPlacesToWrite() {
        _state.update {
            it.copy(
                placesToWrite = 0,
                autoPlace = prefs.autoPlaceSince > 0,
                autoPlaceLocation = com.opensolr.photos.media.DevicePlace.permitted(context),
            )
        }
    }

    fun setAutoPlace(on: Boolean) {
        if (on != (prefs.autoPlaceSince > 0)) prefs.autoPlaceSince = if (on) System.currentTimeMillis() else 0L
        refreshPlacesToWrite()
    }

    private fun refreshSkippedCount() {
        viewModelScope.launch {
            val count = withContext(Dispatchers.IO) { photoCache.skippedCount() }
            _state.update { it.copy(skippedCount = count) }
            if (count == 0 && _state.value.skippedMode) showSkipped()
        }
    }

    fun showSkipped() {
        if (_state.value.skippedMode) {
            _state.update { it.copy(skippedMode = false, searchNotice = null) }
            search(reset = true)
            return
        }
        loadSkipped()
    }

    private fun loadSkipped() {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            val skipped = withContext(Dispatchers.IO) { photoCache.skipped() }
            val hits = skipped.map { s ->
                PhotoHit(
                    id = s.id, mediaId = s.mediaId, path = s.path, fileName = s.fileName, folder = s.folder, mime = s.mime,
                    takenAt = if (s.takenMs > 0) java.time.Instant.ofEpochMilli(s.takenMs).toString() else null,
                    cameraMake = null, cameraModel = null, lens = null, iso = null, exposure = null, fNumber = null, focalLength = null,
                    width = null, height = null, sizeBytes = s.sizeBytes, meaning = s.reason, location = null,
                )
            }
            _state.update {
                it.copy(
                    skippedMode = true, skippedCount = hits.size, duplicatesMode = false, duplicateGroups = emptyList(),
                    similarToId = null, similarToHit = null, hits = hits, numFound = hits.size.toLong(), searching = false,
                    searchError = null, endReached = true, searchedQuery = "", searchGeneration = it.searchGeneration + 1,
                )
            }
        }
    }

    private fun checkForUpdate() {
        if (System.currentTimeMillis() - prefs.updateCheckedAt < UPDATE_CHECK_INTERVAL_MS) return
        viewModelScope.launch {
            val update = UpdateCheck.check().getOrNull() ?: return@launch

            prefs.updateCheckedAt = System.currentTimeMillis()
            if (prefs.updateDismissed == update.version) return@launch
            _state.update { it.copy(update = update) }
        }
    }

    fun installUpdate(context: android.content.Context) {
        val newer = _state.value.update ?: return
        if (_state.value.updateProgress != null) return
        if (!com.opensolr.photos.net.SelfUpdate.canInstall(context)) {
            _state.update { it.copy(updateInstallError = AppText.s(R.string.acc_update_allow)) }
            com.opensolr.photos.net.SelfUpdate.openInstallPermission(context)
            return
        }
        _state.update { it.copy(updateProgress = 0, updateInstallError = null) }
        viewModelScope.launch {
            val outcome = com.opensolr.photos.net.SelfUpdate.downloadAndInstall(context.applicationContext, newer.apkUrl) { pct ->
                _state.update { it.copy(updateProgress = pct) }
            }
            _state.update {
                when (outcome) {
                    is com.opensolr.photos.net.SelfUpdate.Outcome.Started -> it.copy(updateProgress = null)
                    is com.opensolr.photos.net.SelfUpdate.Outcome.NeedsPermission -> it.copy(updateProgress = null, updateInstallError = AppText.s(R.string.acc_update_allow))
                    is com.opensolr.photos.net.SelfUpdate.Outcome.Invalid -> it.copy(updateProgress = null, updateInstallError = AppText.s(R.string.acc_update_invalid))
                    is com.opensolr.photos.net.SelfUpdate.Outcome.Failed -> it.copy(updateProgress = null, updateInstallError = AppText.s(R.string.acc_update_failed))
                }
            }
        }
    }

    fun checkForUpdateNow() {
        if (_state.value.updateChecking) return
        _state.update { it.copy(updateChecking = true, updateResult = null) }
        viewModelScope.launch {
            val outcome = UpdateCheck.check()
            prefs.updateCheckedAt = System.currentTimeMillis()
            val update = outcome.getOrNull()
            _state.update {
                when {

                    outcome.isFailure -> it.copy(updateChecking = false, updateResult = AppText.s(R.string.vm_update_failed))
                    update == null -> it.copy(updateChecking = false, updateResult = AppText.s(R.string.vm_update_latest))
                    else -> it.copy(updateChecking = false, update = update, updateResult = AppText.s(R.string.vm_update_found, update.version))
                }
            }

            if (update != null) prefs.updateDismissed = null
        }
    }

    fun refreshCacheInfo() {
        viewModelScope.launch {
            val held = withContext(Dispatchers.IO) { searches.cachedCount() }
            _state.update { it.copy(cacheSeconds = prefs.cacheSeconds, cachedCount = held, hapticsEnabled = prefs.hapticsEnabled, lexicalWeight = prefs.lexicalWeight, matchLevel = prefs.matchLevel) }
        }
    }

    fun setLexicalWeight(value: Float) {
        prefs.lexicalWeight = value
        _state.update { it.copy(lexicalWeight = prefs.lexicalWeight) }
    }

    fun setMatchLevel(value: Int) {
        prefs.matchLevel = value
        _state.update { it.copy(matchLevel = prefs.matchLevel) }
    }

    fun setHaptics(on: Boolean) {
        prefs.hapticsEnabled = on
        com.opensolr.photos.ui.Haptics.enabled = on
        _state.update { it.copy(hapticsEnabled = on) }
    }

    fun setCacheSeconds(seconds: Int) {
        prefs.cacheSeconds = seconds
        _state.update { it.copy(cacheSeconds = prefs.cacheSeconds) }
    }

    fun clearSearchCache() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { searches.clearCache() }
            _state.update { it.copy(cachedCount = 0) }
        }
    }

    private data class ScrollAt(val key: String?, val index: Int, val offset: Int)

    private var shownContext: String? = null

    private val groupsLoading = java.util.Collections.synchronizedSet(HashSet<String>())
    private val groupLoads = kotlinx.coroutines.sync.Mutex()

    private var wordCounts: Triple<Map<String, Int>, Map<String, Int>, Map<String, Int>>? = null
    private var wordCountsAt = 0L

    private fun contextKey(s: UiState): String {

        val cached = contextKeyCache
        if (cached != null && cached.first === s.filters && cached.second == s.duplicatesMode &&
            cached.third == "${s.similarToId}|${s.duplicateLevel}|${s.searchedQuery}|${s.freshBias}|${s.wordsOnly}|${s.groupBy}"
        ) {
            return contextKeyValue!!
        }
        val key = if (s.duplicatesMode) "duplicates|${s.similarToId}|${s.duplicateLevel}|${if (s.similarToId != null) s.groupBy else ""}"
        else "search|${s.searchedQuery}|${s.filters}|${s.freshBias}|${s.wordsOnly}|${s.groupBy}"
        contextKeyCache = Triple(s.filters, s.duplicatesMode, "${s.similarToId}|${s.duplicateLevel}|${s.searchedQuery}|${s.freshBias}|${s.wordsOnly}|${s.groupBy}")
        contextKeyValue = key
        return key
    }

    private var contextKeyCache: Triple<SearchFilters, Boolean, String>? = null
    private var contextKeyValue: String? = null

    fun rememberGridPosition(key: String?, index: Int, offset: Int) {
        scrollPositions[contextKey(_state.value)] = ScrollAt(key, index, offset)
    }

    fun toggleHeading(key: String) {
        val context = contextKey(_state.value)
        val next = (collapsedHeadings[context] ?: defaultCollapsed(_state.value)).let { if (key in it) it - key else it + key }
        collapsedHeadings[context] = next
        prefs.collapsedHeadings = collapsedHeadings
        _state.update { it.copy(collapsedHeadings = next) }
    }

    fun toggleFilterSection(title: String) {
        val next = _state.value.openFilterSections.let { if (title in it) it - title else it + title }
        prefs.openFilterSections = next
        _state.update { it.copy(openFilterSections = next) }
    }

    fun toggleAlbumSection(title: String) {
        val next = _state.value.foldedAlbumSections.let { if (title in it) it - title else it + title }
        prefs.foldedAlbumSections = next
        _state.update { it.copy(foldedAlbumSections = next) }
    }

    fun setAlbumSections(folded: Set<String>) {
        prefs.foldedAlbumSections = folded
        _state.update { it.copy(foldedAlbumSections = folded) }
    }

    private fun defaultCollapsed(s: UiState): Set<String> =
        if (!s.duplicatesMode && !s.skippedMode && s.searchedQuery.isNotBlank()) setOf("h:Also similar") else emptySet()

    fun setAllHeadings(keys: Set<String>) {
        val context = contextKey(_state.value)
        collapsedHeadings[context] = keys
        prefs.collapsedHeadings = collapsedHeadings
        _state.update { it.copy(collapsedHeadings = keys) }
    }

    private fun targetScroll() {
        val context = contextKey(_state.value)

        val changed = context != shownContext
        shownContext = context
        val at = if (changed) ScrollAt(null, 0, 0) else scrollPositions[context] ?: ScrollAt(null, 0, 0)
        _state.update {
            it.copy(
                gridKey = at.key,
                gridIndex = at.index,
                gridOffset = at.offset,

                collapsedHeadings = collapsedHeadings[context] ?: defaultCollapsed(it),
                restoreGeneration = it.restoreGeneration + 1,
            )
        }
    }

    fun backToSearch() = clearDuplicates()

    fun dismissUpdate() {
        prefs.updateDismissed = _state.value.update?.version
        _state.update { it.copy(update = null) }
    }

    private fun checkConfigVersion() {
        val connection = prefs.connection ?: return
        viewModelScope.launch {
            try {
                val version = indexes.configVersionOf(connection)
                when {
                    version < IndexManager.CONFIG_VERSION -> _state.update { it.copy(rebuildRequired = !prefs.rebuildApproved) }
                    version > IndexManager.CONFIG_VERSION -> _state.update { it.copy(notice = AppText.s(R.string.vm_newer_index)) }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
            }
        }
    }

    fun approveRebuild() = afterStoppingEverything {
        prefs.rebuildApproved = true
        _state.update { it.copy(rebuildRequired = false) }
        true
    }

    fun postponeRebuild() {
        _state.update { it.copy(rebuildRequired = false) }
    }

    fun saveEdits(hit: PhotoHit, tags: List<String>, meaning: String?, persons: List<String>? = null, resetWording: Boolean = false, onDone: () -> Unit) {
        _state.update { it.copy(editSaving = true, editError = null) }
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    edits.saveLocal(hit.id, tags, meaning, persons, resetWording)
                    prefs.facetsJson = null
                    if (resetWording) {
                        prefs.wordingResetIds = prefs.wordingResetIds + hit.id
                        com.opensolr.photos.sync.Resyncing.ask(prefs, listOf(hit.id))
                    }

                    Actions.contentUris(context, listOf(hit)).firstOrNull()?.let { uri ->
                        val (size, modified) = fileStampOf(uri)
                        photoCache.updateDocSize(hit.id, size, modified, fileHashOf(uri))
                    }
                }

                searches.clearCache()
                val updated = hit.copy(
                    meaning = meaning?.trim()?.takeIf { it.isNotEmpty() } ?: hit.meaning,
                    persons = persons?.joinToString(", ") ?: hit.persons,
                    customTags = tags.distinctWords(),
                )
                _state.update { s ->
                    s.copy(
                        editSaving = false,
                        hits = s.hits.map { if (it.id == hit.id) updated else it },
                    )
                }
                flash(AppText.s(R.string.vm_saved))
                SyncScheduler.runNow(context)
                onDone()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(editSaving = false, editError = friendlyMessage(e, AppText.s(R.string.vm_edit_failed))) }
            }
        }
    }

    /** A place the owner set: into the local clone now and into the index with the next sync. The file is never touched. */
    fun setPlace(hits: List<PhotoHit>, lat: Double, lon: Double) {
        if (hits.isEmpty()) return
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    photoCache.inTransaction {
                        hits.forEach { hit ->
                            photoCache.putSetPlace(PhotoCache.SetPlace(hit.id, lat, lon, owner = true, written = true, synced = false))
                            photoCache.moveDocPlace(hit.id, lat, lon)
                        }
                        photoCache.queueActions(hits.map { it.id }, PhotoCache.ACTION_WORDS)
                    }
                    prefs.facetsJson = null
                }
                searches.clearCache()
                val ids = hits.mapTo(HashSet()) { it.id }
                val location = String.format(java.util.Locale.US, "%.6f,%.6f", lat, lon)
                _state.update { s ->
                    s.copy(hits = s.hits.map { if (it.id in ids) it.copy(location = location, city = null, region = null, province = null, country = null) else it })
                }
                flash(if (hits.size == 1) AppText.s(R.string.vm_place_saved) else AppText.p(R.plurals.vm_place_saved_n, hits.size, Actions.formatCount(hits.size.toLong())))
                SyncScheduler.runNow(context)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                flash(friendlyMessage(e, AppText.s(R.string.vm_place_failed)))
            }
        }
    }

    // ---- album links: https://photos.opensolr.com/s/<token>, read only, for anyone who has the link ----

    /** Album links need the backend: the page reads the pictures from it. */
    val canLink: Boolean get() = _state.value.storage != null

    /**
     * What is shown now as a live album: the words (matched by words) and every filter, applied again on each
     * visit; with [part], narrowed to one group. Null when the group cannot be one with the filters.
     */
    fun albumSpec(part: AlbumPart? = null): org.json.JSONObject? {
        val s = _state.value
        val f = s.filters
        val spec = org.json.JSONObject()
        val text = s.searchedQuery.trim()
        if (text.isNotEmpty()) {
            spec.put("q", text.take(300))
            spec.put("mm", SearchRepository.MM_LEVELS[prefs.matchLevel.coerceIn(0, SearchRepository.MM_LEVELS.size - 1)])
        }
        val fields = LinkedHashMap<String, List<String>>()
        f.fields.forEach { (field, values) -> values.filter { '|' !in it }.takeIf { it.isNotEmpty() }?.let { fields[field] = it } }
        part?.field?.let { (field, value) ->
            val have = fields[field]
            if (have != null && value !in have) return null
            fields[field] = listOf(value)
        }
        if (fields.isNotEmpty()) spec.put("fields", org.json.JSONObject().apply { fields.forEach { (k, v) -> put(k, org.json.JSONArray(v)) } })
        if (f.kinds.isNotEmpty()) spec.put("kinds", org.json.JSONArray(f.kinds.toList()))
        if (f.durations.isNotEmpty()) spec.put("durations", org.json.JSONArray(f.chosenDurations.map { org.json.JSONArray(listOf(it.fromMs, it.toMs ?: org.json.JSONObject.NULL)) }))
        val has = ArrayList<String>()
        if (f.withLocation) has += "location"
        f.tagged?.let { has += if (it) "tagged" else "-tagged" }
        f.hasOcr?.let { has += if (it) "ocr" else "-ocr" }
        f.hasPeople?.let { has += if (it) "people" else "-people" }
        f.documents?.let { has += if (it) "documents" else "-documents" }
        if (has.isNotEmpty()) spec.put("has", org.json.JSONArray(has))
        val roots = SearchFilters.folderRoots(prefs.folders).filter { it in f.folders }
        if (roots.isNotEmpty()) spec.put("folders", org.json.JSONArray(roots))
        f.near?.let { spec.put("near", org.json.JSONArray(listOf(it.lat, it.lon, it.radiusKm))) }
        var spans: List<Pair<Long, Long>>? = f.taken?.let { listOf(isoMs(it.fromSolr) to isoMs(it.toSolr)) }
        part?.span?.let { g -> spans = spans?.mapNotNull { x -> maxOf(x.first, g.first).let { a -> minOf(x.second, g.second).let { b -> if (a <= b) a to b else null } } } ?: listOf(g) }
        if (spans?.isEmpty() == true) return null
        if (part?.undated == true) {
            if (spans != null) return null
            spec.put("undated", true)
        }
        spans?.let { list -> spec.put("spans", org.json.JSONArray(list.map { org.json.JSONArray(listOf(isoOf(it.first), isoOf(it.second))) })) }
        part?.place?.let { (country, region, city) -> spec.put("place", org.json.JSONArray(listOf(country, region ?: org.json.JSONObject.NULL, city ?: org.json.JSONObject.NULL))) }
        // nothing in it would be the whole library
        return spec.takeIf { it.length() > 0 }
    }

    /** The name an album of what is shown gets: the words and the chosen values. */
    fun albumTitle(): String {
        val s = _state.value
        val parts = ArrayList<String>()
        s.searchedQuery.trim().takeIf { it.isNotEmpty() }?.let { parts += it }
        s.filters.fields.values.forEach { parts += it }
        s.filters.taken?.let { parts += it.label }
        s.filters.chosenDurations.forEach { parts += AppText.s(it.label) }
        return parts.joinToString(", ").take(160).ifBlank { AppText.s(R.string.sl_default_name) }
    }

    /** Chosen items as a link: the items themselves, a PDF by its file (every page of it). */
    fun itemsSpec(hits: List<PhotoHit>): org.json.JSONObject {
        val ids = LinkedHashSet<String>()
        val parents = LinkedHashSet<String>()
        hits.forEach { if (it.isPdfPage && it.parentId != null) parents += it.parentId else ids += it.id }
        return org.json.JSONObject().put("ids", org.json.JSONArray(ids.toList())).put("parents", org.json.JSONArray(parents.toList()))
    }

    /** The link made: its address and how many items it shows now. Throws on any failure (nothing is assumed made). */
    suspend fun makeShareLink(spec: org.json.JSONObject, title: String, days: Int): Pair<String, Int> {
        val session = prefs.session ?: throw IllegalStateException(AppText.s(R.string.vm_signed_out))
        val index = prefs.connection?.indexName ?: throw IllegalStateException(AppText.s(R.string.vm_signed_out))
        return com.opensolr.photos.net.OpensolrApi().photosShareAdd(session, index, spec, title.trim().ifBlank { AppText.s(R.string.sl_default_name) }, days)
    }

    suspend fun shareLinks(): List<com.opensolr.photos.net.OpensolrApi.ShareLink> {
        val session = prefs.session ?: return emptyList()
        val index = prefs.connection?.indexName ?: return emptyList()
        return com.opensolr.photos.net.OpensolrApi().photosShareList(session, index)
    }

    suspend fun removeShareLink(token: String) {
        val session = prefs.session ?: return
        val index = prefs.connection?.indexName ?: return
        com.opensolr.photos.net.OpensolrApi().photosShareDelete(session, index, token)
    }

    private fun isoOf(ms: Long): String = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.format(java.util.Date(ms))

    private fun isoMs(iso: String): Long = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.parse(iso)?.time ?: 0L

    /** The ticked photos in the order they were ticked (the PDF's pages follow it). */
    fun photosToTag(): List<PhotoHit> {
        val state = _state.value
        val onScreen = HashMap<String, PhotoHit>(state.selectedIds.size)
        for (hit in state.hits) if (hit.id in state.selectedIds) onScreen[hit.id] = hit
        return state.selectedIds.mapNotNull { id -> onScreen[id] ?: state.selectedOffscreen[id] }
    }

    /** The ticked items the index already holds: words, people, places and re-reading need its document. */
    fun photosSynced(): List<PhotoHit> = photosToTag().filter { !it.pending }

    /** A name gone from the whole library, or from the ticked photos: off them and their faces, the filters and the results follow at once. */
    fun removePerson(name: String, selected: Boolean) {
        if (_state.value.bulkTagging) return
        val among = if (selected) photosToTag().mapTo(HashSet()) { it.id } else null
        _state.update { it.copy(bulkTagging = true, bulkTagError = null, bulkTagDone = 0, bulkTagTotal = among?.size ?: 0, bulkTagWriting = false) }
        viewModelScope.launch {
            try {
                val ids = withContext(Dispatchers.IO) {
                    edits.removePerson(name, among) { done -> _state.update { it.copy(bulkTagDone = done) } }
                }
                prefs.facetsJson = null
                wordCountsAt = 0L
                searches.clearCache()
                val gone = ids.toSet()
                _state.update { s ->
                    val facets = s.facets.toMutableMap()
                    facets["persons_ss"] = facets["persons_ss"].orEmpty().mapNotNull {
                        if (!it.value.equals(name, ignoreCase = true)) it
                        else if (selected && it.count > gone.size) it.copy(count = it.count - gone.size) else null
                    }
                    val filters = if (!selected && name in s.filters.values("persons_ss")) s.filters.toggled("persons_ss", name) else s.filters
                    s.copy(
                        bulkTagging = false,
                        bulkTagSaved = s.bulkTagSaved + 1,
                        facets = facets,
                        filters = filters,
                        hits = s.hits.map { hit ->
                            if (hit.id !in gone) hit
                            else hit.copy(persons = hit.persons.split(',').map { it.trim() }.filter { it.isNotEmpty() && !it.equals(name, ignoreCase = true) }.joinToString(", "))
                        },
                    )
                }
                flash(AppText.p(R.plurals.vm_saved_n, ids.size, Actions.formatCount(ids.size.toLong())))
                if (!com.opensolr.photos.data.NetHold.held.value) _state.update { it.copy(sync = it.sync.copy(queued = true)) }
                SyncScheduler.runNow(context)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(bulkTagging = false, bulkTagError = e.message) }
            }
        }
    }

    /**
     * One person's name replaced by another, on the ticked photos or on every photo that carries it: in their people and on
     * their faces. The results, the filters and the list of people follow at once, the index with the sync started now.
     */
    fun renamePerson(person: String, to: String, selected: Boolean) {
        val name = com.opensolr.photos.data.Words.tidy(to.replace(',', ' '))
        if (_state.value.bulkTagging || name.isEmpty() || name == person) return
        val among = if (selected) photosToTag().mapTo(HashSet()) { it.id } else null
        _state.update { it.copy(bulkTagging = true, bulkTagError = null, bulkTagDone = 0, bulkTagTotal = among?.size ?: 0, bulkTagWriting = false) }
        viewModelScope.launch {
            try {
                val done = withContext(Dispatchers.IO) {
                    edits.renamePerson(person, name, among) { n -> _state.update { it.copy(bulkTagDone = n) } }
                }
                prefs.facetsJson = null
                wordCountsAt = 0L
                searches.clearCache()
                val changed = done.ids.toSet()
                _state.update { s ->
                    val facets = s.facets.toMutableMap()
                    val people = facets["persons_ss"].orEmpty()
                    val had = people.firstOrNull { it.value.equals(name, ignoreCase = true) && !it.value.equals(person, ignoreCase = true) }?.count ?: 0
                    val left = (people.firstOrNull { it.value.equals(person, ignoreCase = true) }?.count ?: 0) - changed.size
                    val others = people.filter { !it.value.equals(person, ignoreCase = true) && !it.value.equals(name, ignoreCase = true) }
                    facets["persons_ss"] = (others + com.opensolr.photos.search.FacetValue(name, had + changed.size - done.already) +
                        (if (selected && left > 0) listOf(com.opensolr.photos.search.FacetValue(person, left)) else emptyList())).sortedByDescending { it.count }
                    var filters = s.filters
                    if (!selected && person in filters.values("persons_ss")) {
                        filters = filters.toggled("persons_ss", person)
                        if (name !in filters.values("persons_ss")) filters = filters.toggled("persons_ss", name)
                    }
                    s.copy(
                        bulkTagging = false,
                        bulkTagSaved = s.bulkTagSaved + 1,
                        facets = facets,
                        filters = filters,
                        hits = s.hits.map { hit ->
                            if (hit.id !in changed) hit
                            else hit.copy(persons = hit.persons.split(',').map { it.trim() }.filter { it.isNotEmpty() }.map { if (it.equals(person, ignoreCase = true)) name else it }.distinctWords().joinToString(", "))
                        },
                    )
                }
                flash(AppText.p(R.plurals.vm_saved_n, done.ids.size, Actions.formatCount(done.ids.size.toLong())))
                if (!com.opensolr.photos.data.NetHold.held.value) _state.update { it.copy(sync = it.sync.copy(queued = true)) }
                SyncScheduler.runNow(context)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(bulkTagging = false, bulkTagError = friendlyMessage(e, AppText.s(R.string.vm_tags_failed))) }
            }
        }
    }

    fun tagPhotos(
        tags: List<String>?,
        tagsReplace: Boolean,
        persons: List<String>?,
        personsReplace: Boolean,
    ) {
        if (_state.value.bulkTagging) return
        val targets = photosToTag()
        val ids = targets.map { it.id }
        val clean = tags?.distinctWords()
        val names = persons?.distinctWords()
        if (ids.isEmpty() || (clean == null && names == null)) return
        // the count is shown either way: saving the words alone takes long enough on hundreds of photos
        _state.update { it.copy(bulkTagging = true, bulkTagError = null, bulkTagDone = 0, bulkTagTotal = ids.size, bulkTagWriting = false) }
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    edits.queueForAll(ids, clean, tagsReplace, names, personsReplace) { done ->
                        _state.update { it.copy(bulkTagDone = done) }
                    }
                }
                prefs.facetsJson = null

                searches.clearCache()

                val tagged = ids.toSet()
                _state.update { s ->
                    s.copy(
                        bulkTagging = false,
                        bulkTagSaved = s.bulkTagSaved + 1,
                        selecting = false,
                        selectedIds = emptySet(),
                        selectedOffscreen = emptyMap(),
                        selectedGroups = emptyMap(),
                        hits = s.hits.map { hit ->
                            if (hit.id !in tagged) hit else hit.copy(
                                customTags = when {
                                    clean == null -> hit.customTags
                                    tagsReplace -> clean
                                    else -> (hit.customTags + clean).distinctWords()
                                },
                                persons = when {
                                    names == null -> hit.persons
                                    personsReplace -> names.joinToString(", ")
                                    else -> (hit.persons.split(',').map { it.trim() }.filter { it.isNotEmpty() } + names).distinctWords().joinToString(", ")
                                },
                            )
                        },
                    )
                }
                flash(AppText.p(R.plurals.vm_saved_n, ids.size, Actions.formatCount(ids.size.toLong())))
                // the sync shows as started straight away; the real status replaces this in a moment
                if (!com.opensolr.photos.data.NetHold.held.value) _state.update { it.copy(sync = it.sync.copy(queued = true)) }
                SyncScheduler.runNow(context)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(bulkTagging = false, bulkTagError = friendlyMessage(e, AppText.s(R.string.vm_tags_failed))) }
            }
        }
    }

    fun loadSelectionWords() {
        val ids = _state.value.selectedIds.toList()
        if (ids.isEmpty()) {
            _state.update { it.copy(selectionPersons = emptyList(), selectionTags = emptyList(), selectionWordsLoading = false) }
            return
        }
        _state.update { it.copy(selectionWordsLoading = true) }
        viewModelScope.launch {
            try {
                val (tagCounts, personCounts) = withContext(Dispatchers.IO) { photoCache.wordCountsOf(ids) }
                fun sorted(counts: Map<String, Int>) = counts.entries.sortedByDescending { it.value }
                    .map { com.opensolr.photos.search.FacetValue(it.key, it.value) }
                _state.update { it.copy(selectionPersons = sorted(personCounts), selectionTags = sorted(tagCounts), selectionWordsLoading = false) }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(selectionWordsLoading = false) }
            }
        }
    }

    private fun browsingLocally(): Boolean {
        val s = _state.value
        return s.query.isBlank() && s.filters.count == 0 && !s.duplicatesMode && !s.skippedMode &&
            prefs.cloneComplete && prefs.connection != null
    }

    private fun browseLocally(keepPosition: Boolean) {
        searchJob?.cancel()

        _state.update { it.copy(searching = true, searchError = null) }
        searchJob = viewModelScope.launch {

            val how = _state.value.groupBy
            val byValue = how == GroupBy.PLACE || how == GroupBy.PEOPLE || how == GroupBy.TAGS ||
                how == GroupBy.FOLDER || how == GroupBy.CAMERA
            val groups = if (byValue) emptyList() else withContext(Dispatchers.IO) { buildSkeleton(photoCache.takenTimes()) }
            val valueGroups = if (!byValue) emptyList() else withContext(Dispatchers.IO) { buildResultGroups(photoCache.groupingRows(), how) }
            val count = withContext(Dispatchers.IO) { photoCache.browseCount() }

            val shown = _state.value.hits
            val kept = if (keepPosition && shown.isNotEmpty() && _state.value.searchedQuery.isEmpty()) {
                withContext(Dispatchers.IO) {

                    val fresh = photoCache.docsByIds(shown.map { it.id }).map { searches.hitOf(org.json.JSONObject(it)) }.associateBy { it.id }
                    shown.mapNotNull { fresh[it.id] }
                }
            } else emptyList()
            kotlinx.coroutines.delay(SPINNER_MS)
            _state.update {
                it.copy(
                    searching = false,
                    searchError = null,
                    suggestions = emptyList(),
                    duplicateGroups = emptyList(),
                    duplicatesMode = false,
                    skippedMode = false,
                    similarToId = null,
                    similarToHit = null,
                    hits = kept,
                    numFound = count.toLong(),
                    endReached = true,
                    searchedQuery = "",
                    skeleton = groups,
                    resultGroups = valueGroups,
                    facets = keptFacets() ?: it.facets,
                    searchGeneration = if (keepPosition) it.searchGeneration else it.searchGeneration + 1,
                    resultsGeneration = if (keepPosition) it.resultsGeneration else it.resultsGeneration + 1,
                )
            }
            targetScroll()
            refreshFacetsIfNeeded()
        }
    }

    private fun keptFacets(): Map<String, List<FacetValue>>? {
        val json = prefs.facetsJson ?: return null
        return try {
            val obj = org.json.JSONObject(json)
            obj.keys().asSequence().associateWith { field ->
                val arr = obj.getJSONArray(field)
                (0 until arr.length()).map { i ->
                    val pair = arr.getJSONArray(i)
                    FacetValue(pair.getString(0), pair.getInt(1))
                }
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun refreshFacetsIfNeeded() {
        if (prefs.facetsJson != null || prefs.connection == null) return
        viewModelScope.launch {
            try {
                val facets = searches.browseFacets()
                val obj = org.json.JSONObject()
                facets.forEach { (field, values) ->
                    val arr = org.json.JSONArray()
                    values.forEach { arr.put(org.json.JSONArray().put(it.value).put(it.count)) }
                    obj.put(field, arr)
                }
                prefs.facetsJson = obj.toString()
                // The whole library's facets are the filters of the browse view only, never of a search on screen.
                _state.update { if (it.query.isBlank() && it.filters.count == 0) it.copy(facets = facets) else it }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {

            }
        }
    }

    private fun loadSkeleton() {
        val s = _state.value
        val plain = s.searchedQuery.isBlank() && s.filters.count == 0 && !s.duplicatesMode && !s.skippedMode
        if (!plain) {
            if (s.skeleton.isNotEmpty()) _state.update { it.copy(skeleton = emptyList()) }
            return
        }
        viewModelScope.launch {
            val groups = withContext(Dispatchers.IO) { buildSkeleton(photoCache.takenTimes()) }
            _state.update { it.copy(skeleton = groups) }
        }
    }

    private fun buildSkeleton(times: List<Long>): List<com.opensolr.photos.ui.DateGroup> {
        if (times.isEmpty()) return emptyList()
        val recent = LinkedHashMap<String, MutableList<Long>>()
        val years = LinkedHashMap<String, LinkedHashMap<String, MutableList<Long>>>()
        times.forEach { at ->
            if (Actions.isRecentDay(at)) {
                recent.getOrPut(Actions.dateHeading(at)) { ArrayList() } += at
            } else {
                years.getOrPut(Actions.yearHeading(at)) { LinkedHashMap() }
                    .getOrPut(Actions.monthKey(at)) { ArrayList() } += at
            }
        }

        val recentStart = recent.values.asSequence().flatten().minOrNull()?.let { Actions.daySpan(it).first }
        fun clamp(span: Pair<Long, Long>): Pair<Long, Long> =
            if (recentStart == null) span else span.first to minOf(span.second, recentStart - 1)

        val out = ArrayList<com.opensolr.photos.ui.DateGroup>()
        recent.forEach { (heading, list) ->
            val span = Actions.daySpan(list.first())
            out += com.opensolr.photos.ui.DateGroup(0, heading, heading, list.size, span.first, span.second)
        }
        years.forEach { (year, months) ->
            val all = months.values.sumOf { it.size }
            val span = clamp(Actions.yearSpan(months.values.first().first()))
            out += com.opensolr.photos.ui.DateGroup(0, year, year, all, span.first, span.second)
            months.forEach { (monthKey, list) ->
                val monthSpan = clamp(Actions.monthSpan(list.first()))
                out += com.opensolr.photos.ui.DateGroup(1, monthKey, Actions.monthHeading(list.first()), list.size, monthSpan.first, monthSpan.second)
                val days = LinkedHashMap<String, MutableList<Long>>()
                list.forEach { at -> days.getOrPut(Actions.dayKey(at)) { ArrayList() } += at }

                days.forEach { (dayKey, dayList) ->
                    val daySpan = clamp(Actions.daySpan(dayList.first()))
                    out += com.opensolr.photos.ui.DateGroup(2, dayKey, Actions.dayHeading(dayList.first()), dayList.size, daySpan.first, daySpan.second)
                }
            }
        }
        return out
    }

    fun loadGroupPhotos(key: String, from: Long, to: Long, have: Int, count: Int) {
        if (have >= count || !groupsLoading.add(key)) return
        _state.update { it.copy(loadingGroup = true) }
        viewModelScope.launch {
            try {
                val local = browsingLocally()

                val load = suspend {
                    val s = _state.value
                    val photos = if (local) {
                        withContext(Dispatchers.IO) {
                            photoCache.docsBetween(from, to, com.opensolr.photos.search.SearchRepository.GROUP_TICK_MAX).map { searches.hitOf(org.json.JSONObject(it)) }
                        }
                    } else {
                        searches.photosBetween(s.searchedQuery, s.filters, from, to, s.freshBias, s.wordsOnly, full = true)
                    }
                    _state.update { state ->
                        val seen = state.hits.mapTo(HashSet()) { it.id }
                        val added = photos.filter { seen.add(it.id) }
                        if (added.isEmpty()) state
                        else state.copy(

                            hits = (state.hits + added).sortedByDescending { it.takenMs ?: 0L },
                        )
                    }
                }
                if (local) load() else groupLoads.withLock { load() }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {

            } finally {
                groupsLoading.remove(key)
                if (groupsLoading.isEmpty()) _state.update { it.copy(loadingGroup = false) }
            }
        }
    }

    private fun fileHashOf(uri: android.net.Uri): String? = PhotoReader.fileMd5(context, uri)

    private fun fileStampOf(uri: android.net.Uri): Pair<Long, Long> = try {
        context.contentResolver.query(
            uri,
            arrayOf(android.provider.MediaStore.Images.Media.SIZE, android.provider.MediaStore.Images.Media.DATE_MODIFIED),
            null, null, null,
        )?.use { if (it.moveToFirst()) it.getLong(0) to it.getLong(1) else 0L to 0L } ?: (0L to 0L)
    } catch (e: Exception) {
        0L to 0L
    }

    private fun flash(message: String) {
        _state.update { it.copy(flash = message) }
        viewModelScope.launch {
            kotlinx.coroutines.delay(FLASH_MS)
            _state.update { if (it.flash == message) it.copy(flash = null) else it }
        }
    }

    private fun initialState(): UiState {
        val session = prefs.session
        val screen = when {
            session == null -> Screen.SignIn
            !prefs.foldersChosen -> Screen.Permissions
            prefs.connection == null -> Screen.Setup
            else -> Screen.Search
        }
        val notice = prefs.pendingNotice
        prefs.pendingNotice = null
        return UiState(
            screen = screen,
            notice = notice,
            email = session?.email,
            account = prefs.account,
            planWarnings = prefs.account?.let { PlanWatch.evaluate(it) } ?: emptyList(),
            selectedFolders = prefs.folders,
            schedule = prefs.schedule,
            includeVideos = prefs.includeVideos,
            includePdfs = prefs.includePdfs,
            pdfAccess = Actions.hasAllFilesAccess(),
            pdfMaxPages = prefs.pdfMaxPages,
            lastReport = prefs.lastReport,
            indexName = prefs.connection?.indexName,
            openFilterSections = prefs.openFilterSections,
            foldedAlbumSections = prefs.foldedAlbumSections,
            statsOpen = prefs.statsOpen,
            meZonesOpen = prefs.meZonesOpen,
            groupBy = GroupBy.of(prefs.groupBy),
            useMobileData = prefs.useMobileData,
            readOnPhone = prefs.readOnPhone,
            storage = prefs.storage,
            storageReport = prefs.storageReport,
        )
    }

    // ---- storage backend ----

    /** The count to show for [status]: its own when it counts photos, else the one on screen already. */
    private var lastSync: SyncStatus? = null
    private var lastStorage: com.opensolr.photos.storage.StorageStatus? = null

    private fun withStorage(now: UiState, status: com.opensolr.photos.storage.StorageStatus) =
        now.copy(storageStatus = status, storageCount = countOf(status, now), downloadingAll = prefs.downloadAllOriginals)

    private fun SyncStatus.sameBut(other: SyncStatus) = running == other.running && queued == other.queued && waiting == other.waiting && busy == other.busy

    private fun countOf(status: com.opensolr.photos.storage.StorageStatus, now: UiState): StorageCount? {
        if (prefs.downloadAllOriginals && prefs.downloadTotal > 0) {
            return StorageCount(StorageCount.DOWNLOADED, if (status.phase == AppText.s(R.string.stg_downloading_originals) && status.total > 0) status.done.toLong() else prefs.downloadDone.toLong(), prefs.downloadTotal.toLong())
        }
        if (!status.running || status.total <= 0) return now.storageCount
        return when (status.phase) {
            AppText.s(R.string.stg_downloading_originals) -> StorageCount(StorageCount.DOWNLOADED, status.done.toLong(), status.total.toLong())
            AppText.s(R.string.stg_restoring) -> StorageCount(StorageCount.RESTORED, status.done.toLong(), status.total.toLong())
            AppText.s(R.string.stg_backing_up) -> StorageCount(StorageCount.BACKED_UP, (now.storageStats?.inBackend ?: 0L) + status.done, (now.storageStats?.inBackend ?: 0L) + status.total)
            else -> now.storageCount
        }
    }

    private fun onStorageFinished() {
        _state.update { it.copy(storageReport = prefs.storageReport, storage = prefs.storage) }
        if (_state.value.screen == Screen.Storage) refreshStorageStats()
        if (_state.value.screen == Screen.Search) refresh()
    }

    /** Where the text of new photos and PDFs is read: on this phone, or by Opensolr. What is already indexed keeps its own. */
    fun setReadOnPhone(on: Boolean) {
        prefs.readOnPhone = on
        _state.update { it.copy(readOnPhone = on) }
    }

    fun setUseMobileData(on: Boolean) {
        prefs.useMobileData = on
        _state.update { it.copy(useMobileData = on) }
        com.opensolr.photos.data.NetHold.check(context)
        // the queued runs take the new network rule
        SyncScheduler.applySchedule(context, prefs.schedule)
        com.opensolr.photos.storage.StorageScheduler.applySchedule(context)
    }

    fun setBackupQuality(quality: String) {
        val held = prefs.storage ?: return
        val next = held.copy(quality = quality, updated = System.currentTimeMillis() / 1000)
        prefs.storage = next
        _state.update { it.copy(storage = next) }
        val session = prefs.session ?: return
        val index = prefs.connection?.indexName ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                api.photosStorageQuality(session, index, quality)
            } catch (e: Exception) {
                prefs.storageSynced = false
            }
        }
    }

    fun openStorage() {
        lastStorage?.let { status -> _state.update { withStorage(it, status) } }
        _state.update { it.copy(screen = Screen.Storage, storage = prefs.storage, storageReport = prefs.storageReport, storageEditing = prefs.storage == null, storageTestResult = null, storageTested = null, storageError = null) }
        refreshStorageStats()
    }

    fun refreshStorageStats() {
        viewModelScope.launch {
            val stats = withContext(Dispatchers.IO) {
                val scanned = MediaScanner.scan(context, prefs.folders, photoCache.aliases(), com.opensolr.photos.media.ScanOptions.of(context)) ?: emptyMap()
                val local = scanned.keys
                val (count, bytes) = photoCache.remoteTotals()
                val (cloud, cloudBytes) = photoCache.cloudOnlyItems()
                // on the phone: every item whose file is here, in any folder (a restored clip or PDF too), plus the 720p copies
                com.opensolr.photos.storage.LocalFiles.refresh(context, scanned)
                val here = com.opensolr.photos.storage.LocalFiles.ids.keys.toSet()
                val cloudIds = photoCache.cloudIds()
                val elsewhere = here - local
                val files = photoCache.docFilesOf(elsewhere)
                // a file's bytes once, however many pages of it are items
                val fileBytes = scanned.values.distinctBy { it.parentId ?: it.id }.sumOf { it.sizeBytes } +
                    files.values.filter { it.path.isNotEmpty() }.distinctBy { it.path }.sumOf { it.size }
                val copyBytes = com.opensolr.photos.storage.CloudFiles.dir(context).listFiles()?.sumOf { it.length() } ?: 0L
                // files, as everywhere else: a PDF once, whatever its pages
                fun fileOf(id: String): String = scanned[id]?.let { it.parentId ?: it.id } ?: files[id]?.path?.ifEmpty { null } ?: id
                val onPhone = HashSet<String>().also { all -> here.forEach { all += fileOf(it) }; cloudIds.forEach { all += fileOf(it) } }.size
                val waiting = photoCache.backupPending(local).mapTo(HashSet()) { fileOf(it) }.size
                StorageStats(count, bytes, waiting, cloud, cloudBytes, onPhone, fileBytes + copyBytes)
            }
            val saver = withContext(Dispatchers.IO) { com.opensolr.photos.storage.SpaceSaver.survey(context) }
            _state.update {
                val count = when {
                    prefs.downloadAllOriginals && prefs.downloadTotal > 0 -> StorageCount(StorageCount.DOWNLOADED, prefs.downloadDone.toLong(), prefs.downloadTotal.toLong())
                    it.storageStatus.busy && it.storageCount != null -> it.storageCount
                    // all asked for and all here: said until the backup has something else to count
                    it.storageCount?.kind == StorageCount.DOWNLOADED -> it.storageCount.copy(done = prefs.downloadDone.toLong())
                    else -> StorageCount(StorageCount.BACKED_UP, stats.inBackend, stats.inBackend + stats.pending)
                }
                it.copy(storageStats = stats, storage = prefs.storage, storageReport = prefs.storageReport, spaceSaver = saver, storageCount = count, downloadingAll = prefs.downloadAllOriginals)
            }
        }
    }

    /** What is ticked, looked up once: the Move action is offered only when every one of them can go. */
    fun refreshMovable(ids: Set<String>) {
        if (ids.isEmpty()) {
            if (_state.value.movable.isNotEmpty()) _state.update { it.copy(movable = emptySet()) }
            return
        }
        viewModelScope.launch {
            val can = withContext(Dispatchers.IO) { com.opensolr.photos.storage.SpaceSaver.movable(context, ids) }
            _state.update { it.copy(movable = if (can.size == ids.size) can else emptySet()) }
        }
    }

    /**
     * The 720 px copies of [ids] are written first and the phone is then asked to let the full files go.
     * [onAsk] gets what is ready; nothing counts as moved until [spaceSaverDone] is told what really went.
     */
    fun spaceSaverMove(ids: List<String>, onAsk: (List<String>) -> Unit) {
        if (ids.isEmpty() || _state.value.spaceSaverBusy) return
        _state.update { it.copy(spaceSaverBusy = true) }
        viewModelScope.launch {
            val ready = withContext(Dispatchers.IO) { com.opensolr.photos.storage.SpaceSaver.prepare(context, ids) }
            if (ready.isEmpty()) {
                _state.update { it.copy(spaceSaverBusy = false) }
                return@launch
            }
            onAsk(ready)
        }
    }

    /** After the phone's prompt: the ones whose file really went keep their copy, the rest give theirs back. */
    fun spaceSaverDone(ready: List<String>) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                com.opensolr.photos.storage.LocalFiles.refresh(context)
                val gone = ready.filter { com.opensolr.photos.storage.SpaceSaver.uriOf(context, it) == null }
                com.opensolr.photos.storage.SpaceSaver.commit(context, gone)
                com.opensolr.photos.storage.SpaceSaver.rollback(context, ready - gone.toSet())
            }
            _state.update { it.copy(spaceSaverBusy = false, movable = emptySet()) }
            refreshStorageStats()
            refreshLocalQuietly()
        }
    }

    fun editStorage(on: Boolean) {
        _state.update { it.copy(storageEditing = on, storageTestResult = null, storageTested = null, storageError = null) }
    }

    /** The backend as typed, tried for real; what comes back (host key included) is what Save stores. */
    fun testStorage(config: com.opensolr.photos.data.StorageConfig) {
        val index = prefs.connection?.indexName ?: return
        _state.update { it.copy(storageTesting = true, storageTestResult = null, storageTested = null) }
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) { runCatching { com.opensolr.photos.storage.StorageEngine.test(config, index) } }
            outcome.onSuccess { tested ->
                _state.update { it.copy(storageTesting = false, storageTested = tested, storageTestResult = AppText.s(R.string.stg_test_ok)) }
            }.onFailure { e ->
                _state.update { it.copy(storageTesting = false, storageTestResult = AppText.s(R.string.stg_test_failed) + ": " + (e.message ?: e.javaClass.simpleName)) }
            }
        }
    }

    /** The tested backend becomes the index's: on this phone at once, in the account as soon as it answers, and the first run starts. */
    fun saveStorage() {
        val tested = _state.value.storageTested ?: return
        val session = prefs.session ?: return
        val index = prefs.connection?.indexName ?: return
        _state.update { it.copy(storageSaving = true, storageError = null) }
        viewModelScope.launch {
            val stamped = tested.copy(updated = System.currentTimeMillis() / 1000)
            withContext(Dispatchers.IO) {
                com.opensolr.photos.storage.StorageScheduler.stopAndWait(context, pause = false)
                // another backend's listing does not apply to this one
                if (prefs.storage != null) { photoCache.clearRemote() }
                prefs.storage = stamped
                prefs.storageSynced = false
                prefs.manifestsReadAt = 0L
            }
            val error = withContext(Dispatchers.IO) {
                try { api.photosStorageSave(session, index, stamped); prefs.storageSynced = true; null } catch (e: Exception) { e.message ?: e.javaClass.simpleName }
            }
            _state.update { it.copy(storageSaving = false, storageEditing = false, storage = prefs.storage, storageTested = null, storageTestResult = null, storageError = error?.let { m -> AppText.s(R.string.stg_save_failed) + ": " + m }) }
            com.opensolr.photos.storage.StorageScheduler.resume(context)
            com.opensolr.photos.storage.StorageScheduler.runNow(context)
            refreshStorageStats()
        }
    }

    fun runStorageNow() {
        com.opensolr.photos.storage.StorageScheduler.resume(context)
        com.opensolr.photos.storage.StorageScheduler.runNow(context)
    }

    /** Stop: the run ends, and the originals asked for in bulk are not asked for any more. What came down stays. */
    fun stopStorage() {
        prefs.downloadAllOriginals = false
        _state.update { it.copy(downloadingAll = false, storageCount = null) }
        viewModelScope.launch {
            withContext(Dispatchers.IO) { com.opensolr.photos.storage.StorageScheduler.stopAndWait(context, pause = true) }
            refreshStorageStats()
        }
    }

    fun rereadBackend() {
        prefs.manifestsReadAt = 0L
        runStorageNow()
    }

    fun downloadAllOriginals() {
        viewModelScope.launch {
            val total = withContext(Dispatchers.IO) {
                photoCache.cloudOnlyTotals().first.toInt().also { prefs.downloadTotal = it; prefs.downloadDone = 0; prefs.downloadAllOriginals = true }
            }
            _state.update { it.copy(downloadingAll = true, storageCount = StorageCount(StorageCount.DOWNLOADED, 0, total.toLong())) }
            runStorageNow()
        }
    }

    /** The account forgets the backend; nothing in it is touched. Only when nothing lives there alone. */
    fun forgetStorage() {
        val session = prefs.session ?: return
        val index = prefs.connection?.indexName ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                com.opensolr.photos.storage.StorageScheduler.stopAndWait(context, pause = false)
                runCatching { api.photosStorageDelete(session, index) }
                prefs.storage = null
                prefs.storageSynced = true
                prefs.manifestsReadAt = 0L
                photoCache.clearRemote()
            }
            _state.update { it.copy(storage = null, storageEditing = true, storageStats = null) }
        }
    }

    /** Everything this app wrote for this index removed from the backend, then the backend forgotten. */
    fun clearStorage() {
        val config = prefs.storage ?: return
        val session = prefs.session ?: return
        val index = prefs.connection?.indexName ?: return
        _state.update { it.copy(storageClearing = true, storageError = null) }
        viewModelScope.launch {
            val error = withContext(Dispatchers.IO) {
                com.opensolr.photos.storage.StorageScheduler.stopAndWait(context, pause = false)
                try {
                    com.opensolr.photos.storage.Backend.open(config).use { backend ->
                        backend.connect()
                        backend.deleteTree(com.opensolr.photos.storage.Layout(config, index).home)
                    }
                    runCatching { api.photosStorageDelete(session, index) }
                    prefs.storage = null
                    prefs.storageSynced = true
                    prefs.manifestsReadAt = 0L
                    photoCache.clearRemote()
                    null
                } catch (e: Exception) {
                    e.message ?: e.javaClass.simpleName
                }
            }
            _state.update { it.copy(storageClearing = false, storage = prefs.storage, storageEditing = prefs.storage == null, storageStats = null,
                storageError = error?.let { m -> AppText.s(R.string.stg_clear_failed) + ": " + m }, notice = if (error == null) AppText.s(R.string.stg_cleared) else null) }
        }
    }

    /** The full copy of one photo brought into the phone's folders; the cloud mark goes, the list is read again. */
    fun downloadOriginal(hit: PhotoHit, then: (() -> Unit)? = null) {
        val config = prefs.storage ?: return
        val index = prefs.connection?.indexName ?: return
        if (hit.id in _state.value.downloading) return
        _state.update { it.copy(downloading = it.downloading + hit.id) }
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    com.opensolr.photos.storage.Backend.open(config).use { backend ->
                        backend.connect()
                        com.opensolr.photos.storage.StorageEngine(context).downloadOriginal(backend, com.opensolr.photos.storage.Layout(config, index), hit.id)
                    }
                    photoCache.remote(hit.id)?.path?.substringBeforeLast('/', "").orEmpty()
                }
            }
            _state.update { it.copy(downloading = it.downloading - hit.id,
                notice = outcome.fold({ AppText.s(R.string.stg_downloaded, it.ifBlank { "Pictures" }) }, { AppText.s(R.string.stg_download_failed) + ": " + (it.message ?: "") })) }
            if (outcome.isSuccess) { SyncScheduler.runNow(context); refresh(); then?.invoke() }
        }
    }

    fun beginSignIn(activityContext: Context) {
        _state.update { it.copy(signInError = null, notice = null) }
        AuthFlow.start(activityContext, prefs)
    }

    fun completeSignIn(uri: Uri) {
        val pending = prefs.takePendingSignIn()
        val state = uri.getQueryParameter("state")
        val code = uri.getQueryParameter("code")
        val error = uri.getQueryParameter("error")

        if (pending == null || state == null ||
            !MessageDigest.isEqual(state.toByteArray(Charsets.US_ASCII), pending.second.toByteArray(Charsets.US_ASCII))
        ) {
            _state.update { it.copy(screen = Screen.SignIn, signInError = AppText.s(R.string.vm_signin_stale)) }
            return
        }
        if (error != null) {
            _state.update { it.copy(screen = Screen.SignIn, signInError = AppText.s(R.string.vm_signin_cancelled)) }
            return
        }
        if (code == null || !CODE_PATTERN.matches(code)) {
            _state.update { it.copy(screen = Screen.SignIn, signInError = AppText.s(R.string.vm_signin_invalid)) }
            return
        }

        _state.update { it.copy(busy = true, signInError = null) }
        viewModelScope.launch {
            try {
                val signIn = api.exchangeCode(code, pending.first, com.opensolr.photos.auth.AuthFlow.deviceId(context))
                val session = signIn.session
                val limits = signIn.limits
                prefs.session = session
                prefs.deviceKey = signIn.deviceKey
                prefs.account = limits
                _state.update { it.copy(busy = false, email = session.email, account = limits, screen = Screen.Welcome) }
                // the account's settings come to this phone at once
                launch(Dispatchers.IO) { runCatching { com.opensolr.photos.data.AccountSettings.sync(context, force = true) } }
            } catch (e: Exception) {
                _state.update { it.copy(busy = false, screen = Screen.SignIn, signInError = friendlyMessage(e, AppText.s(R.string.vm_signin_failed))) }
            }
        }
    }

    fun continueFromWelcome() {
        _state.update { it.copy(screen = if (prefs.foldersChosen && prefs.connection != null) Screen.Search else Screen.Permissions) }
        if (_state.value.screen == Screen.Search) search(reset = true)
    }

    fun onPermissionsResult(photosGranted: Boolean) {
        if (!photosGranted) {
            _state.update { it.copy(permissionError = AppText.s(R.string.vm_need_photos)) }
            return
        }
        _state.update { it.copy(permissionError = null) }
        openFolders(Screen.Setup)
    }

    /** The folders this phone syncs, where the scanner saves its pages. */
    fun syncedFolders(): Set<String> = prefs.folders

    fun openFolders(returnTo: Screen) {
        _state.update { it.copy(screen = Screen.Folders, foldersLoading = true, foldersReturnTo = returnTo) }
        viewModelScope.launch {
            val folders = withContext(Dispatchers.IO) { MediaScanner.listFolders(context) }
            val selected = if (prefs.foldersChosen) prefs.folders else MediaScanner.defaultFolders(folders)
            _state.update { it.copy(folders = folders, selectedFolders = selected, foldersLoading = false) }
        }
    }

    fun toggleFolder(path: String) {
        _state.update {
            val next = if (path in it.selectedFolders) {
                it.selectedFolders - path
            } else {

                it.selectedFolders.filterNot { chosen -> chosen.startsWith(path, ignoreCase = true) }.toSet() + path
            }
            it.copy(selectedFolders = next)
        }
    }

    fun saveFolders() {
        val selected = _state.value.selectedFolders
        if (selected.isEmpty()) return
        if (prefs.connection == null || _state.value.foldersReturnTo == Screen.Setup) {
            prefs.folders = selected
            prefs.facetsJson = null
            _state.update { it.copy(screen = Screen.Setup) }
            runSetup()
            return
        }
        applyFolders()
    }

    /**
     * Saves the folder choice: this phone's own, about what it shows and sends. The index is every phone's, so nothing
     * leaves it here; what is left out is hidden on this phone alone and comes back as it was with its folder.
     */
    private fun applyFolders() {
        val selected = _state.value.selectedFolders
        if (selected.isEmpty()) return
        prefs.folders = selected
        prefs.facetsJson = null
        _state.update { it.copy(screen = Screen.Sync) }
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val roots = com.opensolr.photos.media.EditedHere.keptRoots(context, selected)
                photoCache.unparkInside(roots)
                photoCache.parkOutside(roots)
            }
            searches.clearCache()
            refreshFolderCounts()
            SyncScheduler.runNow(context)
        }
    }

    /** The numbers on the Sync screen, read now rather than from the last sync. */
    fun refreshFolderCounts() {
        viewModelScope.launch {
            val read = withContext(Dispatchers.IO) {
                // everything the sync sends from the folders, counted as the index's own number is: a PDF once, whatever its pages
                val here = MediaScanner.scan(context, prefs.folders, photoCache.aliases(), com.opensolr.photos.media.ScanOptions.of(context))
                    ?.let { all -> all.values.mapTo(HashSet(all.size * 2)) { it.parentId ?: it.id }.size }
                Triple(here, photoCache.itemCount(), photoCache.parkedItemCount())
            }
            _state.update { it.copy(liveFolderCount = read.first, liveIndexCount = read.second, parkedCount = read.third) }
        }
    }

    fun runSetup() {
        val session = prefs.session ?: return signedOut()
        _state.update { it.copy(setupStep = AppText.s(R.string.vm_connecting), setupError = null, setupNeedsUpgrade = false) }
        viewModelScope.launch {
            try {
                val (connection, outcome) = indexes.ensure(session) { step -> _state.update { it.copy(setupStep = step) } }
                SyncScheduler.applySchedule(context, prefs.schedule)
                SyncScheduler.watchMedia(context)
                SyncScheduler.runNow(context)
                _state.update { it.copy(screen = Screen.Search, indexName = connection.indexName) }
                refreshAccount()
                search(reset = true)
            } catch (e: SignInRequiredException) {
                signedOut(AppText.s(R.string.vm_signed_out))
            } catch (e: IndexLimitException) {
                _state.update { it.copy(setupError = friendlyMessage(e, AppText.s(R.string.vm_setup_failed)), setupNeedsUpgrade = true) }
            } catch (e: Exception) {
                _state.update { it.copy(setupError = friendlyMessage(e, AppText.s(R.string.vm_setup_failed))) }
            }
        }
    }

    suspend fun personSuggestions(typed: String, onPhoto: Collection<String>): List<String> =
        withContext(Dispatchers.IO) { localWords(typed, onPhoto).second }

    suspend fun tagSuggestions(typed: String, onPhoto: Collection<String>): com.opensolr.photos.search.TagSuggestions =
        withContext(Dispatchers.IO) {
            val (tags, _, meanings) = localWords(typed, onPhoto)
            val skip = (onPhoto + tags).map { com.opensolr.photos.data.Words.fold(it) }.toSet()
            com.opensolr.photos.search.TagSuggestions(tags, meanings.filter { com.opensolr.photos.data.Words.fold(it) !in skip }.take(SUGGEST_WORDS))
        }

    private fun cachedWordCounts(): Triple<Map<String, Int>, Map<String, Int>, Map<String, Int>> {
        val now = System.currentTimeMillis()
        val held = wordCounts
        if (held != null && now - wordCountsAt < WORD_COUNTS_MS) return held
        val fresh = photoCache.wordCounts()
        wordCounts = fresh
        wordCountsAt = now
        return fresh
    }

    private fun localWords(typed: String, exclude: Collection<String>): Triple<List<String>, List<String>, List<String>> {
        val text = com.opensolr.photos.data.Words.fold(typed.trim())
        val skip = exclude.map { com.opensolr.photos.data.Words.fold(it) }.toSet()
        val (tags, persons, meanings) = cachedWordCounts()
        fun pick(counts: Map<String, Int>, limit: Int) = counts.entries
            .filter { com.opensolr.photos.data.Words.fold(it.key).let { key -> key !in skip && (text.isEmpty() || key.contains(text)) } }
            .sortedByDescending { it.value }
            .take(limit)
            .map { it.key }
        val limit = if (text.isEmpty()) SUGGEST_FEW else SUGGEST_MANY
        return Triple(pick(tags, limit), pick(persons, limit), pick(meanings, SUGGEST_WORDS))
    }

    fun onQueryChange(query: String) {
        _state.update { it.copy(query = query) }

        suggestJob?.cancel()
        if (query.trim().length < 2) {
            _state.update { it.copy(suggestions = emptyList()) }
            return
        }
        suggestJob = viewModelScope.launch {
            kotlinx.coroutines.delay(200)
            val found = searches.suggest(query)
            _state.update { if (it.query == query) it.copy(suggestions = found) else it }
        }
    }

    fun applySuggestion(text: String) {
        suggestJob?.cancel()
        _state.update { it.copy(query = text, suggestions = emptyList()) }
        search(reset = true)
    }

    fun search(reset: Boolean, keepPosition: Boolean = false, keepLoaded: Boolean = false) {
        val current = _state.value

        if (!reset && current.duplicatesMode) { loadMoreDuplicates(); return }
        // A search typed while the groups are on screen narrows the groups; it does not throw the
        // owner out of the view. Only "Similar to this photo" keeps its own single question.
        if (reset && current.duplicatesMode && current.similarToId == null) {
            _state.update { it.copy(searchedQuery = current.query, duplicateGroupsLoaded = 0) }
            loadDuplicates(debounceMs = 0)
            return
        }
        if (!reset && current.skippedMode) return
        if (!reset && (current.searching || current.endReached)) return
        searchJob?.cancel()
        val start = if (reset) 0 else current.hits.size
        suggestJob?.cancel()

        if (reset && browsingLocally()) { browseLocally(keepPosition); return }
        if (groupedView(current)) {
            if (reset) searchGrouped(keepPosition)
            return
        }
        _state.update { it.copy(searching = true, searchError = null, suggestions = emptyList(), duplicateGroups = emptyList(), duplicatesMode = false, skippedMode = false, similarToId = null, similarToHit = null, resultGroups = emptyList(), searchGeneration = if (reset && !keepPosition) it.searchGeneration + 1 else it.searchGeneration) }

        if (reset) loadQueryFacets(current.query, current.filters)
        searchJob = viewModelScope.launch {
            try {

                val rows = if (keepLoaded) (current.hits.size + RELOAD_MARGIN).coerceIn(SearchRepository.PAGE, RELOAD_MAX) else SearchRepository.PAGE
                val page = searches.search(current.query, current.filters, start, rows = rows, freshBias = current.freshBias, wordsOnly = current.wordsOnly)
                _state.update {

                    val hits = if (reset && keepPosition && it.hits.isNotEmpty()) {

                        val fresh = page.hits.associateBy { hit -> hit.id }
                        val kept = it.hits.mapNotNull { hit -> fresh[hit.id] }
                        val seen = kept.mapTo(HashSet()) { hit -> hit.id }
                        kept + page.hits.filter { hit -> seen.add(hit.id) }
                    } else if (reset) {
                        page.hits
                    } else {
                        val seen = it.hits.mapTo(HashSet()) { hit -> hit.id }
                        it.hits + page.hits.filter { hit -> seen.add(hit.id) }
                    }
                    it.copy(
                        searching = false,
                        hits = hits,
                        // a later page says only how many documents there are: the number of items came with the first
                        numFound = if (start <= 0) page.items else it.numFound,

                        // Facets come with the first page only; the next pages keep the ones the filters show.
                        facets = if (start <= 0) page.facets else it.facets,
                        smart = page.smart,
                        searchNotice = page.notice,
                        didYouMean = if (reset) page.didYouMean else it.didYouMean,
                        resultsGeneration = if (reset && !keepPosition) it.resultsGeneration + 1 else it.resultsGeneration,
                        searchedQuery = if (reset) current.query else it.searchedQuery,
                        endReached = hits.size >= page.numFound || page.hits.isEmpty(),
                    )
                }

                if (reset) { targetScroll(); loadSkeleton() }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: SignInRequiredException) {
                signedOut(AppText.s(R.string.vm_signed_out))
            } catch (e: Exception) {
                _state.update { it.copy(searching = false, searchError = friendlyMessage(e, AppText.s(R.string.vm_search_failed))) }
            }
        }
    }

    private fun groupedView(s: UiState): Boolean =
        s.groupBy != GroupBy.RELEVANCE && !s.duplicatesMode && !s.skippedMode && (s.query.isNotBlank() || s.filters.count > 0)

    fun toggleMeZone(key: String) {
        val next = _state.value.meZonesOpen.let { if (key in it) it - key else it + key }
        prefs.meZonesOpen = next
        _state.update { it.copy(meZonesOpen = next) }
    }

    fun toggleStatsSection(key: String) {
        val next = _state.value.statsOpen.let { if (key in it) it - key else it + key }
        prefs.statsOpen = next
        _state.update { it.copy(statsOpen = next) }
    }

    fun setStatsOpen(keys: Set<String>) {
        prefs.statsOpen = keys
        _state.update { it.copy(statsOpen = keys) }
    }

    fun setGroupBy(how: GroupBy) {
        if (how == _state.value.groupBy) return
        prefs.groupBy = how.key
        _state.update { it.copy(groupBy = how) }
        if (_state.value.duplicatesMode && _state.value.similarToId != null) loadDuplicates(debounceMs = 0) else search(reset = true)
    }

    private fun searchGrouped(keepPosition: Boolean) {
        searchJob?.cancel()
        val current = _state.value
        _state.update { it.copy(searching = true, searchError = null, suggestions = emptyList(), duplicateGroups = emptyList(), skeleton = emptyList(), searchGeneration = if (!keepPosition) it.searchGeneration + 1 else it.searchGeneration) }
        loadQueryFacets(current.query, current.filters)
        searchJob = viewModelScope.launch {
            try {
                val found = searches.groupedHits(current.query, current.filters, current.freshBias, current.wordsOnly)
                val groups = withContext(Dispatchers.Default) { buildResultGroups(found, current.groupBy) }
                val kept = if (keepPosition && current.hits.isNotEmpty()) {
                    val inView = found.mapTo(HashSet()) { it.id }
                    withContext(Dispatchers.IO) {
                        photoCache.docsByIds(current.hits.map { it.id }.filter { it in inView }).map { searches.hitOf(org.json.JSONObject(it)) }
                    }
                } else emptyList()
                groupsLoading.clear()
                _state.update {
                    it.copy(
                        searching = false,
                        resultGroups = groups,
                        hits = kept,
                        numFound = found.size.toLong(),
                        endReached = true,
                        searchNotice = null,
                        didYouMean = null,
                        searchedQuery = current.query,
                        resultsGeneration = if (!keepPosition) it.resultsGeneration + 1 else it.resultsGeneration,
                    )
                }
                targetScroll()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: SignInRequiredException) {
                signedOut(AppText.s(R.string.vm_signed_out))
            } catch (e: Exception) {
                _state.update { it.copy(searching = false, searchError = friendlyMessage(e, AppText.s(R.string.vm_search_failed))) }
            }
        }
    }

    private fun buildResultGroups(found: List<SearchRepository.GroupedHit>, how: GroupBy): List<ResultGroup> {
        val out = ArrayList<ResultGroup>()
        when (how) {
            GroupBy.DATE -> {
                val dated = found.filter { it.takenMs != null }.sortedByDescending { it.takenMs }
                val recent = LinkedHashMap<String, MutableList<String>>()
                val years = LinkedHashMap<String, Pair<String, LinkedHashMap<String, Pair<String, LinkedHashMap<String, Pair<String, MutableList<String>>>>>>>()
                dated.forEach { hit ->
                    val at = hit.takenMs!!
                    if (Actions.isRecentDay(at)) {
                        recent.getOrPut(Actions.dateHeading(at)) { ArrayList() } += hit.id
                    } else {
                        years.getOrPut(Actions.yearHeading(at)) { Actions.yearHeading(at) to LinkedHashMap() }.second
                            .getOrPut(Actions.monthKey(at)) { Actions.monthHeading(at) to LinkedHashMap() }.second
                            .getOrPut(Actions.dayKey(at)) { Actions.dayHeading(at) to ArrayList() }.second += hit.id
                    }
                }
                // a moment of each heading: its day, month or year span for an album link of it
                val at = HashMap<String, Long>()
                dated.forEach { hit ->
                    val ms = hit.takenMs!!
                    if (Actions.isRecentDay(ms)) at.putIfAbsent("r:" + Actions.dateHeading(ms), ms)
                    else { at.putIfAbsent("y:" + Actions.yearHeading(ms), ms); at.putIfAbsent("m:" + Actions.monthKey(ms), ms); at.putIfAbsent("d:" + Actions.dayKey(ms), ms) }
                }
                fun span(key: String, of: (Long) -> Pair<Long, Long>) = at[key]?.let { AlbumPart(span = of(it)) }
                recent.forEach { (heading, ids) -> out += ResultGroup(0, "date:$heading", heading, ids, span("r:$heading", Actions::daySpan)) }
                years.forEach { (year, yearValue) ->
                    val months = yearValue.second
                    out += ResultGroup(0, "date:$year", yearValue.first, months.values.flatMap { m -> m.second.values.flatMap { it.second } }, span("y:$year", Actions::yearSpan))
                    months.forEach { (monthKey, monthValue) ->
                        out += ResultGroup(1, "date:$monthKey", monthValue.first, monthValue.second.values.flatMap { it.second }, span("m:$monthKey", Actions::monthSpan))
                        monthValue.second.forEach { (dayKey, dayValue) -> out += ResultGroup(2, "date:$dayKey", dayValue.first, dayValue.second, span("d:$dayKey", Actions::daySpan)) }
                    }
                }
                val undated = found.filter { it.takenMs == null }.map { it.id }
                if (undated.isNotEmpty()) out += ResultGroup(0, "date:none", AppText.s(R.string.vm_no_date), undated, AlbumPart(undated = true))
            }
            GroupBy.PLACE -> {
                val countries = LinkedHashMap<String, LinkedHashMap<String, LinkedHashMap<String, MutableList<String>>>>()
                val nowhere = ArrayList<String>()
                found.forEach { hit ->
                    val country = hit.country
                    if (country == null) {
                        nowhere += hit.id
                        return@forEach
                    }
                    countries.getOrPut(country) { LinkedHashMap() }
                        .getOrPut(hit.region ?: "") { LinkedHashMap() }
                        .getOrPut(hit.city ?: "") { ArrayList() } += hit.id
                }
                val fold = com.opensolr.photos.data.Words::fold
                countries.forEach { (country, regions) ->
                    out += ResultGroup(0, "place:$country", country, regions.values.flatMap { r -> r.values.flatten() }, AlbumPart(place = Triple(country, null, null)))
                    regions.forEach { (region, places) ->

                        val regionShown = region.isNotEmpty() && fold(region) != fold(country)
                        val parent = if (regionShown) region else country
                        if (regionShown) out += ResultGroup(1, "place:$country/$region", region, places.values.flatten(), AlbumPart(place = Triple(country, region, null)))

                        val redundant = places.size == 1 && fold(places.keys.first()) == fold(parent) && (regionShown || regions.size == 1)
                        if (!redundant) places.forEach { (place, ids) ->
                            out += ResultGroup(if (regionShown) 2 else 1, "place:$country/$region/$place", place.ifEmpty { parent }, ids, AlbumPart(place = Triple(country, region, place)))
                        }
                    }
                }
                if (nowhere.isNotEmpty()) out += ResultGroup(0, "place:none", AppText.s(R.string.vm_no_place), nowhere)
            }
            GroupBy.PEOPLE, GroupBy.TAGS -> {
                val byValue = LinkedHashMap<String, Pair<String, MutableList<String>>>()
                val without = ArrayList<String>()
                found.forEach { hit ->
                    val values = if (how == GroupBy.PEOPLE) hit.persons else hit.tags
                    if (values.isEmpty()) without += hit.id
                    values.forEach { value ->
                        byValue.getOrPut(com.opensolr.photos.data.Words.fold(value)) { value to ArrayList() }.second += hit.id
                    }
                }
                val prefix = if (how == GroupBy.PEOPLE) "people" else "tag"
                byValue.forEach { (key, value) -> out += ResultGroup(0, "$prefix:$key", value.first, value.second.distinct(), AlbumPart(field = (if (how == GroupBy.PEOPLE) "persons_ss" else "custom_tags") to value.first)) }
                if (without.isNotEmpty()) out += ResultGroup(0, "$prefix:none", if (how == GroupBy.PEOPLE) AppText.s(R.string.vm_no_one) else AppText.s(R.string.vm_no_tags), without)
            }

            GroupBy.CAMERA -> {
                val byValue = LinkedHashMap<String, Pair<String, MutableList<String>>>()
                val without = ArrayList<String>()
                found.forEach { hit ->
                    val value = hit.camera?.trim()?.ifBlank { null }
                    if (value == null) without += hit.id
                    else byValue.getOrPut(com.opensolr.photos.data.Words.fold(value)) { value to ArrayList() }.second += hit.id
                }
                byValue.forEach { (key, value) -> out += ResultGroup(0, "camera:$key", value.first, value.second) }
                if (without.isNotEmpty()) out += ResultGroup(0, "camera:none", AppText.s(R.string.vm_no_camera), without)
            }

            GroupBy.FOLDER -> {
                val root = FolderNode("")
                val without = ArrayList<String>()
                found.forEach { hit ->
                    val path = hit.folder?.trim()?.trim('/')?.ifBlank { null }
                    if (path == null) {
                        without += hit.id
                        return@forEach
                    }
                    var at = root
                    path.split('/').filter { it.isNotEmpty() }.forEach { segment ->
                        at = at.children.getOrPut(com.opensolr.photos.data.Words.fold(segment)) { FolderNode(segment) }
                        at.all += hit.id
                    }
                    at.own += hit.id
                }
                root.children.values.forEach { child -> addFolderGroups(out, child, child.name, child.name, 0) }
                if (without.isNotEmpty()) out += ResultGroup(0, "folder:none", AppText.s(R.string.vm_no_folder), without)
            }
            GroupBy.RELEVANCE -> Unit
        }
        return out
    }

    private class FolderNode(val name: String) {
        val children = LinkedHashMap<String, FolderNode>()
        val own = ArrayList<String>()
        val all = ArrayList<String>()
    }

    private fun addFolderGroups(out: MutableList<ResultGroup>, node: FolderNode, path: String, name: String, level: Int) {
        var at = node
        var key = path
        var label = name
        while (at.own.isEmpty() && at.children.size == 1) {
            val only = at.children.values.first()
            key = "$key/${only.name}"
            label = "$label / ${only.name}"
            at = only
        }
        out += ResultGroup(level, "folder:$key", label, at.all)
        if (at.children.isEmpty() || level >= FOLDER_LEVELS - 1) return
        if (at.own.isNotEmpty()) out += ResultGroup(level + 1, "folder:$key/.", label, at.own)
        at.children.values.forEach { child -> addFolderGroups(out, child, "$key/${child.name}", child.name, level + 1) }
    }

    /** Every page of each PDF in [hits] that came with only some of its pages (a search's matches), by the file's id. */
    suspend fun pdfPagesOf(hits: List<PhotoHit>, known: Set<String>): Map<String, List<PhotoHit>> {
        val partial = hits.filter { it.isPdfPage && it.parentId != null && it.parentId !in known }
            .groupBy { it.parentId!! }
            .filter { (_, pages) -> pages.size < pages.maxOf { it.pages } }
        if (partial.isEmpty()) return emptyMap()
        val wanted = partial.mapValues { (parent, pages) -> (1..pages.maxOf { it.pages }).map { com.opensolr.photos.media.MediaScanner.pageId(parent, it) } }
        val ids = wanted.values.flatten()
        val local = withContext(Dispatchers.IO) { photoCache.docsByIds(ids).map { searches.hitOf(org.json.JSONObject(it)) } }.associateBy { it.id }
        val stillMissing = ids.toSet() - local.keys
        val remote = if (stillMissing.isEmpty()) emptyMap() else runCatching { searches.hitsByIds(stillMissing) }.getOrDefault(emptyList()).associateBy { it.id }
        return partial.mapValues { (parent, given) ->
            val byId = given.associateBy { it.id }
            wanted.getValue(parent).mapNotNull { id -> byId[id] ?: local[id] ?: remote[id] }.sortedBy { it.page }
        }
    }

    fun loadResultGroup(name: String, ids: List<String>) {
        if (!groupsLoading.add("g:$name")) return
        viewModelScope.launch {
            try {
                val have = _state.value.hits.mapTo(HashSet()) { it.id }
                val missing = ids.filter { it !in have }
                if (missing.isEmpty()) return@launch
                val local = withContext(Dispatchers.IO) {
                    photoCache.docsByIds(missing).map { searches.hitOf(org.json.JSONObject(it)) }
                }
                val stillMissing = missing.toSet() - local.mapTo(HashSet()) { it.id }
                val remote = if (stillMissing.isEmpty()) emptyList() else searches.hitsByIds(stillMissing)
                _state.update { state ->
                    val seen = state.hits.mapTo(HashSet()) { it.id }
                    val added = (local + remote).filter { seen.add(it.id) }
                    if (added.isEmpty()) state else state.copy(hits = state.hits + added)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {

            } finally {
                groupsLoading.remove("g:$name")
            }
        }
    }

    fun openAlbums(force: Boolean = false) {
        _state.update { it.copy(screen = Screen.Albums, albumsLoading = true, albumsError = null) }
        viewModelScope.launch {
            try {
                if (force) withContext(Dispatchers.IO) { searches.clearCache() }
                val sections = searches.albums()
                _state.update { it.copy(albums = sections, albumsLoading = false) }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: SignInRequiredException) {
                signedOut(AppText.s(R.string.vm_signed_out))
            } catch (e: Exception) {
                _state.update { it.copy(albumsLoading = false, albumsError = friendlyMessage(e, AppText.s(R.string.vm_albums_failed))) }
            }
        }
    }

    fun toggleAlbumSelected(album: com.opensolr.photos.search.Album) {
        val key = "${album.field}:${album.value}"
        _state.update { it.copy(selectedAlbums = if (key in it.selectedAlbums) it.selectedAlbums - key else it.selectedAlbums + key) }
    }

    fun toggleSectionSelected(title: String) {
        _state.update { it.copy(selectedSections = if (title in it.selectedSections) it.selectedSections - title else it.selectedSections + title) }
    }

    fun selectAllAlbums(all: Boolean) {
        _state.update {
            it.copy(selectedAlbums = emptySet(), selectedSections = if (all) it.albums.map { s -> s.title }.toSet() else emptySet())
        }
    }

    fun clearAlbumSelection() {
        _state.update { it.copy(selectedAlbums = emptySet(), selectedSections = emptySet()) }
    }

    fun withSelectedAlbumPhotos(then: (List<PhotoHit>) -> Unit) {
        val s = _state.value
        val albums = s.albums.flatMap { section ->
            if (section.title in s.selectedSections) section.albums
            else section.albums.filter { "${it.field}:${it.value}" in s.selectedAlbums }
        }.distinctBy { "${it.field}:${it.value}" }
        if (albums.isEmpty()) return
        _state.update { it.copy(albumsWorking = true) }
        viewModelScope.launch {
            try {
                val photos = searches.albumPhotos(albums)
                _state.update { it.copy(albumsWorking = false) }
                then(photos)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(albumsWorking = false, albumsError = friendlyMessage(e, AppText.s(R.string.vm_album_photos_failed))) }
            }
        }
    }

    fun albumPhotosDeleted(ids: Set<String>) {
        clearAlbumSelection()
        removeDeleted(ids)
        viewModelScope.launch {
            kotlinx.coroutines.delay(500)
            openAlbums(force = true)
        }
    }

    fun openAlbum(album: com.opensolr.photos.search.Album) = openFiltered(album.field, album.value)

    var statsScroll: Pair<Int, Int> = 0 to 0

    fun openFiltered(field: String, value: String, fromStats: Boolean = false) {
        _state.update {
            it.copy(
                screen = Screen.Search,
                returnToStats = fromStats,
                query = "",
                filters = SearchFilters().toggled(field, value),
                selecting = false,
                selectedIds = emptySet(),
                duplicateGroups = emptyList(),
                duplicatesMode = false,
                similarToId = null,
                similarToHit = null,
            )
        }
        search(reset = true)
    }

    fun openStats() {
        _state.update { it.copy(screen = Screen.Stats, statsLoading = true, returnToStats = false) }
        viewModelScope.launch {
            val stats = withContext(Dispatchers.IO) { photoCache.libraryStats() }
            _state.update { it.copy(stats = stats, statsLoading = false, statsPartial = !prefs.cloneComplete) }
        }
    }

    /** Where the map was last left, this session: opening it again asks only for that view. */
    var lastMapView: MapFocus? = null

    fun openMap(focus: MapFocus? = null) {
        // a photo's spot, or the view the map was left on: the map asks for that view once it has its size;
        // the first time, the library's cells at the widest zoom place the camera
        val at = focus ?: lastMapView
        _state.update { it.copy(screen = Screen.Map, mapFocus = at) }
        if (at == null) loadPins(null, 4.0)
    }

    /** The photos of map cells, a page at a time, under the map's search and filters. */
    suspend fun cellPhotos(field: String, cells: List<String>, start: Int): Pair<List<PhotoHit>, Long> {
        val s = _state.value
        return searches.cellPhotos(s.query, s.filters, field, cells, start)
    }

    private var pinsJob: kotlinx.coroutines.Job? = null

    /** The pins the phone can draw on its own, parsed once and kept while nothing is indexed anew. */
    private var phonePins: Pair<Int, List<PhotoPin>>? = null

    /**
     * The photos of the area, out of what this phone holds. The map falls back to these whenever the
     * index cannot answer: someone who opens the map wants to see their photos, not an error
     * (Cip, 09/23/2026).
     */
    private suspend fun pinsFromPhone(area: com.opensolr.photos.search.SearchRepository.MapArea?): List<PhotoPin> =
        withContext(Dispatchers.IO) {
            val count = photoCache.docCount()
            val all = phonePins?.takeIf { it.first == count }?.second ?: photoCache.locatedDocs(PHONE_PINS_MAX)
                .mapNotNull { json ->
                    val hit = runCatching { searches.hitOf(org.json.JSONObject(json)) }.getOrNull() ?: return@mapNotNull null
                    hit.latLon?.let { (lat, lon) -> PhotoPin(hit, lat, lon) }
                }.also { phonePins = count to it }
            val inArea = if (area == null) all else all.filter {
                it.lat >= area.south && it.lat <= area.north && it.lon >= area.west && it.lon <= area.east
            }
            inArea.take(com.opensolr.photos.search.SearchRepository.MAP_ROWS)
        }

    /** The pins of the area the map is showing; null asks for the newest ones, to place the camera. */
    // the area and zoom of the last pins asked for, so a delete on the map can ask for the same view again
    private var lastPinArea: com.opensolr.photos.search.SearchRepository.MapArea? = null
    private var lastPinZoom = 4.0

    fun loadPins(area: com.opensolr.photos.search.SearchRepository.MapArea? = null, zoom: Double = 4.0) {
        lastPinArea = area; lastPinZoom = zoom
        val current = _state.value
        pinsJob?.cancel()
        _state.update { it.copy(pinsLoading = true, pinsError = null) }
        pinsJob = viewModelScope.launch {
            try {
                val found = try {
                    searches.pins(current.query, current.filters, area, zoom)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: SignInRequiredException) {
                    throw e
                } catch (e: Exception) {
                    // The index is gone, unreachable or slow: the phone draws its own photos instead.
                    android.util.Log.w("Map", "pins from the index failed", e)
                    pinsFromPhone(area).let { com.opensolr.photos.search.SearchRepository.MapPins(it, it.size) }
                }
                _state.update { it.copy(pins = found.pins, pinsTotal = found.total, pinsLoading = false, pinsError = null) }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: SignInRequiredException) {
                signedOut(AppText.s(R.string.vm_signed_out))
            } catch (e: Exception) {
                _state.update { it.copy(pinsLoading = false, pinsError = friendlyMessage(e, AppText.s(R.string.vm_map_failed))) }
            }
        }
    }

    fun searchNear(lat: Double, lon: Double, radiusKm: Double) {
        _state.update { it.copy(screen = Screen.Search, filters = it.filters.copy(near = NearFilter(lat, lon, radiusKm))) }
        search(reset = true)
    }

    fun setFilters(filters: SearchFilters) {
        _state.update { it.copy(filters = filters) }
        search(reset = true)
    }

    fun forceResync() = afterStoppingEverything { true }

    /**
     * Every button that touches the index works the same way: everything running is stopped and waited for,
     * the button's own work is done, then the machinery starts again. Nothing is ever refused as "busy".
     */
    private fun afterStoppingEverything(work: suspend () -> Boolean) {
        viewModelScope.launch {
            _state.update { it.copy(notice = AppText.s(R.string.vm_stopping)) }
            withContext(Dispatchers.IO) { SyncScheduler.stopAndWait(context, pause = false) }
            val go = try { work() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {
                _state.update { it.copy(notice = AppText.s(R.string.vm_empty_failed, friendlyMessage(e, AppText.s(R.string.vm_try_again)))) }
                false
            }
            SyncScheduler.resume(context)
            if (go) {
                syncAsked = true
                SyncScheduler.restartNow(context)
            }
        }
    }

    private var syncAsked = false

    fun syncNow() = afterStoppingEverything { true }

    fun rereadAll() = afterStoppingEverything {
        prefs.rereadAllSince = System.currentTimeMillis() - 10 * 60 * 1000L
        true
    }

    fun resetIndex() = afterStoppingEverything {
        val connection = prefs.connection ?: return@afterStoppingEverything false
        // Reset is about the index only: emptied, then filled again from the local clone by the sync that
        // starts now. The clone, the source of truth, is not touched and no photo is sent again.
        withContext(Dispatchers.IO) {
            // this phone's copy must hold all the index does before the index goes: what other phones sent is read first
            val solr = com.opensolr.photos.net.SolrClient(connection)
            com.opensolr.photos.storage.Deletions.push(context)
            com.opensolr.photos.search.IndexChanges.pull(context)
            if (photoCache.docCount() + photoCache.parkedCount() < solr.count()) throw java.io.IOException("the copy on this phone is not whole")
            photoCache.unparkAll()
            solr.deleteAll()
        }
        prefs.restoreFromClone = true
        prefs.restoreAfter = ""
        searches.clearCache()
        _state.update { it.copy(notice = null, hits = emptyList(), numFound = 0, duplicateGroups = emptyList(), duplicatesMode = false, similarToId = null, similarToHit = null) }
        true
    }

    fun rebuildOcr() = afterStoppingEverything {
        run {

            // Whether a photo carries text is what was read in it, not a word in its description:
            // this reads again exactly the photos that have printed text in the index.
            val ids = withContext(Dispatchers.IO) { photoCache.docsWithText() }
            if (ids.isEmpty()) {
                _state.update { it.copy(notice = AppText.s(R.string.vm_no_documents)) }
                return@afterStoppingEverything true
            }
            withContext(Dispatchers.IO) { photoCache.queueActions(ids, com.opensolr.photos.data.PhotoCache.ACTION_INDEX) }
            searches.clearCache()
            _state.update {
                it.copy(notice = AppText.p(R.plurals.vm_documents_n, ids.size, Actions.formatCount(ids.size.toLong())))
            }
            true
        }
    }

    /**
     * Stop: everything running or queued stops, and nothing starts on its own until the owner presses a button.
     * What was asked to be read again is dropped with it, so the next sync brings only what is new.
     */
    fun stopSync() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                SyncScheduler.haltAll(context, pause = true)
                // before the wait, so the app ended meanwhile does not keep them, and after it, for what the run still queued
                dropRereads()
                SyncScheduler.stopAndWait(context, pause = true)
                dropRereads()
            }
            _state.update { it.copy(notice = AppText.s(R.string.vm_sync_stopped)) }
        }
    }

    private fun dropRereads() {
        prefs.rereadAllSince = 0L
        com.opensolr.photos.sync.Resyncing.forget(prefs)
        photoCache.dropRereads()
    }

    private fun loadMoreDuplicates() {
        val current = _state.value
        if (current.searching || current.endReached || current.similarToId != null) return
        val level = current.duplicateLevel
        val from = current.duplicateGroupsLoaded
        _state.update { it.copy(searching = true) }
        searchJob = viewModelScope.launch {
            try {
                val page = searches.duplicates(level, groupsFrom = from, query = current.query, filters = current.filters)
                _state.update {
                    if (!it.duplicatesMode || it.duplicateLevel != level || it.duplicateGroupsLoaded != from) it
                    else it.copy(
                        searching = false,
                        hits = it.hits + page.hits,
                        duplicateGroups = it.duplicateGroups + page.sizes,

                        duplicateGroupsLoaded = from + page.groupsUsed,
                        numFound = if (page.totalPhotos > 0) page.totalPhotos.toLong() else (it.hits.size + page.hits.size).toLong(),
                        endReached = page.endReached,
                    )
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(searching = false, searchError = friendlyMessage(e, AppText.s(R.string.vm_dup_failed))) }
            }
        }
    }

    /**
     * A finger held on [ids] starts a sweep: they are ticked, or unticked when they were ticked already. True when the sweep
     * unticks. What it goes over next stays with the grid ([endDragSelect]), so a moving finger never redraws the whole screen.
     */
    fun beginDragSelect(ids: List<String>): Boolean {
        val current = _state.value
        val base = if (current.selecting) current.selectedIds else emptySet()
        val unselecting = base.containsAll(ids)
        _state.update { it.copy(selecting = true, selectedIds = if (unselecting) base - ids.toSet() else base + ids) }
        return unselecting
    }

    /** The finger is up: [picked] is the selection it left, null when it went over nothing else. */
    fun endDragSelect(picked: Set<String>?) {
        _state.update {
            val next = picked ?: it.selectedIds
            if (next.isEmpty()) it.copy(selecting = false, selectedIds = emptySet(), selectedOffscreen = emptyMap(), selectedGroups = emptyMap())
            else it.copy(selecting = true, selectedIds = next)
        }
    }

    fun setSelecting(on: Boolean) {
        _state.update { it.copy(selecting = on, selectedIds = if (on) it.selectedIds else emptySet(), selectedOffscreen = if (on) it.selectedOffscreen else emptyMap(), selectedGroups = if (on) it.selectedGroups else emptyMap()) }
    }

    fun toggleSelected(id: String) {
        _state.update {
            val next = if (id in it.selectedIds) it.selectedIds - id else it.selectedIds + id
            if (next.isEmpty()) it.copy(selecting = false, selectedIds = emptySet(), selectedOffscreen = emptyMap(), selectedGroups = emptyMap())
            else it.copy(selecting = true, selectedIds = next)
        }
    }

    /** One item (a photo, a clip, a PDF with all its pages) checked or unchecked as a whole, never half of it. */
    fun setSelected(ids: List<String>, on: Boolean) {
        _state.update {
            val next = if (on) it.selectedIds + ids else it.selectedIds - ids.toSet()
            if (next.isEmpty()) it.copy(selecting = false, selectedIds = emptySet(), selectedOffscreen = emptyMap(), selectedGroups = emptyMap())
            else it.copy(selecting = true, selectedIds = next)
        }
    }

    fun toggleSelectedGroup(key: String, allIds: List<String>, range: Pair<Long, Long>? = null) {
        val ids = allIds
        val current = _state.value
        val already = current.selectedGroups[key]
        if (already != null) {

            _state.update {
                val next = it.selectedIds - already
                if (next.isEmpty()) it.copy(selecting = false, selectedIds = emptySet(), selectedOffscreen = emptyMap(), selectedGroups = emptyMap())
                else it.copy(selectedIds = next, selectedOffscreen = it.selectedOffscreen - already, selectedGroups = it.selectedGroups - key)
            }
            return
        }
        if (range == null) {

            if (ids.isEmpty()) return
            val all = current.selectedIds.containsAll(ids)
            _state.update {
                val next = if (all) it.selectedIds - ids.toSet() else it.selectedIds + ids
                if (next.isEmpty()) it.copy(selecting = false, selectedIds = emptySet(), selectedOffscreen = emptyMap(), selectedGroups = emptyMap())
                else it.copy(selecting = true, selectedIds = next)
            }
            return
        }

        _state.update { it.copy(selecting = true, selectedIds = it.selectedIds + ids, selectingGroup = true) }
        viewModelScope.launch {
            try {
                val s = _state.value
                val whole = if (browsingLocally()) {
                    withContext(Dispatchers.IO) {
                        photoCache.docsBetween(range.first, range.second, com.opensolr.photos.search.SearchRepository.GROUP_TICK_MAX).map { searches.hitOf(org.json.JSONObject(it)) }
                    }
                } else {
                    searches.photosBetween(s.searchedQuery, s.filters, range.first, range.second, s.freshBias, s.wordsOnly)
                }
                val onScreen = _state.value.hits.map { it.id }.toSet()
                _state.update { st ->
                    st.copy(
                        selecting = true,
                        selectedIds = st.selectedIds + whole.map { it.id },
                        selectedOffscreen = st.selectedOffscreen + whole.filter { it.id !in onScreen }.associateBy { it.id },
                        selectedGroups = st.selectedGroups + (key to (whole.map { it.id } + ids).toSet()),
                        selectingGroup = false,
                    )
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {

                _state.update { it.copy(selectingGroup = false) }
            }
        }
    }

    fun showDuplicates() {
        if (_state.value.duplicatesMode) { clearDuplicates(); return }

        _state.update {
            it.copy(
                duplicatesMode = true, skippedMode = false, similarToId = null, similarToHit = null,
                duplicateLevel = it.duplicateLevel.coerceAtLeast(com.opensolr.photos.search.SearchRepository.FIRST_LIBRARY_LEVEL),
            )
        }
        loadDuplicates(debounceMs = 0)
    }

    fun showSimilar(hit: PhotoHit) {
        // the comparison is about the photo alone: whatever was typed or filtered before is dropped
        _state.update {
            it.copy(
                screen = Screen.Search, duplicatesMode = true, duplicateLevel = 0, similarToId = hit.id, similarToHit = hit,
                query = "", searchedQuery = "", filters = com.opensolr.photos.search.SearchFilters(), suggestions = emptyList(),
            )
        }
        loadDuplicates(debounceMs = 0)
    }

    fun setDuplicateLevel(level: Int) {
        val first = if (_state.value.similarToId != null) 0 else com.opensolr.photos.search.SearchRepository.FIRST_LIBRARY_LEVEL
        val clamped = level.coerceIn(first, com.opensolr.photos.search.SearchRepository.DUPLICATE_STOPS.size - 1)
        if (clamped == _state.value.duplicateLevel && _state.value.duplicateGroups.isNotEmpty()) return
        _state.update { it.copy(duplicateLevel = clamped) }
        if (_state.value.duplicatesMode) loadDuplicates(debounceMs = 300)
    }

    private fun loadDuplicates(debounceMs: Long, keepPages: Boolean = false) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            if (debounceMs > 0) kotlinx.coroutines.delay(debounceMs)
            val level = _state.value.duplicateLevel
            val anchor = _state.value.similarToId

            val hadGroups = _state.value.duplicateGroupsLoaded
            _state.update { it.copy(searching = true, searchError = null, suggestions = emptyList()) }
            try {

                val hits: List<PhotoHit>
                val groups: List<Int>
                val loaded: Int
                val done: Boolean
                val total: Int
                var similarGroups = emptyList<ResultGroup>()
                var photosTotal = 0
                if (anchor != null) {
                    val (h, g) = searches.similarTo(anchor, level, _state.value.filters)
                    hits = h; groups = g; loaded = g.size; done = true; total = g.size; photosTotal = h.size

                    val how = _state.value.groupBy
                    if (how != GroupBy.RELEVANCE) similarGroups = withContext(Dispatchers.Default) {
                        buildResultGroups(h.map { hit ->
                            SearchRepository.GroupedHit(
                                id = hit.id,
                                takenMs = hit.takenMs,
                                country = hit.country?.trim()?.ifBlank { null },
                                region = hit.region?.trim()?.ifBlank { null },
                                city = (hit.city ?: hit.province)?.trim()?.ifBlank { null },
                                persons = hit.persons.split(',').map { it.trim() }.filter { it.isNotEmpty() },
                                tags = hit.customTags,
                                folder = com.opensolr.photos.search.SearchFilters.folderPath(hit.folder),
                                camera = com.opensolr.photos.search.SearchFilters.cameraName(hit.cameraMake, hit.cameraModel),
                            )
                        }, how)
                    }
                } else {
                    // the groups answer about what is on screen: the typed words and the active filters
                    val asked = _state.value
                    val first = searches.duplicates(level, groupsFrom = 0, query = asked.query, filters = asked.filters)
                    val allHits = ArrayList(first.hits)
                    val allSizes = ArrayList(first.sizes)

                    var used = first.groupsUsed
                    var end = first.endReached

                    var pages = 1
                    while (keepPages && !end && used < hadGroups && pages < REPAGE_MAX) {
                        pages++
                        val next = searches.duplicates(level, groupsFrom = used, query = asked.query, filters = asked.filters)
                        if (next.groupsUsed == 0) break
                        allHits += next.hits
                        allSizes += next.sizes
                        used += next.groupsUsed
                        end = next.endReached
                    }
                    hits = allHits; groups = allSizes
                    loaded = used
                    done = end; total = first.totalGroups; photosTotal = first.totalPhotos
                }
                _state.update {
                    if (!it.duplicatesMode || it.duplicateLevel != level || it.similarToId != anchor) it
                    else it.copy(
                        searching = false,
                        hits = hits,
                        duplicateGroups = groups,
                        resultGroups = similarGroups,
                        duplicateGroupsLoaded = loaded,
                        duplicateGroupsTotal = total,
                        // how many photos the groups hold altogether, so scrolling does not change the count
                        numFound = photosTotal.coerceAtLeast(hits.size).toLong(),
                        endReached = done,
                        searchNotice = when {
                            hits.isNotEmpty() -> null
                            anchor != null -> AppText.s(R.string.vm_nothing_similar)
                            else -> AppText.s(R.string.vm_no_dups)
                        },
                        resultsGeneration = it.resultsGeneration + 1,
                    )
                }

                // Groups arrive open, and stay however the owner left them: targetScroll() reads that
                // back per photo, stop and filter set.
                targetScroll()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: SignInRequiredException) {
                signedOut(AppText.s(R.string.vm_signed_out))
            } catch (e: Exception) {
                _state.update { it.copy(searching = false, searchError = friendlyMessage(e, AppText.s(R.string.vm_dup_failed))) }
            }
        }
    }

    fun selectOneOfEachDuplicate() {
        val s = _state.value
        if (!s.duplicatesMode || s.duplicateGroups.isEmpty()) return
        val picked = LinkedHashSet<String>()
        var at = 0
        for (size in s.duplicateGroups) {
            if (size >= 2 && at + size <= s.hits.size) picked += s.hits[at + size - 1].id
            at += size
        }
        _state.update { it.copy(selecting = true, selectedIds = picked) }
    }

    fun refresh() {

        when {
            _state.value.skippedMode -> loadSkipped()

            _state.value.duplicatesMode -> loadDuplicates(debounceMs = 0, keepPages = true)
            else -> search(reset = true, keepPosition = true, keepLoaded = true)
        }
    }

    /** Pulled down: what the other devices added or deleted comes first, so the list read after it already has it. */
    fun pullRefresh() {
        if (_state.value.pulling) return
        _state.update { it.copy(pulling = true) }
        viewModelScope.launch {
            val held = com.opensolr.photos.data.NetHold.held.value
            withContext(Dispatchers.IO) {
                if (!held) {
                    runCatching { com.opensolr.photos.storage.Deletions.pull(context) }
                    runCatching { com.opensolr.photos.search.IndexChanges.pull(context) }
                }
                searches.clearCache()
            }
            _state.update { it.copy(cachedCount = 0) }
            if (!_state.value.duplicatesMode && !_state.value.skippedMode) search(reset = true, keepLoaded = true) else refresh()
            _state.update { it.copy(pulling = false) }
            if (!held) syncNow()
        }
    }

    fun forceRefresh(toTop: Boolean = false) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { searches.clearCache() }
            _state.update { it.copy(cachedCount = 0) }

            if (toTop && !_state.value.duplicatesMode && !_state.value.skippedMode) search(reset = true, keepLoaded = true)
            else refresh()
        }
    }

    private fun clearDuplicates() {
        if (!_state.value.duplicatesMode) return
        _state.update { it.copy(duplicatesMode = false, duplicateGroups = emptyList(), similarToId = null, similarToHit = null, searchNotice = null) }
        search(reset = true)
    }

    fun setFreshBias(on: Boolean) {
        if (_state.value.freshBias == on) return
        _state.update { it.copy(freshBias = on) }
        search(reset = true)
    }

    fun setWordsOnly(on: Boolean) {
        if (_state.value.wordsOnly == on) return
        _state.update { it.copy(wordsOnly = on) }
        search(reset = true)
    }

    private fun loadQueryFacets(query: String, filters: SearchFilters) {
        facetsJob?.cancel()
        if (query.isBlank()) {
            _state.update { it.copy(queryFacets = emptyMap()) }
            return
        }
        facetsJob = viewModelScope.launch {
            val facets = searches.queryFacets(query, filters)
            _state.update { if (it.query == query) it.copy(queryFacets = facets) else it }
        }
    }

    fun removeDeleted(asked: Set<String>) {
        if (asked.isEmpty()) return
        // a PDF goes whole: every page of a deleted file leaves the index and the other devices, not just the one shown
        val byId = _state.value.hits.associateBy { it.id }
        val ids = asked.flatMap { id ->
            val hit = byId[id]
            val parent = hit?.parentId
            if (hit != null && hit.isPdfPage && parent != null) {
                listOf(id) + (1..hit.pages.coerceAtLeast(1)).map { com.opensolr.photos.media.MediaScanner.pageId(parent, it) }
            } else listOf(id)
        }.toSet()
        // not synced yet: nothing of it is in the index or the backup, so nothing is asked of either
        val waiting = (_state.value.hits.asSequence() + _state.value.selectedOffscreen.values.asSequence()).filter { it.pending && it.id in ids }.mapTo(HashSet()) { it.id }
        // a PDF is one item, whatever its pages
        val gone = _state.value.hits.asSequence().filter { it.id in ids }.mapTo(HashSet()) { it.parentId ?: it.id }.size
        _state.update {
            it.copy(
                hits = it.hits.filterNot { hit -> hit.id in ids },
                selectedIds = it.selectedIds - ids,
                selecting = false,
                numFound = (it.numFound - gone).coerceAtLeast(0),
            )
        }
        viewModelScope.launch {
            try {
                // one the sync reached in the meantime is in the index after all
                val local = if (waiting.isEmpty()) emptySet() else withContext(Dispatchers.IO) { (waiting - photoCache.docIdsAmong(waiting)).also { photoCache.removeIncoming(it) } }
                val synced = ids - local
                if (synced.isNotEmpty()) {
                    val connection = prefs.connection ?: return@launch
                    com.opensolr.photos.net.SolrClient(connection).delete(synced, now = true)
                    // deleted everywhere: every other device of the index removes it too, and the backend's copy goes
                    withContext(Dispatchers.IO) { com.opensolr.photos.storage.Deletions.deletedHere(context, synced); photoCache.clearActions(synced) }
                }
            } catch (e: Exception) {

            }

            searches.clearCache()

            if (_state.value.screen == Screen.Search) refresh()
            // on the map, the pins of the current view are asked again, so a deleted photo leaves the map too
            if (_state.value.screen == Screen.Map) loadPins(lastPinArea, lastPinZoom)
        }
    }

    /** A photo saved by the editor: written over, it is read again first; a new copy comes in with the sync started now. */
    fun photoEdited(overwrittenId: String?) {
        if (overwrittenId != null && _state.value.hits.none { it.id == overwrittenId && it.pending }) com.opensolr.photos.sync.Resyncing.ask(prefs, listOf(overwrittenId))
        afterStoppingEverything { true }
    }

    /** A photo read again shows its new words at once, wherever it stands in the list. */
    private fun showResynced() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { com.opensolr.photos.sync.Resyncing.show(prefs) }
            var before = emptySet<String>()
            com.opensolr.photos.sync.Resyncing.ids.collect { now ->
                val landed = before - now
                before = now
                if (landed.isEmpty() || _state.value.hits.none { it.id in landed }) return@collect
                val fresh = withContext(Dispatchers.IO) {
                    photoCache.docsByIds(_state.value.hits.map { it.id }.filter { it in landed }).map { searches.hitOf(org.json.JSONObject(it)) }.associateBy { it.id }
                }
                _state.update { s -> s.copy(hits = s.hits.map { h -> fresh[h.id]?.copy(score = h.score) ?: h }) }
            }
        }
    }

    fun resyncSelected() {
        val chosen = photosSynced()
        // read again from the file itself: only the phone that has it can
        val local = com.opensolr.photos.storage.LocalFiles
        val ids = chosen.filter { !local.ready.value || it.isPdfPage || local.has(it.id) }.mapTo(HashSet()) { it.id }
        if (ids.isEmpty()) {
            if (chosen.isNotEmpty()) flash(AppText.s(R.string.vm_resync_not_here))
            return
        }
        com.opensolr.photos.sync.Resyncing.ask(prefs, ids)
        _state.update { it.copy(selecting = false, selectedIds = emptySet()) }

        // A sync already running is no reason to refuse: the photos asked for here are read with
        // the next batch of that sync (SyncEngine.readNow), ahead of everything still queued.
        flash(AppText.s(R.string.vm_resync_now, Actions.formatCount(ids.size.toLong())))
        afterStoppingEverything { true }
    }

    fun dismissBusyDialog() {
        _state.update { it.copy(showBusyDialog = false) }
    }

    /** True the first time only: the video permission is asked once on its own, then only from the Videos switch. */
    fun askVideoPermissionOnce(): Boolean {
        val sp = context.getSharedPreferences("opensolr_photos", Context.MODE_PRIVATE)
        if (sp.getBoolean("video_permission_asked", false)) return false
        sp.edit().putBoolean("video_permission_asked", true).apply()
        return true
    }

    /** PDFs are to be read and Android hides them: asked once by itself, then it stays written on the Sync screen. */
    fun askPdfAccessOnce() {
        val s = _state.value
        val sp = context.getSharedPreferences("opensolr_photos", Context.MODE_PRIVATE)
        if (!s.includePdfs || s.pdfAccess || sp.getBoolean("pdf_access_asked", false)) return
        sp.edit().putBoolean("pdf_access_asked", true).apply()
        _state.update { it.copy(askPdfAccess = true) }
    }

    fun answerPdfAccess(allow: Boolean) {
        _state.update { it.copy(askPdfAccess = false) }
        if (allow) Actions.openAllFilesAccess(context)
    }

    /** Back on screen: the access may have been given in the system settings, and the PDFs seen now are read at once. */
    fun pdfAccessSeen() {
        val now = Actions.hasAllFilesAccess()
        val sp = context.getSharedPreferences("opensolr_photos", Context.MODE_PRIVATE)
        // Android may have ended the app as the access changed: what it was is kept, not remembered
        val before = sp.getBoolean("pdf_access", now)
        if (before != now || !sp.contains("pdf_access")) sp.edit().putBoolean("pdf_access", now).apply()
        _state.update { it.copy(pdfAccess = now, askPdfAccess = it.askPdfAccess && !now) }
        if (now && !before && prefs.includePdfs && prefs.session != null && prefs.folders.isNotEmpty()) forceResync()
    }

    /** Videos (their first frame) join the index, or leave it at the next sync. */
    fun setIncludeVideos(on: Boolean) {
        prefs.includeVideos = on
        _state.update { it.copy(includeVideos = on) }
        afterStoppingEverything { true }
    }

    /** PDFs, page by page, join the index, or leave it at the next sync. */
    fun setIncludePdfs(on: Boolean) {
        prefs.includePdfs = on
        _state.update { it.copy(includePdfs = on, askPdfAccess = on && !it.pdfAccess) }
        afterStoppingEverything { true }
    }

    fun setPdfMaxPages(pages: Int) {
        prefs.pdfMaxPages = pages
        _state.update { it.copy(pdfMaxPages = prefs.pdfMaxPages) }
    }

    fun setSchedule(schedule: SyncSchedule) {
        prefs.schedule = schedule
        SyncScheduler.applySchedule(context, schedule)
        _state.update { it.copy(schedule = schedule) }
    }

    suspend fun searchPlaces(query: String): List<com.opensolr.photos.net.PlaceHit> {
        val session = prefs.session ?: return emptyList()

        val q = query.replace(Regex("[,;]+"), " ").replace(Regex("\\s+"), " ").trim()
        if (q.length < 2) return emptyList()

        val cache = com.opensolr.photos.data.SearchCache.of(context)
        val key = com.opensolr.photos.data.SearchCache.key(
            session.email, "/place_search", listOf("q" to q.lowercase(java.util.Locale.ROOT)),
        )
        cache.get(key, prefs.cacheSeconds)?.let { stored ->
            runCatching { com.opensolr.photos.net.PlaceHit.listFromJson(stored) }.getOrNull()?.let { return it }
        }
        return try {

            api.searchPlaces(session, q).also {
                if (it.isNotEmpty()) cache.put(key, com.opensolr.photos.net.PlaceHit.listToJson(it))
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun refreshAccount() {
        val session = prefs.session ?: return
        val connection = prefs.connection ?: return
        _state.update { it.copy(accountRefreshing = true, accountError = null) }
        viewModelScope.launch {
            try {
                val limits = api.accountSummary(session, connection.indexName, prefs.account)
                prefs.account = limits
                val warnings = PlanWatch.notifyNew(context, prefs, limits)
                _state.update { it.copy(account = limits, accountRefreshing = false, planWarnings = warnings) }
            } catch (e: SignInRequiredException) {
                signedOut(AppText.s(R.string.vm_signed_out))
            } catch (e: Exception) {
                _state.update { it.copy(accountRefreshing = false, accountError = friendlyMessage(e, AppText.s(R.string.vm_limits_failed))) }
            }
        }
    }

    fun signOut() {
        SyncScheduler.cancelAll(context)
        com.opensolr.photos.storage.StorageScheduler.cancelAll(context)
        viewModelScope.launch(Dispatchers.IO) { PhotoCache.of(context).clear() }
        signedOut(null)
    }

    fun open(screen: Screen) {
        _state.update { now -> now.copy(screen = screen).let { s -> lastSync?.let { s.copy(sync = it) } ?: s } }
        if (screen == Screen.Account) refreshAccount()
        if (screen == Screen.Sync) refreshFolderCounts()
    }

    /** Me › Backup Configuration, opened and brought into view: where "Use mobile data" is. */
    fun openBackupSettings() {
        if (prefs.session == null || prefs.connection == null) return
        val zones = _state.value.meZonesOpen + "set_backup"
        prefs.meZonesOpen = zones
        _state.update { it.copy(meZonesOpen = zones, meFocus = "set_backup") }
        open(Screen.Account)
    }

    fun meFocusDone() = _state.update { it.copy(meFocus = null) }

    fun openIfSignedIn(screen: Screen) {
        if (prefs.session != null && prefs.connection != null) open(screen)
    }

    fun back() {
        val current = _state.value
        when (current.screen) {

            Screen.Map, Screen.Albums, Screen.Stats -> {
                if (current.selectedAlbums.isNotEmpty() || current.selectedSections.isNotEmpty()) {
                    clearAlbumSelection()
                    return
                }
                _state.update { it.copy(screen = Screen.Search) }
                targetScroll()
                if (quietRefreshOwed) refreshLocalQuietly()
            }

            Screen.Sync, Screen.Account -> {
                _state.update { it.copy(screen = Screen.Search) }

                refresh()
            }
            Screen.Storage -> {
                _state.update { it.copy(screen = Screen.Account) }
                refreshAccount()
            }
            Screen.Search -> if (current.returnToStats) openStats()
            Screen.Folders -> if (current.foldersReturnTo == Screen.Sync) _state.update { it.copy(screen = Screen.Sync) }
            else -> Unit
        }
    }

    private fun onSyncFinished() {
        val report = prefs.lastReport

        if (mediaChangedDuringSync) {
            mediaChangedDuringSync = false
            viewModelScope.launch {
                val behind = withContext(Dispatchers.IO) { try { phoneAheadOfIndex() } catch (e: Exception) { true } }
                if (behind) SyncScheduler.runNow(context)
            }
        }

        if (report == null || report.added > 0 || report.deleted > 0) {
            searches.clearCache()
        }
        _state.update { it.copy(lastReport = report, account = prefs.account, planWarnings = prefs.account?.let { a -> PlanWatch.evaluate(a) } ?: emptyList(), indexName = prefs.connection?.indexName, missingHeld = prefs.missingHeld) }
        refreshFolderCounts()
        if (report?.status == "sign_in_required") {
            signedOut(prefs.pendingNotice ?: AppText.s(R.string.vm_signed_out))
            prefs.pendingNotice = null
            return
        }
        if (syncAsked && report != null) {
            syncAsked = false
            if (report.status == "ok") flash(report.outcome())
        }
        if (report?.status == "rebuild_required") _state.update { it.copy(rebuildRequired = true) }
        if (report?.status == "update_app") _state.update { it.copy(notice = report.message) }
        refreshSkippedCount()
        refreshPlacesToWrite()

        val wrote = report == null || report.added > 0 || report.deleted > 0

        if (wrote) prefs.facetsJson = null
        // a sync that wrote anything means what is on screen is now behind: read it again
        if (wrote && _state.value.screen == Screen.Search) refresh()
        else if (report != null && report.added > 0 && _state.value.screen == Screen.Search) refresh()
        refreshFacetsIfNeeded()
    }

    private fun signedOut(message: String? = null) {
        prefs.signOut()
        com.opensolr.photos.data.AccountSettings.forget(context)
        _state.update {
            UiState(screen = Screen.SignIn, notice = message, schedule = prefs.schedule, selectedFolders = prefs.folders, sync = it.sync)
        }
    }

    companion object {
        /** How often a running sync or backup may read the list again. */
        /** Coming back to the app looks for people again at most this often; a sync does it after every run. */
        private const val LEARN_EVERY_MS = 15 * 60_000L
        private const val RUN_REFRESH_MS = 6_000L
        /** Most files one of Android's "allow changes" requests covers. */
        private const val FILE_WRITE_BATCH = 2000

        private const val UPDATE_CHECK_INTERVAL_MS = 24 * 60 * 60 * 1000L
        private val CODE_PATTERN = Regex("^[A-Za-z0-9_-]{43}$")

        private const val REPAGE_MAX = 10

        private const val FLASH_MS = 4000L

        private const val FOLDER_LEVELS = 3

        private const val SPINNER_MS = 350L

        /** The most photos the phone parses out of its own store for the map. */
        private const val PHONE_PINS_MAX = 20_000

        private const val MEDIA_SETTLE_MS = 400L

        private const val INCOMING_WINDOW_S = 3 * 24 * 60 * 60L

        private const val QUIET_REFRESH_GAP_MS = 700L

        private const val PROGRESS_MS = 100L

        private const val WORD_COUNTS_MS = 3000L

        private const val SUGGEST_FEW = 5
        private const val SUGGEST_MANY = 8

        private const val SUGGEST_WORDS = 5

        private const val RELOAD_MAX = 1000

        private const val RELOAD_MARGIN = 100

    }
}
