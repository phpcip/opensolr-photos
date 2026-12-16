package com.opensolr.photos.search

import com.opensolr.photos.data.distinctWords

import android.content.Context
import com.opensolr.photos.data.AppPrefs
import com.opensolr.photos.data.PhotoCache
import com.opensolr.photos.net.OpensolrApi
import com.opensolr.photos.net.WordsItem
import org.json.JSONObject

class EditRepository(private val context: Context) {

    // how often the bulk edit tells the screen where it is
    private val PROGRESS_EVERY = 25

    private val prefs = AppPrefs(context)
    private val api = OpensolrApi()
    private val cache = PhotoCache.of(context)

    fun saveLocal(id: String, tags: List<String>, meaning: String?, persons: List<String>?, resetWording: Boolean = false) {
        val clean = tags.distinctWords()
        val names = persons?.distinctWords()
        val wording = meaning?.trim()?.take(com.opensolr.photos.media.PhotoReader.MEANING_MAX_CHARS)?.takeIf { it.isNotEmpty() }
        cache.inTransaction {
            val doc = cache.doc(id)
            val edits = cache.getEdits(id)
            var what = cache.changesOf(id)
            if (doc == null || clean != doc.tags) what = what or PhotoCache.TAGS
            if (names != null && names != (doc?.persons ?: edits?.persons)) what = what or PhotoCache.PERSONS
            if (wording != null && wording != doc?.meaning) what = what or PhotoCache.MEANING
            // no new wording: the owner's earlier one stays. A reset stores "" - the mark that the photo
            // takes no wording from the file either, until the owner writes one again
            val kept = wording ?: if (resetWording) "" else edits?.meaning
            if (names != null) facesFollow(id, doc?.persons ?: edits?.persons ?: emptyList(), names)
            cache.putEdits(id, PhotoCache.Edits(clean, kept, names))
            doc?.let {
                val finalNames = names ?: doc.persons
                val finalMeaning = wording ?: doc.meaning
                cache.putDoc(
                    doc.copy(
                        tags = clean,
                        persons = finalNames,
                        meaning = finalMeaning,
                        json = withWords(doc.json, clean, finalNames, finalMeaning),
                    )
                )
            }
            // after a reset the photo is read again: its old wording must not be written back over what the read produced
            if (resetWording) {
                what = what and PhotoCache.MEANING.inv()
                cache.clearActions(listOf(id))
            }
            if (what != 0) cache.queueAction(id, PhotoCache.ACTION_WORDS, what)
        }
    }

    /** Whoever the owner took off the photo leaves its faces too, for good; whoever they put on may be found on them again. */
    private fun facesFollow(id: String, had: List<String>, now: List<String>) {
        had.filter { h -> now.none { it.equals(h, ignoreCase = true) } }.forEach { cache.unnameFaces(it, listOf(id)) }
        now.filter { n -> had.none { it.equals(n, ignoreCase = true) } }.forEach { cache.mayBeAgain(id, it) }
    }

    private fun withWords(json: String?, tags: List<String>, persons: List<String>, meaning: String?): String? {
        if (json == null) return null
        return try {
            JSONObject(json).apply {
                put("custom_tags", org.json.JSONArray(tags))
                put("persons_ss", org.json.JSONArray(persons))
                put("persons_t", persons.joinToString(", "))
                if (meaning != null) put("meaning", meaning)
            }.toString()
        } catch (e: Exception) {
            json
        }
    }

