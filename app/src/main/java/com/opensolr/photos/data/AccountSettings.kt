package com.opensolr.photos.data

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

/** The app settings, one set for the whole Opensolr account: a change on any phone reaches every phone signed in to it. */
object AccountSettings {

    private const val PREFS = "opensolr_photos"
    private const val STATE = "account_settings"
    private const val UPDATED = "updated"
    private const val DIRTY = "dirty"
    private const val PULLED_FOR = "pulled_for"
    private const val PULLED_AT = "pulled_at"
    private const val LANGUAGE = "language"
    private const val AUTO_PLACE = "auto_place"
    private const val PULL_EVERY_MS = 30_000L
    private const val PUSH_AFTER_MS = 2_000L

    private sealed class Kind {
        object Bool : Kind()
        object Int_ : Kind()
        object Float_ : Kind()
        object Str : Kind()
    }

    // the prefs keys that are settings, as stored by AppPrefs and the scanner
    private val KEYS: Map<String, Kind> = mapOf(
        "schedule" to Kind.Str,
        "group_by" to Kind.Str,
        "haptics_enabled" to Kind.Bool,
        "lexical_weight" to Kind.Float_,
        "match_level" to Kind.Int_,
        "cache_seconds" to Kind.Int_,
        "include_videos" to Kind.Bool,
        "include_pdfs" to Kind.Bool,
        "pdf_max_pages" to Kind.Int_,
        "use_mobile_data" to Kind.Bool,
        "ocr_on_phone" to Kind.Bool,
        "pdf_on_phone" to Kind.Bool,
        "scan_zoom" to Kind.Float_,
    )
    private const val AUTO_PLACE_KEY = "auto_place_on_since"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private var pushJob: Job? = null
    @Volatile private var applying = false
    private var listener: SharedPreferences.OnSharedPreferenceChangeListener? = null

    private val _applied = MutableStateFlow(0)
    /** Bumped each time settings from the account were written here, so the screens read them again. */
    val applied: StateFlow<Int> = _applied

