package com.opensolr.photos.net

import com.opensolr.photos.R
import com.opensolr.photos.AppText
import android.util.Base64
import com.opensolr.photos.auth.AuthFlow
import com.opensolr.photos.data.AccountLimits
import com.opensolr.photos.data.IndexConnection
import com.opensolr.photos.data.Session
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import okio.source
import org.json.JSONArray
import org.json.JSONObject
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

data class ClipResult(val text: String, val labels: List<String>, val model: String)

data class IngestItem(
    val photo: com.opensolr.photos.media.LocalPhoto, val jpeg: ByteArray, val tags: List<String>?, val meaning: String?, val fileHash: String? = null,
    val persons: List<String> = emptyList(), val resetWording: Boolean = false,
    /** Which of the words are the owner's own current list on this phone (they replace the index's); the rest came from the file and are added to it. */
    val ownerTags: Boolean = false, val ownerPersons: Boolean = false, val ownerMeaning: Boolean = false,
    /** The faces as the index keeps them (FaceStore), and the md5 of the picture's pixels alone. */
    val faces: String? = null, val pixelHash: String? = null,
    /** The phone could not decode the picture: the server indexes the file by its facts and reads nothing. */
    val noRead: Boolean = false,
    /** The printed text was read on this phone ([ocrText], "" when there was none): the server does not read it again. */
    val ocrPhone: Boolean = false, val ocrText: String = "",
    /** Of a PDF page read here: the text is the file's own, or how much of what was seen on it was read. */
    val textLayer: Boolean = false, val ocrSure: Float = 0f,
)

/** What the owner put on a page by hand, as [IngestItem] carries it for a photo. */
data class PageWords(
    val tags: List<String>?, val persons: List<String>?, val meaning: String?, val resetWording: Boolean,
    val ownerTags: Boolean, val ownerPersons: Boolean, val ownerMeaning: Boolean,
)

/** A PDF sent whole, to be drawn and read by Opensolr: any of its pages carries the file's facts, [wanted] are the pages to read. */
class PdfItem(
    val file: com.opensolr.photos.media.LocalPhoto, val parentId: String, val fileHash: String?, val bytes: Long,
    val wanted: List<Int>, val words: Map<Int, PageWords>, val open: () -> java.io.InputStream,
)

data class WordsItem(
    val id: String,
    val tags: List<String>?,
    val persons: List<String>?,
    val meaning: String?,
    /** Where the file is on this phone: the document follows the photo from phone to phone. */
    val mediaId: Long? = null, val path: String? = null,

    val fileHash: String? = null,

    val location: Pair<Double, Double>? = null,
    val faces: String? = null,
)

data class IngestResult(val words: Boolean, val place: Boolean, val doc: JSONObject? = null)

data class ImageReading(val clip: ClipResult, val vector: FloatArray, val embedModel: String)

data class PlaceInfo(
    val city: String,
    val region: String?,
    val province: String?,
    val community: String?,
    val country: String?,
    val countryCode: String,
)

data class PlaceHit(
    val name: String,

    val province: String?,
    val region: String?,
    val country: String?,
    val countryCode: String,
    val lat: Double,
    val lon: Double,
    val kind: String,

    val population: Int = 0,
    val locality: String? = null,
    val postalCode: String? = null,
) {

    val label: String get() = listOfNotNull(name, locality, province, region, country).distinct().joinToString(", ")

    companion object {

        fun listToJson(hits: List<PlaceHit>): String = org.json.JSONArray().apply {
            hits.forEach { h ->
                val o = JSONObject()
                    .put("place", h.name)
                    .put("country_code", h.countryCode)
                    .put("lat", h.lat)
                    .put("lon", h.lon)
                    .put("kind", h.kind)

                h.province?.let { o.put("province", it) }
                h.region?.let { o.put("region", it) }
                h.country?.let { o.put("country", it) }
                if (h.population > 0) o.put("population", h.population)
                h.locality?.let { o.put("locality", it) }
                h.postalCode?.let { o.put("postal_code", it) }
                put(o)
            }
        }.toString()

        fun listFromJson(text: String): List<PlaceHit> {
            val array = org.json.JSONArray(text)
            return (0 until array.length()).mapNotNull { i ->
                val o = array.optJSONObject(i) ?: return@mapNotNull null
                val name = o.optString("place")
                if (name.isBlank()) return@mapNotNull null
                PlaceHit(
                    name = name,
                    province = o.optString("province").ifBlank { null },
                    region = o.optString("region").ifBlank { null },
                    country = o.optString("country").ifBlank { null },
                    countryCode = o.optString("country_code"),
                    lat = o.optDouble("lat", Double.NaN),
                    lon = o.optDouble("lon", Double.NaN),
                    kind = o.optString("kind").ifBlank { "city" },
                    population = o.optInt("population", 0),
                    locality = o.optString("locality").ifBlank { null },
                    postalCode = o.optString("postal_code").ifBlank { null },
                ).takeIf { !it.lat.isNaN() && !it.lon.isNaN() }
            }
        }
    }
}