    fun queueForAll(ids: Collection<String>, tags: List<String>?, tagsReplace: Boolean, persons: List<String>?, personsReplace: Boolean, auto: Boolean = false, onProgress: (Int) -> Unit = {}) {
        if (tags == null && persons == null) return
        val addTags = tags?.distinctWords()
        val addNames = persons?.distinctWords()
        cache.inTransaction {
            // people the owner puts on are theirs from now on, even if the matcher had put them there first
            if (!auto && addNames != null) cache.ownAutoWords(ids, if (personsReplace) null else addNames)
            var done = 0
            ids.forEach { id ->
                val doc = cache.doc(id)
                val edits = cache.getEdits(id)
                val hadTags = doc?.tags ?: edits?.tags ?: emptyList()
                val hadNames = doc?.persons ?: edits?.persons ?: emptyList()
                val finalTags = when {
                    addTags == null -> hadTags
                    tagsReplace -> addTags
                    else -> (hadTags + addTags).distinctWords()
                }
                val finalNames = when {
                    addNames == null -> hadNames
                    personsReplace -> addNames
                    else -> (hadNames + addNames).distinctWords()
                }
                if (!auto && addNames != null) facesFollow(id, hadNames, finalNames)
                cache.putEdits(id, PhotoCache.Edits(finalTags, edits?.meaning, finalNames))
                doc?.let {
                    cache.putDoc(it.copy(tags = finalTags, persons = finalNames, json = withWords(it.json, finalTags, finalNames, it.meaning)))
                }
                done++
                if (done % PROGRESS_EVERY == 0) onProgress(done)
            }
            onProgress(ids.size)

            cache.queueActions(ids, PhotoCache.ACTION_WORDS, (if (addTags != null) PhotoCache.TAGS else 0) or (if (addNames != null) PhotoCache.PERSONS else 0) or (if (auto) PhotoCache.FACES else 0))
        }
    }

    /** [person] taken off every photo and face that carries it, or off those [among]; the photos go to the index as usual. Which ones. */
    fun removePerson(person: String, among: Set<String>?, onProgress: (Int) -> Unit = {}): List<String> {
        val ids = cache.idsWithPerson(person).let { all -> if (among == null) all else all.filter { it in among } }
        if (ids.isEmpty()) return ids
        cache.inTransaction {
            ids.forEachIndexed { i, id ->
                val doc = cache.doc(id)
                val edits = cache.getEdits(id)
                val had = doc?.persons ?: edits?.persons ?: emptyList()
                val names = had.filter { !it.equals(person, ignoreCase = true) }
                val tags = doc?.tags ?: edits?.tags ?: emptyList()
                cache.putEdits(id, PhotoCache.Edits(tags, edits?.meaning, names))
                doc?.let { cache.putDoc(it.copy(persons = names, json = withWords(it.json, tags, names, it.meaning))) }
                if ((i + 1) % PROGRESS_EVERY == 0) onProgress(i + 1)
            }
            cache.unnameFaces(person, if (among == null) null else ids)
            cache.queueActions(ids, PhotoCache.ACTION_WORDS, PhotoCache.PERSONS or PhotoCache.FACES)
        }
        onProgress(ids.size)
        return ids
    }

    /** [ids]: the photos that carried the name; [already]: how many of them had the new one too. */
    class Renamed(val ids: List<String>, val already: Int)

    /**
     * [person] is [to] on the photos that carry it, on all of them or on those [among]: in their people and on their faces,
     * everyone else as they were. Only the words and the faces travel to the index; no photo is read or sent again.
     */
    fun renamePerson(person: String, to: String, among: Set<String>?, onProgress: (Int) -> Unit = {}): Renamed {
        val ids = cache.idsWithPerson(person).let { all -> if (among == null) all else all.filter { it in among } }
        if (ids.isEmpty()) return Renamed(ids, 0)
        var already = 0
        cache.inTransaction {
            cache.freshName(to)
            cache.renameFaces(person, to, if (among == null) null else ids)
            ids.forEachIndexed { i, id ->
                val doc = cache.doc(id)
                val edits = cache.getEdits(id)
                val had = doc?.persons ?: edits?.persons ?: emptyList()
                if (!to.equals(person, ignoreCase = true) && had.any { it.equals(to, ignoreCase = true) }) already++
                val names = had.map { if (it.equals(person, ignoreCase = true)) to else it }.distinctWords()
                val tags = doc?.tags ?: edits?.tags ?: emptyList()
                cache.putEdits(id, PhotoCache.Edits(tags, edits?.meaning, names))
                doc?.let { cache.putDoc(it.copy(persons = names, json = withWords(it.json, tags, names, it.meaning))) }
                if ((i + 1) % PROGRESS_EVERY == 0) onProgress(i + 1)
            }
            cache.queueActions(ids, PhotoCache.ACTION_WORDS, PhotoCache.PERSONS or PhotoCache.FACES)
        }
        onProgress(ids.size)
        return Renamed(ids, already)
    }