    private fun state(context: Context) = context.applicationContext.getSharedPreferences(STATE, Context.MODE_PRIVATE)
    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Every change of a setting on this phone is noted and sent; called once from the Application. */
    fun start(context: Context) {
        val app = context.applicationContext
        if (listener != null) return
        val l = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key != null && (key in KEYS || key == AUTO_PLACE_KEY)) changed(app)
        }
        listener = l
        prefs(app).registerOnSharedPreferenceChangeListener(l)
    }

    /** A setting was changed by the owner on this phone (the language calls this itself). */
    fun changed(context: Context) {
        if (applying) return
        val app = context.applicationContext
        val signedIn = AppPrefs(app).session ?: return
        // before the account was read once on this phone, its settings win over anything set here
        if (state(app).getString(PULLED_FOR, null) != signedIn.email) return
        state(app).edit().putLong(UPDATED, System.currentTimeMillis()).putBoolean(DIRTY, true).commit()
        pushJob?.cancel()
        pushJob = scope.launch {
            delay(PUSH_AFTER_MS)
            runCatching { sync(app, force = true) }
        }
    }

    /** Takes the account's settings when they are newer, sends this phone's when they are. Errors change nothing here. */
    suspend fun sync(context: Context, force: Boolean = false) {
        val app = context.applicationContext
        val session = AppPrefs(app).session ?: return
        lock.withLock {
            val st = state(app)
            val now = System.currentTimeMillis()
            if (!force && st.getString(PULLED_FOR, null) == session.email && now - st.getLong(PULLED_AT, 0L) < PULL_EVERY_MS && !st.getBoolean(DIRTY, false)) return
            val api = com.opensolr.photos.net.OpensolrApi()
            val firstTime = st.getString(PULLED_FOR, null) != session.email
            if (firstTime) st.edit().putLong(UPDATED, 0L).putBoolean(DIRTY, false).commit()
            val local = st.getLong(UPDATED, 0L)
            val (remote, remoteAt) = if (st.getBoolean(DIRTY, false)) {
                api.photosSettingsSave(session, snapshot(app), local, com.opensolr.photos.auth.AuthFlow.deviceId(app))
            } else {
                api.photosSettingsGet(session)
            }
            if (remote != null && remoteAt > local) {
                apply(app, remote)
                st.edit().putLong(UPDATED, remoteAt).putBoolean(DIRTY, false).commit()
            } else if (remote == null) {
                // nothing in the account yet: this phone's settings become the account's
                val at = if (local > 0) local else now
                val (_, savedAt) = api.photosSettingsSave(session, snapshot(app), at, com.opensolr.photos.auth.AuthFlow.deviceId(app))
                st.edit().putLong(UPDATED, maxOf(at, savedAt)).putBoolean(DIRTY, false).commit()
            } else {
                st.edit().putBoolean(DIRTY, false).commit()
            }
            st.edit().putString(PULLED_FOR, session.email).putLong(PULLED_AT, now).commit()
        }
    }

    /** Signed out: the next account starts from its own settings. */
    fun forget(context: Context) {
        pushJob?.cancel()
        state(context).edit().clear().commit()
    }

    private fun snapshot(context: Context): JSONObject {
        val p = prefs(context)
        val all = p.all
        val out = JSONObject()
        KEYS.forEach { (key, kind) ->
            val v = all[key] ?: return@forEach
            when (kind) {
                Kind.Bool -> (v as? Boolean)?.let { out.put(key, it) }
                Kind.Int_ -> (v as? Int)?.let { out.put(key, it) }
                Kind.Float_ -> (v as? Float)?.let { out.put(key, it.toDouble()) }
                Kind.Str -> (v as? String)?.let { out.put(key, it) }
            }
        }
        out.put(AUTO_PLACE, p.getLong(AUTO_PLACE_KEY, 0L) > 0)
        out.put(LANGUAGE, com.opensolr.photos.ui.AppLanguage.chosen(context))
        return out
    }

    private fun apply(context: Context, json: JSONObject) {
        val p = prefs(context)
        val before = p.all
        applying = true
        try {
            val e = p.edit()
            KEYS.forEach { (key, kind) ->
                if (!json.has(key) || json.isNull(key)) return@forEach
                when (kind) {
                    Kind.Bool -> e.putBoolean(key, json.optBoolean(key))
                    Kind.Int_ -> e.putInt(key, json.optInt(key))
                    Kind.Float_ -> e.putFloat(key, json.optDouble(key).toFloat())
                    Kind.Str -> e.putString(key, json.optString(key))
                }
            }
            if (json.has(AUTO_PLACE)) {
                val on = json.optBoolean(AUTO_PLACE)
                val was = p.getLong(AUTO_PLACE_KEY, 0L) > 0
                if (on != was) e.putLong(AUTO_PLACE_KEY, if (on) System.currentTimeMillis() else 0L)
            }
            e.commit()
            if (json.has(LANGUAGE)) {
                val tag = json.optString(LANGUAGE)
                if (tag != com.opensolr.photos.ui.AppLanguage.chosen(context)) com.opensolr.photos.ui.AppLanguage.set(context, tag)
            }
        } finally {
            applying = false
        }
        val prefsNow = AppPrefs(context)
        com.opensolr.photos.ui.Haptics.enabled = prefsNow.hapticsEnabled
        if (before["schedule"] != p.getString("schedule", null) || before["use_mobile_data"] != p.all["use_mobile_data"]) {
            NetHold.check(context)
            com.opensolr.photos.sync.SyncScheduler.applySchedule(context, prefsNow.schedule)
        }
        val reindex = listOf("include_videos", "include_pdfs", "pdf_max_pages").any { before[it] != p.all[it] }
        if (reindex && prefsNow.connection != null) com.opensolr.photos.sync.SyncScheduler.runNow(context)
        _applied.value = _applied.value + 1
    }
}
