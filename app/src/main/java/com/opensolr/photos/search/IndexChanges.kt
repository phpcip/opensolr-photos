package com.opensolr.photos.search

import android.content.Context
import com.opensolr.photos.data.AppPrefs
import com.opensolr.photos.data.PhotoCache
import com.opensolr.photos.net.SolrClient

/**
 * What any device changed in the shared index since this phone last looked (edits, places, new items) read into
 * this phone's clone, so an edit made on one phone is the one every phone keeps and sends. Walked by the index's
 * own version numbers, a page at a time; an item with a change of this phone still waiting is left alone.
 */
object IndexChanges {

    private const val SP = "opensolr_photos"
    private const val PAGE = 1000

    suspend fun pull(context: Context, onCount: suspend (Int, Int) -> Unit = { _, _ -> }) {
        val prefs = AppPrefs(context)
        val connection = prefs.connection ?: return
        if (!prefs.cloneComplete) return
        val sp = context.getSharedPreferences(SP, Context.MODE_PRIVATE)
        val key = "version_cursor:" + connection.indexName
        val solr = SolrClient(connection)
        var cursor = sp.getLong(key, 0L)
        if (cursor <= 0L) {
            // the first time: the clone was just read whole, so only what changes from now on is followed
            val top = solr.select(listOf("q" to "*:*", "rows" to "1", "fl" to "_version_", "sort" to "_version_ desc"))
            val v = top.optJSONObject("response")?.optJSONArray("docs")?.optJSONObject(0)?.optLong("_version_") ?: 0L
            if (v > 0) sp.edit().putLong(key, v).apply()
            return
        }
        val cache = PhotoCache.of(context)
        val edits = EditRepository(context)
        // once: items kept as deleted although they were saved again under the same name come back
        if (!sp.getBoolean("deleted_checked", false)) {
            com.opensolr.photos.storage.Deletions.revive(context, cache.deletedAll())
            sp.edit().putBoolean("deleted_checked", true).apply()
        }
        var read = 0
        var all = 0
        while (true) {
            val answer = solr.select(listOf(
                "q" to "*:*", "fq" to "{!frange l=$cursor incl=false}_version_",
                "fl" to "id,_version_", "sort" to "_version_ asc", "rows" to PAGE.toString(),
            ))
            val docs = answer.optJSONObject("response")?.optJSONArray("docs") ?: break
            if (docs.length() == 0) break
            if (all == 0) all = answer.optJSONObject("response")?.optInt("numFound") ?: 0
            onCount(read, all)
            val ids = ArrayList<String>(docs.length())
            var top = cursor
            for (i in 0 until docs.length()) {
                val d = docs.optJSONObject(i) ?: continue
                d.optString("id").takeIf { it.isNotEmpty() }?.let { ids += it }
                top = maxOf(top, d.optLong("_version_"))
            }
            // a deleted name written again after its deletion is a new item
            com.opensolr.photos.storage.Deletions.revive(context, cache.deletedAmong(ids))
            val waiting = cache.pendingAmong(ids)
            edits.readDocsIntoCache(ids.filter { it !in waiting })
            com.opensolr.photos.data.CloneChanges.changed()
            cursor = top
            sp.edit().putLong(key, cursor).apply()
            read += docs.length()
            onCount(read, all)
            if (docs.length() < PAGE) break
        }
    }
}