    fun pendingCount(): Int = cache.actionCount()


    suspend fun sendWords(onProgress: suspend (Int, Int) -> Unit = { _, _ -> }): Int {
        // what the owner changes while this is sending goes up too, without waiting for another sync; nothing is tried twice
        val tried = HashMap<String, Long>()
        var written = 0
        while (true) {
            cache.queueRefusals()
            // noted before anything is sent: what a failed sending leaves waits for the next sync, it does not start one
            lookedAt = System.currentTimeMillis()
            val waiting = cache.waitingWords().filter { (id, at) -> tried[id] != at }
            if (waiting.isEmpty()) return written
            tried += waiting
            written += sendWaiting(waiting.keys.toList(), tried, onProgress) ?: return written
        }
    }

    private suspend fun sendWaiting(waiting: List<String>, tried: HashMap<String, Long>, onProgress: suspend (Int, Int) -> Unit): Int? {
        val session = prefs.session ?: return null
        val connection = prefs.connection ?: return null
        var written = 0
        waiting.chunked(WORDS_BATCH).forEach { batch ->

            val since = System.currentTimeMillis()
            val places = cache.setPlaces(batch).filterValues { !it.synced }
            val refusals = HashMap<String, List<Long>>()
            val items = batch.map { id ->
                val doc = cache.doc(id)
                // only what the owner changed here travels: everything else is as another phone may have left it
                val what = cache.changesOf(id)
                val edits = if (what and (PhotoCache.TAGS or PhotoCache.PERSONS or PhotoCache.MEANING) == 0) null else cache.getEdits(id)
                if (what and PhotoCache.FACES != 0) refusals[id] = cache.unsentRefusals(id)
                WordsItem(
                    id = id,
                    tags = edits?.tags?.takeIf { what and PhotoCache.TAGS != 0 },
                    persons = edits?.persons?.takeIf { what and PhotoCache.PERSONS != 0 },
                    meaning = edits?.meaning?.takeIf { what and PhotoCache.MEANING != 0 && it.isNotEmpty() },
                    fileHash = doc?.fileHash,
                    location = places[id]?.let { it.lat to it.lon },
                    faces = if (what and PhotoCache.FACES != 0) cache.facesForIndex(id, doc?.sizeBytes ?: 0L) else null,
                )
            }
            val results = api.photosWords(session, connection.indexName, items)
            val placed = ArrayList<String>()
            // a document the index no longer holds is written back from the clone, never read from the file again;
            // only a photo the clone has nothing for goes up as a new one
            val rewrite = ArrayList<String>()
            batch.forEachIndexed { index, id ->
                val answer = results.getOrNull(index)
                if (answer == null || !answer.optBoolean("status")) {
                    val json = cache.doc(id)?.json
                    if (answer?.optString("msg") == "NOT_INDEXED" && json != null) rewrite += json
                    else if (answer == null || answer.optString("msg") == "NOT_INDEXED") cache.queueAction(id, PhotoCache.ACTION_INDEX)
                } else {
                    places[id]?.let { place ->
                        val got = com.opensolr.photos.search.parseLatLon(answer.optString("location"))
                        if (got != null && kotlin.math.abs(got.first - place.lat) < 1e-5 && kotlin.math.abs(got.second - place.lon) < 1e-5) placed += id
                    }
                    cache.inTransaction {
                        cache.settleAction(id, since)
                        refusals[id]?.let { cache.refusalsSent(it) }
                        val place = places[id]
                        if (place != null && id in placed) {
                            // moved again while this was on its way: that place is still to go up
                            val now = cache.setPlaces(listOf(id))[id]
                            if (now == null || (now.lat == place.lat && now.lon == place.lon)) cache.markPlacesSynced(listOf(id))
                        } else if (place != null) {
                            cache.queueAction(id, PhotoCache.ACTION_WORDS)
                            cache.waitingWords()[id]?.let { tried[id] = it }
                        }
                        if (place == null || id in placed) storeDoc(id, answer, read = true)
                    }
                    written++
                }
            }
            if (rewrite.isNotEmpty()) {
                val docs = rewrite.map { json -> runCatching { JSONObject(json).apply { PhotoCache.ANSWER_KEYS.forEach { remove(it) } }.toString() }.getOrDefault(json) }
                api.photosRestore(session, connection.indexName, docs)
                // the words stay queued: the place and the faces go on the rewritten document at the next pass
            }
            onProgress(written, waiting.size)
        }
        return written
    }

