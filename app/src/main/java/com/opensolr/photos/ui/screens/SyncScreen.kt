package com.opensolr.photos.ui.screens

import com.opensolr.photos.ui.readable
import com.opensolr.photos.ui.Haptics
import com.opensolr.photos.ui.tapClickable
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.Icon
import androidx.compose.ui.res.painterResource
import com.opensolr.photos.R
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.opensolr.photos.ui.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import com.opensolr.photos.data.SyncSchedule
import com.opensolr.photos.ui.AccentButton
import com.opensolr.photos.ui.Actions
import com.opensolr.photos.ui.AppViewModel
import com.opensolr.photos.ui.GhostButton
import com.opensolr.photos.ui.InfoRow
import com.opensolr.photos.ui.Notice
import com.opensolr.photos.ui.Screen
import com.opensolr.photos.ui.ScreenHeader
import com.opensolr.photos.ui.SectionLabel
import com.opensolr.photos.ui.UiState
import com.opensolr.photos.ui.theme.LocalPalette

@Composable
fun SyncScreen(state: UiState, viewModel: AppViewModel) {
    val p = LocalPalette.current
    var confirmReset by remember { mutableStateOf(false) }
    var confirmReread by remember { mutableStateOf(false) }
    var confirmRebuildOcr by remember { mutableStateOf(false) }
    var confirmMissing by remember { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()).readable()
            .padding(horizontal = 20.dp)
    ) {
        ScreenHeader(stringResource(R.string.sync_title), onBack = { viewModel.back() })

        SectionLabel(stringResource(R.string.sync_status))
        Spacer(Modifier.height(14.dp))
        val sync = state.sync
        when {
            sync.running -> {
                Text(sync.phase.ifBlank { stringResource(R.string.sync_syncing) }, style = MaterialTheme.typography.titleMedium, color = p.ink)
                Spacer(Modifier.height(10.dp))
                if (sync.total > 0) {
                    LinearProgressIndicator(
                        progress = { sync.done.toFloat() / sync.total },
                        modifier = Modifier.fillMaxWidth().height(6.dp),
                        color = p.accent, trackColor = p.chip, strokeCap = StrokeCap.Butt, gapSize = 0.dp, drawStopIndicator = {},
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.sync_x_of_y, Actions.formatCount(sync.done.toLong()), Actions.formatCount(sync.total.toLong())), style = MaterialTheme.typography.bodyMedium, color = p.muted)
                } else {
                    LinearProgressIndicator(Modifier.fillMaxWidth().height(6.dp), color = p.accent, trackColor = p.chip, strokeCap = StrokeCap.Butt)
                }
            }

            sync.waiting -> Text(stringResource(R.string.stg_rs_wifi), style = MaterialTheme.typography.titleMedium, color = p.ink)
            sync.queued -> Text(stringResource(R.string.sync_queued), style = MaterialTheme.typography.titleMedium, color = p.ink)
            else -> Text(statusLine(state), style = MaterialTheme.typography.titleMedium, color = p.ink)
        }
        Spacer(Modifier.height(20.dp))

        state.lastReport?.let { report ->

            var showOutcome by remember(report.finishedAt) { mutableStateOf(System.currentTimeMillis() - report.finishedAt < OUTCOME_VISIBLE_MS) }
            LaunchedEffect(report.finishedAt) {
                if (showOutcome) { delay(OUTCOME_VISIBLE_MS); showOutcome = false }
            }
            // what the last run did, not while another one runs above it
            if (showOutcome && report.status == "ok" && !sync.running) {
                Text(report.outcome(), style = MaterialTheme.typography.bodyMedium, color = p.accent)
                Spacer(Modifier.height(14.dp))
            }
            if (report.message.isNotBlank()) {
                Spacer(Modifier.height(14.dp))
                // the notice says when it was written: a sync running now has not replaced it yet
                Notice(Actions.formatDate(report.finishedAt) + " · " + report.message)
            }
            if (state.missingHeld > 0) {
                Spacer(Modifier.height(10.dp))
                com.opensolr.photos.ui.GhostButton(stringResource(R.string.sy_remove_missing, Actions.formatCount(state.missingHeld.toLong())), onClick = { confirmMissing = true }, modifier = Modifier.fillMaxWidth())
            }
            if (report.recreated) {
                Spacer(Modifier.height(14.dp))
                Notice(stringResource(R.string.sync_recreated_text), title = stringResource(R.string.sync_recreated_title))
            }
            if (report.message.isNotBlank() || state.missingHeld > 0 || report.recreated) Spacer(Modifier.height(14.dp))
        }

        // always in sight, never inside a folded zone: without it not one PDF of another app is seen
        if (state.includePdfs && !state.pdfAccess) {
            Notice(stringResource(R.string.sync_pdfs_access_text), title = stringResource(R.string.sync_pdfs_access_title))
            Spacer(Modifier.height(8.dp))
            GhostButton(stringResource(R.string.sync_pdfs_access_allow), onClick = { viewModel.answerPdfAccess(true) }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(14.dp))
        }

        com.opensolr.photos.ui.Dock(Modifier.fillMaxWidth()) {
            HeaderItem(stringResource(R.string.sync_btn_resync), onClick = { viewModel.forceResync() }) {
                Icon(painterResource(R.drawable.ic_sync), contentDescription = null, tint = p.accent, modifier = Modifier.size(20.dp))
            }

            HeaderItem(stringResource(R.string.sync_btn_stop), active = state.sync.busy, onClick = { viewModel.stopSync() }) {
                Icon(
                    painterResource(R.drawable.ic_stop),
                    contentDescription = null,
                    tint = if (state.sync.busy) p.accent else p.muted,
                    modifier = Modifier.size(20.dp),
                )
            }
            HeaderItem(stringResource(R.string.sync_btn_reread), onClick = { confirmReread = true }) {
                Icon(painterResource(R.drawable.ic_reload), contentDescription = null, tint = p.ink, modifier = Modifier.size(20.dp))
            }
            HeaderItem(stringResource(R.string.sync_btn_documents), onClick = { confirmRebuildOcr = true }) {
                Icon(painterResource(R.drawable.ic_rebuild), contentDescription = null, tint = p.ink, modifier = Modifier.size(20.dp))
            }
            HeaderItem(stringResource(R.string.sync_btn_reset), onClick = { confirmReset = true }) {
                Icon(painterResource(R.drawable.ic_reset), contentDescription = null, tint = p.ink, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(Modifier.height(14.dp))

        // the numbers are there when the screen opens; the rest folds like the zones of Me, each where it was left
        state.lastReport?.let { report ->
            FilterGroup(stringResource(R.string.sync_last), 0, "sync_last_shut" !in state.meZonesOpen, { viewModel.toggleMeZone("sync_last_shut") }) {
                Column {
                    InfoRow(stringResource(R.string.sync_finished), Actions.formatDate(report.finishedAt))
                    InfoRow(stringResource(R.string.sync_result), resultLabel(report.status))
                    // read now, so a folder change shows at once instead of after the next sync
                    InfoRow(stringResource(R.string.sync_photos_folders), Actions.formatCount((state.liveFolderCount ?: report.localCount).toLong()))
                    InfoRow(stringResource(R.string.sync_photos_index), Actions.formatCount((state.liveIndexCount ?: report.indexAfter).toLong()))
                    if (state.parkedCount > 0) InfoRow(stringResource(R.string.sync_hidden), Actions.formatCount(state.parkedCount.toLong()))
                    Spacer(Modifier.height(18.dp))
                }
            }
        }
        FilterGroup(stringResource(R.string.sync_folders), 0, "sync_folders" in state.meZonesOpen, { viewModel.toggleMeZone("sync_folders") }) {
            Column {
                val context = androidx.compose.ui.platform.LocalContext.current
                // each indexed folder: a tap opens it in the phone's files app, nothing else
                com.opensolr.photos.search.SearchFilters.folderRoots(state.selectedFolders).forEach { root -> FolderRow(root) { Actions.openFolder(context, root) } }
                Spacer(Modifier.height(14.dp))
                GhostButton(stringResource(R.string.sync_change_folders), onClick = { viewModel.openFolders(Screen.Sync) }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(18.dp))
            }
        }
        FilterGroup(stringResource(R.string.sync_also), 0, "sync_also" in state.meZonesOpen, { viewModel.toggleMeZone("sync_also") }) {
            Column {
                val videoContext = androidx.compose.ui.platform.LocalContext.current
                val videoAsk = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { viewModel.setIncludeVideos(true) }
                KindSwitch(stringResource(R.string.sync_videos), stringResource(R.string.sync_videos_text), state.includeVideos) { on ->
                    val needs = on && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
                        androidx.core.content.ContextCompat.checkSelfPermission(videoContext, android.Manifest.permission.READ_MEDIA_VIDEO) != android.content.pm.PackageManager.PERMISSION_GRANTED
                    if (needs) videoAsk.launch(android.Manifest.permission.READ_MEDIA_VIDEO) else viewModel.setIncludeVideos(on)
                }
                HorizontalDivider(color = p.hairline)
                KindSwitch(stringResource(R.string.sync_pdfs), stringResource(R.string.sync_pdfs_text), state.includePdfs) { viewModel.setIncludePdfs(it) }
                if (state.includePdfs) {
                    Text(stringResource(R.string.sync_pdf_pages, Actions.formatCount(state.pdfMaxPages.toLong())), style = MaterialTheme.typography.bodyMedium, color = p.ink, modifier = Modifier.padding(top = 10.dp))
                    androidx.compose.material3.Slider(
                        value = state.pdfMaxPages.toFloat(),
                        onValueChange = { viewModel.setPdfMaxPages(it.toInt()) },
                        valueRange = 10f..500f,
                        steps = 48,
                        colors = androidx.compose.material3.SliderDefaults.colors(thumbColor = p.accent, activeTrackColor = p.accent, inactiveTrackColor = p.hairline),
                    )
                }
                Spacer(Modifier.height(18.dp))
            }
        }
        FilterGroup(stringResource(R.string.sync_auto), 0, "sync_auto" in state.meZonesOpen, { viewModel.toggleMeZone("sync_auto") }) {
            Column {
                ScheduleOption(stringResource(R.string.sync_daily), state.schedule == SyncSchedule.DAILY) { viewModel.setSchedule(SyncSchedule.DAILY) }
                HorizontalDivider(color = p.hairline)
                ScheduleOption(stringResource(R.string.sync_weekly), state.schedule == SyncSchedule.WEEKLY) { viewModel.setSchedule(SyncSchedule.WEEKLY) }
                HorizontalDivider(color = p.hairline)
                ScheduleOption(stringResource(R.string.sync_monthly), state.schedule == SyncSchedule.MONTHLY) { viewModel.setSchedule(SyncSchedule.MONTHLY) }
                HorizontalDivider(color = p.hairline)
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.sync_safety), style = MaterialTheme.typography.bodySmall, color = p.muted)
                Spacer(Modifier.height(18.dp))
            }
        }
        // Faces in every photo: only when the owner asks, with progress and a stop
        val faceScan by com.opensolr.photos.sync.FaceWorker.progress.collectAsState()
        var confirmFaceScan by remember { mutableStateOf(false) }
        FilterGroup(stringResource(R.string.fc_people), 0, faceScan.running || "sync_faces" in state.meZonesOpen, { viewModel.toggleMeZone("sync_faces") }) {
            Column {
                if (faceScan.running) {
                    Text(stringResource(R.string.fc_scan_progress, Actions.formatCount(faceScan.done.toLong()), Actions.formatCount(faceScan.total.toLong())), style = MaterialTheme.typography.bodyMedium, color = p.ink)
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { if (faceScan.total == 0) 0f else faceScan.done.toFloat() / faceScan.total },
                        modifier = Modifier.fillMaxWidth().height(6.dp), color = p.accent, trackColor = p.chip, strokeCap = StrokeCap.Butt, gapSize = 0.dp, drawStopIndicator = {},
                    )
                    Spacer(Modifier.height(12.dp))
                    GhostButton(stringResource(R.string.sync_btn_stop), onClick = { viewModel.stopFaceScan() }, modifier = Modifier.fillMaxWidth())
                } else {
                    GhostButton(stringResource(R.string.fc_scan_all), onClick = { confirmFaceScan = true }, modifier = Modifier.fillMaxWidth())
                }
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.fc_scan_text), style = MaterialTheme.typography.bodySmall, color = p.muted)
                Spacer(Modifier.height(18.dp))
            }
        }
        if (confirmFaceScan) {
            AlertDialog(
                onDismissRequest = { confirmFaceScan = false },
                title = { Text(stringResource(R.string.fc_scan_all)) },
                text = { com.opensolr.photos.ui.KeyboardBack(); Text(stringResource(R.string.fc_scan_text)) },
                confirmButton = { TextButton(onClick = { confirmFaceScan = false; viewModel.startFaceScan() }) { Text(stringResource(R.string.fc_scan_start), color = p.accent) } },
                dismissButton = { TextButton(onClick = { confirmFaceScan = false }) { Text(stringResource(R.string.sync_cancel), color = p.ink) } },
                containerColor = p.paper,
                titleContentColor = p.ink,
                textContentColor = p.muted,
            )
        }
        FilterGroup(stringResource(R.string.sync_buttons_zone), 0, "sync_buttons" in state.meZonesOpen, { viewModel.toggleMeZone("sync_buttons") }) {
            Column {
                ButtonDoes(R.drawable.ic_sync, stringResource(R.string.sync_btn_resync), androidx.compose.ui.res.stringArrayResource(R.array.sync_does_resync))
                ButtonDoes(R.drawable.ic_stop, stringResource(R.string.sync_btn_stop), androidx.compose.ui.res.stringArrayResource(R.array.sync_does_stop))
                ButtonDoes(R.drawable.ic_reload, stringResource(R.string.sync_btn_reread), androidx.compose.ui.res.stringArrayResource(R.array.sync_does_reread))
                ButtonDoes(R.drawable.ic_rebuild, stringResource(R.string.sync_btn_documents), androidx.compose.ui.res.stringArrayResource(R.array.sync_does_documents))
                ButtonDoes(R.drawable.ic_reset, stringResource(R.string.sync_btn_reset), androidx.compose.ui.res.stringArrayResource(R.array.sync_does_reset), last = true)
                Spacer(Modifier.height(18.dp))
            }
        }
        Spacer(Modifier.height(40.dp))
    }

    if (confirmMissing) {
        com.opensolr.photos.ui.CountedDelete(
            title = stringResource(R.string.sy_remove_missing, Actions.formatCount(state.missingHeld.toLong())), text = stringResource(R.string.sy_missing_text), count = state.missingHeld,
            onDismiss = { confirmMissing = false }, onDelete = { confirmMissing = false; viewModel.removeMissingPhotos() },
        )
    }

    if (confirmRebuildOcr) {
        AlertDialog(
            onDismissRequest = { confirmRebuildOcr = false },
            title = { Text(stringResource(R.string.sync_ocr_q)) },
            text = { com.opensolr.photos.ui.KeyboardBack(); Text(stringResource(R.string.sync_ocr_text)) },
            confirmButton = { TextButton(onClick = { confirmRebuildOcr = false; viewModel.rebuildOcr() }) { Text(stringResource(R.string.sync_rebuild), color = p.accent) } },
            dismissButton = { TextButton(onClick = { confirmRebuildOcr = false }) { Text(stringResource(R.string.sync_cancel), color = p.ink) } },
            containerColor = p.paper,
            titleContentColor = p.ink,
            textContentColor = p.muted,
        )
    }

    if (confirmReread) {
        AlertDialog(
            onDismissRequest = { confirmReread = false },
            title = { Text(stringResource(R.string.sync_reread_q)) },
            text = { com.opensolr.photos.ui.KeyboardBack();
                Text(
                    stringResource(R.string.sync_reread_text)
                )
            },
            confirmButton = { TextButton(onClick = { confirmReread = false; viewModel.rereadAll() }) { Text(stringResource(R.string.sync_btn_reread), color = p.accent) } },
            dismissButton = { TextButton(onClick = { confirmReread = false }) { Text(stringResource(R.string.sync_cancel), color = p.ink) } },
            containerColor = p.paper,
            titleContentColor = p.ink,
            textContentColor = p.muted,
        )
    }

    if (confirmReset) {
        com.opensolr.photos.ui.CountedDelete(
            title = stringResource(R.string.sync_reset_q), text = stringResource(R.string.sync_reset_text), count = (state.liveIndexCount ?: 0).toInt(),
            onDismiss = { confirmReset = false }, okLabel = stringResource(R.string.sync_btn_reset),
        ) { confirmReset = false; viewModel.resetIndex() }
    }
}

