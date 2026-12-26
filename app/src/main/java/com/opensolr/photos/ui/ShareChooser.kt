package com.opensolr.photos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.opensolr.photos.R
import com.opensolr.photos.search.PhotoHit
import com.opensolr.photos.ui.theme.LocalPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Share [hits]: a read-only link (with [viewModel] and a backup backend), ready at once, the original files, or
 * 1024 px copies. Files that have to be brought or made first go through [SharePrepareDialog].
 */
@Composable
fun ShareChooser(hits: List<PhotoHit>, fullScreen: Boolean = false, viewModel: AppViewModel? = null, onDismiss: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val p = LocalPalette.current
    val scope = rememberCoroutineScope()
    val items = remember(hits) { Actions.shareItems(hits) }
    val photoCount = items.count { it.mediaKind == com.opensolr.photos.media.Kind.PHOTO }
    // a link shows what the index holds: not offered while one of them is still on its way there
    val linkable = viewModel != null && viewModel.canLink && hits.none { it.pending }
    var linking by remember { mutableStateOf(false) }
    var locating by remember { mutableStateOf(false) }
    var prep by remember { mutableStateOf<SharePrep?>(null) }
    // everything on this phone goes straight to the share sheet; the rest is made ready in sight
    fun files(small: Boolean) {
        if (locating) return
        locating = true
        scope.launch {
            val made = SharePrep(context, items, small)
            if (made.locate() && withContext(Dispatchers.IO) { made.send() }) onDismiss() else prep = made
        }
    }
    if (linking && viewModel != null) {
        val linkTitle = remember(items) { if (items.size == 1) items[0].fileName.ifBlank { context.getString(R.string.sl_default_name) } else context.resources.getQuantityString(R.plurals.sl_items, items.size, Actions.formatCount(items.size.toLong())) }
        ShareLinkDialog(viewModel.itemsSpec(hits), linkTitle, live = false, viewModel = viewModel, fullScreen = fullScreen, onDismiss = onDismiss)
        return
    }
    prep?.let {
        SharePrepareDialog(it, fullScreen, onLink = if (linkable) ({ linking = true }) else null, onDismiss = onDismiss)
        return
    }
    // no photo in it and no link to offer: clips and PDFs go as their files, nothing to choose
    if (photoCount == 0 && !linkable) {
        androidx.compose.runtime.LaunchedEffect(items) { files(small = false) }
        return
    }
    val count = Actions.formatCount(items.size.toLong())
    val bytes = remember(items) { if (items.all { it.sizeBytes > 0 }) Actions.formatFileSize(items.sumOf { it.sizeBytes }) else "" }
    val away = remember(items) { items.count { com.opensolr.photos.storage.CloudFiles.has(it.id) || com.opensolr.photos.ui.screens.absentHere(it) } }
    val fromBackup = if (away > 0) pluralStringResource(R.plurals.sp_from_backup, away, Actions.formatCount(away.toLong())) else null

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), color = p.ink) } },
        title = { Text(if (photoCount == items.size) pluralStringResource(R.plurals.sh_title, items.size, count) else pluralStringResource(R.plurals.sh_files, items.size, count)) },
        text = { com.opensolr.photos.ui.KeyboardBack();
            // over the full screen viewer the status bar stays hidden
            if (fullScreen) HideStatusBar()
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (linkable) ChoiceOption(stringResource(R.string.sl_copy_link), stringResource(R.string.sp_link_sub), tag = stringResource(R.string.sp_fast)) { if (!locating) linking = true }
                val whole = listOfNotNull(bytes.ifBlank { null }, fromBackup)
                if (photoCount == 0) {
                    ChoiceOption(stringResource(R.string.sl_files), (listOf(stringResource(R.string.sl_files_sub)) + whole).joinToString("\n")) { files(small = false) }
                } else {
                    ChoiceOption(stringResource(R.string.sh_original), (listOf(stringResource(R.string.sh_original_sub)) + whole).joinToString("\n")) { files(small = false) }
                    ChoiceOption(stringResource(R.string.sh_small), listOfNotNull(stringResource(R.string.sh_small_sub), fromBackup).joinToString("\n")) { files(small = true) }
                }
                if (locating) LinearProgressIndicator(Modifier.fillMaxWidth(), color = p.accent, trackColor = p.hairline)
            }
        },
        containerColor = p.paper,
        titleContentColor = p.ink,
        textContentColor = p.muted,
    )
}

@Composable
internal fun ChoiceOption(title: String, sub: String, tag: String? = null, onClick: () -> Unit) {
    val p = LocalPalette.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(OptionCorner)
            .border(if (tag != null) 2.dp else 1.dp, if (tag != null) p.accent else p.ink, OptionCorner)
            .tapClickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold), color = p.ink, modifier = Modifier.weight(1f))
            if (tag != null) Text(tag, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), color = p.onAccentFill, modifier = Modifier.clip(OptionCorner).background(p.accentFill).padding(horizontal = 8.dp, vertical = 2.dp))
        }
        Text(sub, style = MaterialTheme.typography.bodyMedium, color = p.muted)
    }
}

private val OptionCorner = RoundedCornerShape(2.dp)

/** Keeps the status bar hidden while the dialog this is composed in is shown (over the full screen viewer). */
@Composable
internal fun HideStatusBar() {
    val dialogView = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.SideEffect {
        (dialogView.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window?.let { w ->
            androidx.core.view.WindowCompat.getInsetsController(w, w.decorView).apply {
                systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(androidx.core.view.WindowInsetsCompat.Type.statusBars())
            }
        }
    }
}