    fun cloneMissing(): Boolean = !prefs.cloneComplete || cache.docCount() == 0

    suspend fun readIndexIntoCache(onCount: suspend (Int, Int) -> Unit = { _, _ -> }) {
        val connection = prefs.connection ?: return
        prefs.cloneComplete = false
        val solr = com.opensolr.photos.net.SolrClient(connection)
        val all = solr.count().toInt()
        var read = 0
        IndexChanges.around(context, connection.indexName, solr) {
            solr.forEachDoc(CLONE_FIELDS, pageSize = CLONE_PAGE) { d ->
                if (read++ % 50 == 0) onCount(read - 1, all)
                val id = d.optString("id")
                if (id.isNotEmpty()) storeDoc(id, d, indexedAt = com.opensolr.photos.ui.Actions.solrDateMillis(d.optString("indexed_at")) ?: 0L, read = true)
            }
        }
        // photos kept in the index from folders no longer indexed stay parked, never read as deleted
        cache.parkOutside(com.opensolr.photos.media.EditedHere.keptRoots(context, prefs.folders))

        prefs.cloneComplete = true
    }

    /**
     * Documents another phone wrote into the shared index after this phone read it: read by id into the clone, so
     * browsing, Stats and the restore know them. In chunks, never the whole index again.
     */
    suspend fun readDocsIntoCache(ids: Collection<String>, onCount: suspend (Int, Int) -> Unit = { _, _ -> }) {
        val connection = prefs.connection ?: return
        val solr = com.opensolr.photos.net.SolrClient(connection)
        ids.chunked(200).forEachIndexed { n, batch ->
            onCount(n * 200, ids.size)
            solr.forEachDoc(CLONE_FIELDS, pageSize = CLONE_PAGE, filters = listOf("fq" to "{!terms f=id}" + batch.joinToString(","))) { d ->
                val id = d.optString("id")
                if (id.isNotEmpty()) storeDoc(id, d, indexedAt = com.opensolr.photos.ui.Actions.solrDateMillis(d.optString("indexed_at")) ?: 0L, read = true)
            }
        }
    }

    /** Names other devices replaced by another one, as met while reading, old to new. */
    private val renamed = LinkedHashMap<String, String>()

    /** A name replaced everywhere on another device: what was refused for the old one here is refused for the new one. */
    fun followRenames() {
        renamed.forEach { (from, to) -> if (cache.idsWithPerson(from).isEmpty()) cache.moveRefusals(from, to) }
        renamed.clear()
    }

    /**
     * [read]: as the index has it now, whoever wrote it, so this phone's own record of the owner's words and the faces follow
     * it; what the owner changed here and is still to go up stays as it is here.
     */
    fun storeDoc(id: String, answered: JSONObject, indexedAt: Long = System.currentTimeMillis(), ownPlace: Boolean = false, read: Boolean = false) =
        cache.inTransaction { keepDoc(id, answered, indexedAt, ownPlace, read) }