data class AccountIndex(val name: String, val deviceName: String?, val deviceId: String?, val numDocs: Int, val lastIndex: Long, val created: Long) {

    val isPhotos: Boolean get() = Regex("^photos_[a-f0-9]{1,32}__dense$").matches(name)
}

data class VectorRegion(val environment: String, val country: String, val solrVersion: String, val nearest: Boolean = false)

class OpensolrApi(private val http: OkHttpClient = Http.client) {

    /** Result of a sign-in: the session, the plan, and whether the key is this phone's own. */
    data class SignIn(val session: Session, val limits: AccountLimits, val deviceKey: Boolean)

    suspend fun exchangeCode(code: String, verifier: String, deviceId: String): SignIn = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("grant_type", "authorization_code")
            .put("code", code)
            .put("code_verifier", verifier)
            .put("client_id", AuthFlow.CLIENT_ID)
            .put("redirect_uri", AuthFlow.REDIRECT_URI)
            .put("device_id", deviceId)
            .put("device_label", AuthFlow.deviceLabel())
            .put("app_version", com.opensolr.photos.BuildConfig.VERSION_NAME)
            .toString()
            .toRequestBody(JSON)
        val request = Request.Builder().url("$SITE/app/token").post(body).build()
        http.newCall(request).execute().use { response ->
            val json = parseObject(response.body?.string().orEmpty())
            if (response.code == 429) throw RateLimitedException(60)
            if (!json.optBoolean("status")) throw SignInFailedException(json.optString("error", "HTTP ${response.code}"))
            val email = json.optString("email")
            val key = json.optString("api_key")
            if (email.isBlank() || key.isBlank()) throw SignInFailedException("empty answer")
            SignIn(Session(email, key), AccountLimits.fromJson(json.optJSONObject("account") ?: JSONObject()), json.optString("key_kind") == "device")
        }
    }

    /** Trades the account key of an older sign-in for this phone's own key; null when the server does not offer one. */
    suspend fun upgradeToDeviceKey(session: Session, deviceId: String): Session? = withContext(Dispatchers.IO) {
        val body = JSONObject().put("email", session.email).put("api_key", session.apiKey).put("client_id", AuthFlow.CLIENT_ID)
            .put("device_id", deviceId).put("device_label", AuthFlow.deviceLabel())
            .put("app_version", com.opensolr.photos.BuildConfig.VERSION_NAME)
            .toString().toRequestBody(JSON)
        http.newCall(Request.Builder().url("$SITE/app/api/device_key").post(body).build()).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (response.code == 401 || text.contains("ERROR_AUTHENTICATION_FAILED")) throw SignInRequiredException()
            val msg = runCatching { JSONObject(text).optJSONObject("msg") }.getOrNull()
            val key = msg?.optString("api_key")
            if (msg?.optString("key_kind") == "device" && !key.isNullOrBlank() && Regex("^[0-9a-f]{32}$").matches(key)) Session(session.email, key) else null
        }
    }

    suspend fun indexNames(session: Session): List<String> = indexes(session).map { it.name }

    suspend fun indexes(session: Session): List<AccountIndex> = withContext(Dispatchers.IO) {
        indexListFrom(post(MANAGEMENT + "get_index_list", form(session)))
    }

    /** The account's indexes, get_index_list, index connection and account limits from one photos_sync_info call; null when the server cannot answer it. */
    class SyncInfo(
        val indexes: List<AccountIndex>,
        private val name: String,
        private val connection: IndexConnection?,
        private val account: AccountLimits?,
    ) {
        fun connectionFor(indexName: String): IndexConnection? = if (indexName == name) connection else null
        fun accountFor(indexName: String): AccountLimits? = if (indexName == name) account else null
    }

    suspend fun syncInfo(session: Session, name: String, previous: AccountLimits?): SyncInfo? = withContext(Dispatchers.IO) {
        val signature = hmacSha256Hex(session.apiKey, name + session.email)
        val json = parseObject(post(MANAGEMENT + "photos_sync_info", form(session) {
            add("core_name", name)
            add("signature", signature)
        }))
        if (!json.optBoolean("status")) return@withContext null
        val list = json.optJSONArray("index_list") ?: return@withContext null
        SyncInfo(
            indexes = indexListFrom(list.toString()),
            name = name,
            connection = json.optJSONObject("core_info")?.let { runCatching { connectionFrom(name, it) }.getOrNull() },
            account = json.optJSONObject("account_summary")?.let { runCatching { accountFrom(it, previous) }.getOrNull() },
        )
    }

    private fun indexListFrom(text: String): List<AccountIndex> {
        val trimmed = text.trim()
        if (!trimmed.startsWith("[")) throw ServiceException(platformMessage(trimmed))
        val array = JSONArray(trimmed)
        return (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            val name = o.optString("index_name").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            AccountIndex(
                name = name,
                deviceName = o.optString("device_name").ifBlank { null },
                deviceId = o.optString("device_id").ifBlank { null },
                numDocs = o.optInt("num_docs"),
                lastIndex = o.optLong("last_index"),
                created = o.optLong("created"),
            )
        }
    }

    // the platform flags the region nearest to this phone among those the app's configuration runs on
    suspend fun vectorRegions(session: Session): List<VectorRegion> = withContext(Dispatchers.IO) {
        val trimmed = post(MANAGEMENT + "vector_regions", form(session) {
            add("nearest", "1")
            add("min_solr", MIN_SOLR)
        }).trim()
        if (!trimmed.startsWith("[")) throw ServiceException(platformMessage(trimmed))
        val array = JSONArray(trimmed)
        (0 until array.length()).mapNotNull {
            array.optJSONObject(it)?.let { row ->
                VectorRegion(row.optString("environment"), row.optString("country"), row.optString("solr_version"), row.optBoolean("nearest"))
            }
        }.filter { it.environment.isNotBlank() }
    }

    suspend fun createIndex(session: Session, name: String, environment: String, deviceName: String = "", deviceId: String = "") = withContext(Dispatchers.IO) {
        val url = (MANAGEMENT + "create_index").toHttpUrl().newBuilder()
            .addQueryParameter("core_name", name)
            .addQueryParameter("region", environment)
            .build()

        val json = parseObject(post(url.toString(), form(session) {
            add("core_name", name)
            if (deviceName.isNotBlank()) add("device_name", deviceName.take(120))
            if (deviceId.isNotBlank()) add("device_id", deviceId.take(40))
        }))
        if (!json.optBoolean("status")) {
            val msg = json.optString("msg")
            when {
                msg.startsWith("ERROR_CANNOT_ADD_MORE_THAN_") -> throw IndexLimitException(
                    AppText.s(R.string.err_no_room)
                )
                msg == "ERROR_CORE_NAME_TAKEN_CHOOSE_ANOTHER_CORE_NAME" -> throw ServiceException(
                    AppText.s(R.string.err_name_taken, name)
                )
                else -> throw ServiceException(platformMessage(json.toString()))
            }
        }
    }

    suspend fun uploadConfig(session: Session, name: String, zip: ByteArray) = withContext(Dispatchers.IO) {
        val body = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("email", session.email)
            .addFormDataPart("api_key", session.apiKey)
            .addFormDataPart("core_name", name)
            .addFormDataPart("userfile", "opensolr-photos-conf.zip", zip.toRequestBody("application/zip".toMediaType()))
            .build()
        val text = execute(Request.Builder().url(MANAGEMENT + "upload_zip_config_files").post(body).build())
        val start = text.indexOf('{')
        val json = if (start >= 0) parseObject(text.substring(start)) else JSONObject()
        if (!json.optBoolean("status")) throw ServiceException(AppText.s(R.string.err_config_upload, platformMessage(text)))
    }

    suspend fun connection(session: Session, name: String): IndexConnection = withContext(Dispatchers.IO) {
        connectionFrom(name, parseObject(post(MANAGEMENT + "get_core_info", form(session) { add("core_name", name) })))
    }

    private fun connectionFrom(name: String, json: JSONObject): IndexConnection {
        if (!json.optBoolean("status")) {
            if (json.optString("msg") == "NOT_OWNER_ERROR") throw IndexMissingException()
            throw ServiceException(platformMessage(json.toString()))
        }
        val info = json.optJSONObject("msg")?.optJSONObject("info") ?: throw ServiceException("get_core_info returned no connection details")
        val url = info.optString("connection_url")
        if (!url.startsWith("https://")) throw ServiceException("The index does not offer an HTTPS address")
        return IndexConnection(
            indexName = name,
            baseUrl = url,
            username = info.optString("auth_username"),
            password = info.optString("auth_password"),
            environment = info.optString("environment_identifier"),
        )
    }

    suspend fun accountSummary(session: Session, name: String, previous: AccountLimits?): AccountLimits = withContext(Dispatchers.IO) {
        val signature = hmacSha256Hex(session.apiKey, name + session.email)
        accountFrom(parseObject(post(MANAGEMENT + "get_account_summary", form(session) {
            add("core_name", name)
            add("signature", signature)
        })), previous)
    }

    private fun accountFrom(json: JSONObject, previous: AccountLimits?): AccountLimits {
        if (!json.optBoolean("status")) throw ServiceException(platformMessage(json.toString()))
        return AccountLimits.fromJson(json.optJSONObject("msg") ?: JSONObject(), previous)
    }

    suspend fun nearbyPlaces(session: Session, coords: List<String>): Map<String, PlaceInfo?> = withContext(Dispatchers.IO) {
        if (coords.isEmpty()) return@withContext emptyMap()
        val json = parseObject(post(MANAGEMENT + "nearby_places", form(session) {
            add("coords", coords.take(50).joinToString(";") + if (coords.size == 1) ";" else "")
            add("within", "25")
        }))
        if (!json.optBoolean("status")) throw ServiceException(platformMessage(json.toString()))
        val results = json.optJSONObject("results") ?: throw ServiceException("nearby_places returned no results")
        val out = HashMap<String, PlaceInfo?>()
        results.keys().forEach { key ->
            val entry = results.optJSONObject(key) ?: return@forEach
            if (!entry.optBoolean("status")) {
                if (entry.optString("msg") == "ERROR_GEO_NO_DATA") out[key] = null
                return@forEach
            }
            val nearest = entry.optJSONObject("nearest") ?: run { out[key] = null; return@forEach }
            val city = nearest.optString("city").ifBlank { nearest.optString("place") }
            out[key] = if (city.isBlank()) null else PlaceInfo(
                city = city,
                region = nearest.optString("region").ifBlank { null },
                province = nearest.optString("province").ifBlank { null },
                community = nearest.optString("community").ifBlank { null },
                country = nearest.optString("country").ifBlank { null },
                countryCode = nearest.optString("country_code"),
            )
        }
        out
    }

    suspend fun searchPlaces(session: Session, query: String, limit: Int = 10): List<PlaceHit> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val json = parseObject(post(MANAGEMENT + "place_search", form(session) {
            add("q", query.trim())
            add("limit", limit.toString())
        }))
        if (!json.optBoolean("status")) return@withContext emptyList()
        val places = json.optJSONArray("places") ?: return@withContext emptyList()
        (0 until places.length()).mapNotNull { i ->
            val o = places.optJSONObject(i) ?: return@mapNotNull null
            val name = o.optString("place")
            if (name.isBlank()) return@mapNotNull null
            PlaceHit(
                name = name,
                province = o.optString("province").ifBlank { null },
                region = o.optString("region").ifBlank { null },
                country = o.optString("country").ifBlank { null },
                countryCode = o.optString("country_code"),
                lat = o.optDouble("lat", Double.NaN),
                lon = o.optDouble("lon", Double.NaN),
                kind = o.optString("kind").ifBlank { "city" },
                population = o.optInt("population", 0),
                locality = o.optString("locality").ifBlank { null },
                postalCode = o.optString("postal_code").ifBlank { null },
            ).takeIf { !it.lat.isNaN() && !it.lon.isNaN() }
        }
    }

    suspend fun imageClip(session: Session, name: String, jpeg: ByteArray): ClipResult = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("email", session.email)
            .put("api_key", session.apiKey)
            .put("index_name", name)
            .put("top_k", 12)
            .put("image", Base64.encodeToString(jpeg, Base64.NO_WRAP))
        val request = Request.Builder().url(AI + "image_clip").post(body.toString().toRequestBody(JSON)).build()
        http.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            classify(response.code, text, response.header("Retry-After"))
            if (response.code in 400..499) throw refusal(response.code, text, R.string.err_photo_refused)
            if (response.code >= 500) throw ServiceException("The Opensolr AI service answered HTTP ${response.code}")
            val json = parseObject(text)
            if (!json.optBoolean("status")) throw ServiceException(platformMessage(text))
            val array = json.optJSONArray("labels") ?: JSONArray()
            val labels = (0 until array.length()).mapNotNull { array.optJSONObject(it)?.optString("label")?.takeIf { l -> l.isNotBlank() } }
            ClipResult(json.optString("text"), labels, json.optString("model"))
        }
    }

    suspend fun imageIndex(session: Session, name: String, jpegs: List<ByteArray>): List<ImageReading?> = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("email", session.email)
            .put("api_key", session.apiKey)
            .put("index_name", name)
            .put("top_k", 12)
            .put("images", JSONArray(jpegs.map { Base64.encodeToString(it, Base64.NO_WRAP) }))
        val request = Request.Builder().url(AI + "image_index").post(body.toString().toRequestBody(JSON)).build()
        http.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            classify(response.code, text, response.header("Retry-After"))
            if (response.code in 400..499) throw refusal(response.code, text, R.string.err_photos_refused)
            if (response.code >= 500) throw ServiceException("The Opensolr AI service answered HTTP ${response.code}")
            val json = parseObject(text)
            if (!json.optBoolean("status")) throw ServiceException(platformMessage(text))
            val results = json.optJSONArray("results") ?: throw ServiceException("The Opensolr AI service answered without results")
            if (results.length() != jpegs.size) throw ServiceException("The Opensolr AI service answered ${results.length()} readings for ${jpegs.size} photos")
            (0 until results.length()).map { i ->
                val item = results.optJSONObject(i) ?: return@map null
                if (!item.optBoolean("status")) return@map null
                val vector = item.optJSONArray("embedding")?.takeIf { it.length() > 0 } ?: return@map null
                val array = item.optJSONArray("labels") ?: JSONArray()
                val labels = (0 until array.length()).mapNotNull { array.optJSONObject(it)?.optString("label")?.takeIf { l -> l.isNotBlank() } }
                ImageReading(ClipResult(item.optString("text"), labels, item.optString("model")), toFloats(vector), item.optString("embed_model"))
            }
        }
    }

    suspend fun photosIngest(session: Session, name: String, items: List<IngestItem>): List<IngestResult?> = withContext(Dispatchers.IO) {
        val photos = JSONArray()
        items.forEach { item ->
            val p = item.photo
            photos.put(JSONObject().apply {
                put("id", p.id)
                put("path", p.absolutePath)
                put("folder", p.folder)
                put("file_name", p.fileName)
                put("media_id", p.mediaId)
                put("mime", p.mime)
                put("size_bytes", p.sizeBytes)

                item.fileHash?.let { put("file_hash", it) }

                if (item.persons.isNotEmpty() || item.ownerPersons) put("persons", JSONArray(item.persons))
                if (item.ownerTags) put("owner_tags", true)
                if (item.ownerPersons) put("owner_persons", true)
                if (item.ownerMeaning) put("owner_meaning", true)
                item.faces?.let { put("faces", it) }
                item.pixelHash?.let { put("pixel_hash", it) }
                if (p.modifiedSec > 0) put("modified_at", isoUtc(p.modifiedSec * 1000L))
                put("width", p.width)
                put("height", p.height)
                when (p.kind) {
                    com.opensolr.photos.media.Kind.VIDEO -> { put("kind", "video"); put("duration_ms", p.durationMs) }
                    com.opensolr.photos.media.Kind.PDF -> { put("kind", "pdf_page"); put("page", p.page); put("pages", p.pages); put("parent_id", p.parentId) }
                    else -> Unit
                }
                if (item.noRead) put("no_read", true)
                if (item.ocrPhone) { put("ocr_phone", true); put("ocr_text", item.ocrText); if (item.textLayer) put("text_layer", true) else put("ocr_sure", item.ocrSure.toDouble()) }
                put("image", Base64.encodeToString(item.jpeg, Base64.NO_WRAP))

                item.tags?.let { put("tags", JSONArray(it)) }
                item.meaning?.let { put("meaning", it) }
                if (item.resetWording) put("meaning_reset", true)
            })
        }
        val body = JSONObject()
            .put("email", session.email)
            .put("api_key", session.apiKey)
            .put("index_name", name)
            .put("top_k", 12)
            .put("photos", photos)
        val request = Request.Builder().url(AI + "photos_ingest").post(body.toString().toRequestBody(JSON)).build()
        http.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            classify(response.code, text, response.header("Retry-After"))
            if (response.code in 400..499) throw refusal(response.code, text, R.string.err_photos_refused)
            if (response.code >= 500) throw ServiceException("The Opensolr AI service answered HTTP ${response.code}")
            val json = parseObject(text)
            if (!json.optBoolean("status")) throw ServiceException(platformMessage(text))
            val results = json.optJSONArray("results") ?: throw ServiceException("The Opensolr AI service answered without results")
            if (results.length() != items.size) throw ServiceException("The Opensolr AI service answered ${results.length()} results for ${items.size} photos")
            (0 until results.length()).map { i ->
                val item = results.optJSONObject(i) ?: return@map null
                if (!item.optBoolean("status")) return@map null
                IngestResult(item.optBoolean("words"), item.optBoolean("place"), item)
            }
        }
    }

    /**
     * Up to 10 PDFs, each read from the disk straight into the request. Opensolr answers ten pages at a time, as they
     * are done: [onPages] gets them, [onRefused] a file it could not read (and why). Returns when the last one is answered.
     */
    suspend fun photosPdfs(
        session: Session, name: String, items: List<PdfItem>,
        onPages: suspend (PdfItem, List<IngestResult?>) -> Unit, onRefused: suspend (PdfItem, String) -> Unit,
    ) = withContext(Dispatchers.IO) {
        val about = JSONArray()
        items.forEachIndexed { k, item ->
            val p = item.file
            about.put(JSONObject().apply {
                put("part", "pdf$k")
                put("parent_id", item.parentId)
                put("path", p.absolutePath)
                put("folder", p.folder)
                put("file_name", p.fileName)
                put("media_id", p.mediaId)
                put("size_bytes", p.sizeBytes)
                if (p.modifiedSec > 0) put("modified_at", isoUtc(p.modifiedSec * 1000L))
                item.fileHash?.let { put("file_hash", it) }
                put("pages", p.pages)
                put("wanted", JSONArray(item.wanted))
                if (item.words.isNotEmpty()) put("own", JSONObject().apply {
                    item.words.forEach { (n, w) ->
                        put(n.toString(), JSONObject().apply {
                            w.tags?.let { put("tags", JSONArray(it)) }
                            w.persons?.let { put("persons", JSONArray(it)) }
                            w.meaning?.let { put("meaning", it) }
                            if (w.ownerTags) put("owner_tags", true)
                            if (w.ownerPersons) put("owner_persons", true)
                            if (w.ownerMeaning) put("owner_meaning", true)
                            if (w.resetWording) put("meaning_reset", true)
                        })
                    }
                })
            })
        }
        val body = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("email", session.email)
            .addFormDataPart("api_key", session.apiKey)
            .addFormDataPart("index_name", name)
            .addFormDataPart("top_k", "12")
            .addFormDataPart("pdfs", about.toString())
        items.forEachIndexed { k, item ->
            body.addFormDataPart("pdf$k", "$k.pdf", object : RequestBody() {
                override fun contentType() = PDF
                override fun contentLength() = item.bytes
                override fun writeTo(sink: BufferedSink) { item.open().source().use { sink.writeAll(it) } }
            })
        }
        val byParent = items.associateBy { it.parentId }
        http.newCall(Request.Builder().url(AI + "photos_pdfs").post(body.build()).build()).execute().use { response ->
            if (response.code != 200) {
                val text = response.body?.string().orEmpty()
                classify(response.code, text, response.header("Retry-After"))
                if (response.code in 400..499) throw refusal(response.code, text, R.string.err_photos_refused)
                throw ServiceException("The Opensolr AI service answered HTTP ${response.code}")
            }
            val lines = response.body?.source() ?: throw ServiceException("The Opensolr AI service answered without results")
            while (true) {
                val line = lines.readUtf8Line() ?: throw ServiceException("The Opensolr AI service stopped before the last page")
                if (line.isBlank()) continue
                val json = parseObject(line)
                if (json.optBoolean("done")) break
                val item = byParent[json.optString("parent_id")]
                if (item == null) {
                    classify(200, line, null)
                    throw ServiceException(platformMessage(line))
                }
                val results = json.optJSONArray("results")
                if (results == null) onRefused(item, json.optString("error"))
                else onPages(item, (0 until results.length()).map { i ->
                    val one = results.optJSONObject(i) ?: return@map null
                    if (one.optBoolean("status")) IngestResult(one.optBoolean("words"), one.optBoolean("place"), one) else null
                })
            }
        }
    }

    /** Whole documents of the local clone written back into the emptied index; true for each that was written. */
    suspend fun photosRestore(session: Session, name: String, docs: List<String>): List<Boolean> = withContext(Dispatchers.IO) {
        val list = JSONArray()
        docs.forEach { runCatching { JSONObject(it) }.getOrNull()?.let { list.put(it) } }
        val body = JSONObject()
            .put("email", session.email)
            .put("api_key", session.apiKey)
            .put("index_name", name)
            .put("docs", list)
        val request = Request.Builder().url(AI + "photos_restore").post(body.toString().toRequestBody(JSON)).build()
        http.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            classify(response.code, text, response.header("Retry-After"))
            if (response.code >= 400) throw ServiceException(platformMessage(text))
            val json = parseObject(text)
            if (!json.optBoolean("status")) throw ServiceException(platformMessage(text))
            val results = json.optJSONArray("results") ?: throw ServiceException("The Opensolr AI service answered without results")
            (0 until results.length()).map { results.optJSONObject(it)?.optBoolean("status") ?: false }
        }
    }

    suspend fun photosWords(session: Session, name: String, items: List<WordsItem>): List<JSONObject?> = withContext(Dispatchers.IO) {
        val photos = JSONArray()
        items.forEach { item ->
            photos.put(JSONObject().apply {
                put("id", item.id)
                item.tags?.let { put("tags", JSONArray(it)) }
                item.persons?.let { put("persons", JSONArray(it)) }
                item.meaning?.let { put("meaning", it) }
                item.fileHash?.let { put("file_hash", it) }
                item.location?.let { (lat, lon) -> put("location", JSONObject().put("lat", lat).put("lon", lon)) }
                item.faces?.let { put("faces", it) }
                item.mediaId?.let { put("media_id", it) }
                item.path?.let { put("path", it) }
            })
        }
        val body = JSONObject()
            .put("email", session.email)
            .put("api_key", session.apiKey)
            .put("index_name", name)
            .put("photos", photos)
        val request = Request.Builder().url(AI + "photos_words").post(body.toString().toRequestBody(JSON)).build()
        http.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            classify(response.code, text, response.header("Retry-After"))
            if (response.code in 400..499) throw refusal(response.code, text, R.string.err_words_refused)
            if (response.code >= 500) throw ServiceException("The Opensolr AI service answered HTTP ${response.code}")
            val json = parseObject(text)
            if (!json.optBoolean("status")) throw ServiceException(platformMessage(text))
            val results = json.optJSONArray("results") ?: throw ServiceException("The Opensolr AI service answered without results")
            // every answer comes back, refused ones too (status false, msg): the caller decides what a refusal means
            val byId = HashMap<String, JSONObject>()
            (0 until results.length()).forEach { i ->
                val r = results.optJSONObject(i) ?: return@forEach
                byId[r.optString("id")] = r
            }
            items.map { byId[it.id] }
        }
    }

    /** Search by meaning on the phone's own index: the text is embedded and used on Opensolr's side, only Solr's answer comes back. */
    suspend fun photosSelect(session: Session, name: String, vectorText: String, topK: Int, params: List<Pair<String, String>>): String = withContext(Dispatchers.IO) {
        val pairs = JSONArray()
        params.forEach { (k, v) -> pairs.put(JSONArray().put(k).put(v)) }
        val body = JSONObject()
            .put("email", session.email)
            .put("api_key", session.apiKey)
            .put("index_name", name)
            .put("vector_text", vectorText)
            .put("top_k", topK)
            .put("params", pairs)
        http.newCall(Request.Builder().url(AI + "photos_select").post(body.toString().toRequestBody(JSON)).build()).execute().use { response ->
            val text = response.body?.string().orEmpty()
            classify(response.code, text, response.header("Retry-After"))
            if (!response.isSuccessful) throw ServiceException("The index answered HTTP ${response.code}")
            text
        }
    }

    /** The storage backend of [name] as the account holds it (null when none), and whether the platform can seal one. */
    suspend fun photosStorageGet(session: Session, name: String): Pair<com.opensolr.photos.data.StorageConfig?, Boolean> = withContext(Dispatchers.IO) {
        val json = storageAnswer(post(MANAGEMENT + "photos_storage_get", form(session) { add("core_name", name) }))
        val msg = json.optJSONObject("msg") ?: JSONObject()
        val config = msg.optJSONObject("storage")?.let { com.opensolr.photos.data.StorageConfig.fromJson(it) }
        config to msg.optBoolean("ready", false)
    }

    suspend fun photosStorageSave(session: Session, name: String, config: com.opensolr.photos.data.StorageConfig): com.opensolr.photos.data.StorageConfig = withContext(Dispatchers.IO) {
        val json = storageAnswer(post(MANAGEMENT + "photos_storage_save", form(session) {
            add("core_name", name)
            add("kind", config.kind)
            add("label", config.label)
            add("quality", config.quality)
            add("config", config.toJson().getJSONObject("config").toString())
        }))
        json.optJSONObject("msg")?.optJSONObject("storage")?.let { com.opensolr.photos.data.StorageConfig.fromJson(it) } ?: config
    }

    suspend fun photosStorageQuality(session: Session, name: String, quality: String) = withContext(Dispatchers.IO) {
        storageAnswer(post(MANAGEMENT + "photos_storage_quality", form(session) { add("core_name", name); add("quality", quality) }))
        Unit
    }

    /** The app settings of the account as (settings, updated ms); settings null when none were stored yet. */
    suspend fun photosSettingsGet(session: Session): Pair<JSONObject?, Long> = withContext(Dispatchers.IO) {
        val msg = storageAnswer(post(MANAGEMENT + "photos_settings_get", form(session))).optJSONObject("msg") ?: JSONObject()
        msg.optJSONObject("settings") to msg.optLong("updated")
    }

    /** Sends this phone's settings changed at [updated]; the answer is what the account holds now (a newer change from another phone wins). */
    suspend fun photosSettingsSave(session: Session, settings: JSONObject, updated: Long, device: String): Pair<JSONObject?, Long> = withContext(Dispatchers.IO) {
        val msg = storageAnswer(post(MANAGEMENT + "photos_settings_save", form(session) {
            // base64: the site's input filter would rewrite some characters
            add("settings", android.util.Base64.encodeToString(settings.toString().toByteArray(), android.util.Base64.NO_WRAP))
            add("updated", updated.toString())
            add("device", device)
        })).optJSONObject("msg") ?: JSONObject()
        msg.optJSONObject("settings") to msg.optLong("updated")
    }

    suspend fun photosStorageDelete(session: Session, name: String) = withContext(Dispatchers.IO) {
        storageAnswer(post(MANAGEMENT + "photos_storage_delete", form(session) { add("core_name", name) }))
        Unit
    }

    /** A read-only album link of [name] anyone with it can open: (address, items it shows now). [days] 0 = never runs out. */
    suspend fun photosShareAdd(session: Session, name: String, spec: JSONObject, title: String, days: Int): Pair<String, Int> = withContext(Dispatchers.IO) {
        val json = storageAnswer(post(MANAGEMENT + "photos_share_add", form(session) {
            add("core_name", name)
            // base64: the site's input filter would cut "2<65%" and the like out of the album's words
            add("spec", android.util.Base64.encodeToString(spec.toString().toByteArray(), android.util.Base64.NO_WRAP))
            add("title", title)
            add("days", days.toString())
        }))
        val msg = json.optJSONObject("msg") ?: JSONObject()
        msg.optString("url") to msg.optInt("count")
    }

    data class ShareLink(val token: String, val url: String, val title: String, val album: Boolean, val expiresAt: Long)

    /** The album links of [name], newest first. */
    suspend fun photosShareList(session: Session, name: String): List<ShareLink> = withContext(Dispatchers.IO) {
        val json = storageAnswer(post(MANAGEMENT + "photos_share_list", form(session) { add("core_name", name) }))
        val links = json.optJSONObject("msg")?.optJSONArray("links") ?: org.json.JSONArray()
        (0 until links.length()).map { i ->
            val l = links.getJSONObject(i)
            ShareLink(l.optString("token"), l.optString("url"), l.optString("title"), l.optString("kind") == "album", l.optLong("expires_at"))
        }
    }

    /** An album link removed: it stops opening at once. */
    suspend fun photosShareDelete(session: Session, name: String, token: String) = withContext(Dispatchers.IO) {
        storageAnswer(post(MANAGEMENT + "photos_share_delete", form(session) { add("core_name", name); add("token", token) }))
        Unit
    }

    /** Tells the account that [ids] were deleted on this device, so every other device of the index removes them too. */
    suspend fun photosDeletedAdd(session: Session, name: String, ids: Collection<String>, device: String) = withContext(Dispatchers.IO) {
        storageAnswer(post(MANAGEMENT + "photos_deleted_add", form(session) { add("core_name", name); add("ids", ids.joinToString(",")); add("device", device) }))
        Unit
    }

    /** The deletions recorded after [since]: (id, when) pairs, the next cursor, and whether more follow. */
    suspend fun photosDeletedSince(session: Session, name: String, since: Long): Triple<List<Pair<String, Long>>, Long, Boolean> = withContext(Dispatchers.IO) {
        val json = storageAnswer(post(MANAGEMENT + "photos_deleted_since", form(session) { add("core_name", name); add("since", since.toString()); add("limit", "2000") }))
        val msg = json.optJSONObject("msg") ?: JSONObject()
        val list = msg.optJSONArray("deleted")
        val out = ArrayList<Pair<String, Long>>()
        if (list != null) for (i in 0 until list.length()) list.optJSONObject(i)?.let { o -> out += o.optString("id") to o.optLong("at") }
        Triple(out, msg.optLong("next", since), msg.optBoolean("more", false))
    }

    private fun storageAnswer(text: String): JSONObject {
        val json = parseObject(text)
        if (!json.optBoolean("status")) throw ServiceException(platformMessage(text))
        return json
    }

    private fun post(url: String, body: FormBody): String =
        execute(Request.Builder().url(url).post(body).build())

    private fun execute(request: Request): String =
        http.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            classify(response.code, text, response.header("Retry-After"))
            if (response.code >= 500) throw ServiceException("Opensolr answered HTTP ${response.code}")
            text
        }

    private fun classify(code: Int, text: String, retryAfter: String?) {
        if (text.contains("ERROR_AUTHENTICATION_FAILED")) throw SignInRequiredException()
        if (text.contains("VECTOR_NOT_ALLOWED")) throw VectorNotAllowedException()
        if (code == 429) {
            if (text.contains("ERROR_AI_MONTHLY_QUOTA_EXCEEDED")) {
                throw QuotaExceededException(runCatching { JSONObject(text).optString("resets_at") }.getOrNull())
            }
            throw RateLimitedException(retryAfter?.toLongOrNull() ?: 60L)
        }
    }

    /** A 4xx the service itself gave is a refusal. One from the web server in front of it, as it restarts, is a failure: asked again. */
    private fun refusal(code: Int, text: String, message: Int): OpensolrException =
        if (parseObject(text).has("status")) PhotoRejectedException(AppText.s(message, platformMessage(text)))
        else ServiceException("The Opensolr AI service answered HTTP $code")

    private fun form(session: Session, extra: FormBody.Builder.() -> Unit = {}): FormBody =
        FormBody.Builder().add("email", session.email).add("api_key", session.apiKey).apply(extra).build()

    private fun parseObject(text: String): JSONObject = try {
        JSONObject(text.trim())
    } catch (e: Exception) {
        JSONObject()
    }

    private fun platformMessage(text: String): String {
        val json = parseObject(text)
        val msg = json.opt("msg")
        return when (msg) {
            is String -> msg
            is JSONObject -> msg.optString("ERROR", msg.toString())
            else -> text.take(160).ifBlank { "empty answer" }
        }
    }

    private fun toFloats(array: JSONArray): FloatArray = FloatArray(array.length()) { array.getDouble(it).toFloat() }

    private fun isoUtc(millis: Long): String =
        java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.format(millis)

    private fun hmacSha256Hex(key: String, message: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return mac.doFinal(message.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }

    companion object {
        const val SITE = "https://opensolr.com"
        const val MANAGEMENT = "https://opensolr.com/solr_manager/api/"

        const val MIN_SOLR = "9.6"
        const val AI = "https://api.opensolr.com/solr_manager/api/"
        private val JSON = "application/json; charset=utf-8".toMediaType()
        private val PDF = "application/pdf".toMediaType()
    }
}
