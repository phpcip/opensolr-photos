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
        // no new wording: the owner's earlier one stays. A reset stores "" - the mark that the photo
        // takes no wording from the file either, until the owner writes one again
        val kept = wording ?: if (resetWording) "" else cache.getEdits(id)?.meaning
        cache.putEdits(id, PhotoCache.Edits(clean, kept, names))
        cache.doc(id)?.let { doc ->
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
        // after a reset the photo is read again, which carries the tags and the names too: a words call
        // on top of it would only write the old wording back over what the read produced
        if (resetWording) cache.clearActions(listOf(id)) else cache.queueAction(id, PhotoCache.ACTION_WORDS)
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
                cache.putEdits(id, PhotoCache.Edits(finalTags, edits?.meaning, finalNames))
                doc?.let {
                    cache.putDoc(it.copy(tags = finalTags, persons = finalNames, json = withWords(it.json, finalTags, finalNames, it.meaning)))
                }
                done++
                if (done % PROGRESS_EVERY == 0) onProgress(done)
            }
            onProgress(ids.size)

            cache.queueActions(ids, PhotoCache.ACTION_WORDS)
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
            cache.queueActions(ids, PhotoCache.ACTION_WORDS)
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
            cache.queueActions(ids, PhotoCache.ACTION_WORDS)
        }
        onProgress(ids.size)
        return Renamed(ids, already)
    }

    fun pendingCount(): Int = cache.actionCount()


    suspend fun sendWords(onProgress: suspend (Int, Int) -> Unit = { _, _ -> }): Int {
        val waiting = cache.actions(PhotoCache.ACTION_WORDS)
        if (waiting.isEmpty()) return 0
        val session = prefs.session ?: return 0
        val connection = prefs.connection ?: return 0
        var written = 0
        waiting.chunked(WORDS_BATCH).forEach { batch ->

            val places = cache.setPlaces(batch).filterValues { !it.synced }
            val items = batch.map { id ->
                val edits = cache.getEdits(id)

                val doc = cache.doc(id)
                // only what the owner changed travels; a photo queued for its place or its faces alone sends no
                // words, so the server keeps its vector instead of making it again
                WordsItem(
                    id = id,
                    tags = edits?.tags,
                    persons = edits?.persons,
                    meaning = edits?.meaning,
                    fileHash = doc?.fileHash,
                    location = places[id]?.let { it.lat to it.lon },
                    // the faces travel with the words: a name put on one changes both
                    faces = cache.facesForIndex(id, doc?.sizeBytes ?: 0L),
                )
            }
            val results = api.photosWords(session, connection.indexName, items)
            val done = ArrayList<String>(batch.size)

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
                    if (id !in places || id in placed) storeDoc(id, answer)
                    done += id
                    written++
                }
            }
            cache.clearActions(done)
            cache.markPlacesSynced(placed)
            if (rewrite.isNotEmpty()) {
                val docs = rewrite.map { json -> runCatching { JSONObject(json).apply { PhotoCache.ANSWER_KEYS.forEach { remove(it) } }.toString() }.getOrDefault(json) }
                api.photosRestore(session, connection.indexName, docs)
                // the words stay queued: the place and the faces go on the rewritten document at the next pass
            }

            done.filter { it in places && it !in placed }.let { if (it.isNotEmpty()) cache.queueActions(it, PhotoCache.ACTION_WORDS) }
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
        solr.forEachDoc(CLONE_FIELDS, pageSize = CLONE_PAGE) { d ->
                if (read++ % 50 == 0) onCount(read - 1, all)
                val id = d.optString("id")
                if (id.isNotEmpty()) storeDoc(id, d, indexedAt = com.opensolr.photos.ui.Actions.solrDateMillis(d.optString("indexed_at")) ?: 0L, read = true)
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

    /** [read]: read from the index as another device may have left it, not the answer to what this phone just sent. */
    fun storeDoc(id: String, answered: JSONObject, indexedAt: Long = System.currentTimeMillis(), ownPlace: Boolean = false, read: Boolean = false) {
        // the document alone is kept: what the server said about the call travels no further
        val answer = JSONObject(answered.toString()).apply { PhotoCache.ANSWER_KEYS.forEach { remove(it) } }
        // the faces the index keeps for this photo: taken as they are when this phone has none for this file
        fun words(field: String): List<String> =
            answer.optJSONArray(field)?.let { a -> (0 until a.length()).map { a.optString(it) } }?.filter { it.isNotBlank() } ?: emptyList()
        val persons = words("persons_ss").ifEmpty {
            answer.optString("persons_t").split(',').map { it.trim() }.filter { it.isNotEmpty() }
        }
        com.opensolr.photos.data.FaceStore.decode(answer.optString("faces_json").ifBlank { null })?.let { stored ->
            if (!cache.faceScanned(id, stored.sizeBytes)) cache.importFaces(id, com.opensolr.photos.storage.LocalFiles.mediaId(id) ?: 0L, stored)
            else if (read) cache.takeFaceNames(id, stored, persons)
        }

        val size = if (answer.has("size_bytes")) answer.optLong("size_bytes") else null
        val modified = com.opensolr.photos.ui.Actions.solrDateMillis(answer.optString("modified_at"))?.div(1000)
        val had = if (size != null && modified != null) null else cache.doc(id)
        cache.putDoc(
            PhotoCache.Doc(
                id = id,
                sizeBytes = size ?: had?.sizeBytes ?: 0L,
                indexedAt = indexedAt,
                takenAt = answer.optString("taken_at").ifBlank { null },
                tags = words("custom_tags"),
                persons = persons,
                meaning = answer.optString("meaning").ifBlank { null },
                ocr = answer.optString("ocr_t").ifBlank { null },
                city = answer.optString("city").ifBlank { null },
                country = answer.optString("country").ifBlank { null },
                region = answer.optString("region").ifBlank { null },

                folder = SearchFilters.folderPath(answer.optString("folder")),
                camera = SearchFilters.cameraName(answer.optString("camera_make"), answer.optString("camera_model")),
                cameraModel = answer.optString("camera_model").trim().ifBlank { null },
                labels = words("labels").map { it.trim() }.distinct(),
                json = answer.toString(),
                modified = modified ?: had?.modified ?: 0L,
                embedModel = answer.optString("embed_model").ifBlank { null },
                fileHash = answer.optString("file_hash").ifBlank { null },
            ),
            ownPlace,
        )
    }

    companion object {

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