    private fun keepDoc(id: String, answered: JSONObject, indexedAt: Long, ownPlace: Boolean, read: Boolean) {
        // the document alone is kept: what the server said about the call travels no further
        val answer = JSONObject(answered.toString()).apply { PhotoCache.ANSWER_KEYS.forEach { remove(it) } }
        fun words(field: String): List<String> =
            answer.optJSONArray(field)?.let { a -> (0 until a.length()).map { a.optString(it) } }?.filter { it.isNotBlank() } ?: emptyList()
        val waiting = if (read) cache.changesOf(id) else 0
        val own = if (waiting and (PhotoCache.TAGS or PhotoCache.PERSONS or PhotoCache.MEANING) != 0) cache.getEdits(id) else null
        val named = words("persons_ss").ifEmpty {
            answer.optString("persons_t").split(',').map { it.trim() }.filter { it.isNotEmpty() }
        }
        val tags = own?.tags?.takeIf { waiting and PhotoCache.TAGS != 0 } ?: words("custom_tags")
        val persons = own?.persons?.takeIf { waiting and PhotoCache.PERSONS != 0 } ?: named
        val meaning = own?.meaning?.takeIf { waiting and PhotoCache.MEANING != 0 && it.isNotEmpty() } ?: answer.optString("meaning").ifBlank { null }
        // the faces the index keeps for this photo: taken as they are when this phone has none for this file
        com.opensolr.photos.data.FaceStore.decode(answer.optString("faces_json").ifBlank { null })?.let { stored ->
            val held = waiting and PhotoCache.FACES != 0 && cache.facesOf(id).isNotEmpty()
            if (!held && !cache.faceScanned(id, stored.sizeBytes)) cache.importFaces(id, com.opensolr.photos.storage.LocalFiles.mediaId(id) ?: 0L, stored)
            else if (read) cache.takeFaceNames(id, stored, named, held).forEach { (from, to) -> renamed[from] = to }
        }
        if (read) cache.settleEdits(id, tags, persons, meaning, waiting)

        val size = if (answer.has("size_bytes")) answer.optLong("size_bytes") else null
        val modified = com.opensolr.photos.ui.Actions.solrDateMillis(answer.optString("modified_at"))?.div(1000)
        val had = if (size != null && modified != null) null else cache.doc(id)
        cache.putDoc(
            PhotoCache.Doc(
                id = id,
                sizeBytes = size ?: had?.sizeBytes ?: 0L,
                indexedAt = indexedAt,
                takenAt = answer.optString("taken_at").ifBlank { null },
                tags = tags,
                persons = persons,
                meaning = meaning,
                ocr = answer.optString("ocr_t").ifBlank { null },
                city = answer.optString("city").ifBlank { null },
                country = answer.optString("country").ifBlank { null },
                region = answer.optString("region").ifBlank { null },

                folder = SearchFilters.folderPath(answer.optString("folder")),
                camera = SearchFilters.cameraName(answer.optString("camera_make"), answer.optString("camera_model")),
                cameraModel = answer.optString("camera_model").trim().ifBlank { null },
                labels = words("labels").map { it.trim() }.distinct(),
                json = if (own == null) answer.toString() else withWords(answer.toString(), tags, persons, meaning),
                modified = modified ?: had?.modified ?: 0L,
                embedModel = answer.optString("embed_model").ifBlank { null },
                fileHash = answer.optString("file_hash").ifBlank { null },
            ),
            ownPlace,
        )
        // a place set here and not sent yet stays where the owner put it
        if (read) cache.setPlaces(listOf(id))[id]?.let { if (!it.synced) cache.moveDocPlace(id, it.lat, it.lon) }
    }

    companion object {

        @Volatile private var lookedAt = Long.MAX_VALUE

        /** Whether something was changed after the last sending looked for it: the sync that just ended did not take it. */
        fun leftBehind(context: Context): Boolean = PhotoCache.of(context).waitingWords().values.any { it > lookedAt }

        private const val WORDS_BATCH = 50
        private const val CLONE_PAGE = 10000

        const val CLONE_FIELDS = "id,media_id,path,file_name,folder,mime,size_bytes,file_hash," +
            "taken_at,indexed_at,modified_at,year,month,width,height,orientation," +
            "camera_make,camera_model,lens,iso,exposure,f_number,focal_length,flash," +
            "has_location,location,altitude,city,region,province,community,country,country_code,street_s,postal_code_s," +
            "labels,meaning,ocr_t,persons_t,persons_ss,custom_tags,clip_model,embed_model,faces_json,pixel_hash," +
            "kind_s,duration_l,page_i,pages_i,parent_s,no_picture_b,page_text_l,taken_own_b"
    }
}