@Composable
private fun KindSwitch(title: String, text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val view = androidx.compose.ui.platform.LocalView.current
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = p.ink)
            Text(text, style = MaterialTheme.typography.bodySmall, color = p.muted)
        }
        Spacer(Modifier.width(12.dp))
        androidx.compose.material3.Switch(
            checked = checked,
            onCheckedChange = { Haptics.toggle(view, it); onChange(it) },
            colors = androidx.compose.material3.SwitchDefaults.colors(checkedTrackColor = p.accentFill, checkedThumbColor = p.onAccentFill, uncheckedTrackColor = p.chip, uncheckedBorderColor = p.hairline, uncheckedThumbColor = p.muted),
        )
    }
}

@Composable
private fun ScheduleOption(label: String, selected: Boolean, onSelect: () -> Unit) {
    val view = androidx.compose.ui.platform.LocalView.current
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().tapClickable(onClick = onSelect).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = { Haptics.tap(view); onSelect() }, colors = RadioButtonDefaults.colors(selectedColor = p.accent, unselectedColor = p.muted))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = p.ink)
    }
}

private const val OUTCOME_VISIBLE_MS = 8000L

@Composable
private fun statusLine(state: UiState): String {
    val report = state.lastReport ?: return stringResource(R.string.st_none)
    return when (report.status) {
        "ok" -> when {
            report.localCount == 0 -> stringResource(R.string.st_no_photos)
            report.added + report.deleted == 0 && report.failed > 0 -> stringResource(R.string.st_none_read)
            else -> stringResource(R.string.st_in_step)
        }
        "stopped_quota" -> stringResource(R.string.st_quota)
        "stopped_plan_limit" -> stringResource(R.string.st_plan)
        "sign_in_required" -> stringResource(R.string.st_sign_in)
        "rebuild_required" -> stringResource(R.string.st_rebuild)
        "update_app" -> stringResource(R.string.st_update)
        "waiting_battery" -> stringResource(R.string.st_battery, report.message)
        "retry_later" -> stringResource(R.string.st_retry)
        else -> stringResource(R.string.st_failed)
    }
}

