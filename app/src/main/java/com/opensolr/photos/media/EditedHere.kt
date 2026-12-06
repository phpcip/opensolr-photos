package com.opensolr.photos.media

import android.content.Context

/**
 * Files the editor wrote outside the synced folders (an original brought down from the backup, edited over, or the
 * copy saved next to it): every scan takes them in with the synced folders, so the edit is indexed and backed up.
 */
object EditedHere {

    private const val PREFS = "opensolr_photos"
    private const val KEY = "edited_outside_paths"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun paths(context: Context): Set<String> = prefs(context).getStringSet(KEY, emptySet()).orEmpty()

    /** [absolutePath] kept when its folder is not one of [folders]; nothing to keep otherwise. */
    @Synchronized
    fun keepIfOutside(context: Context, absolutePath: String, folders: Set<String>) {
        if (absolutePath.isBlank()) return
        val root = android.os.Environment.getExternalStorageDirectory().absolutePath.trimEnd('/') + "/"
        val folder = absolutePath.removePrefix(root).substringBeforeLast('/', "")
        if (MediaScanner.inFolders(folder, folders)) return
        val now = paths(context) + absolutePath
        prefs(context).edit().putStringSet(KEY, now).apply()
    }

    @Synchronized
    fun forget(context: Context, gone: Set<String>) {
        if (gone.isEmpty()) return
        prefs(context).edit().putStringSet(KEY, paths(context) - gone).apply()
    }

    /** The folders whose photos stay in the clone: the synced [folders] and those the edited files are in. */
    fun keptRoots(context: Context, folders: Set<String>): List<String> =
        com.opensolr.photos.search.SearchFilters.folderRoots(folders + folders(context))

    /** The folders those files are in, relative to the storage root. */
    fun folders(context: Context): Set<String> {
        val root = android.os.Environment.getExternalStorageDirectory().absolutePath.trimEnd('/') + "/"
        return paths(context).mapTo(HashSet()) { it.removePrefix(root).substringBeforeLast('/', "") + "/" }
    }
}
