package com.opensolr.photos.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.nio.ByteBuffer
import java.nio.ByteOrder

class PhotoCache private constructor(context: Context) : SQLiteOpenHelper(context.applicationContext, NAME, null, VERSION) {

    private val app = context.applicationContext

    init {
        // reads go on beside a write: a long download or sync never keeps the list waiting
        setWriteAheadLoggingEnabled(true)
    }

    data class Entry(val docJson: String, val vector: FloatArray?)

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE photos (" +
                "id TEXT PRIMARY KEY NOT NULL, " +
                "size_bytes INTEGER NOT NULL, " +
                "modified INTEGER NOT NULL, " +
                "doc_json TEXT NOT NULL, " +
                "vector BLOB)"
        )
        db.execSQL("CREATE TABLE IF NOT EXISTS places (key TEXT PRIMARY KEY NOT NULL, place_json TEXT NOT NULL)")
        db.execSQL(EDITS_TABLE)
        db.execSQL(DOCS_TABLE)
        db.execSQL(DOCS_TAKEN_INDEX)
        db.execSQL(DOCS_INDEXED_INDEX)
        db.execSQL(DOCS_STAMP_INDEX)
        db.execSQL(DOCS_WORDLESS_INDEX)
        db.execSQL(DOCS_PDF_INDEX)
        db.execSQL(DOCS_CAMERA_INDEX)
        db.execSQL(DOCS_PLACE_INDEX)
        db.execSQL(WORDS_TABLE)
        db.execSQL(WORDS_INDEX)
        db.execSQL(ACTIONS_TABLE)
        db.execSQL(ACTIONS_KIND_INDEX)
        db.execSQL(WORD_RETRIES_TABLE)
        db.execSQL(SKIPPED_TABLE)
        db.execSQL(SET_PLACES_TABLE)
        db.execSQL(INCOMING_TABLE)
        db.execSQL(INCOMING_TAKEN_INDEX)
        db.execSQL(PARKED_DOCS_TABLE)
        db.execSQL(PARKED_WORDS_TABLE)
        createStorageTables(db)
        createFaceTables(db)
        forgetWhatWasRead()
    }

    // a library begun anew (the file was damaged) holds nothing of what was read before: the index, the backup's lists and the deletions are read again, whole
    private fun forgetWhatWasRead() {
        val sp = app.getSharedPreferences("opensolr_photos", Context.MODE_PRIVATE)
        val read = sp.all.keys.filter { it in READ_MARKS || it.startsWith("deleted_cursor") || it.startsWith("version_cursor") }
        if (read.isNotEmpty()) sp.edit().apply { read.forEach { remove(it) } }.commit()
    }

    private fun createStorageTables(db: SQLiteDatabase) {
        db.execSQL(REMOTE_TABLE)
        db.execSQL(REMOTE_DEVICE_INDEX)
        db.execSQL(REMOTE_PATH_INDEX)
        db.execSQL(CLOUD_TABLE)
        db.execSQL(ALIASES_TABLE)
        db.execSQL(PDF_PAGES_TABLE)
        db.execSQL(SEEN_TABLE)
        db.execSQL(PLACED_TABLE)
        db.execSQL(DELETED_TABLE)
    }

    private fun createFaceTables(db: SQLiteDatabase) {
        db.execSQL(FACES_TABLE)
        db.execSQL("CREATE INDEX IF NOT EXISTS faces_photo ON faces (photo_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS faces_person ON faces (person)")
        db.execSQL("CREATE INDEX IF NOT EXISTS faces_media ON faces (media_id)")
        db.execSQL(FACE_REJECTS_TABLE)
        db.execSQL(FACE_SCANNED_TABLE)
        db.execSQL(AUTO_WORDS_TABLE)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("CREATE TABLE IF NOT EXISTS places (key TEXT PRIMARY KEY NOT NULL, place_json TEXT NOT NULL)")
        }
        if (oldVersion < 3) {
            db.execSQL("CREATE TABLE IF NOT EXISTS edits (id TEXT PRIMARY KEY NOT NULL, tags_json TEXT NOT NULL, meaning TEXT, updated INTEGER NOT NULL)")
        }
        if (oldVersion < 4) {
            db.execSQL(WORD_RETRIES_TABLE)
        }
        if (oldVersion < 5) {
            db.execSQL(SKIPPED_TABLE)
        }
        if (oldVersion < 6) {
            addColumnIfMissing(db, "edits", "persons_json", "TEXT")
        }
        if (oldVersion < 7) {
            addColumnIfMissing(db, "edits", "pending", "INTEGER NOT NULL DEFAULT 0")
            addColumnIfMissing(db, "edits", "tags_mode", "TEXT")
            addColumnIfMissing(db, "edits", "persons_mode", "TEXT")
        }
        if (oldVersion < 8) {

            db.execSQL(DOCS_TABLE)
            db.execSQL(ACTIONS_TABLE)
        }
        if (oldVersion in 8..8) {

            db.execSQL("DROP TABLE IF EXISTS docs")
            db.execSQL(DOCS_TABLE)
        }
        if (oldVersion < 10) {
            addColumnIfMissing(db, "docs", "modified", "INTEGER NOT NULL DEFAULT 0")
            addColumnIfMissing(db, "docs", "json", "TEXT")
        }
        if (oldVersion < 11) {

            addColumnIfMissing(db, "docs", "taken_ms", "INTEGER NOT NULL DEFAULT 0")
            db.execSQL(DOCS_TAKEN_INDEX)
            backfillTakenMs(db)
        }
        if (oldVersion < 12) {
            addColumnIfMissing(db, "docs", "embed_model", "TEXT")
            db.execSQL(DOCS_INDEXED_INDEX)
            db.execSQL(WORDS_TABLE)
            db.execSQL(WORDS_INDEX)
            backfillWords(db)
        }
        if (oldVersion < 13) {

            addColumnIfMissing(db, "docs", "file_hash", "TEXT")
            db.execSQL(DOCS_STAMP_INDEX)
            db.execSQL(ACTIONS_KIND_INDEX)
            backfillFileHash(db)

            db.execSQL(DOCS_WORDLESS_INDEX)
        }
        if (oldVersion < 14) {
            db.execSQL(SET_PLACES_TABLE)
        }
        if (oldVersion < 15) {
            addColumnIfMissing(db, "set_places", "synced", "INTEGER NOT NULL DEFAULT 1")
        }
        if (oldVersion < 16) {

            addColumnIfMissing(db, "docs", "region", "TEXT")
            backfillRegion(db)
        }
        if (oldVersion < 17) {

            addColumnIfMissing(db, "docs", "folder", "TEXT")
            addColumnIfMissing(db, "docs", "camera", "TEXT")
            backfillFolderAndCamera(db)
        }
        if (oldVersion in 17..17) {

            backfillFolderAndCamera(db)
        }
        if (oldVersion < 19) {
            addColumnIfMissing(db, "docs", "camera_model", "TEXT")
            db.execSQL(DOCS_CAMERA_INDEX)
            db.execSQL(DOCS_PLACE_INDEX)
            backfillLabelsAndModel(db)
        }
        if (oldVersion < 20) {
            db.execSQL(INCOMING_TABLE)
            db.execSQL(INCOMING_TAKEN_INDEX)
        }
        if (oldVersion < 21) {
            // places the app used to guess for new photos: kept for the index, never written into the files
            db.execSQL("UPDATE set_places SET written = 1 WHERE owner = 0")
        }
        if (oldVersion < 22) {
            db.execSQL(PARKED_DOCS_TABLE)
            db.execSQL(PARKED_WORDS_TABLE)
        }
        if (oldVersion < 23) {
            createFaceTables(db)
        }
        if (oldVersion < 27) {
            // the photo's file is never written any more: the queues that fed those writes go
            db.execSQL("DROP TABLE IF EXISTS file_writes")
            db.execSQL("DROP TABLE IF EXISTS face_writes")
        }
        if (oldVersion < 28) {
            db.execSQL(AUTO_WORDS_TABLE)
        }
        if (oldVersion < 29) {
            db.execSQL("CREATE INDEX IF NOT EXISTS faces_media ON faces (media_id)")
        }
        if (oldVersion < 30) {
            // where the file is on this phone, as columns: filled once from the documents' json
            addColumnIfMissing(db, "docs", "media_id", "INTEGER NOT NULL DEFAULT 0")
            addColumnIfMissing(db, "docs", "path", "TEXT")
            db.rawQuery("SELECT id, json FROM docs WHERE json IS NOT NULL", null).use { c ->
                while (c.moveToNext()) {
                    val doc = runCatching { org.json.JSONObject(c.getString(1)) }.getOrNull() ?: continue
                    db.execSQL("UPDATE docs SET media_id = ?, path = ? WHERE id = ?", arrayOf<Any>(doc.optLong("media_id", 0L), doc.optString("path"), c.getString(0)))
                }
            }
        }
        if (oldVersion < 31) {
            createStorageTables(db)
        }
        if (oldVersion < 32) {
            db.execSQL(PDF_PAGES_TABLE)
        }
        if (oldVersion < 33) {
            // a phone that had the index alone until now: everything in it was this phone's
            db.execSQL(SEEN_TABLE)
            db.execSQL("INSERT OR IGNORE INTO seen (id) SELECT id FROM docs")
            db.execSQL("INSERT OR IGNORE INTO seen (id) SELECT id FROM parked_docs")
        }
        if (oldVersion < 34) {
            db.execSQL(DELETED_TABLE)
        }
        if (oldVersion < 36) {
            db.execSQL(PLACED_TABLE)
        }
        if (oldVersion < 39) db.execSQL(REMOTE_PATH_INDEX)
        // the file's own date, for the phones it comes down on
        if (oldVersion < 38) db.execSQL(DOCS_PDF_INDEX)
        if (oldVersion < 37) addColumnIfMissing(db, "remote", "modified", "INTEGER NOT NULL DEFAULT 0")
        if (oldVersion < 35) {
            // what a waiting file is (a clip, a page of a PDF): the rows written without it are listed again by the next sync
            addColumnIfMissing(db, "incoming", "kind", "TEXT NOT NULL DEFAULT ''")
            addColumnIfMissing(db, "incoming", "duration_ms", "INTEGER NOT NULL DEFAULT 0")
            addColumnIfMissing(db, "incoming", "page", "INTEGER NOT NULL DEFAULT 0")
            addColumnIfMissing(db, "incoming", "pages", "INTEGER NOT NULL DEFAULT 0")
            addColumnIfMissing(db, "incoming", "parent", "TEXT NOT NULL DEFAULT ''")
            db.execSQL("DELETE FROM incoming")
        }
        if (oldVersion < 24) {
            // who named a face: 0 the owner, 1 learned from the photos' tags, 2 the matcher on its own
            addColumnIfMissing(db, "faces", "how", "INTEGER NOT NULL DEFAULT 0")
            // names given before this came from single-face photos, which can be anyone: they are learned again
            db.execSQL("UPDATE faces SET how = 1 WHERE person IS NOT NULL AND sure = 1")
            db.execSQL("UPDATE faces SET how = 2 WHERE person IS NOT NULL AND sure = 0")
        }
        if (oldVersion < 40) {
            addColumnIfMissing(db, "actions", "what", "INTEGER NOT NULL DEFAULT 0")
            db.execSQL("UPDATE actions SET what = $EVERYTHING")
            addColumnIfMissing(db, "face_rejects", "sent", "INTEGER NOT NULL DEFAULT 0")
            // the owner's words as this phone last wrote them follow what any phone changed since
            for (docs in listOf("docs", "parked_docs")) db.execSQL(
                "UPDATE edits SET tags_json = (SELECT COALESCE(d.tags_json, '[]') FROM $docs d WHERE d.id = edits.id), " +
                    "persons_json = CASE WHEN persons_json IS NULL THEN NULL ELSE (SELECT COALESCE(d.persons_json, '[]') FROM $docs d WHERE d.id = edits.id) END, " +
                    "meaning = CASE WHEN COALESCE(meaning, '') = '' THEN meaning ELSE COALESCE((SELECT NULLIF(d.meaning, '') FROM $docs d WHERE d.id = edits.id), meaning) END " +
                    "WHERE id IN (SELECT id FROM $docs) AND id NOT IN (SELECT id FROM actions)"
            )
        }
    }

    private fun backfillLabelsAndModel(db: SQLiteDatabase) {
        db.compileStatement("INSERT OR IGNORE INTO doc_words (id, kind, word) VALUES (?, '$WORD_LABEL', ?)").use { insert ->
            db.compileStatement("UPDATE docs SET camera_model = ? WHERE id = ?").use { update ->
                forEachPage(db, "docs", arrayOf("id", "json"), "json IS NOT NULL") { id, row ->
                    val doc = try {
                        org.json.JSONObject(row[1] ?: return@forEachPage)
                    } catch (e: Exception) {
                        return@forEachPage
                    }
                    labelsOf(doc).forEach { word ->
                        insert.clearBindings()
                        insert.bindString(1, id)
                        insert.bindString(2, word)
                        insert.executeInsert()
                    }
                    val model = doc.optString("camera_model").trim().ifBlank { null } ?: return@forEachPage
                    update.clearBindings()
                    update.bindString(1, model)
                    update.bindString(2, id)
                    update.executeUpdateDelete()
                }
            }
        }
    }

    private fun backfillFolderAndCamera(db: SQLiteDatabase) {
        db.compileStatement("UPDATE docs SET folder = ?, camera = ? WHERE id = ?").use { update ->
            forEachPage(db, "docs", arrayOf("id", "json"), "json IS NOT NULL") { id, row ->
                val doc = try {
                    org.json.JSONObject(row[1] ?: return@forEachPage)
                } catch (e: Exception) {
                    return@forEachPage
                }
                val folder: String? = com.opensolr.photos.search.SearchFilters.folderPath(doc.optString("folder"))
                val camera: String? = com.opensolr.photos.search.SearchFilters.cameraName(doc.optString("camera_make"), doc.optString("camera_model"))
                if (folder == null && camera == null) return@forEachPage
                update.clearBindings()
                if (folder == null) update.bindNull(1) else update.bindString(1, folder)
                if (camera == null) update.bindNull(2) else update.bindString(2, camera)
                update.bindString(3, id)
                update.executeUpdateDelete()
            }
        }
    }

    private fun backfillRegion(db: SQLiteDatabase) {
        db.compileStatement("UPDATE docs SET region = ? WHERE id = ?").use { update ->
            forEachPage(db, "docs", arrayOf("id", "json"), "json IS NOT NULL") { id, row ->
                val region = try {
                    org.json.JSONObject(row[1] ?: return@forEachPage).optString("region").trim().ifBlank { null }
                } catch (e: Exception) {
                    null
                } ?: return@forEachPage
                update.clearBindings()
                update.bindString(1, region)
                update.bindString(2, id)
                update.executeUpdateDelete()
            }
        }
    }

    fun groupingRows(): List<com.opensolr.photos.search.SearchRepository.GroupedHit> {
        val out = ArrayList<com.opensolr.photos.search.SearchRepository.GroupedHit>()
        fun list(text: String?): List<String> = if (text.isNullOrEmpty() || text == "[]") emptyList() else try {
            org.json.JSONArray(text).let { a -> (0 until a.length()).map { a.optString(it).trim() }.filter { it.isNotEmpty() } }
        } catch (e: Exception) {
            emptyList()
        }
        readableDatabase.query("docs", arrayOf("id", "taken_ms", "city", "region", "country", "persons_json", "tags_json", "folder", "camera"), null, null, null, null, "taken_ms DESC").use { c ->
            while (c.moveToNext()) {
                out += com.opensolr.photos.search.SearchRepository.GroupedHit(
                    id = c.getString(0),
                    takenMs = c.getLong(1).takeIf { it > 0 },
                    city = c.getString(2)?.trim()?.ifBlank { null },
                    region = c.getString(3)?.trim()?.ifBlank { null },
                    country = c.getString(4)?.trim()?.ifBlank { null },
                    persons = list(c.getString(5)),
                    tags = list(c.getString(6)),
                    folder = c.getString(7)?.trim()?.ifBlank { null },
                    camera = c.getString(8)?.trim()?.ifBlank { null },
                )
            }
        }
        return out
    }

    private fun backfillFileHash(db: SQLiteDatabase) {
        db.compileStatement("UPDATE docs SET file_hash = ?, embed_model = coalesce(?, embed_model) WHERE id = ?").use { update ->
            forEachPage(db, "docs", arrayOf("id", "json"), "json IS NOT NULL") { id, row ->
                val json = row[1] ?: return@forEachPage

                val (hash, model) = try {
                    val o = org.json.JSONObject(json)
                    o.optString("file_hash").ifBlank { null } to o.optString("embed_model").ifBlank { null }
                } catch (e: Exception) {
                    null to null
                }
                if (hash == null && model == null) return@forEachPage
                update.clearBindings()
                if (hash == null) update.bindNull(1) else update.bindString(1, hash)
                if (model == null) update.bindNull(2) else update.bindString(2, model)
                update.bindString(3, id)
                update.executeUpdateDelete()
            }
        }
    }

    private fun forEachPage(
        db: SQLiteDatabase,
        table: String,
        columns: Array<String>,
        where: String?,
        work: (String, Array<String?>) -> Unit,
    ) {
        var after = ""
        while (true) {
            val page = ArrayList<Array<String?>>(MIGRATION_PAGE)
            val clause = if (where == null) "id > ?" else "id > ? AND ($where)"
            db.query(table, columns, clause, arrayOf(after), null, null, "id ASC", MIGRATION_PAGE.toString()).use { c ->
                while (c.moveToNext()) {
                    page += Array(columns.size) { i -> if (c.isNull(i)) null else c.getString(i) }
                }
            }
            if (page.isEmpty()) return
            page.forEach { row ->
                val id = row[0] ?: return@forEach
                work(id, row)
            }
            after = page.last()[0] ?: return
            if (page.size < MIGRATION_PAGE) return
        }
    }

    private fun backfillTakenMs(db: SQLiteDatabase) {
        db.compileStatement("UPDATE docs SET taken_ms = ? WHERE id = ?").use { update ->
            forEachPage(db, "docs", arrayOf("id", "taken_at"), "taken_at IS NOT NULL") { id, row ->
                val at = com.opensolr.photos.ui.Actions.solrDateMillis(row[1]) ?: return@forEachPage
                update.clearBindings()
                update.bindLong(1, at)
                update.bindString(2, id)
                update.executeUpdateDelete()
            }
        }
    }

    private fun backfillWords(db: SQLiteDatabase) {

        db.compileStatement("INSERT OR IGNORE INTO doc_words (id, kind, word) VALUES (?, ?, ?)").use { insert ->
            forEachPage(db, "docs", arrayOf("id", "meaning", "tags_json", "persons_json"), null) { id, row ->
                fun write(kind: String, word: String) {
                    val clean = word.trim()
                    if (clean.isEmpty()) return
                    insert.clearBindings()
                    insert.bindString(1, id)
                    insert.bindString(2, kind)
                    insert.bindString(3, clean)
                    insert.executeInsert()
                }
                jsonWords(row[2]).forEach { write(WORD_TAG, it) }
                jsonWords(row[3]).forEach { write(WORD_PERSON, it) }
                row[1]?.split(',')?.forEach { write(WORD_MEANING, it) }
            }
        }
    }

    private fun writeWords(db: SQLiteDatabase, id: String, tags: List<String>, persons: List<String>, meaning: String?, labels: List<String>?) {
        if (labels == null) {
            db.delete("doc_words", "id = ? AND kind != ?", arrayOf(id, WORD_LABEL))
        } else {
            db.delete("doc_words", "id = ?", arrayOf(id))
        }

        fun writeWord(kind: String, word: String) {
            val clean = word.trim()
            if (clean.isEmpty()) return
            val values = ContentValues()
            values.put("id", id)
            values.put("kind", kind)
            values.put("word", clean)
            db.insertWithOnConflict("doc_words", null, values, SQLiteDatabase.CONFLICT_IGNORE)
        }
        tags.forEach { writeWord(WORD_TAG, it) }
        persons.forEach { writeWord(WORD_PERSON, it) }
        meaning?.split(',')?.forEach { writeWord(WORD_MEANING, it) }
        labels?.forEach { writeWord(WORD_LABEL, it) }
    }

    private fun addColumnIfMissing(db: SQLiteDatabase, table: String, column: String, type: String) {
        val has = try {
            db.rawQuery("PRAGMA table_info($table)", null).use { c ->
                val nameColumn = c.getColumnIndex("name")
                var found = false
                while (c.moveToNext()) {
                    if (nameColumn >= 0 && c.getString(nameColumn) == column) { found = true; break }
                }
                found
            }
        } catch (e: Exception) {
            true
        }
        if (!has) {
            try {
                db.execSQL("ALTER TABLE $table ADD COLUMN $column $type")
            } catch (e: Exception) {

            }
        }
    }

    data class Skipped(
        val id: String,
        val sizeBytes: Long,
        val mediaId: Long,
        val path: String,
        val folder: String,
        val fileName: String,
        val mime: String,
        val takenMs: Long,
        val reason: String,
    )

    fun markSkipped(photo: com.opensolr.photos.media.LocalPhoto, reason: String) {
        val values = ContentValues().apply {
            put("id", photo.id)
            put("size_bytes", photo.sizeBytes)
            put("media_id", photo.mediaId)
            put("path", photo.absolutePath)
            put("folder", photo.folder)
            put("file_name", photo.fileName)
            put("mime", photo.mime)
            put("taken_ms", if (photo.dateTakenMs > 0) photo.dateTakenMs else photo.modifiedSec * 1000L)
            put("reason", reason)
            put("at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("skipped", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun skippedSizes(): Map<String, Long> {
        val out = HashMap<String, Long>()
        readableDatabase.query("skipped", arrayOf("id", "size_bytes"), null, null, null, null, null).use { cursor ->
            while (cursor.moveToNext()) out[cursor.getString(0)] = cursor.getLong(1)
        }
        return out
    }

    fun skipped(): List<Skipped> {
        val out = ArrayList<Skipped>()
        readableDatabase.query(
            "skipped",
            arrayOf("id", "size_bytes", "media_id", "path", "folder", "file_name", "mime", "taken_ms", "reason"),
            null, null, null, null, "taken_ms DESC",
        ).use { c ->
            while (c.moveToNext()) {
                out += Skipped(c.getString(0), c.getLong(1), c.getLong(2), c.getString(3), c.getString(4), c.getString(5), c.getString(6), c.getLong(7), c.getString(8))
            }
        }
        return out
    }

    fun skippedCount(): Int =
        readableDatabase.rawQuery("SELECT COUNT(*) FROM skipped", null).use { if (it.moveToFirst()) it.getInt(0) else 0 }

    fun clearSkipped(id: String) {
        writableDatabase.delete("skipped", "id = ?", arrayOf(id))
    }

    fun keepSkippedOnly(onPhone: Set<String>) {
        val gone = skippedSizes().keys.filter { it !in onPhone }
        gone.forEach { clearSkipped(it) }
    }

    fun wordRetriesWaiting(now: Long): Set<String> {
        val out = HashSet<String>()
        readableDatabase.query("word_retries", arrayOf("id"), "next_at > ?", arrayOf(now.toString()), null, null, null).use { cursor ->
            while (cursor.moveToNext()) out += cursor.getString(0)
        }
        return out
    }

    fun noteWordsMissing(id: String, now: Long) {
        var attempts = 0
        readableDatabase.query("word_retries", arrayOf("attempts"), "id = ?", arrayOf(id), null, null, null, "1").use { cursor ->
            if (cursor.moveToFirst()) attempts = cursor.getInt(0)
        }
        attempts++
        val hours = if (attempts >= 4) 24L else 1L shl (2 * (attempts - 1))
        val values = ContentValues().apply {
            put("id", id)
            put("attempts", attempts)
            put("next_at", now + hours * 3_600_000L)
        }
        writableDatabase.insertWithOnConflict("word_retries", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun clearWordRetry(id: String) {
        writableDatabase.delete("word_retries", "id = ?", arrayOf(id))
    }

    data class Doc(
        val id: String,
        val sizeBytes: Long,
        val indexedAt: Long,
        val takenAt: String?,
        val tags: List<String>,
        val persons: List<String>,
        val meaning: String?,
        val ocr: String?,
        val city: String?,
        val country: String?,

        val json: String? = null,

        val modified: Long = 0,

        val embedModel: String? = null,

        val fileHash: String? = null,

        val region: String? = null,

        val folder: String? = null,

        val camera: String? = null,

        val cameraModel: String? = null,

        val labels: List<String>? = null,
    )

    /** [ownPlace]: the document was just read from this phone's file, so the place it names is this phone's. */
    fun putDoc(doc: Doc, ownPlace: Boolean = false) {
        // the index names the file's place on whichever phone wrote it: this phone's own place, once known, stays
        val kept = if (ownPlace) null else readableDatabase.query("docs", arrayOf("media_id", "path"), "id = ?", arrayOf(doc.id), null, null, null, "1").use { c ->
            if (c.moveToFirst() && c.getLong(0) > 0) c.getLong(0) to (if (c.isNull(1)) "" else c.getString(1)) else null
        }
        val values = ContentValues().apply {
            put("id", doc.id)
            put("size_bytes", doc.sizeBytes)
            put("indexed_at", doc.indexedAt)
            if (doc.takenAt == null) putNull("taken_at") else put("taken_at", doc.takenAt)
            put("tags_json", org.json.JSONArray(doc.tags).toString())
            put("persons_json", org.json.JSONArray(doc.persons).toString())
            if (doc.meaning == null) putNull("meaning") else put("meaning", doc.meaning)
            if (doc.ocr == null) putNull("ocr") else put("ocr", doc.ocr)
            if (doc.city == null) putNull("city") else put("city", doc.city)
            if (doc.country == null) putNull("country") else put("country", doc.country)
            if (doc.region == null) putNull("region") else put("region", doc.region)
            if (doc.folder == null) putNull("folder") else put("folder", doc.folder)
            if (doc.camera == null) putNull("camera") else put("camera", doc.camera)
            if (doc.cameraModel == null) putNull("camera_model") else put("camera_model", doc.cameraModel)
            if (doc.json == null) putNull("json") else put("json", doc.json)
            put("modified", doc.modified)
            put("taken_ms", com.opensolr.photos.ui.Actions.solrDateMillis(doc.takenAt) ?: 0L)

            if (doc.embedModel == null) putNull("embed_model") else put("embed_model", doc.embedModel)
            if (doc.fileHash == null) putNull("file_hash") else put("file_hash", doc.fileHash)
            val where = runCatching { org.json.JSONObject(doc.json ?: "{}") }.getOrNull()
            put("media_id", kept?.first ?: where?.optLong("media_id", 0L) ?: 0L)
            put("path", kept?.second ?: where?.optString("path").orEmpty())
        }
        writableDatabase.beginTransaction()
        try {
            writableDatabase.insertWithOnConflict("docs", null, values, SQLiteDatabase.CONFLICT_REPLACE)
            writeWords(writableDatabase, doc.id, doc.tags, doc.persons, doc.meaning, doc.labels)
            writableDatabase.setTransactionSuccessful()
        } finally {
            writableDatabase.endTransaction()
        }
    }

    fun docFileHash(id: String): String? {
        readableDatabase.query("docs", arrayOf("file_hash"), "id = ?", arrayOf(id), null, null, null, "1").use { c ->
            return if (c.moveToFirst() && !c.isNull(0)) c.getString(0).ifBlank { null } else null
        }
    }

    fun doc(id: String): Doc? {
        readableDatabase.query("docs", DOC_COLUMNS, "id = ?", arrayOf(id), null, null, null, "1").use { c ->
            return if (c.moveToFirst()) readDoc(c) else null
        }
    }

    /** Where each document says its file is: this phone's MediaStore id and absolute path, or another phone's. */
    /** This phone's own media id and path of each of [ids], from the clone: the index holds the last phone's. */
    fun mediaFor(ids: Collection<String>): Map<String, Pair<Long, String>> {
        val out = HashMap<String, Pair<Long, String>>()
        ids.chunked(400).forEach { batch ->
            val marks = batch.joinToString(",") { "?" }
            readableDatabase.rawQuery("SELECT id, media_id, path FROM docs WHERE id IN ($marks)", batch.toTypedArray()).use { c ->
                while (c.moveToNext()) out[c.getString(0)] = c.getLong(1) to c.getString(2).orEmpty()
            }
        }
        return out
    }

    /** Backed-up ids the clone has no document for: written by another phone after this one read the index. */
    fun remoteWithoutDoc(): List<String> {
        val out = ArrayList<String>()
        readableDatabase.rawQuery("SELECT id FROM remote WHERE id NOT IN (SELECT id FROM docs) AND id NOT IN (SELECT id FROM parked_docs) AND id NOT IN (SELECT id FROM deleted)", null).use { c -> while (c.moveToNext()) out += c.getString(0) }
        return out
    }

    /** Videos and PDF pages that an older version brought back as 720 px copies: they come back as their files. */
    fun cloudVideosAndPages(videos: Boolean, pages: Boolean): List<String> {
        val kinds = listOfNotNull("video".takeIf { videos }, "pdf_page".takeIf { pages })
        if (kinds.isEmpty()) return emptyList()
        val out = ArrayList<String>()
        val where = kinds.joinToString(" OR ") { "d.json LIKE ?" }
        readableDatabase.rawQuery("SELECT c.id FROM cloud c INNER JOIN docs d ON d.id = c.id WHERE $where", kinds.map { "%\"kind_s\":\"$it\"%" }.toTypedArray()).use { c -> while (c.moveToNext()) out += c.getString(0) }
        return out
    }

    /** The documents whose file has one of [sizes]: size -> (id, path). One pass per 400 sizes, never per file. */
    fun docsOfSizes(sizes: Collection<Long>): Map<Long, List<Pair<String, String>>> {
        val out = HashMap<Long, MutableList<Pair<String, String>>>()
        sizes.distinct().chunked(400).forEach { batch ->
            val marks = batch.joinToString(",") { "?" }
            readableDatabase.rawQuery("SELECT id, size_bytes, path FROM docs WHERE size_bytes IN ($marks)", batch.map { it.toString() }.toTypedArray()).use { c ->
                while (c.moveToNext()) out.getOrPut(c.getLong(1)) { ArrayList() } += c.getString(0) to (if (c.isNull(2)) "" else c.getString(2))
            }
        }
        return out
    }

    fun parkedIds(): List<String> {
        val out = ArrayList<String>()
        readableDatabase.query("parked_docs", arrayOf("id"), null, null, null, null, null).use { c -> while (c.moveToNext()) out += c.getString(0) }
        return out
    }

    /** A document's file as the clone knows it, and where the backend keeps it (null when not backed up). */
    data class DocFile(val mediaId: Long, val path: String, val size: Long, val remotePath: String?, val remoteBytes: Long)

    /** Ids of the documents matching a fixed condition written in this app's code (never user input). */
    fun docIdsWhere(condition: String): Set<String> {
        val out = HashSet<String>()
        readableDatabase.rawQuery("SELECT id FROM docs WHERE $condition", null).use { c -> while (c.moveToNext()) out += c.getString(0) }
        return out
    }

    fun docFilesOf(ids: Collection<String>): Map<String, DocFile> {
        val out = HashMap<String, DocFile>()
        ids.chunked(400).forEach { batch ->
            val marks = batch.joinToString(",") { "?" }
            readableDatabase.rawQuery("SELECT d.id, d.media_id, d.path, d.size_bytes, r.path, r.bytes FROM docs d LEFT JOIN remote r ON r.id = d.id WHERE d.id IN ($marks)", batch.toTypedArray()).use { c ->
                while (c.moveToNext()) out[c.getString(0)] = DocFile(c.getLong(1), if (c.isNull(2)) "" else c.getString(2), c.getLong(3), if (c.isNull(4)) null else c.getString(4), if (c.isNull(5)) 0L else c.getLong(5))
            }
        }
        return out
    }

    /** The documents of the clone at each of [paths]: path -> ids. */
    fun docIdsAtPaths(paths: Collection<String>): Map<String, List<String>> {
        val out = HashMap<String, MutableList<String>>()
        paths.distinct().chunked(400).forEach { batch ->
            val marks = batch.joinToString(",") { "?" }
            readableDatabase.rawQuery("SELECT id, path FROM docs WHERE path IN ($marks)", batch.toTypedArray()).use { c ->
                while (c.moveToNext()) out.getOrPut(c.getString(1)) { ArrayList() } += c.getString(0)
            }
        }
        return out
    }

    /** Which of [paths] a document of the clone points at. */
    fun docPathsAmong(paths: Collection<String>): Set<String> {
        val out = HashSet<String>()
        paths.chunked(400).forEach { batch ->
            val marks = batch.joinToString(",") { "?" }
            readableDatabase.rawQuery("SELECT path FROM docs WHERE path IN ($marks)", batch.toTypedArray()).use { c -> while (c.moveToNext()) out += c.getString(0) }
        }
        return out
    }

    fun docFiles(): Map<String, DocFile> {
        val out = HashMap<String, DocFile>()
        readableDatabase.rawQuery("SELECT d.id, d.media_id, d.path, d.size_bytes, r.path, r.bytes FROM docs d LEFT JOIN remote r ON r.id = d.id", null).use { c ->
            while (c.moveToNext()) out[c.getString(0)] = DocFile(c.getLong(1), if (c.isNull(2)) "" else c.getString(2), c.getLong(3), if (c.isNull(4)) null else c.getString(4), if (c.isNull(5)) 0L else c.getLong(5))
        }
        return out
    }

    fun docMedia(): Map<String, Pair<Long, String>> {
        val out = HashMap<String, Pair<Long, String>>()
        readableDatabase.query("docs", arrayOf("id", "media_id", "path"), null, null, null, null, null).use { c ->
            while (c.moveToNext()) out[c.getString(0)] = c.getLong(1) to (if (c.isNull(2)) "" else c.getString(2))
        }
        return out
    }

    /** The file is here, under this id and path: this phone's clone says so now; the index is not told. */
    fun relocateDoc(id: String, mediaId: Long, path: String) {
        val json = readableDatabase.query("docs", arrayOf("json"), "id = ?", arrayOf(id), null, null, null, "1").use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getString(0) else null
        }
        val updated = json?.let { runCatching { org.json.JSONObject(it).put("media_id", mediaId).put("path", path).toString() }.getOrNull() }
        writableDatabase.execSQL("UPDATE docs SET media_id = ?, path = ?, json = COALESCE(?, json) WHERE id = ?", arrayOf<Any?>(mediaId, path, updated, id))
    }

    // ---- storage backend: what the backend holds (remote), the 720 px copies on this phone (cloud), id aliases ----

    /** [modified]: the file's own date in seconds, 0 when the phone that sent it did not tell. */
    data class Remote(val id: String, val device: String, val kind: String, val bytes: Long, val path: String, val md5: String?, val at: Long, val modified: Long = 0L)

    fun putRemote(rows: Collection<Remote>) {
        if (rows.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.compileStatement("INSERT OR REPLACE INTO remote (id, device, kind, bytes, path, md5, at, modified) VALUES (?,?,?,?,?,?,?,?)").use { st ->
                for (r in rows) {
                    st.clearBindings()
                    st.bindString(1, r.id); st.bindString(2, r.device); st.bindString(3, r.kind); st.bindLong(4, r.bytes)
                    st.bindString(5, r.path); if (r.md5 == null) st.bindNull(6) else st.bindString(6, r.md5); st.bindLong(7, r.at); st.bindLong(8, r.modified)
                    st.executeInsert()
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun remote(id: String): Remote? =
        readableDatabase.query("remote", REMOTE_COLUMNS, "id = ?", arrayOf(id), null, null, null, "1").use { c -> if (c.moveToFirst()) readRemote(c) else null }

    /** The backend's rows of [device] that its manifest no longer lists are dropped: that device took them out. */
    fun keepRemoteOfDevice(device: String, listed: Set<String>) {
        val gone = ArrayList<String>()
        readableDatabase.query("remote", arrayOf("id"), "device = ?", arrayOf(device), null, null, null).use { c ->
            while (c.moveToNext()) c.getString(0).let { if (it !in listed) gone += it }
        }
        deleteByIds("remote", gone)
    }

    fun remoteIds(): Set<String> {
        val out = HashSet<String>()
        readableDatabase.query("remote", arrayOf("id"), null, null, null, null, null).use { c -> while (c.moveToNext()) out += c.getString(0) }
        return out
    }

    /** Count and bytes of everything the backend holds (as the manifests say): files, so a PDF once, whatever its pages. */
    fun remoteTotals(): Pair<Long, Long> =
        readableDatabase.rawQuery("SELECT COUNT(*), COALESCE(SUM(b), 0) FROM (SELECT MAX(bytes) AS b FROM remote GROUP BY CASE WHEN path = '' THEN id ELSE path END)", null).use { c -> if (c.moveToFirst()) c.getLong(0) to c.getLong(1) else 0L to 0L }

    fun forEachRemoteOfDevice(device: String, block: (Remote) -> Unit) {
        readableDatabase.query("remote", REMOTE_COLUMNS, "device = ?", arrayOf(device), null, null, "at ASC").use { c -> while (c.moveToNext()) block(readRemote(c)) }
    }

    fun clearRemote() {
        writableDatabase.delete("remote", null, null)
        writableDatabase.delete("placed", null, null)
    }

    private fun readRemote(c: android.database.Cursor) = Remote(c.getString(0), c.getString(1), c.getString(2), c.getLong(3), c.getString(4), if (c.isNull(5)) null else c.getString(5), c.getLong(6), c.getColumnIndex("modified").let { if (it >= 0) c.getLong(it) else 0L })

    /** The photos of the index that are in the backend but have no file on this phone, newest first; [limit] of them. */
    /** The next [limit] backed-up documents without a 720 px copy here, newest first, after the cursor (taken, id): each with its date. */
    fun restoreCandidates(limit: Int, afterTaken: Long, afterId: String): List<Pair<Remote, Long>> {
        val out = ArrayList<Pair<Remote, Long>>()
        readableDatabase.rawQuery(
            "SELECT r.id, r.device, r.kind, r.bytes, r.path, r.md5, r.at, d.taken_ms FROM remote r INNER JOIN docs d ON d.id = r.id " +
                "WHERE r.id NOT IN (SELECT id FROM cloud) AND r.id NOT IN (SELECT id FROM deleted) AND (d.taken_ms < ? OR (d.taken_ms = ? AND r.id < ?)) ORDER BY d.taken_ms DESC, r.id DESC LIMIT ?",
            arrayOf(afterTaken.toString(), afterTaken.toString(), afterId, limit.toString()),
        ).use { c ->
            while (c.moveToNext()) out += readRemote(c) to c.getLong(7)
        }
        return out
    }

    /** Whether a document has no copy in the backend that this phone knows of and no 720 px copy here: one to send, or one another phone has yet to show in its manifest. */
    fun anyWithoutBackupCopy(): Boolean =
        readableDatabase.rawQuery(
            "SELECT 1 FROM docs WHERE id NOT IN (SELECT id FROM remote) AND id NOT IN (SELECT id FROM cloud) AND id NOT IN (SELECT id FROM deleted) LIMIT 1",
            null,
        ).use { it.moveToFirst() }

    /** How many backed-up documents without a 720 px copy here pass [wanted]: the restore's real total. */
    fun restorePendingCount(wanted: (String) -> Boolean): Int {
        var n = 0
        readableDatabase.rawQuery("SELECT r.id FROM remote r INNER JOIN docs d ON d.id = r.id WHERE r.id NOT IN (SELECT id FROM cloud)", null).use { c ->
            while (c.moveToNext()) if (wanted(c.getString(0))) n++
        }
        return n
    }

    /** Indexed photos on this phone that the backend does not have yet: id, folder, file name, media id, size. */
    data class ToBackup(val id: String, val folder: String, val fileName: String, val mediaId: Long, val sizeBytes: Long, val takenMs: Long)

    fun backupCandidates(local: Set<String>, limit: Int): List<ToBackup> {
        val out = ArrayList<ToBackup>()
        readableDatabase.rawQuery(
            // an item deleted on any device whose file still waits here to be removed is never sent up again
            "SELECT id, folder, path, media_id, size_bytes, taken_ms FROM docs WHERE id NOT IN (SELECT id FROM remote) AND id NOT IN (SELECT id FROM deleted) ORDER BY taken_ms DESC",
            null,
        ).use { c ->
            while (c.moveToNext() && out.size < limit) {
                val id = c.getString(0)
                if (id !in local) continue
                val path = c.getString(2).orEmpty()
                out += ToBackup(id, c.getString(1).orEmpty(), path.substringAfterLast('/'), c.getLong(3), c.getLong(4), c.getLong(5))
            }
        }
        return out
    }

    fun backupPendingCount(local: Set<String>): Int = backupPending(local).size

    /** The documents of [local] whose file is not in the backend yet. */
    fun backupPending(local: Set<String>): List<String> {
        val n = ArrayList<String>()
        readableDatabase.rawQuery("SELECT id FROM docs WHERE id NOT IN (SELECT id FROM remote) AND id NOT IN (SELECT id FROM deleted)", null).use { c -> while (c.moveToNext()) c.getString(0).let { if (it in local) n += it } }
        return n
    }

    /**
     * The photos this phone still holds at their full size although the backend already has them: how many
     * and how much room they take here. Clips and PDFs are left out: the backend keeps those as they are and
     * there is no smaller copy of them to fall back on.
     */
    fun spaceSaverTotals(here: Collection<String>): Pair<Int, Long> {
        var count = 0
        var bytes = 0L
        here.chunked(400).forEach { batch ->
            val marks = batch.joinToString(",") { "?" }
            readableDatabase.rawQuery(SPACE_SAVER_COUNT.replace("?IDS?", marks), batch.toTypedArray()).use { c ->
                if (c.moveToFirst()) { count += c.getInt(0); bytes += c.getLong(1) }
            }
        }
        return count to bytes
    }

    /** The same photos, newest first, [limit] of them. */
    fun spaceSaverIds(here: Collection<String>, limit: Int): List<String> {
        val out = ArrayList<Pair<String, Long>>()
        here.chunked(400).forEach { batch ->
            val marks = batch.joinToString(",") { "?" }
            readableDatabase.rawQuery(SPACE_SAVER_IDS.replace("?IDS?", marks), batch.toTypedArray()).use { c ->
                while (c.moveToNext()) out += c.getString(0) to c.getLong(1)
            }
        }
        return out.sortedByDescending { it.second }.take(limit).map { it.first }
    }

    /** Of [ids], the ones that can be moved: a photo, in the backend, and still here at full size. */
    fun spaceSaverAmong(ids: Collection<String>): Set<String> {
        val out = HashSet<String>()
        ids.chunked(400).forEach { batch ->
            val marks = batch.joinToString(",") { "?" }
            readableDatabase.rawQuery(SPACE_SAVER_SOME.replace("?IDS?", marks), batch.toTypedArray()).use { c ->
                while (c.moveToNext()) out += c.getString(0)
            }
        }
        return out
    }

    fun putCloud(id: String, bytes: Long) {
        writableDatabase.execSQL("INSERT OR REPLACE INTO cloud (id, bytes, at) VALUES (?, ?, ?)", arrayOf<Any>(id, bytes, System.currentTimeMillis()))
    }

    fun removeCloud(id: String) {
        writableDatabase.delete("cloud", "id = ?", arrayOf(id))
    }

    fun cloudIds(): Set<String> {
        val out = HashSet<String>()
        readableDatabase.query("cloud", arrayOf("id"), null, null, null, null, null).use { c -> while (c.moveToNext()) out += c.getString(0) }
        return out
    }

    /** The original of [id] is on this phone. */
    fun putPlaced(id: String) = writableDatabase.execSQL("INSERT OR IGNORE INTO placed (id) VALUES (?)", arrayOf(id))

    /** Photos whose original only the backend has, with the full size it holds. */
    fun cloudOnlyTotals(): Pair<Long, Long> =
        readableDatabase.rawQuery("SELECT COUNT(*), COALESCE(SUM(r.bytes), 0) FROM remote r WHERE $STILL_OUT", null).use { c -> if (c.moveToFirst()) c.getLong(0) to c.getLong(1) else 0L to 0L }

    /** The same as files: a PDF once, whatever its pages. */
    fun cloudOnlyItems(): Pair<Long, Long> =
        readableDatabase.rawQuery("SELECT COUNT(*), COALESCE(SUM(b), 0) FROM (SELECT MAX(r.bytes) AS b FROM remote r WHERE $STILL_OUT GROUP BY CASE WHEN r.path = '' THEN r.id ELSE r.path END)", null).use { c -> if (c.moveToFirst()) c.getLong(0) to c.getLong(1) else 0L to 0L }

    /** The next [limit] photos whose original is not here, by id after [afterId]: a walk that never meets the same one twice. Every one the backup has, in the index or not. */
    fun cloudOnlyIds(limit: Int, afterId: String = ""): List<String> {
        val out = ArrayList<String>()
        readableDatabase.rawQuery("SELECT r.id FROM remote r WHERE r.id > ? AND $STILL_OUT ORDER BY r.id LIMIT ?", arrayOf(afterId, limit.toString())).use { c -> while (c.moveToNext()) out += c.getString(0) }
        return out
    }

    fun clearCloud() {
        writableDatabase.delete("cloud", null, null)
    }

    /** A file written where Android allowed instead of its own folder keeps the photo's id: alias (path id) -> id. */
    fun putAlias(aliasId: String, id: String) {
        writableDatabase.execSQL("INSERT OR REPLACE INTO aliases (alias_id, id) VALUES (?, ?)", arrayOf<Any>(aliasId, id))
    }

    fun removeAliases(aliasIds: Collection<String>) = deleteByIds("aliases", aliasIds, "alias_id")

    /** The ids this phone has ever had as files: only those can be missing here; the rest are other phones'. */
    fun seenIds(): Set<String> {
        val out = HashSet<String>()
        readableDatabase.query("seen", arrayOf("id"), null, null, null, null, null).use { c -> while (c.moveToNext()) out += c.getString(0) }
        return out
    }

    fun addSeen(ids: Collection<String>) {
        if (ids.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.compileStatement("INSERT OR IGNORE INTO seen (id) VALUES (?)").use { st -> ids.forEach { st.clearBindings(); st.bindString(1, it); st.executeInsert() } }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /** How many pages a PDF (by id and size) was found to have; null when it was never opened. */
    fun pdfPages(id: String, sizeBytes: Long): Int? =
        readableDatabase.query("pdf_pages", arrayOf("pages"), "id = ? AND size_bytes = ?", arrayOf(id, sizeBytes.toString()), null, null, null, "1").use { c -> if (c.moveToFirst()) c.getInt(0) else null }

    fun putPdfPages(id: String, sizeBytes: Long, pages: Int) {
        writableDatabase.execSQL("INSERT OR REPLACE INTO pdf_pages (id, size_bytes, pages) VALUES (?, ?, ?)", arrayOf<Any>(id, sizeBytes, pages))
    }

    /** The page documents of one PDF, by its id. */
    fun docIdsOfParent(parentId: String): List<String> {
        val out = ArrayList<String>()
        readableDatabase.query("docs", arrayOf("id"), "json LIKE ?", arrayOf("%\"parent_s\":\"$parentId\"%"), null, null, null).use { c -> while (c.moveToNext()) out += c.getString(0) }
        return out
    }

    fun aliases(): Map<String, String> {
        val out = HashMap<String, String>()
        readableDatabase.query("aliases", arrayOf("alias_id", "id"), null, null, null, null, null).use { c -> while (c.moveToNext()) out[c.getString(0)] = c.getString(1) }
        return out
    }

    fun docSizes(): Map<String, Pair<Long, Long>> {
        val out = HashMap<String, Pair<Long, Long>>()
        readableDatabase.query("docs", arrayOf("id", "size_bytes", "modified"), null, null, null, null, null).use { c ->
            while (c.moveToNext()) out[c.getString(0)] = c.getLong(1) to c.getLong(2)
        }
        return out
    }

    // The browsing list: what is indexed plus the photos still on their way up.
    fun takenTimes(): List<Long> {
        val out = ArrayList<Long>()
        readableDatabase.rawQuery(
            "SELECT taken_ms FROM docs WHERE taken_ms > 0 UNION ALL $INCOMING_TAKEN ORDER BY taken_ms DESC", null,
        ).use { c ->
            while (c.moveToNext()) out += c.getLong(0)
        }
        return out
    }

    fun docsBetween(from: Long, to: Long, limit: Int): List<String> {
        val rows = ArrayList<Pair<Long, String>>()
        readableDatabase.query(
            "docs", arrayOf("taken_ms", "json"),
            "taken_ms BETWEEN ? AND ? AND json IS NOT NULL",
            arrayOf(from.toString(), to.toString()),
            null, null, "taken_ms DESC", limit.coerceAtLeast(1).toString(),
        ).use { c ->
            while (c.moveToNext()) rows += c.getLong(0) to c.getString(1)
        }
        readableDatabase.rawQuery(
            "SELECT $INCOMING_COLUMNS FROM incoming WHERE taken_ms BETWEEN ? AND ? AND id NOT IN (SELECT id FROM docs) ORDER BY taken_ms DESC LIMIT ?",
            arrayOf(from.toString(), to.toString(), limit.coerceAtLeast(1).toString()),
        ).use { c ->
            while (c.moveToNext()) rows += c.getLong(7) to incomingJson(c)
        }
        if (rows.size == 1) return listOf(rows[0].second)
        // the pages of one PDF share their file's date: among equal dates they go file by file, page 1 first
        return rows.sortedWith(compareByDescending<Pair<Long, String>> { it.first }.thenBy { pdfParent(it.second) }.thenBy { pdfPage(it.second) })
            .take(limit.coerceAtLeast(1)).map { it.second }
    }

    private val parentField = Regex("\"parent_s\"\\s*:\\s*\"([^\"]*)\"")
    private val pageField = Regex("\"page_i\"\\s*:\\s*(\\d+)")
    /** The PDF a document is a page of ("" for a photo or a clip), read straight from its stored JSON. */
    private fun pdfParent(json: String): String = parentField.find(json)?.groupValues?.get(1).orEmpty()
    private fun pdfPage(json: String): Int = pageField.find(json)?.groupValues?.get(1)?.toIntOrNull() ?: 0

    /** Every document of the clone, [batch] at a time, in id order; never all in memory. */
    fun forEachDocJson(batch: Int, from: String = "", block: suspend (docs: List<String>, lastId: String) -> Unit) = kotlinx.coroutines.runBlocking {
        var after = from
        while (true) {
            val page = ArrayList<String>(batch)
            var last = after
            readableDatabase.rawQuery("SELECT id, json FROM docs WHERE id > ? AND json IS NOT NULL ORDER BY id LIMIT $batch", arrayOf(after)).use { c ->
                while (c.moveToNext()) { last = c.getString(0); page += c.getString(1) }
            }
            if (page.isEmpty()) return@runBlocking
            block(page, last)
            after = last
            if (page.size < batch) return@runBlocking
        }
    }

    fun docsByIds(ids: Collection<String>): List<String> {
        val out = ArrayList<String>(ids.size)
        ids.chunked(500).forEach { chunk ->
            val marks = chunk.joinToString(",") { "?" }
            readableDatabase.rawQuery(
                "SELECT json FROM docs WHERE id IN ($marks) AND json IS NOT NULL",
                chunk.toTypedArray(),
            ).use { c ->
                while (c.moveToNext()) out += c.getString(0)
            }
            readableDatabase.rawQuery(
                "SELECT $INCOMING_COLUMNS FROM incoming WHERE id IN ($marks) AND id NOT IN (SELECT id FROM docs)",
                chunk.toTypedArray(),
            ).use { c ->
                while (c.moveToNext()) out += incomingJson(c)
            }
        }
        return out
    }

    /** What the index holds as its owner counts it: a photo, a clip, or a PDF once, whatever its pages. */
    fun itemCount(): Int = itemsIn("docs")

    /** The same, of what is kept from folders taken out on this phone. */
    fun parkedItemCount(): Int = itemsIn("parked_docs")

    fun hasPdfPages(): Boolean =
        readableDatabase.rawQuery("SELECT 1 FROM docs WHERE $IS_PDF_PAGE LIMIT 1", null).use { it.moveToFirst() }

    private fun itemsIn(table: String): Int =
        readableDatabase.rawQuery("SELECT (SELECT COUNT(*) FROM $table) - (SELECT COUNT(*) - COUNT(DISTINCT $PDF_OF_PAGE) FROM $table WHERE $IS_PDF_PAGE)", null)
            .use { if (it.moveToFirst()) it.getInt(0) else 0 }

    fun docCount(): Int =
        readableDatabase.rawQuery("SELECT COUNT(*) FROM docs", null).use { if (it.moveToFirst()) it.getInt(0) else 0 }

    /** Clone entries kept only until their deleted item's file is removed from this phone. */
    fun deletedDocCount(): Int =
        readableDatabase.rawQuery("SELECT COUNT(*) FROM docs WHERE id IN (SELECT id FROM deleted)", null).use { if (it.moveToFirst()) it.getInt(0) else 0 }

    /** How many documents come before and including [id] in id order: where a refill that stopped there stands. */
    fun docCountUpTo(id: String): Int =
        readableDatabase.rawQuery("SELECT COUNT(*) FROM docs WHERE id <= ?", arrayOf(id)).use { if (it.moveToFirst()) it.getInt(0) else 0 }

    fun docIdsAmong(ids: Collection<String>): Set<String> {
        val out = HashSet<String>()
        ids.chunked(500).forEach { chunk ->
            val marks = chunk.joinToString(",") { "?" }
            readableDatabase.rawQuery("SELECT id FROM docs WHERE id IN ($marks)", chunk.toTypedArray()).use { c ->
                while (c.moveToNext()) out += c.getString(0)
            }
        }
        return out
    }

    fun browseCount(): Int =
        itemCount() + readableDatabase.rawQuery("SELECT COUNT(DISTINCT CASE WHEN parent = '' THEN id ELSE parent END) FROM incoming WHERE id NOT IN (SELECT id FROM docs)", null)
            .use { if (it.moveToFirst()) it.getInt(0) else 0 }

    fun putIncoming(photos: Collection<com.opensolr.photos.media.LocalPhoto>, takenMs: (com.opensolr.photos.media.LocalPhoto) -> Long) {
        if (photos.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.compileStatement("INSERT OR IGNORE INTO incoming (id, media_id, path, folder, file_name, mime, size_bytes, taken_ms, width, height, at, kind, duration_ms, page, pages, parent) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)").use { st ->
                val now = System.currentTimeMillis()
                photos.forEach { p ->
                    st.clearBindings()
                    st.bindString(1, p.id)
                    st.bindLong(2, p.mediaId)
                    st.bindString(3, p.absolutePath)
                    st.bindString(4, p.folder)
                    st.bindString(5, p.fileName)
                    st.bindString(6, p.mime)
                    st.bindLong(7, p.sizeBytes)
                    st.bindLong(8, takenMs(p))
                    st.bindLong(9, p.width.toLong())
                    st.bindLong(10, p.height.toLong())
                    st.bindLong(11, now)
                    st.bindString(12, when (p.kind) { com.opensolr.photos.media.Kind.VIDEO -> "video"; com.opensolr.photos.media.Kind.PDF -> "pdf_page"; else -> "" })
                    st.bindLong(13, p.durationMs)
                    st.bindLong(14, p.page.toLong())
                    st.bindLong(15, p.pages.toLong())
                    st.bindString(16, p.parentId.orEmpty())
                    st.executeInsert()
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun incomingIds(): Set<String> = incomingMedia().keys

    fun incomingMedia(): Map<String, Long> {
        val out = HashMap<String, Long>()
        readableDatabase.query("incoming", arrayOf("id", "media_id"), null, null, null, null, null).use { c ->
            while (c.moveToNext()) out[c.getString(0)] = c.getLong(1)
        }
        return out
    }

    fun removeIncoming(ids: Collection<String>) = deleteByIds("incoming", ids)

    // What is indexed by now, or no longer on the phone, is not on its way any more.
    fun pruneIncoming(onPhone: Set<String>?) {
        writableDatabase.execSQL("DELETE FROM incoming WHERE id IN (SELECT id FROM docs)")
        if (onPhone != null) removeIncoming(incomingIds().filter { it !in onPhone })
    }

    private fun incomingJson(c: android.database.Cursor): String {
        val taken = c.getLong(7)
        return org.json.JSONObject()
            .put("id", c.getString(0))
            .put("media_id", c.getLong(1))
            .put("path", c.getString(2))
            .put("folder", c.getString(3))
            .put("file_name", c.getString(4))
            .put("mime", c.getString(5))
            .put("size_bytes", c.getLong(6))
            .apply { if (taken > 0) put("taken_at", isoUtc(taken)) }
            .put("width", c.getInt(8))
            .put("height", c.getInt(9))
            .apply {
                // a clip or a page of a PDF is listed as what it is while it waits
                val kind = c.getString(10)
                if (kind.isNotEmpty()) put("kind_s", kind)
                if (c.getLong(11) > 0) put("duration_l", c.getLong(11))
                if (c.getInt(12) > 0) put("page_i", c.getInt(12)).put("pages_i", c.getInt(13))
                if (c.getString(14).isNotEmpty()) put("parent_s", c.getString(14))
            }
            .put("pending", true)
            .toString()
    }

    private fun isoUtc(millis: Long): String =
        java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US)
            .apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.format(millis)

    fun docsWithoutWords(): List<String> {
        val out = ArrayList<String>()

        readableDatabase.query(
            "docs", arrayOf("id"),
            "meaning IS NULL OR meaning = '' OR embed_model IS NULL OR embed_model = ''",
            null, null, null, null,
        ).use { c ->
            while (c.moveToNext()) out += c.getString(0)
        }
        return out
    }

    /** The newest photos the phone holds that carry a place: what the map draws by itself. */
    fun locatedDocs(limit: Int): List<String> {
        val out = ArrayList<String>()
        readableDatabase.rawQuery(
            "SELECT json FROM docs WHERE json LIKE '%\"location\"%' ORDER BY taken_ms DESC LIMIT ?",
            arrayOf(limit.toString()),
        ).use { c ->
            while (c.moveToNext()) if (!c.isNull(0)) out += c.getString(0)
        }
        return out
    }

    fun docsWithText(): List<String> {
        val out = ArrayList<String>()
        readableDatabase.query("docs", arrayOf("id"), "ocr IS NOT NULL AND ocr != ''", null, null, null, null).use { c ->
            while (c.moveToNext()) out += c.getString(0)
        }
        return out
    }

    fun docsIndexedBefore(before: Long): List<String> {
        val out = ArrayList<String>()
        readableDatabase.query("docs", arrayOf("id"), "indexed_at < ?", arrayOf(before.toString()), null, null, null).use { c ->
            while (c.moveToNext()) out += c.getString(0)
        }
        return out
    }

    fun updateDocSize(id: String, size: Long, modified: Long, fileHash: String? = null) {
        if (size <= 0) return
        writableDatabase.execSQL("UPDATE docs SET size_bytes = ?, modified = ? WHERE id = ?", arrayOf<Any>(size, modified, id))

        if (fileHash == null) return
        writableDatabase.execSQL("UPDATE docs SET file_hash = ? WHERE id = ?", arrayOf<Any>(fileHash, id))

        val json = readableDatabase.query("docs", arrayOf("json"), "id = ?", arrayOf(id), null, null, null, "1").use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getString(0) else null
        } ?: return
        val updated = try {
            org.json.JSONObject(json).put("file_hash", fileHash).put("size_bytes", size).toString()
        } catch (e: Exception) {
            return
        }
        writableDatabase.execSQL("UPDATE docs SET json = ? WHERE id = ?", arrayOf<Any>(updated, id))
    }

    /**
     * Photos of folders taken out of indexing but kept in the index: their rows leave the local clone for
     * the parked tables, so nothing on the phone lists them, and come back as they were when the folder is
     * added again. [roots] are the folders still indexed ("DCIM/", "Pictures/Trips/"). Returns how many moved.
     */
    fun parkOutside(roots: List<String>): Int = move("docs", "doc_words", "parked_docs", "parked_words", roots, inside = false)

    /**
     * Parked photos the storage backend holds go back into the clone: with a backend the whole library is this
     * phone's, as 720 px copies, whatever folders this phone syncs. Returns how many came back.
     */
    fun unparkBackedUp(): Int {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.execSQL("INSERT OR REPLACE INTO doc_words (id, kind, word) SELECT id, kind, word FROM parked_words WHERE id IN (SELECT id FROM remote)")
            db.execSQL("DELETE FROM parked_words WHERE id IN (SELECT id FROM remote)")
            db.execSQL("INSERT OR REPLACE INTO docs ($PARKED_COLUMNS) SELECT $PARKED_COLUMNS FROM parked_docs WHERE id IN (SELECT id FROM remote)")
            val moved = db.compileStatement("SELECT changes()").use { it.simpleQueryForLong().toInt() }
            db.execSQL("DELETE FROM parked_docs WHERE id IN (SELECT id FROM remote)")
            db.setTransactionSuccessful()
            return moved
        } finally {
            db.endTransaction()
        }
    }

    /** Every parked photo back into the local clone: before the index is filled again from it. */
    fun unparkAll() {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.execSQL("INSERT OR REPLACE INTO doc_words (id, kind, word) SELECT id, kind, word FROM parked_words")
            db.execSQL("INSERT OR REPLACE INTO docs ($PARKED_COLUMNS) SELECT $PARKED_COLUMNS FROM parked_docs")
            db.execSQL("DELETE FROM parked_words")
            db.execSQL("DELETE FROM parked_docs")
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /** Parked photos under [roots] back into the local clone. Returns how many came back. */
    fun unparkInside(roots: List<String>): Int = move("parked_docs", "parked_words", "docs", "doc_words", roots, inside = true)

    // one read again from the index is among the documents until it is parked again: counted once
    fun parkedCount(): Int =
        readableDatabase.rawQuery("SELECT COUNT(*) FROM parked_docs WHERE id NOT IN (SELECT id FROM docs)", null).use { if (it.moveToFirst()) it.getInt(0) else 0 }

    /** Parked photos with their MediaStore id, to find the ones deleted from the phone meanwhile. Paged, never all at once. */
    fun forEachParkedMedia(page: Int = MIGRATION_PAGE, block: (List<Triple<String, Long, String>>) -> Unit) {
        var after = ""
        while (true) {
            val rows = ArrayList<Triple<String, Long, String>>(page)
            readableDatabase.rawQuery("SELECT id, json FROM parked_docs WHERE id > ? ORDER BY id LIMIT $page", arrayOf(after)).use { c ->
                while (c.moveToNext()) {
                    val doc = runCatching { org.json.JSONObject(c.getString(1) ?: "{}") }.getOrNull()
                    rows += Triple(c.getString(0), doc?.optLong("media_id") ?: 0L, doc?.optString("path").orEmpty())
                }
            }
            if (rows.isEmpty()) return
            block(rows)
            after = rows.last().first
            if (rows.size < page) return
        }
    }

    fun dropParked(ids: Collection<String>) {
        deleteByIds("parked_docs", ids)
        deleteByIds("parked_words", ids)
    }

    private fun move(fromDocs: String, fromWords: String, toDocs: String, toWords: String, roots: List<String>, inside: Boolean): Int {
        val (under, args) = underRoots(roots)
        // a row whose folder is unknown is never parked
        // a photo the storage backend holds is never parked: it belongs to the library on every phone
        val where = if (inside) "($under)" else "folder IS NOT NULL AND NOT ($under) AND id NOT IN (SELECT id FROM remote)"
        val cols = PARKED_COLUMNS
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.execSQL("INSERT OR REPLACE INTO $toWords (id, kind, word) SELECT w.id, w.kind, w.word FROM $fromWords w JOIN $fromDocs d ON d.id = w.id WHERE ${where.replace("folder", "d.folder").replace("id NOT IN", "d.id NOT IN")}", args)
            db.execSQL("DELETE FROM $fromWords WHERE id IN (SELECT id FROM $fromDocs WHERE $where)", args)
            db.execSQL("INSERT OR REPLACE INTO $toDocs ($cols) SELECT $cols FROM $fromDocs WHERE $where", args)
            val moved = db.compileStatement("SELECT changes()").use { it.simpleQueryForLong().toInt() }
            db.execSQL("DELETE FROM $fromDocs WHERE $where", args)
            db.setTransactionSuccessful()
            return moved
        } finally {
            db.endTransaction()
        }
    }

    /** SQL for "the row's folder lies under one of [roots]"; no roots = nothing is under. */
    private fun underRoots(roots: List<String>): Pair<String, Array<String>> {
        if (roots.isEmpty()) return "0" to emptyArray()
        val clause = roots.joinToString(" OR ") { "(COALESCE(folder, '') || '/') LIKE ? ESCAPE '\\'" }
        val args = roots.map { r -> r.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%" }.toTypedArray()
        return clause to args
    }

    /** A face found in a photo: box as shares of the upright photo, the person it was named as (null = nobody yet). */
    data class FaceRow(val fid: Long, val photoId: String, val mediaId: Long, val x: Float, val y: Float, val w: Float, val h: Float, val person: String?, val similarity: Float = 0f)

    /** The file size each photo had when its faces were read: a changed size means read them again. */
    fun faceScannedSizes(): Map<String, Long> {
        val out = HashMap<String, Long>()
        readableDatabase.rawQuery("SELECT photo_id, size_bytes FROM face_scanned", null).use { c -> while (c.moveToNext()) out[c.getString(0)] = c.getLong(1) }
        return out
    }

    /**
     * The faces of one photo, replacing what it had. A face that sits where an earlier one sat keeps what the
     * owner said about it (its name, whether that name is sure, the people it is not), so an edited file or a
     * better finder never loses who is in the photo. Returns the rows as stored.
     */
    fun putFaces(photoId: String, mediaId: Long, sizeBytes: Long, faces: List<com.opensolr.photos.media.FaceEngine.Face>): List<FaceRow> {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val before = ArrayList<Triple<FaceRow, Boolean, Long>>()
            val hows = HashMap<Long, Int>()
            db.rawQuery("SELECT fid, photo_id, media_id, x, y, w, h, person, sure, how FROM faces WHERE photo_id = ?", arrayOf(photoId)).use { c ->
                while (c.moveToNext()) {
                    before += Triple(FaceRow(c.getLong(0), c.getString(1), c.getLong(2), c.getFloat(3), c.getFloat(4), c.getFloat(5), c.getFloat(6), c.getString(7)), c.getInt(8) == 1, c.getLong(0))
                    hows[c.getLong(0)] = c.getInt(9)
                }
            }
            db.delete("faces", "photo_id = ?", arrayOf(photoId))
            val claimed = HashSet<Long>()
            val rows = faces.map { f ->
                val was = before.filter { it.third !in claimed }.maxByOrNull { boxOverlap(it.first, f) }?.takeIf { boxOverlap(it.first, f) > 0.5f }
                was?.let { claimed += it.third }
                val named = was?.first?.person
                val values = ContentValues().apply {
                    put("photo_id", photoId); put("media_id", mediaId); put("x", f.x); put("y", f.y); put("w", f.w); put("h", f.h); put("score", f.score)
                    put("vec", toBytes(f.vector))
                    if (named == null) putNull("person") else put("person", named)
                    put("sure", if (was == null || was.second) 1 else 0)
                    put("how", was?.let { hows[it.third] } ?: HOW_OWNER)
                }
                val fid = db.insert("faces", null, values)
                if (was != null) db.execSQL("UPDATE face_rejects SET fid = ? WHERE fid = ?", arrayOf<Any>(fid, was.third))
                FaceRow(fid, photoId, mediaId, f.x, f.y, f.w, f.h, named)
            }
            // what was said about faces the new reading no longer finds goes with them
            before.filter { it.third !in claimed }.forEach { db.delete("face_rejects", "fid = ?", arrayOf(it.third.toString())) }
            db.insertWithOnConflict("face_scanned", null, ContentValues().apply {
                put("photo_id", photoId); put("size_bytes", sizeBytes); put("faces", faces.size)
            }, SQLiteDatabase.CONFLICT_REPLACE)
            db.setTransactionSuccessful()
            return rows
        } finally {
            db.endTransaction()
        }
    }

    /** Every photo's faces are read again (a better finder): marks cleared, names and refusals kept by [putFaces]. */
    fun rereadAllFaces() {
        writableDatabase.execSQL("UPDATE face_scanned SET size_bytes = -1")
    }

    private fun boxOverlap(a: FaceRow, b: com.opensolr.photos.media.FaceEngine.Face): Float = boxOverlap(a, b.x, b.y, b.w, b.h)

    private fun boxOverlap(a: FaceRow, x: Float, y: Float, w: Float, h: Float): Float {
        val x1 = maxOf(a.x, x); val y1 = maxOf(a.y, y)
        val x2 = minOf(a.x + a.w, x + w); val y2 = minOf(a.y + a.h, y + h)
        val inter = maxOf(0f, x2 - x1) * maxOf(0f, y2 - y1)
        val union = a.w * a.h + w * h - inter
        return if (union > 0f) inter / union else 0f
    }

    fun facesOf(photoId: String): List<FaceRow> {
        val out = ArrayList<FaceRow>()
        readableDatabase.rawQuery("SELECT fid, photo_id, media_id, x, y, w, h, person FROM faces WHERE photo_id = ? ORDER BY x", arrayOf(photoId)).use { c ->
            while (c.moveToNext()) out += FaceRow(c.getLong(0), c.getString(1), c.getLong(2), c.getFloat(3), c.getFloat(4), c.getFloat(5), c.getFloat(6), c.getString(7))
        }
        return out
    }

    /** Whether the faces of this version of the file ([sizeBytes]) were read with the current finder. */
    fun faceScanned(photoId: String, sizeBytes: Long): Boolean =
        readableDatabase.rawQuery("SELECT 1 FROM face_scanned WHERE photo_id = ? AND size_bytes = ?", arrayOf(photoId, sizeBytes.toString())).use { it.moveToFirst() }

    /**
     * Names faces (or clears the name with null); a named face is no longer refused for that person. [sure] false
     * = named by the matcher on its own: shown and searchable, but never used to recognise anyone else.
     */
    fun setFacePerson(fids: Collection<Long>, person: String?, sure: Boolean = true, how: Int = HOW_OWNER) {
        if (fids.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            fids.chunked(DELETE_BATCH).forEach { batch ->
                val marks = batch.joinToString(",") { "?" }
                val args = batch.map { it.toString() }.toTypedArray()
                db.update("faces", ContentValues().apply { if (person == null) putNull("person") else put("person", person); put("sure", if (sure) 1 else 0); put("how", how) }, "fid IN ($marks)", args)
                if (person != null) db.delete("face_rejects", "fid IN ($marks) AND person = ? COLLATE NOCASE", args + person)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /** Names once learned from the photos' tags go: a person is only the faces the owner named. */
    fun clearAllLearned() {
        writableDatabase.execSQL("UPDATE faces SET person = NULL, sure = 1, how = $HOW_OWNER WHERE how = $HOW_LEARNED AND sure = 1")
    }

    /** Names the matcher gave on its own go too; the matcher gives them again with the people as learned now. */
    fun clearAutoNames() {
        writableDatabase.execSQL("UPDATE faces SET person = NULL, sure = 1, how = $HOW_OWNER WHERE how = $HOW_AUTO")
    }

    /** Remembers that the matcher, not the owner, put [persons] on [photoId]. */
    fun noteAutoWords(photoId: String, persons: Collection<String>) {
        val db = writableDatabase
        persons.forEach { db.insertWithOnConflict("auto_words", null, ContentValues().apply { put("photo_id", photoId); put("person", it) }, SQLiteDatabase.CONFLICT_IGNORE) }
    }

    /** The owner put [persons] on these photos themself: they are theirs now, whatever the matcher did before. */
    fun ownAutoWords(ids: Collection<String>, persons: Collection<String>?) {
        if (ids.isEmpty()) return
        val db = writableDatabase
        ids.chunked(DELETE_BATCH).forEach { batch ->
            val marks = batch.joinToString(",") { "?" }
            if (persons == null) db.delete("auto_words", "photo_id IN ($marks)", batch.toTypedArray())
            else persons.forEach { db.delete("auto_words", "photo_id IN ($marks) AND person = ?", (batch + it).toTypedArray()) }
        }
    }

    /** Every person the matcher put on a photo by itself, per photo. */
    fun autoWords(): Map<String, List<String>> {
        val out = HashMap<String, MutableList<String>>()
        readableDatabase.rawQuery("SELECT photo_id, person FROM auto_words", null).use { c ->
            while (c.moveToNext()) out.getOrPut(c.getString(0)) { ArrayList() } += c.getString(1)
        }
        return out
    }

    fun clearAutoWords() { writableDatabase.delete("auto_words", null, null) }

    /** The faces of one photo with their fingerprints. */
    fun facesWithVectors(photoId: String): List<Pair<FaceRow, FloatArray>> {
        val out = ArrayList<Pair<FaceRow, FloatArray>>()
        readableDatabase.rawQuery("SELECT fid, photo_id, media_id, x, y, w, h, person, vec FROM faces WHERE photo_id = ?", arrayOf(photoId)).use { c ->
            while (c.moveToNext()) out += FaceRow(c.getLong(0), c.getString(1), c.getLong(2), c.getFloat(3), c.getFloat(4), c.getFloat(5), c.getFloat(6), c.getString(7)) to toFloats(c.getBlob(8))
        }
        return out
    }

    /** The photo's faces as the index keeps them, or null when none were read yet. */
    fun facesForIndex(photoId: String, sizeBytes: Long): String? {
        val rows = facesWithVectors(photoId)
        val flags = faceFlags(photoId)
        if (rows.isEmpty() && !faceScanned(photoId, sizeBytes)) return null
        return FaceStore.encode(sizeBytes, com.opensolr.photos.media.FaceEngine.VERSION, rows, flags, refusedNames(photoId))
    }

    /** Each face of the photo: whether its name is sure, and who gave it. */
    fun faceFlags(photoId: String): Map<Long, Pair<Boolean, Int>> {
        val flags = HashMap<Long, Pair<Boolean, Int>>()
        readableDatabase.rawQuery("SELECT fid, sure, how FROM faces WHERE photo_id = ?", arrayOf(photoId)).use { c ->
            while (c.moveToNext()) flags[c.getLong(0)] = (c.getInt(1) == 1) to c.getInt(2)
        }
        return flags
    }

    /** The faces the clone's document carries for a photo this phone has none for, taken in. True when some were. */
    fun importFacesFromClone(photoId: String, mediaId: Long): Boolean {
        val json = readableDatabase.rawQuery("SELECT json FROM docs WHERE id = ?", arrayOf(photoId)).use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: return false
        val stored = FaceStore.decode(runCatching { org.json.JSONObject(json).optString("faces_json") }.getOrNull()?.ifBlank { null }) ?: return false
        if (faceScanned(photoId, stored.sizeBytes)) return false
        importFaces(photoId, mediaId, stored)
        return true
    }

    /** Every photo of the clone without faces on this phone gets those its document carries, in pages by id. */
    fun importAllFacesFromClone(mediaOf: (String) -> Long) {
        var after = ""
        while (true) {
            val page = ArrayList<Pair<String, String>>(FACE_PAGE)
            readableDatabase.rawQuery(
                "SELECT id, json FROM docs WHERE id > ? AND json LIKE '%\"faces_json\"%' AND id NOT IN (SELECT photo_id FROM face_scanned) ORDER BY id LIMIT $FACE_PAGE",
                arrayOf(after),
            ).use { c -> while (c.moveToNext()) page += c.getString(0) to c.getString(1) }
            if (page.isEmpty()) return
            // one write per page, not one per photo
            val db = writableDatabase
            db.beginTransaction()
            try {
                page.forEach { (id, json) ->
                    val stored = FaceStore.decode(runCatching { org.json.JSONObject(json).optString("faces_json") }.getOrNull()?.ifBlank { null })
                    if (stored != null) importFaces(id, mediaOf(id), stored)
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            after = page.last().first
            if (page.size < FACE_PAGE) return
        }
    }

    /** Faces read back from the index for a photo this phone has not read itself: stored as they were, nothing computed. */
    fun importFaces(photoId: String, mediaId: Long, stored: FaceStore.Stored) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            // what the owner said here about these faces and the index does not know yet stays with them
            val kept = ArrayList<Triple<FaceRow, String, Int>>()
            db.rawQuery("SELECT f.x, f.y, f.w, f.h, r.person, r.sent FROM face_rejects r JOIN faces f ON f.fid = r.fid WHERE f.photo_id = ?", arrayOf(photoId)).use { c ->
                while (c.moveToNext()) kept += Triple(FaceRow(0, photoId, mediaId, c.getFloat(0), c.getFloat(1), c.getFloat(2), c.getFloat(3), null), c.getString(4), c.getInt(5))
            }
            db.execSQL("DELETE FROM face_rejects WHERE fid IN (SELECT fid FROM faces WHERE photo_id = ?)", arrayOf(photoId))
            db.delete("faces", "photo_id = ?", arrayOf(photoId))
            stored.faces.forEach { f ->
                val fid = db.insert("faces", null, ContentValues().apply {
                    put("photo_id", photoId); put("media_id", mediaId); put("x", f.x); put("y", f.y); put("w", f.w); put("h", f.h); put("score", f.score)
                    put("vec", toBytes(f.vector))
                    if (f.person == null) putNull("person") else put("person", f.person)
                    put("sure", if (f.sure) 1 else 0); put("how", f.how)
                })
                f.not?.forEach { name -> if (!name.equals(f.person, ignoreCase = true)) refuse(db, fid, name, REFUSED_SENT) }
                kept.forEach { (was, name, sent) ->
                    if ((f.not == null || sent == REFUSED_UNSENT) && !name.equals(f.person, ignoreCase = true) && boxOverlap(was, f.x, f.y, f.w, f.h) > 0.5f) refuse(db, fid, name, sent)
                }
            }
            db.insertWithOnConflict("face_scanned", null, ContentValues().apply {
                put("photo_id", photoId); put("size_bytes", stored.sizeBytes); put("faces", stored.faces.size)
            }, SQLiteDatabase.CONFLICT_REPLACE)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /** Every photo that carries [person]: as one of its people or on one of its faces. */
    fun idsWithPerson(person: String): List<String> {
        val out = LinkedHashSet<String>()
        readableDatabase.rawQuery(
            "SELECT id FROM doc_words WHERE kind = '$WORD_PERSON' AND word = ? COLLATE NOCASE UNION SELECT photo_id FROM faces WHERE person = ? COLLATE NOCASE",
            arrayOf(person, person),
        ).use { c -> while (c.moveToNext()) out += c.getString(0) }
        return out.toList()
    }

    /**
     * The name comes off every face that carries it, and what was refused for it is forgotten. With [photoIds]: off the faces
     * of these photos only, and it is not put on them again.
     */
    fun unnameFaces(person: String, photoIds: Collection<String>? = null) {
        val db = writableDatabase
        if (photoIds != null) {
            photoIds.chunked(DELETE_BATCH).forEach { batch ->
                val marks = batch.joinToString(",") { "?" }
                val args = (listOf(person) + batch).toTypedArray()
                db.execSQL("INSERT OR IGNORE INTO face_rejects (fid, person) SELECT fid, person FROM faces WHERE person = ? COLLATE NOCASE AND photo_id IN ($marks)", args)
                db.execSQL("UPDATE faces SET person = NULL, sure = 1, how = $HOW_OWNER WHERE person = ? COLLATE NOCASE AND photo_id IN ($marks)", args)
                db.execSQL("DELETE FROM auto_words WHERE person = ? COLLATE NOCASE AND photo_id IN ($marks)", args)
            }
            return
        }
        db.execSQL("UPDATE faces SET person = NULL, sure = 1, how = $HOW_OWNER WHERE person = ? COLLATE NOCASE", arrayOf(person))
        forgetRefusals(person)
        db.delete("auto_words", "person = ? COLLATE NOCASE", arrayOf(person))
    }

    /**
     * The faces named [person] are [to] from now on. Everywhere ([photoIds] null): each as sure as it was. On some photos
     * only: the owner said so, so they are named for sure, and [person] is not put on those faces again.
     */
    fun renameFaces(person: String, to: String, photoIds: Collection<String>?) {
        val db = writableDatabase
        val same = person.equals(to, ignoreCase = true)
        if (photoIds == null) {
            db.execSQL("UPDATE faces SET person = ? WHERE person = ? COLLATE NOCASE", arrayOf(to, person))
            if (same) return
            moveRefusals(person, to)
            db.execSQL("UPDATE OR IGNORE auto_words SET person = ? WHERE person = ?", arrayOf(to, person))
            db.delete("auto_words", "person = ?", arrayOf(person))
            db.execSQL("DELETE FROM face_rejects WHERE person = ? AND fid IN (SELECT fid FROM faces WHERE person = ? COLLATE NOCASE)", arrayOf(to, to))
            return
        }
        photoIds.chunked(DELETE_BATCH).forEach { batch ->
            val marks = batch.joinToString(",") { "?" }
            val named = "SELECT fid FROM faces WHERE person = ? COLLATE NOCASE AND photo_id IN ($marks)"
            if (!same) {
                db.execSQL("DELETE FROM face_rejects WHERE person = ? AND fid IN ($named)", (listOf(to, person) + batch).toTypedArray())
                db.execSQL("INSERT OR IGNORE INTO face_rejects (fid, person) SELECT fid, ? FROM faces WHERE person = ? COLLATE NOCASE AND photo_id IN ($marks)", (listOf(person, person) + batch).toTypedArray())
            }
            db.execSQL("UPDATE faces SET person = ?, sure = 1, how = $HOW_OWNER WHERE person = ? COLLATE NOCASE AND photo_id IN ($marks)", (listOf(to, person) + batch).toTypedArray())
            db.execSQL("DELETE FROM auto_words WHERE person IN (?, ?) AND photo_id IN ($marks)", (listOf(person, to) + batch).toTypedArray())
        }
    }

    /**
     * The names another device put on this photo's faces, and the people it said they are not, as its document in the index
     * has them, go on the same faces here: a person renamed or taken off there is so on this phone too, and is not recognised
     * again. [waiting]: the owner changed faces of this photo here and they are still to go up, so only what was refused is
     * taken. Returns the names that became another one, old to new.
     */
    fun takeFaceNames(photoId: String, stored: FaceStore.Stored, persons: List<String>, waiting: Boolean = false): List<Pair<String, String>> {
        val rows = facesOf(photoId)
        if (rows.isEmpty()) return emptyList()
        val flags = faceFlags(photoId)
        val refused = refusedNames(photoId)
        val had by lazy { doc(photoId)?.persons.orEmpty() }
        val db = writableDatabase
        val renamed = ArrayList<Pair<String, String>>()
        rows.forEach { row ->
            val f = stored.faces.firstOrNull { s -> near(s.x, row.x) && near(s.y, row.y) && near(s.w, row.w) && near(s.h, row.h) } ?: return@forEach
            val not = f.not.orEmpty()
            val offHere = row.person != null && not.any { it.equals(row.person, ignoreCase = true) }
            if (waiting) {
                if (offHere && flags[row.fid]?.second != HOW_OWNER) setFacePerson(listOf(row.fid), null)
                not.filter { !it.equals(row.person, ignoreCase = true) || flags[row.fid]?.second != HOW_OWNER }.forEach { refuse(db, row.fid, it, REFUSED_SENT) }
                return@forEach
            }
            if (f.not != null) {
                val known = refused[row.fid].orEmpty()
                known.filter { k -> not.none { it.equals(k, ignoreCase = true) } }
                    .forEach { db.delete("face_rejects", "fid = ? AND person = ? AND sent != $REFUSED_UNSENT", arrayOf(row.fid.toString(), it)) }
                not.forEach { refuse(db, row.fid, it, REFUSED_SENT) }
            }
            if (f.person == row.person) return@forEach
            // a label this phone gave by itself, never told: it stays while the photo still names that person
            if (f.person == null && !offHere && flags[row.fid]?.second != HOW_OWNER && persons.any { it.equals(row.person, ignoreCase = true) }) return@forEach
            setFacePerson(listOf(row.fid), f.person, f.sure, f.how)
            val was = row.person ?: return@forEach
            if (f.person != null) {
                if (!offHere && !f.person.equals(was, ignoreCase = true)) renamed += was to f.person
                return@forEach
            }
            // the photo named them until now: taken off by the owner, so not put back by this phone
            if (!offHere && had.any { it.equals(was, ignoreCase = true) } && persons.none { it.equals(was, ignoreCase = true) }) refuse(db, row.fid, was, REFUSED_HERE)
        }
        return renamed
    }

    /** The people the owner said are not on these faces, in lower case, per face of the photo. */
    fun rejectedOn(photoId: String): Map<Long, Set<String>> {
        val out = HashMap<Long, MutableSet<String>>()
        readableDatabase.rawQuery("SELECT r.fid, r.person FROM face_rejects r JOIN faces f ON f.fid = r.fid WHERE f.photo_id = ?", arrayOf(photoId)).use { c ->
            while (c.moveToNext()) out.getOrPut(c.getLong(0)) { HashSet() } += c.getString(1).lowercase()
        }
        return out
    }

    /** The people the owner said are not on these faces, as written, per face of the photo. */
    private fun refusedNames(photoId: String): Map<Long, List<String>> {
        val out = HashMap<Long, MutableList<String>>()
        readableDatabase.rawQuery("SELECT r.fid, r.person FROM face_rejects r JOIN faces f ON f.fid = r.fid WHERE f.photo_id = ?", arrayOf(photoId)).use { c ->
            while (c.moveToNext()) out.getOrPut(c.getLong(0)) { ArrayList() } += c.getString(1)
        }
        return out
    }

    private fun refuse(db: SQLiteDatabase, fid: Long, person: String, sent: Int) {
        db.execSQL("INSERT OR IGNORE INTO face_rejects (fid, person, sent) VALUES (?, ?, ?)", arrayOf<Any>(fid, person, sent))
        // the index has it now, or the owner said it themself where it was only drawn from elsewhere
        if (sent == REFUSED_SENT) db.execSQL("UPDATE face_rejects SET sent = $REFUSED_SENT WHERE fid = ? AND person = ?", arrayOf<Any>(fid, person))
        else if (sent == REFUSED_UNSENT) db.execSQL("UPDATE face_rejects SET sent = $REFUSED_UNSENT WHERE fid = ? AND person = ? AND sent = $REFUSED_HERE", arrayOf<Any>(fid, person))
    }

    /** A name that is on no photo and no face starts anew: what was refused for it before is forgotten. */
    fun freshName(person: String) {
        if (idsWithPerson(person).isEmpty()) forgetRefusals(person)
    }

    /** Nothing is refused for [person] any more, here and, with the next sync, in the index. */
    private fun forgetRefusals(person: String) {
        val told = ArrayList<String>()
        readableDatabase.rawQuery(
            "SELECT DISTINCT f.photo_id FROM face_rejects r JOIN faces f ON f.fid = r.fid WHERE r.person = ? AND r.sent = $REFUSED_SENT AND f.photo_id IN (SELECT id FROM docs)", arrayOf(person),
        ).use { c -> while (c.moveToNext()) told += c.getString(0) }
        writableDatabase.delete("face_rejects", "person = ?", arrayOf(person))
        queueActions(told, ACTION_WORDS, FACES)
    }

    /** What was refused for [person] is refused for [to], their name from now on. */
    fun moveRefusals(person: String, to: String) {
        val db = writableDatabase
        db.execSQL("UPDATE OR IGNORE face_rejects SET person = ?, sent = CASE sent WHEN $REFUSED_HERE THEN sent ELSE $REFUSED_UNSENT END WHERE person = ?", arrayOf(to, person))
        db.delete("face_rejects", "person = ?", arrayOf(person))
        db.execSQL("DELETE FROM face_rejects WHERE person = ? AND fid IN (SELECT fid FROM faces WHERE person = ? COLLATE NOCASE)", arrayOf(to, to))
    }

    /** The owner put [person] on this photo: a face of it may be theirs again, unless one already is. */
    fun mayBeAgain(photoId: String, person: String) {
        writableDatabase.execSQL(
            "DELETE FROM face_rejects WHERE person = ? AND fid IN (SELECT fid FROM faces WHERE photo_id = ?) " +
                "AND NOT EXISTS (SELECT 1 FROM faces WHERE photo_id = ? AND person = ? COLLATE NOCASE)",
            arrayOf(person, photoId, photoId, person),
        )
    }

    /** People taken off this photo's faces who are not on the photo: the names its file still carries do not bring them back. */
    fun takenOff(photoId: String): Set<String> {
        val off = refusedNames(photoId).values.flatten().mapTo(HashSet()) { it.lowercase() }
        if (off.isEmpty()) return off
        facesOf(photoId).forEach { f -> f.person?.let { off -= it.lowercase() } }
        doc(photoId)?.persons?.forEach { off -= it.lowercase() }
        return off
    }

    /** Whether [person] is still a name the owner gave to some face. */
    fun knowsPerson(person: String): Boolean =
        readableDatabase.rawQuery("SELECT 1 FROM faces WHERE person = ? AND sure = 1 LIMIT 1", arrayOf(person)).use { it.moveToFirst() }

    /** Photos with something refused that the index does not know yet wait to be sent. */
    fun queueRefusals() {
        val ids = ArrayList<String>()
        readableDatabase.rawQuery(
            "SELECT DISTINCT f.photo_id FROM face_rejects r JOIN faces f ON f.fid = r.fid WHERE r.sent = $REFUSED_UNSENT AND f.photo_id IN (SELECT id FROM docs)", null,
        ).use { c -> while (c.moveToNext()) ids += c.getString(0) }
        queueActions(ids, ACTION_WORDS, FACES)
    }

    /** The refusals of [photoId] still to go up, by row. */
    fun unsentRefusals(photoId: String): List<Long> {
        val out = ArrayList<Long>()
        readableDatabase.rawQuery("SELECT r.rowid FROM face_rejects r JOIN faces f ON f.fid = r.fid WHERE r.sent = $REFUSED_UNSENT AND f.photo_id = ?", arrayOf(photoId)).use { c -> while (c.moveToNext()) out += c.getLong(0) }
        return out
    }

    fun refusalsSent(rows: Collection<Long>) = rows.chunked(DELETE_BATCH).forEach { batch ->
        writableDatabase.execSQL("UPDATE face_rejects SET sent = $REFUSED_SENT WHERE rowid IN (${batch.joinToString(",")})")
    }

    private fun near(a: Float, b: Float) = kotlin.math.abs(a - b) < 0.001f

    /** Photos with a person on them who is on none of their faces while some face is still unnamed: photo to those people. */
    fun openTaggedFaces(photoId: String? = null): Map<String, List<String>> {
        val out = LinkedHashMap<String, MutableList<String>>()
        readableDatabase.rawQuery(
            "SELECT DISTINCT w.id, w.word FROM doc_words w WHERE w.kind = '$WORD_PERSON'" + (if (photoId != null) " AND w.id = ?" else "") +
                " AND EXISTS (SELECT 1 FROM faces f WHERE f.photo_id = w.id AND f.person IS NULL)" +
                " AND NOT EXISTS (SELECT 1 FROM faces o WHERE o.photo_id = w.id AND o.person = w.word COLLATE NOCASE)",
            if (photoId != null) arrayOf(photoId) else null,
        ).use { c -> while (c.moveToNext()) out.getOrPut(c.getString(0)) { ArrayList() } += c.getString(1) }
        return out
    }

    /** Every photo with a face nobody has named yet, newest first. */
    fun photosWithUnnamedFaces(): List<String> {
        val out = ArrayList<String>()
        readableDatabase.rawQuery(
            "SELECT DISTINCT f.photo_id FROM faces f LEFT JOIN docs d ON d.id = f.photo_id WHERE f.person IS NULL ORDER BY d.taken_ms DESC",
            null,
        ).use { c -> while (c.moveToNext()) out += c.getString(0) }
        return out
    }

    /**
     * Every photo moved to the id [newIdOf] gives for its document, in every table that keys on it, in one
     * transaction: the clone keeps everything it had under the new name. How many changed.
     */
    fun migrateIds(newIdOf: (json: String) -> String?): Int {
        val moves = ArrayList<Pair<String, String>>()
        for (table in listOf("docs", "parked_docs")) {
            readableDatabase.rawQuery("SELECT id, json FROM $table WHERE json IS NOT NULL", null).use { c ->
                while (c.moveToNext()) {
                    val old = c.getString(0)
                    val new = newIdOf(c.getString(1)) ?: continue
                    if (new != old) moves += old to new
                }
            }
        }
        if (moves.isEmpty()) return 0
        val keyed = listOf(
            "docs" to "id", "parked_docs" to "id", "doc_words" to "id", "parked_words" to "id", "edits" to "id", "set_places" to "id",
            "actions" to "id", "skipped" to "id", "incoming" to "id", "word_retries" to "id", "remote" to "id", "cloud" to "id",
            "faces" to "photo_id", "face_scanned" to "photo_id", "auto_words" to "photo_id",
        )
        val db = writableDatabase
        db.beginTransaction()
        try {
            moves.forEach { (old, new) ->
                keyed.forEach { (table, column) -> db.execSQL("UPDATE OR REPLACE $table SET $column = ? WHERE $column = ?", arrayOf(new, old)) }
                for (table in listOf("docs", "parked_docs")) {
                    db.execSQL("UPDATE $table SET json = replace(json, ?, ?) WHERE id = ?", arrayOf("\"id\":\"$old\"", "\"id\":\"$new\"", new))
                }
            }
            // the list cache is keyed by the old ids: read again from the documents
            db.delete("photos", null, null)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return moves.size
    }

    /**
     * Faces read for the same file under another photo id (the id rule changed, or the file moved): they become
     * this photo's, names and all, in place of anything read anew without them. True when something was adopted.
     */
    /** media id -> the photo ids its faces are kept under, in one read. */
    fun faceOwners(): Map<Long, Set<String>> {
        val out = HashMap<Long, MutableSet<String>>()
        readableDatabase.rawQuery("SELECT DISTINCT media_id, photo_id FROM faces", null).use { c ->
            while (c.moveToNext()) out.getOrPut(c.getLong(0)) { HashSet(2) } += c.getString(1)
        }
        return out
    }

    fun adoptFaces(photoId: String, mediaId: Long): Boolean {
        if (mediaId <= 0) return false
        val old = readableDatabase.rawQuery("SELECT photo_id FROM faces WHERE media_id = ? AND photo_id != ? LIMIT 1", arrayOf(mediaId.toString(), photoId)).use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        } ?: return false
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("faces", "photo_id = ?", arrayOf(photoId))
            db.delete("face_scanned", "photo_id = ?", arrayOf(photoId))
            db.execSQL("UPDATE faces SET photo_id = ? WHERE photo_id = ?", arrayOf(photoId, old))
            db.execSQL("UPDATE OR REPLACE face_scanned SET photo_id = ? WHERE photo_id = ?", arrayOf(photoId, old))
            db.execSQL("UPDATE OR REPLACE auto_words SET photo_id = ? WHERE photo_id = ?", arrayOf(photoId, old))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return true
    }

    /** Every face on the phone with its fingerprint, in pages (id order), never all in memory at once. */
    fun forEachFace(page: Int = FACE_PAGE, block: (List<Pair<FaceRow, FloatArray>>) -> Unit) {
        var after = 0L
        while (true) {
            val rows = ArrayList<Pair<FaceRow, FloatArray>>(page)
            readableDatabase.rawQuery("SELECT fid, photo_id, media_id, x, y, w, h, person, vec FROM faces WHERE fid > ? ORDER BY fid LIMIT $page", arrayOf(after.toString())).use { c ->
                while (c.moveToNext()) {
                    rows += FaceRow(c.getLong(0), c.getString(1), c.getLong(2), c.getFloat(3), c.getFloat(4), c.getFloat(5), c.getFloat(6), c.getString(7)) to toFloats(c.getBlob(8))
                }
            }
            if (rows.isEmpty()) return
            block(rows)
            after = rows.last().first.fid
            if (rows.size < page) return
        }
    }


    fun rejectFaces(fids: Collection<Long>, person: String) {
        if (fids.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            fids.forEach { fid ->
                refuse(db, fid, person, REFUSED_UNSENT)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /** Up to [limit] fingerprints of faces already named [person], the clearest first. */
    fun personVectors(person: String, limit: Int): List<FloatArray> {
        val out = ArrayList<FloatArray>()
        readableDatabase.rawQuery("SELECT vec FROM faces WHERE person = ? COLLATE NOCASE AND sure = 1 ORDER BY score DESC LIMIT $limit", arrayOf(person)).use { c ->
            while (c.moveToNext()) out += toFloats(c.getBlob(0))
        }
        return out
    }

    /** Every person named for sure, with how many faces carry the name. */
    fun facePeople(): Map<String, Int> {
        val out = LinkedHashMap<String, Int>()
        readableDatabase.rawQuery("SELECT person, COUNT(*) n FROM faces WHERE person IS NOT NULL AND sure = 1 GROUP BY person COLLATE NOCASE ORDER BY n DESC", null).use { c ->
            while (c.moveToNext()) out[c.getString(0)] = c.getInt(1)
        }
        return out
    }

    /**
     * Unnamed faces not refused for [person], in pages (id order), never all in memory at once: the matcher
     * compares each page against the person's fingerprints and keeps only what is close.
     */
    fun forEachOpenFace(person: String, page: Int = FACE_PAGE, block: (List<Pair<FaceRow, FloatArray>>) -> Unit) {
        var after = 0L
        while (true) {
            val rows = ArrayList<Pair<FaceRow, FloatArray>>(page)
            readableDatabase.rawQuery(
                "SELECT f.fid, f.photo_id, f.media_id, f.x, f.y, f.w, f.h, f.vec FROM faces f WHERE f.fid > ? AND f.person IS NULL " +
                    "AND NOT EXISTS (SELECT 1 FROM face_rejects r WHERE r.fid = f.fid AND r.person = ? COLLATE NOCASE) " +
                    "AND NOT EXISTS (SELECT 1 FROM faces o WHERE o.photo_id = f.photo_id AND o.person = ? COLLATE NOCASE) " +
                    // a photo already tagged with the person needs nothing: it is never offered again
                    "AND NOT EXISTS (SELECT 1 FROM doc_words w WHERE w.id = f.photo_id AND w.kind = '$WORD_PERSON' AND w.word = ? COLLATE NOCASE) " +
                    "ORDER BY f.fid LIMIT $page",
                arrayOf(after.toString(), person, person, person),
            ).use { c ->
                while (c.moveToNext()) {
                    rows += FaceRow(c.getLong(0), c.getString(1), c.getLong(2), c.getFloat(3), c.getFloat(4), c.getFloat(5), c.getFloat(6), null) to toFloats(c.getBlob(7))
                }
            }
            if (rows.isEmpty()) return
            block(rows)
            after = rows.last().first.fid
            if (rows.size < page) return
        }
    }

    /** Faces and their read marks of photos no longer on the phone nor in the library (clone or kept hidden in the index). */
    fun dropFacesExcept(keep: Set<String>) {
        val stale = ArrayList<String>()
        readableDatabase.rawQuery("SELECT photo_id FROM face_scanned WHERE photo_id NOT IN (SELECT id FROM parked_docs) AND photo_id NOT IN (SELECT id FROM docs)", null).use { c ->
            while (c.moveToNext()) c.getString(0).let { if (it !in keep) stale += it }
        }
        if (stale.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            stale.chunked(DELETE_BATCH).forEach { batch ->
                val marks = batch.joinToString(",") { "?" }
                val args = batch.toTypedArray()
                db.execSQL("DELETE FROM face_rejects WHERE fid IN (SELECT fid FROM faces WHERE photo_id IN ($marks))", args)
                db.delete("faces", "photo_id IN ($marks)", args)
                db.delete("face_scanned", "photo_id IN ($marks)", args)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    // ---- deletions shared by every device of the index ----

    fun markDeleted(ids: Collection<String>, at: Long, sent: Boolean) {
        if (ids.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            ids.forEach { id ->
                // insert, else keep the later time and a sent mark (older Androids have no upsert)
                db.execSQL("INSERT OR IGNORE INTO deleted (id, at, sent, prompt) VALUES (?, ?, ?, 0)", arrayOf<Any>(id, at, if (sent) 1 else 0))
                db.execSQL("UPDATE deleted SET at = MAX(at, ?), sent = MAX(sent, ?) WHERE id = ?", arrayOf<Any>(at, if (sent) 1 else 0, id))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun unsentDeleted(limit: Int): List<String> {
        val out = ArrayList<String>()
        readableDatabase.rawQuery("SELECT id FROM deleted WHERE sent = 0 LIMIT ?", arrayOf(limit.toString())).use { c -> while (c.moveToNext()) out += c.getString(0) }
        return out
    }

    fun markDeletedSent(ids: Collection<String>) = updateByIds("UPDATE deleted SET sent = 1 WHERE id IN", ids)

    fun setDeletePrompt(ids: Collection<String>, on: Boolean) = updateByIds("UPDATE deleted SET prompt = ${if (on) 1 else 0} WHERE id IN", ids)

    fun promptDeleted(): List<String> {
        val out = ArrayList<String>()
        readableDatabase.rawQuery("SELECT id FROM deleted WHERE prompt = 1", null).use { c -> while (c.moveToNext()) out += c.getString(0) }
        return out
    }

    /** When each of [ids] was deleted, for those that were. */
    fun deletedAmong(ids: Collection<String>): Map<String, Long> {
        val out = HashMap<String, Long>()
        ids.chunked(400).forEach { batch ->
            val marks = batch.joinToString(",") { "?" }
            readableDatabase.rawQuery("SELECT id, at FROM deleted WHERE id IN ($marks)", batch.toTypedArray()).use { c -> while (c.moveToNext()) out[c.getString(0)] = c.getLong(1) }
        }
        return out
    }

    /** Every deleted item and when it was deleted. */
    fun deletedAll(): Map<String, Long> {
        val out = HashMap<String, Long>()
        readableDatabase.rawQuery("SELECT id, at FROM deleted", null).use { c -> while (c.moveToNext()) out[c.getString(0)] = c.getLong(1) }
        return out
    }

    /** A file of that name came back after the deletion: it is a new one, no longer deleted. */
    fun forgetDeleted(ids: Collection<String>) = deleteByIds("deleted", ids)

    /**
     * Deleted items the backend still holds: id and path, for the storage run to remove. Not yet one whose file is a
     * photo of the library that has no backup of its own (moved or renamed): the backend lets go of a file only once
     * it holds it under its new name.
     */
    fun deletedInRemote(limit: Int): List<Remote> {
        val out = ArrayList<Remote>()
        readableDatabase.rawQuery("SELECT r.id, r.device, r.kind, r.bytes, r.path, r.md5, r.at FROM remote r INNER JOIN deleted d ON d.id = r.id WHERE r.bytes NOT IN " +
            "(SELECT size_bytes FROM docs WHERE size_bytes > 0 AND id NOT IN (SELECT id FROM remote) AND id NOT IN (SELECT id FROM deleted)) LIMIT ?", arrayOf(limit.toString())).use { c -> while (c.moveToNext()) out += readRemote(c) }
        return out
    }

    fun removeRemote(ids: Collection<String>) = deleteByIds("remote", ids)

    /** Those of [ids] with an edit or a read still waiting to go up: never overwritten from the index. */
    fun pendingAmong(ids: Collection<String>): Set<String> {
        val out = HashSet<String>()
        ids.chunked(400).forEach { batch ->
            val marks = batch.joinToString(",") { "?" }
            readableDatabase.rawQuery("SELECT id FROM actions WHERE id IN ($marks) UNION SELECT id FROM deleted WHERE id IN ($marks)", (batch + batch).toTypedArray()).use { c -> while (c.moveToNext()) out += c.getString(0) }
        }
        return out
    }

    /** What the backend holds at [path], as the manifests say. */
    fun remoteAt(path: String): List<Remote> {
        val out = ArrayList<Remote>()
        readableDatabase.query("remote", REMOTE_COLUMNS, "path = ?", arrayOf(path), null, null, null).use { c -> while (c.moveToNext()) out += readRemote(c) }
        return out
    }

    /** Photos and clips of different phones listed at one path of the backend with different sizes: one of them was written over. */
    fun remoteOverwritten(): List<Remote> {
        val out = ArrayList<Remote>()
        readableDatabase.rawQuery(
            "SELECT ${REMOTE_COLUMNS.joinToString(", ")} FROM remote WHERE path IN (SELECT path FROM remote WHERE path <> '' AND path NOT LIKE '%.pdf' " +
                "GROUP BY path HAVING COUNT(DISTINCT device) > 1 AND COUNT(DISTINCT bytes) > 1) AND id NOT IN (SELECT id FROM deleted)", null,
        ).use { c -> while (c.moveToNext()) out += readRemote(c) }
        return out
    }

    /** Whether the library has an item, or the first page of a document, of the file [fileId]. */
    fun hasItemOf(fileId: String): Boolean =
        readableDatabase.rawQuery("SELECT 1 FROM docs WHERE id IN (?, ?) LIMIT 1", arrayOf(fileId, com.opensolr.photos.media.MediaScanner.pageId(fileId, 1))).use { it.moveToFirst() }

    fun remotePathInUse(path: String): Boolean =
        readableDatabase.rawQuery("SELECT 1 FROM remote WHERE path = ? AND id NOT IN (SELECT id FROM deleted) LIMIT 1", arrayOf(path)).use { it.moveToFirst() }

    /** Every trace of [ids] on this phone's side, except what the backend holds (the storage run removes that). */
    fun dropDeleted(ids: Collection<String>) {
        removeDocs(ids)
        deleteByIds("parked_docs", ids)
        deleteByIds("cloud", ids)
        deleteByIds("seen", ids)
        deleteByIds("actions", ids)
    }

    private fun updateByIds(sqlPrefix: String, ids: Collection<String>) {
        ids.chunked(400).forEach { batch ->
            writableDatabase.execSQL("$sqlPrefix (" + batch.joinToString(",") { "?" } + ")", batch.toTypedArray())
        }
    }

    fun removeDocs(ids: Collection<String>) {
        deleteByIds("docs", ids)
        deleteByIds("doc_words", ids)
        deleteByIds("set_places", ids)
    }

    data class SetPlace(val id: String, val lat: Double, val lon: Double, val owner: Boolean, val written: Boolean, val synced: Boolean = true)

    fun putSetPlace(place: SetPlace) {
        val values = ContentValues().apply {
            put("id", place.id)
            put("lat", place.lat)
            put("lon", place.lon)
            put("owner", if (place.owner) 1 else 0)
            put("written", if (place.written) 1 else 0)
            put("synced", if (place.synced) 1 else 0)
            put("at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("set_places", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun setPlaces(ids: Collection<String>): Map<String, SetPlace> {
        if (ids.isEmpty()) return emptyMap()
        val out = HashMap<String, SetPlace>()
        ids.chunked(DELETE_BATCH).forEach { batch ->
            val marks = batch.joinToString(",") { "?" }
            readableDatabase.query("set_places", SET_PLACE_COLUMNS, "id IN ($marks)", batch.toTypedArray(), null, null, null).use { c ->
                while (c.moveToNext()) setPlaceOf(c).let { out[it.id] = it }
            }
        }
        return out
    }


    fun markPlacesSynced(ids: Collection<String>) = markPlaces("synced", ids)

    private fun markPlaces(column: String, ids: Collection<String>) {
        if (ids.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            ids.chunked(DELETE_BATCH).forEach { batch ->
                val marks = batch.joinToString(",") { "?" }
                db.execSQL("UPDATE set_places SET $column = 1 WHERE id IN ($marks)", batch.toTypedArray())
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun setPlaceOf(c: android.database.Cursor) =
        SetPlace(c.getString(0), c.getDouble(1), c.getDouble(2), c.getInt(3) == 1, c.getInt(4) == 1, c.getInt(5) == 1)

    fun positionsBetween(from: Long, to: Long): List<Triple<Long, Double, Double>> {
        val out = ArrayList<Triple<Long, Double, Double>>()
        readableDatabase.rawQuery(
            "SELECT d.taken_ms, d.json FROM docs d LEFT JOIN set_places p ON p.id = d.id " +
                "WHERE d.taken_ms BETWEEN ? AND ? AND d.json LIKE '%\"location\"%' AND (p.id IS NULL OR p.owner = 1)",
            arrayOf(from.toString(), to.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                val position = try {
                    com.opensolr.photos.search.parseLatLon(org.json.JSONObject(c.getString(1)).optString("location"))
                } catch (e: Exception) {
                    null
                } ?: continue
                out += Triple(c.getLong(0), position.first, position.second)
            }
        }
        return out
    }

    fun moveDocPlace(id: String, lat: Double, lon: Double) {
        val json = readableDatabase.query("docs", arrayOf("json"), "id = ?", arrayOf(id), null, null, null, "1").use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getString(0) else null
        } ?: return
        val updated = try {
            org.json.JSONObject(json).apply {
                put("location", String.format(java.util.Locale.US, "%.6f,%.6f", lat, lon))
                put("has_location", true)
                PLACE_NAME_FIELDS.forEach { remove(it) }
                remove("altitude")
            }.toString()
        } catch (e: Exception) {
            return
        }
        writableDatabase.execSQL("UPDATE docs SET json = ?, city = NULL, region = NULL, country = NULL WHERE id = ?", arrayOf<Any>(updated, id))
    }

    private fun deleteByIds(table: String, ids: Collection<String>, column: String) {
        if (ids.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            ids.chunked(DELETE_BATCH).forEach { batch ->
                db.delete(table, "$column IN (${batch.joinToString(",") { "?" }})", batch.toTypedArray())
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun deleteByIds(table: String, ids: Collection<String>) {
        if (ids.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            ids.chunked(DELETE_BATCH).forEach { batch ->
                val marks = batch.joinToString(",") { "?" }
                db.delete(table, "id IN ($marks)", batch.toTypedArray())
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun clearDocs() {
        writableDatabase.delete("docs", null, null)
        writableDatabase.delete("incoming", null, null)
        writableDatabase.delete("doc_words", null, null)
        writableDatabase.delete("actions", null, null)
        writableDatabase.delete("parked_docs", null, null)
        writableDatabase.delete("parked_words", null, null)
    }

    fun wordCounts(): Triple<Map<String, Int>, Map<String, Int>, Map<String, Int>> {
        val tags = HashMap<String, Int>()
        val persons = HashMap<String, Int>()
        val meanings = HashMap<String, Int>()
        // the third kind is the model's labels: meaning is one sentence now, never a list of words
        readableDatabase.rawQuery("SELECT kind, word, COUNT(*) FROM doc_words WHERE kind IN ('$WORD_TAG','$WORD_PERSON','$WORD_LABEL') GROUP BY kind, word", null).use { c ->
            while (c.moveToNext()) {
                val into = when (c.getString(0)) {
                    WORD_TAG -> tags
                    WORD_PERSON -> persons
                    else -> meanings
                }
                into[c.getString(1)] = c.getInt(2)
            }
        }
        return Triple(tags, persons, meanings)
    }

    fun libraryStats(): LibraryStats {
        val db = readableDatabase
        var total = 0
        var bytes = 0L
        var tagged = 0
        var withPeople = 0
        var withPlace = 0
        var withText = 0
        db.rawQuery(
            "SELECT COUNT(*), COALESCE(SUM(size_bytes), 0), " +
                "COALESCE(SUM(tags_json IS NOT NULL AND tags_json NOT IN ('', '[]')), 0), " +
                "COALESCE(SUM(persons_json IS NOT NULL AND persons_json NOT IN ('', '[]')), 0), " +
                "COALESCE(SUM(COALESCE(city, '') != '' OR COALESCE(country, '') != ''), 0), " +
                "COALESCE(SUM(COALESCE(ocr, '') != ''), 0) FROM docs",
            null,
        ).use { c ->
            if (c.moveToFirst()) {
                total = c.getInt(0)
                bytes = c.getLong(1)
                tagged = c.getInt(2)
                withPeople = c.getInt(3)
                withPlace = c.getInt(4)
                withText = c.getInt(5)
            }
        }
        // what the library holds by kind: clips, PDF documents (a file once, whatever its pages) and their pages
        var clips = 0
        var pdfPages = 0
        var pdfDocs = 0
        db.rawQuery(
            "SELECT COALESCE(SUM(json LIKE '%\"kind_s\":\"video\"%'), 0), COALESCE(SUM(json LIKE '%\"kind_s\":\"pdf_page\"%'), 0), " +
                "COUNT(DISTINCT CASE WHEN json LIKE '%\"kind_s\":\"pdf_page\"%' THEN COALESCE(NULLIF(substr(json, instr(json, '\"parent_s\":\"') + 12, 32), ''), path) END) FROM docs",
            null,
        ).use { c ->
            if (c.moveToFirst()) {
                clips = c.getInt(0)
                pdfPages = c.getInt(1)
                pdfDocs = c.getInt(2)
            }
        }
        // a PDF's bytes once, not once per page
        db.rawQuery(
            "SELECT COALESCE(SUM(size_bytes), 0) FROM docs WHERE json LIKE '%\"kind_s\":\"pdf_page\"%' AND json NOT LIKE '%\"page_i\":1,%' AND json NOT LIKE '%\"page_i\":1}%'",
            null,
        ).use { c -> if (c.moveToFirst()) bytes -= c.getLong(0) }

        val unread = db.rawQuery(
            "SELECT COUNT(*) FROM docs WHERE meaning IS NULL OR meaning = '' OR embed_model IS NULL OR embed_model = ''",
            null,
        ).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }

        val years = HashMap<String, Int>()
        val months = IntArray(12)
        val weekdays = IntArray(7)
        val hours = IntArray(24)
        var dated = 0
        db.rawQuery(
            "SELECT strftime('%Y', taken_ms / 1000, 'unixepoch'), " +
                "strftime('%m', taken_ms / 1000, 'unixepoch', 'localtime'), " +
                "strftime('%w', taken_ms / 1000, 'unixepoch', 'localtime'), " +
                "strftime('%H', taken_ms / 1000, 'unixepoch', 'localtime'), COUNT(*) " +
                "FROM docs WHERE taken_ms != 0 GROUP BY 1, 2, 3, 4",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                val n = c.getInt(4)
                dated += n
                c.getString(0)?.let { years[it] = (years[it] ?: 0) + n }
                c.getString(1)?.toIntOrNull()?.takeIf { it in 1..12 }?.let { months[it - 1] += n }
                c.getString(2)?.toIntOrNull()?.takeIf { it in 0..6 }?.let { weekdays[it] += n }
                c.getString(3)?.toIntOrNull()?.takeIf { it in 0..23 }?.let { hours[it] += n }
            }
        }

        val people = ArrayList<StatRow>()
        val tags = ArrayList<StatRow>()
        val things = ArrayList<StatRow>()
        db.rawQuery(
            "SELECT kind, word, COUNT(*) FROM doc_words WHERE kind IN ('$WORD_TAG', '$WORD_PERSON', '$WORD_LABEL') GROUP BY kind, word",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                val word = c.getString(1)
                val n = c.getInt(2)
                when (c.getString(0)) {
                    WORD_PERSON -> people += StatRow(word, n, "persons_ss", word)
                    WORD_TAG -> tags += StatRow(word, n, "custom_tags", word)
                    WORD_LABEL -> things += StatRow(word, n, "labels", word)
                }
            }
        }

        val countries = HashMap<String, Int>()
        val cities = ArrayList<StatRow>()
        db.rawQuery(
            "SELECT country, city, COUNT(*) FROM docs WHERE COALESCE(country, '') != '' OR COALESCE(city, '') != '' GROUP BY country, city",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                val country = c.getString(0)?.trim()?.ifBlank { null }
                val city = c.getString(1)?.trim()?.ifBlank { null }
                val n = c.getInt(2)
                if (country != null) countries[country] = (countries[country] ?: 0) + n
                if (city != null) cities += StatRow(if (country != null) "$city, $country" else city, n, "city", city)
            }
        }

        val cameras = ArrayList<StatRow>()
        db.rawQuery(
            "SELECT camera_model, camera, COUNT(*) FROM docs WHERE COALESCE(camera_model, '') != '' GROUP BY camera_model, camera",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                val model = c.getString(0)
                cameras += StatRow(c.getString(1)?.ifBlank { null } ?: model, c.getInt(2), "camera_model", model)
            }
        }

        val byCount = compareByDescending<StatRow> { it.count }.thenBy { it.label.lowercase() }
        return LibraryStats(
            total = total,
            bytes = bytes,
            photos = (total - clips - pdfPages).coerceAtLeast(0),
            clips = clips,
            pdfDocs = pdfDocs,
            pdfPages = pdfPages,
            tagged = tagged,
            withPeople = withPeople,
            withPlace = withPlace,
            withText = withText,
            unread = unread,
            undated = (total - dated).coerceAtLeast(0),
            years = years.entries.sortedByDescending { it.key }.map { StatRow(it.key, it.value, "year", it.key) },
            months = months,
            weekdays = weekdays,
            hours = hours,
            people = people.sortedWith(byCount),
            tags = tags.sortedWith(byCount),
            things = things.sortedWith(byCount),
            countries = countries.entries.map { StatRow(it.key, it.value, "country", it.key) }.sortedWith(byCount),
            cities = cities.sortedWith(byCount),
            cameras = cameras.sortedWith(byCount),
        )
    }

    fun wordCountsOf(ids: Collection<String>): Pair<Map<String, Int>, Map<String, Int>> {
        val tags = HashMap<String, Int>()
        val persons = HashMap<String, Int>()
        ids.chunked(400).forEach { batch ->
            val marks = batch.joinToString(",") { "?" }
            val args = batch.toTypedArray()
            readableDatabase.rawQuery(
                "SELECT kind, word, COUNT(*) FROM doc_words WHERE kind IN ('$WORD_TAG','$WORD_PERSON') AND id IN ($marks) GROUP BY kind, word",
                args,
            ).use { c ->
                while (c.moveToNext()) {
                    val into = if (c.getString(0) == WORD_TAG) tags else persons
                    into[c.getString(1)] = (into[c.getString(1)] ?: 0) + c.getInt(2)
                }
            }
        }
        return tags to persons
    }

    /** [what]: the owner's words or faces changed here, added to what already waits on this photo. */
    fun queueAction(id: String, kind: String, what: Int = 0) {
        val winner = winningAction(actionOf(id), kind)
        val values = ContentValues().apply {
            put("id", id)
            put("kind", winner)
            put("at", System.currentTimeMillis())
            put("what", what or changesOf(id))
        }
        writableDatabase.insertWithOnConflict("actions", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun <T> inTransaction(work: () -> T): T {
        writableDatabase.beginTransaction()
        return try {
            val result = work()
            writableDatabase.setTransactionSuccessful()
            result
        } finally {
            writableDatabase.endTransaction()
        }
    }

    fun queueActions(ids: Collection<String>, kind: String, what: Int = 0) {
        if (ids.isEmpty()) return
        val current = HashMap<String, Pair<String, Int>>()
        readableDatabase.query("actions", arrayOf("id", "kind", "what"), null, null, null, null, null).use { c ->
            while (c.moveToNext()) current[c.getString(0)] = c.getString(1) to c.getInt(2)
        }
        val now = System.currentTimeMillis()
        val db = writableDatabase
        db.beginTransaction()
        try {

            db.compileStatement("INSERT OR REPLACE INTO actions (id, kind, at, what) VALUES (?, ?, ?, ?)").use { statement ->
                ids.forEach { id ->
                    statement.clearBindings()
                    statement.bindString(1, id)
                    statement.bindString(2, winningAction(current[id]?.first, kind))
                    statement.bindLong(3, now)
                    statement.bindLong(4, (what or (current[id]?.second ?: 0)).toLong())
                    statement.executeInsert()
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun winningAction(current: String?, incoming: String): String = when {
        current == null -> incoming
        current == ACTION_DELETE || incoming == ACTION_DELETE -> ACTION_DELETE
        current == ACTION_INDEX || incoming == ACTION_INDEX -> ACTION_INDEX
        else -> incoming
    }

    fun actionOf(id: String): String? {
        readableDatabase.query("actions", arrayOf("kind"), "id = ?", arrayOf(id), null, null, null, "1").use { c ->
            return if (c.moveToFirst()) c.getString(0) else null
        }
    }

    /** What the owner changed on [id] that is still to go up. */
    fun changesOf(id: String): Int =
        readableDatabase.query("actions", arrayOf("what"), "id = ?", arrayOf(id), null, null, null, "1").use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }

    /** [id] was written as it stood at [since]: nothing waits on it any more, except what the owner changed after that. */
    fun settleAction(id: String, since: Long) {
        val db = writableDatabase
        db.execSQL("DELETE FROM actions WHERE id = ? AND at < ?", arrayOf<Any>(id, since))
        val left = "kind = '$ACTION_INDEX' AND id = ?"
        db.execSQL("UPDATE actions SET kind = '$ACTION_WORDS' WHERE $left AND (what != 0 OR id IN (SELECT id FROM set_places WHERE synced = 0))", arrayOf(id))
        db.execSQL("DELETE FROM actions WHERE $left", arrayOf(id))
    }

    fun actions(kind: String, limit: Int = 100000): List<String> {
        val out = ArrayList<String>()
        readableDatabase.query("actions", arrayOf("id"), "kind = ?", arrayOf(kind), null, null, "at ASC", limit.toString()).use { c ->
            while (c.moveToNext()) out += c.getString(0)
        }
        return out
    }

    /** Photos whose words, place or faces wait to be sent, each with when that was asked for last, the oldest first. */
    fun waitingWords(): Map<String, Long> {
        val out = LinkedHashMap<String, Long>()
        readableDatabase.query("actions", arrayOf("id", "at"), "kind = ?", arrayOf(ACTION_WORDS), null, null, "at ASC").use { c -> while (c.moveToNext()) out[c.getString(0)] = c.getLong(1) }
        return out
    }

    fun actionCount(): Int =
        readableDatabase.rawQuery("SELECT COUNT(*) FROM actions", null).use { if (it.moveToFirst()) it.getInt(0) else 0 }

    fun clearActions(ids: Collection<String>) {
        deleteByIds("actions", ids)
    }

    /**
     * Stop: what stands in the queue only to be read again leaves it. A photo the index does not hold yet stays,
     * and one whose words or place the owner changed since it was last written keeps those to send.
     */
    fun dropRereads() = inTransaction {
        val known = "kind = '$ACTION_INDEX' AND id IN (SELECT id FROM docs WHERE json IS NOT NULL)"
        writableDatabase.execSQL(
            "UPDATE actions SET kind = '$ACTION_WORDS' WHERE $known AND (what != 0 OR id IN (SELECT id FROM set_places WHERE synced = 0))"
        )
        writableDatabase.execSQL("DELETE FROM actions WHERE $known")
    }

    private fun labelsOf(doc: org.json.JSONObject): List<String> =
        doc.optJSONArray("labels")?.let { a -> (0 until a.length()).map { a.optString(it).trim() } }?.filter { it.isNotEmpty() }?.distinct() ?: emptyList()

    private fun jsonWords(json: String?): List<String> {
        if (json.isNullOrEmpty()) return emptyList()
        return try {
            org.json.JSONArray(json).let { a -> (0 until a.length()).map { a.getString(it) } }.filter { it.isNotBlank() }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun readDoc(c: android.database.Cursor) = Doc(
        id = c.getString(0),
        sizeBytes = c.getLong(1),
        indexedAt = c.getLong(2),
        takenAt = if (c.isNull(3)) null else c.getString(3),
        tags = jsonWords(c.getString(4)),
        persons = jsonWords(c.getString(5)),
        meaning = if (c.isNull(6)) null else c.getString(6),
        ocr = if (c.isNull(7)) null else c.getString(7),
        city = if (c.isNull(8)) null else c.getString(8),
        country = if (c.isNull(9)) null else c.getString(9),
        json = if (c.isNull(10)) null else c.getString(10),
        modified = c.getLong(11),
        embedModel = if (c.isNull(12)) null else c.getString(12),
        fileHash = if (c.isNull(13)) null else c.getString(13),
        region = if (c.isNull(14)) null else c.getString(14),
        folder = if (c.isNull(15)) null else c.getString(15),
        camera = if (c.isNull(16)) null else c.getString(16),
        cameraModel = if (c.isNull(17)) null else c.getString(17),
    )

    data class Edits(val tags: List<String>, val meaning: String?, val persons: List<String>? = null)

    fun editedIds(): Set<String> {
        val out = HashSet<String>()
        readableDatabase.query("edits", arrayOf("id"), null, null, null, null, null).use { c ->
            while (c.moveToNext()) out += c.getString(0)
        }
        return out
    }

    fun getEdits(id: String): Edits? {
        readableDatabase.query("edits", EDIT_COLUMNS, "id = ?", arrayOf(id), null, null, null, "1").use { cursor ->
            if (!cursor.moveToFirst()) return null
            return readEdits(cursor)
        }
    }

    fun putEdits(id: String, edits: Edits) {
        // The row is kept even when everything in it is empty: an empty tag list is the owner
        // saying the photo has no tags, and dropping the row would let the old ones come back
        // from the index at the next write.
        val values = ContentValues().apply {
            put("id", id)
            put("tags_json", org.json.JSONArray(edits.tags).toString())
            if (edits.meaning == null) putNull("meaning") else put("meaning", edits.meaning)
            if (edits.persons == null) putNull("persons_json") else put("persons_json", org.json.JSONArray(edits.persons).toString())
            put("updated", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("edits", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    /** The owner's words of [id] as the index has them now, except what still waits here ([waiting]). */
    fun settleEdits(id: String, tags: List<String>, persons: List<String>, meaning: String?, waiting: Int) {
        val had = getEdits(id) ?: return
        val now = Edits(
            if (waiting and TAGS != 0) had.tags else tags,
            if (waiting and MEANING != 0 || had.meaning.isNullOrEmpty() || meaning.isNullOrBlank()) had.meaning else meaning,
            if (waiting and PERSONS != 0 || had.persons == null) had.persons else persons,
        )
        if (now != had) putEdits(id, now)
    }

    private fun readEdits(cursor: android.database.Cursor, offset: Int = 0): Edits {
        val array = org.json.JSONArray(cursor.getString(offset))
        val tags = (0 until array.length()).map { array.getString(it) }
        val persons = if (cursor.isNull(offset + 2)) null else org.json.JSONArray(cursor.getString(offset + 2)).let { a -> (0 until a.length()).map { a.getString(it) } }
        return Edits(tags, if (cursor.isNull(offset + 1)) null else cursor.getString(offset + 1), persons)
    }

    fun has(id: String): Boolean {
        readableDatabase.query("photos", arrayOf("id"), "id = ?", arrayOf(id), null, null, null, "1").use { return it.moveToFirst() }
    }

    fun getPlace(key: String): String? {
        readableDatabase.query("places", arrayOf("place_json"), "key = ?", arrayOf(key), null, null, null, "1").use { cursor ->
            return if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }

    fun putPlace(key: String, placeJson: String) {
        val values = ContentValues().apply {
            put("key", key)
            put("place_json", placeJson)
        }
        writableDatabase.insertWithOnConflict("places", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun get(id: String, sizeBytes: Long, modified: Long): Entry? {
        readableDatabase.query(
            "photos", arrayOf("doc_json", "vector"),
            "id = ? AND size_bytes = ? AND modified = ?",
            arrayOf(id, sizeBytes.toString(), modified.toString()),
            null, null, null, "1"
        ).use { cursor ->
            if (!cursor.moveToFirst()) return null
            val blob = if (cursor.isNull(1)) null else cursor.getBlob(1)
            return Entry(cursor.getString(0), blob?.let { toFloats(it) })
        }
    }

    fun allStamps(): Map<String, Stamp> {
        val out = HashMap<String, Stamp>()
        readableDatabase.query("photos", arrayOf("id", "size_bytes", "modified"), null, null, null, null, null).use { cursor ->
            while (cursor.moveToNext()) out[cursor.getString(0)] = Stamp(cursor.getLong(1), cursor.getLong(2))
        }
        return out
    }

    data class Stamp(val sizeBytes: Long, val modified: Long)

    fun getLatest(id: String): Entry? {
        readableDatabase.query("photos", arrayOf("doc_json", "vector"), "id = ?", arrayOf(id), null, null, null, "1").use { cursor ->
            if (!cursor.moveToFirst()) return null
            val blob = if (cursor.isNull(1)) null else cursor.getBlob(1)
            return Entry(cursor.getString(0), blob?.let { toFloats(it) })
        }
    }

    fun isStale(id: String, sizeBytes: Long, modified: Long): Boolean {
        readableDatabase.query("photos", arrayOf("size_bytes", "modified"), "id = ?", arrayOf(id), null, null, null, "1").use { cursor ->
            if (!cursor.moveToFirst()) return false
            return cursor.getLong(0) != sizeBytes || cursor.getLong(1) != modified
        }
    }

    fun put(id: String, sizeBytes: Long, modified: Long, docJson: String, vector: FloatArray?) {
        val values = ContentValues().apply {
            put("id", id)
            put("size_bytes", sizeBytes)
            put("modified", modified)
            put("doc_json", docJson)
            if (vector == null) putNull("vector") else put("vector", toBytes(vector))
        }
        writableDatabase.insertWithOnConflict("photos", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun removeAllExcept(keep: Set<String>) {
        val stale = mutableListOf<String>()
        readableDatabase.query("photos", arrayOf("id"), null, null, null, null, null).use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getString(0)
                if (id !in keep) stale += id
            }
        }
        if (stale.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            stale.forEach { db.delete("photos", "id = ?", arrayOf(it)) }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun clear() {

        writableDatabase.delete("photos", null, null)
        writableDatabase.delete("places", null, null)
        writableDatabase.delete("word_retries", null, null)
        writableDatabase.delete("skipped", null, null)
        writableDatabase.delete("incoming", null, null)
    }

    private fun toBytes(vector: FloatArray): ByteArray {
        val buffer = ByteBuffer.allocate(vector.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        vector.forEach { buffer.putFloat(it) }
        return buffer.array()
    }

    private fun toFloats(bytes: ByteArray): FloatArray {
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        return FloatArray(bytes.size / 4) { buffer.getFloat() }
    }

    companion object {
        private const val NAME = "photo_cache.db"
        private const val VERSION = 40

        @Volatile private var shared: PhotoCache? = null

        fun of(context: Context): PhotoCache = shared ?: synchronized(this) {
            shared ?: PhotoCache(context.applicationContext).also { shared = it }
        }

        private val READ_MARKS = setOf("manifests_read_at", "manifest_sizes", "deleted_checked", "clone_complete", "folder_stamp")

        private const val SET_PLACES_TABLE = "CREATE TABLE IF NOT EXISTS set_places (id TEXT PRIMARY KEY NOT NULL, lat REAL NOT NULL, lon REAL NOT NULL, owner INTEGER NOT NULL, written INTEGER NOT NULL, at INTEGER NOT NULL, synced INTEGER NOT NULL DEFAULT 1)"
        private val SET_PLACE_COLUMNS = arrayOf("id", "lat", "lon", "owner", "written", "synced")

        private val PLACE_NAME_FIELDS = listOf("city", "region", "province", "community", "country", "country_code", "street_s", "postal_code_s")

        private const val DOCS_TABLE = "CREATE TABLE IF NOT EXISTS docs (id TEXT PRIMARY KEY NOT NULL, size_bytes INTEGER NOT NULL, indexed_at INTEGER NOT NULL, taken_at TEXT, tags_json TEXT, persons_json TEXT, meaning TEXT, ocr TEXT, city TEXT, country TEXT, json TEXT, modified INTEGER NOT NULL DEFAULT 0, taken_ms INTEGER NOT NULL DEFAULT 0, embed_model TEXT, file_hash TEXT, region TEXT, folder TEXT, camera TEXT, camera_model TEXT, media_id INTEGER NOT NULL DEFAULT 0, path TEXT)"

        // One shape for the space-saver reads: in the backend, still here with a file of its own, not already
        // a 720 px copy, and a photo (the kind is in the document the index holds).
        private const val SPACE_SAVER_WHERE =
            "FROM docs d INNER JOIN remote r ON r.id = d.id " +
                "WHERE d.size_bytes > 0 AND d.id NOT IN (SELECT id FROM cloud) " +
                "AND d.id NOT IN (SELECT id FROM deleted) " +
                "AND IFNULL(d.json, '') NOT LIKE '%\"kind_s\":\"video\"%' AND IFNULL(d.json, '') NOT LIKE '%\"kind_s\":\"pdf_page\"%'"

        private const val SPACE_SAVER_COUNT = "SELECT COUNT(*), COALESCE(SUM(d.size_bytes), 0) $SPACE_SAVER_WHERE AND d.id IN (?IDS?)"

        private const val SPACE_SAVER_IDS = "SELECT d.id, d.taken_ms $SPACE_SAVER_WHERE AND d.id IN (?IDS?)"

        private const val SPACE_SAVER_SOME = "SELECT d.id $SPACE_SAVER_WHERE AND d.id IN (?IDS?)"

        // the pages of PDFs alone, so counting a PDF once never reads the whole library
        private const val IS_PDF_PAGE = "instr(json, '\"kind_s\":\"pdf_page\"') > 0"
        private const val DOCS_PDF_INDEX = "CREATE INDEX IF NOT EXISTS docs_pdf_pages ON docs (id) WHERE $IS_PDF_PAGE"

        /** The PDF a page belongs to; the page itself when its document does not say. */
        private const val PDF_OF_PAGE = "COALESCE(NULLIF(CASE WHEN instr(json, '\"parent_s\":\"') > 0 THEN substr(json, instr(json, '\"parent_s\":\"') + 12, 32) END, ''), id)"

        private const val DOCS_TAKEN_INDEX = "CREATE INDEX IF NOT EXISTS docs_taken_ms ON docs (taken_ms)"

        private const val DOCS_INDEXED_INDEX = "CREATE INDEX IF NOT EXISTS docs_indexed_at ON docs (indexed_at)"

        private const val DOCS_STAMP_INDEX = "CREATE INDEX IF NOT EXISTS docs_stamp ON docs (id, size_bytes, modified)"

        private const val ACTIONS_KIND_INDEX = "CREATE INDEX IF NOT EXISTS actions_kind_at ON actions (kind, at)"

        private const val DOCS_WORDLESS_INDEX = "CREATE INDEX IF NOT EXISTS docs_wordless ON docs (id) WHERE meaning IS NULL OR meaning = '' OR embed_model IS NULL OR embed_model = ''"

        private const val WORDS_TABLE = "CREATE TABLE IF NOT EXISTS doc_words (id TEXT NOT NULL, kind TEXT NOT NULL, word TEXT NOT NULL, PRIMARY KEY (id, kind, word))"
        private const val WORDS_INDEX = "CREATE INDEX IF NOT EXISTS doc_words_kind ON doc_words (kind, word)"

        const val WORD_TAG = "tag"
        const val WORD_PERSON = "person"
        const val WORD_MEANING = "meaning"

        const val WORD_LABEL = "label"

        private const val DOCS_CAMERA_INDEX = "CREATE INDEX IF NOT EXISTS docs_camera ON docs (camera_model, camera)"

        private const val DOCS_PLACE_INDEX = "CREATE INDEX IF NOT EXISTS docs_place ON docs (country, city)"

        private const val ACTIONS_TABLE = "CREATE TABLE IF NOT EXISTS actions (id TEXT PRIMARY KEY NOT NULL, kind TEXT NOT NULL, at INTEGER NOT NULL, what INTEGER NOT NULL DEFAULT 0)"

        /** What the owner changed on a waiting photo: only that travels, the rest is as the index has it. */
        const val TAGS = 1
        const val PERSONS = 2
        const val MEANING = 4
        const val FACES = 8
        const val EVERYTHING = TAGS or PERSONS or MEANING or FACES

        const val ACTION_INDEX = "index"

        const val ACTION_WORDS = "words"

        const val ACTION_DELETE = "delete"

        private val DOC_COLUMNS = arrayOf("id", "size_bytes", "indexed_at", "taken_at", "tags_json", "persons_json", "meaning", "ocr", "city", "country", "json", "modified", "embed_model", "file_hash", "region", "folder", "camera", "camera_model")

        private const val MIGRATION_PAGE = 500

        private const val DELETE_BATCH = 400
        private val EDIT_COLUMNS = arrayOf("tags_json", "meaning", "persons_json")
        private const val EDITS_TABLE = "CREATE TABLE IF NOT EXISTS edits (id TEXT PRIMARY KEY NOT NULL, tags_json TEXT NOT NULL, meaning TEXT, updated INTEGER NOT NULL, persons_json TEXT, pending INTEGER NOT NULL DEFAULT 0, tags_mode TEXT, persons_mode TEXT)"
        private const val SKIPPED_TABLE = "CREATE TABLE IF NOT EXISTS skipped (id TEXT PRIMARY KEY NOT NULL, size_bytes INTEGER NOT NULL, media_id INTEGER NOT NULL, path TEXT NOT NULL, folder TEXT NOT NULL, file_name TEXT NOT NULL, mime TEXT NOT NULL, taken_ms INTEGER NOT NULL, reason TEXT NOT NULL, at INTEGER NOT NULL)"
        private const val INCOMING_TABLE = "CREATE TABLE IF NOT EXISTS incoming (id TEXT PRIMARY KEY NOT NULL, media_id INTEGER NOT NULL, path TEXT NOT NULL, folder TEXT NOT NULL, file_name TEXT NOT NULL, mime TEXT NOT NULL, size_bytes INTEGER NOT NULL, taken_ms INTEGER NOT NULL, width INTEGER NOT NULL, height INTEGER NOT NULL, at INTEGER NOT NULL, kind TEXT NOT NULL DEFAULT '', duration_ms INTEGER NOT NULL DEFAULT 0, page INTEGER NOT NULL DEFAULT 0, pages INTEGER NOT NULL DEFAULT 0, parent TEXT NOT NULL DEFAULT '')"
        private const val INCOMING_TAKEN_INDEX = "CREATE INDEX IF NOT EXISTS incoming_taken_ms ON incoming (taken_ms)"
        private const val INCOMING_COLUMNS = "id, media_id, path, folder, file_name, mime, size_bytes, taken_ms, width, height, kind, duration_ms, page, pages, parent"
        private const val INCOMING_TAKEN = "SELECT taken_ms FROM incoming WHERE taken_ms > 0 AND id NOT IN (SELECT id FROM docs)"
        private const val PARKED_DOCS_TABLE = "CREATE TABLE IF NOT EXISTS parked_docs (id TEXT PRIMARY KEY NOT NULL, size_bytes INTEGER NOT NULL, indexed_at INTEGER NOT NULL, taken_at TEXT, tags_json TEXT, persons_json TEXT, meaning TEXT, ocr TEXT, city TEXT, country TEXT, json TEXT, modified INTEGER NOT NULL DEFAULT 0, taken_ms INTEGER NOT NULL DEFAULT 0, embed_model TEXT, file_hash TEXT, region TEXT, folder TEXT, camera TEXT, camera_model TEXT)"
        private const val PARKED_WORDS_TABLE = "CREATE TABLE IF NOT EXISTS parked_words (id TEXT NOT NULL, kind TEXT NOT NULL, word TEXT NOT NULL, PRIMARY KEY (id, kind, word))"
        private const val PARKED_COLUMNS = "id, size_bytes, indexed_at, taken_at, tags_json, persons_json, meaning, ocr, city, country, json, modified, taken_ms, embed_model, file_hash, region, folder, camera, camera_model"
        private const val FACES_TABLE = "CREATE TABLE IF NOT EXISTS faces (fid INTEGER PRIMARY KEY AUTOINCREMENT, photo_id TEXT NOT NULL, media_id INTEGER NOT NULL, x REAL NOT NULL, y REAL NOT NULL, w REAL NOT NULL, h REAL NOT NULL, score REAL NOT NULL, vec BLOB NOT NULL, person TEXT, sure INTEGER NOT NULL DEFAULT 1, how INTEGER NOT NULL DEFAULT 0)"
        private const val FACE_REJECTS_TABLE = "CREATE TABLE IF NOT EXISTS face_rejects (fid INTEGER NOT NULL, person TEXT NOT NULL COLLATE NOCASE, sent INTEGER NOT NULL DEFAULT 0, PRIMARY KEY (fid, person))"
        /** Where a refusal is: only on this phone and still to go up, in the index, or drawn here from a name gone elsewhere. */
        private const val REFUSED_UNSENT = 0
        private const val REFUSED_SENT = 1
        private const val REFUSED_HERE = 2
        private const val FACE_SCANNED_TABLE = "CREATE TABLE IF NOT EXISTS face_scanned (photo_id TEXT PRIMARY KEY NOT NULL, size_bytes INTEGER NOT NULL, faces INTEGER NOT NULL)"
        /** People the matcher put on photos by itself: taken off again when the people are learned anew. */
        private const val AUTO_WORDS_TABLE = "CREATE TABLE IF NOT EXISTS auto_words (photo_id TEXT NOT NULL, person TEXT NOT NULL COLLATE NOCASE, PRIMARY KEY (photo_id, person))"
        private const val FACE_PAGE = 2000
        /** Keys the server's answers carry beside a document: never part of the document itself. */
        val ANSWER_KEYS = listOf("status", "msg", "words", "place", "error", "results", "charged", "score", "_version_")
        const val HOW_OWNER = 0
        const val HOW_LEARNED = 1
        const val HOW_AUTO = 2
        private const val WORD_RETRIES_TABLE = "CREATE TABLE IF NOT EXISTS word_retries (id TEXT PRIMARY KEY NOT NULL, attempts INTEGER NOT NULL, next_at INTEGER NOT NULL)"
        private const val REMOTE_TABLE = "CREATE TABLE IF NOT EXISTS remote (id TEXT PRIMARY KEY NOT NULL, device TEXT NOT NULL, kind TEXT NOT NULL, bytes INTEGER NOT NULL, path TEXT NOT NULL, md5 TEXT, at INTEGER NOT NULL, modified INTEGER NOT NULL DEFAULT 0)"
        private const val REMOTE_DEVICE_INDEX = "CREATE INDEX IF NOT EXISTS remote_device ON remote (device, at)"
        private const val REMOTE_PATH_INDEX = "CREATE INDEX IF NOT EXISTS remote_path ON remote (path)"
        private val REMOTE_COLUMNS = arrayOf("id", "device", "kind", "bytes", "path", "md5", "at", "modified")
        private const val CLOUD_TABLE = "CREATE TABLE IF NOT EXISTS cloud (id TEXT PRIMARY KEY NOT NULL, bytes INTEGER NOT NULL, at INTEGER NOT NULL)"
        private const val ALIASES_TABLE = "CREATE TABLE IF NOT EXISTS aliases (alias_id TEXT PRIMARY KEY NOT NULL, id TEXT NOT NULL)"
        /** Backed-up items whose original is on this phone although the index no longer lists them. */
        private const val PLACED_TABLE = "CREATE TABLE IF NOT EXISTS placed (id TEXT PRIMARY KEY NOT NULL)"
        /** What the backend has and this phone has no original of: held as a 720 px copy, or not at all. */
        private const val STILL_OUT = "r.id NOT IN (SELECT id FROM deleted) AND (r.id IN (SELECT id FROM cloud) OR " +
            "(r.id NOT IN (SELECT id FROM docs) AND r.id NOT IN (SELECT id FROM parked_docs) AND r.id NOT IN (SELECT id FROM placed)))"
        private const val SEEN_TABLE = "CREATE TABLE IF NOT EXISTS seen (id TEXT PRIMARY KEY NOT NULL)"
        // items deleted on any device of the index: when (ms), whether the account was told, whether this phone must still ask to remove its file
        private const val DELETED_TABLE = "CREATE TABLE IF NOT EXISTS deleted (id TEXT PRIMARY KEY NOT NULL, at INTEGER NOT NULL, sent INTEGER NOT NULL DEFAULT 0, prompt INTEGER NOT NULL DEFAULT 0)"
        private const val PDF_PAGES_TABLE = "CREATE TABLE IF NOT EXISTS pdf_pages (id TEXT PRIMARY KEY NOT NULL, size_bytes INTEGER NOT NULL, pages INTEGER NOT NULL)"
    }
}