@Composable
private fun resultLabel(status: String): String = when (status) {
    "ok" -> stringResource(R.string.rs_ok)
    "stopped_quota" -> stringResource(R.string.rs_quota)
    "stopped_plan_limit" -> stringResource(R.string.rs_plan)
    "sign_in_required" -> stringResource(R.string.rs_sign_in)
    "rebuild_required" -> stringResource(R.string.rs_rebuild)
    "update_app" -> stringResource(R.string.rs_update)
    "waiting_battery" -> stringResource(R.string.rs_battery)
    "retry_later" -> stringResource(R.string.rs_retry)
    else -> stringResource(R.string.rs_failed)
}

/** An indexed folder: its name, the full path under it; a tap opens it in the phone's files app. */
@Composable
private fun FolderRow(relative: String, onOpen: () -> Unit) {
    val p = LocalPalette.current
    val trimmed = relative.trim('/')
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().tapClickable(onClick = onOpen).padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(trimmed.substringAfterLast('/').ifBlank { "/" }, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), color = p.ink)
                Text(Actions.fullFolderPath(relative), style = MaterialTheme.typography.bodySmall, color = p.muted)
            }
            Icon(painterResource(R.drawable.ic_open), contentDescription = null, tint = p.accent, modifier = Modifier.size(18.dp))
        }
        HorizontalDivider(color = p.hairline, thickness = 1.dp)
    }
}

/** One button of the Sync screen explained: its icon and name, then what it does, a point at a time. */
@Composable
private fun ButtonDoes(icon: Int, name: String, points: Array<String>, last: Boolean = false) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(icon), contentDescription = null, tint = p.accent, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(name, style = MaterialTheme.typography.titleSmall, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = p.ink)
        }
        points.forEach { point ->
            Row(Modifier.padding(start = 30.dp, top = 6.dp)) {
                Text("\u2022", style = MaterialTheme.typography.bodyMedium, color = p.accent)
                Spacer(Modifier.width(8.dp))
                Text(point, style = MaterialTheme.typography.bodyMedium, color = p.muted)
            }
        }
    }
    if (!last) HorizontalDivider(color = p.hairline)
}
