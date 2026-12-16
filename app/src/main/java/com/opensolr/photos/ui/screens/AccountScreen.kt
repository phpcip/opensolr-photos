package com.opensolr.photos.ui.screens

import com.opensolr.photos.ui.readable
import com.opensolr.photos.ui.Haptics
import com.opensolr.photos.R
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.opensolr.photos.ui.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.opensolr.photos.BuildConfig
import com.opensolr.photos.data.SearchCache
import com.opensolr.photos.ui.AccentButton
import com.opensolr.photos.ui.Actions
import kotlinx.coroutines.launch
import com.opensolr.photos.ui.AppViewModel
import com.opensolr.photos.ui.GhostButton
import com.opensolr.photos.ui.InfoRow
import com.opensolr.photos.ui.Notice
import com.opensolr.photos.ui.ScreenHeader
import com.opensolr.photos.ui.SectionLabel
import com.opensolr.photos.ui.SubZone
import com.opensolr.photos.ui.UiState
import com.opensolr.photos.ui.UsageRow
import com.opensolr.photos.ui.theme.LocalPalette

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun AccountScreen(state: UiState, viewModel: AppViewModel) {
    val view = androidx.compose.ui.platform.LocalView.current
    val p = LocalPalette.current
    val context = LocalContext.current
    var confirmSignOut by remember { mutableStateOf(false) }
    var discloseLocation by remember { mutableStateOf(false) }
    var getApp by remember { mutableStateOf(false) }
    val account = state.account

    LaunchedEffect(Unit) {
        viewModel.refreshCacheInfo()
        viewModel.refreshPlacesToWrite()
        viewModel.refreshFolderCounts()
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()).readable()
            .padding(horizontal = 20.dp)
    ) {
        ScreenHeader(stringResource(R.string.acc_title), onBack = { viewModel.back() })

        FilterGroup(stringResource(R.string.acc_zone_updates), if (state.update != null) 1 else 0, "updates" in state.meZonesOpen, { viewModel.toggleMeZone("updates") }) {
            Column {

                InfoRow(stringResource(R.string.acc_app_version), BuildConfig.VERSION_NAME)
                Spacer(Modifier.height(10.dp))
                GhostButton(
                    if (state.updateChecking) stringResource(R.string.acc_checking) else stringResource(R.string.acc_check_updates),
                    onClick = { viewModel.checkForUpdateNow() },
                    enabled = !state.updateChecking,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (state.updateResult == null) {
                    state.update?.let { newer ->
                        Spacer(Modifier.height(12.dp))
                        Notice(newer.notes.ifBlank { stringResource(R.string.acc_update_notes) }, title = stringResource(R.string.acc_version_available, newer.version))
                        Spacer(Modifier.height(10.dp))
                        UpdateButton(state, newer, viewModel)
                    }
                }
                state.updateResult?.let { result ->
                    Spacer(Modifier.height(12.dp))
                    Notice(result, title = if (state.update != null) stringResource(R.string.acc_update_available) else stringResource(R.string.acc_version))

                    state.update?.let { newer ->
                        Spacer(Modifier.height(10.dp))
                        UpdateButton(state, newer, viewModel)
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
        }
        // who, what is used of the plan, the index, and what can be done with the account: one zone, a part at a time
        FilterGroup(stringResource(R.string.acc_zone_info), state.planWarnings.size, "info" in state.meZonesOpen, { viewModel.toggleMeZone("info") }) {
            Column {
                state.planWarnings.forEach { warning ->
                    Notice(warning.text, title = warning.title)
                    Spacer(Modifier.height(10.dp))
                }
                InfoRow(stringResource(R.string.acc_email), state.email ?: "")
                account?.let { InfoRow(stringResource(R.string.acc_plan), it.planLabel, onOpen = { Actions.openUrl(context, Actions.DASHBOARD_URL) }) }
                Spacer(Modifier.height(18.dp))
                com.opensolr.photos.ui.Dock(Modifier.fillMaxWidth()) {
                    HeaderItem(stringResource(R.string.acc_dock_account), lines = 2, onClick = { Actions.openUrl(context, Actions.DASHBOARD_URL) }) {
                        DockIcon(R.drawable.ic_open)
                    }
                    state.indexName?.let { name ->
                        HeaderItem(stringResource(R.string.acc_dock_index), lines = 2, onClick = { Actions.openUrl(context, Actions.indexUrl(name)) }) {
                            DockIcon(R.drawable.ic_index)
                        }
                    }
                    HeaderItem(stringResource(R.string.acc_dock_privacy), lines = 2, onClick = { Actions.openUrl(context, Actions.PRIVACY_URL) }) {
                        DockIcon(R.drawable.ic_shield)
                    }
                    HeaderItem(stringResource(R.string.acc_dock_delete), lines = 2, onClick = { Actions.openUrl(context, Actions.DELETE_ACCOUNT_URL) }) {
                        DockIcon(R.drawable.ic_delete)
                    }
                }

                Spacer(Modifier.height(24.dp))
                SectionLabel(stringResource(R.string.acc_sec_usage))
                if (account != null) {
                    UsageRow(
                        stringResource(R.string.acc_disk),
                        Actions.formatMb(account.diskUsedMb), Actions.formatMb(account.diskLimitMb),
                        if (account.diskLimitMb > 0) (account.diskUsedMb / account.diskLimitMb).toFloat() else null,
                    )
                    UsageRow(
                        stringResource(R.string.acc_bw),
                        Actions.formatMb(account.bandwidthUsedMb), Actions.formatMb(account.bandwidthLimitMb),
                        if (account.bandwidthLimitMb > 0) (account.bandwidthUsedMb / account.bandwidthLimitMb).toFloat() else null,
                    )
                    if (account.maxAiRequests > 0) {
                        UsageRow(
                            stringResource(R.string.acc_ai_month),
                            Actions.formatCount(account.aiRequestsUsed.toLong()), Actions.formatCount(account.maxAiRequests.toLong()),
                            account.aiRequestsUsed.toFloat() / account.maxAiRequests,
                        )
                    } else {
                        InfoRow(stringResource(R.string.acc_ai_month), stringResource(R.string.acc_no_cap))
                    }
                    InfoRow(stringResource(R.string.acc_photos_month), account.photosPerMonth?.let { stringResource(R.string.acc_about, Actions.formatCount(it.toLong())) } ?: stringResource(R.string.acc_no_cap))
                    account.photosLeftThisMonth?.let { InfoRow(stringResource(R.string.acc_photos_left), stringResource(R.string.acc_about, Actions.formatCount(it.toLong()))) }
                    InfoRow(stringResource(R.string.acc_updated), Actions.formatDate(account.refreshedAt))
                }
                state.accountError?.let {
                    Spacer(Modifier.height(14.dp))
                    Notice(it, title = stringResource(R.string.acc_could_not_refresh))
                }
                Spacer(Modifier.height(14.dp))
                GhostButton(if (state.accountRefreshing) stringResource(R.string.acc_refreshing) else stringResource(R.string.acc_refresh), onClick = { viewModel.refreshAccount() }, enabled = !state.accountRefreshing, modifier = Modifier.fillMaxWidth())
                if (account != null) {
                    Spacer(Modifier.height(14.dp))
                    Notice(stringResource(R.string.acc_limit_text), title = stringResource(R.string.acc_limit_title))
                }

                Spacer(Modifier.height(24.dp))
                SectionLabel(stringResource(R.string.acc_sec_index))
                if (account != null) {
                    // the same number the Sync screen shows: a PDF once, whatever its pages
                    (state.liveIndexCount?.toLong() ?: account.indexedDocs).let { if (it > 0) InfoRow(stringResource(R.string.acc_photos_index), Actions.formatCount(it)) }
                    InfoRow(stringResource(R.string.acc_meaning_search), if (account.vectorAllowed) stringResource(R.string.acc_included) else stringResource(R.string.acc_not_included))
                    InfoRow(stringResource(R.string.acc_indexes), stringResource(R.string.acc_x_of_y, account.indexesUsed.toString(), account.indexLimit.toString()))
                }
                Spacer(Modifier.height(18.dp))
            }
        }
        // the read-only album links of the index: copy or remove each
        if (state.storage != null) {
            FilterGroup(stringResource(R.string.sl_zone), 0, "links" in state.meZonesOpen, { viewModel.toggleMeZone("links") }) {
                AlbumLinks(viewModel)
            }
        }
        FilterGroup(stringResource(R.string.stg_zone), 0, "set_backup" in state.meZonesOpen, { viewModel.toggleMeZone("set_backup") }) {
            val backupSpot = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
            LaunchedEffect(state.meFocus) {
                if (state.meFocus == "set_backup") {
                    repeat(12) { androidx.compose.runtime.withFrameNanos { } }
                    runCatching { backupSpot.bringIntoView() }
                    viewModel.meFocusDone()
                }
            }
            Column(Modifier.bringIntoViewRequester(backupSpot)) {
                Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.stg_mobile_data), style = MaterialTheme.typography.bodyLarge, color = p.ink)
                        Text(stringResource(R.string.stg_mobile_data_text), style = MaterialTheme.typography.bodySmall, color = p.muted)
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked = state.useMobileData,
                        onCheckedChange = { viewModel.setUseMobileData(it); Haptics.toggle(view, it) },
                        colors = SwitchDefaults.colors(checkedTrackColor = p.accentFill, checkedThumbColor = p.onAccentFill, uncheckedTrackColor = p.chip, uncheckedBorderColor = p.hairline, uncheckedThumbColor = p.muted),
                    )
                }
                state.storage?.let { storage ->
                    Text(stringResource(R.string.stg_quality), style = MaterialTheme.typography.bodyLarge, color = p.ink)
                    Spacer(Modifier.height(4.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(com.opensolr.photos.data.StorageConfig.QUALITY_ORIGINAL to stringResource(R.string.stg_quality_original), com.opensolr.photos.data.StorageConfig.QUALITY_1080 to stringResource(R.string.stg_quality_1080)).forEach { (q, name) ->
                            val on = storage.quality == q
                            Text(
                                name,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (on) p.accent else p.ink,
                                modifier = Modifier
                                    .border(if (on) 1.5.dp else 1.dp, if (on) p.accent else p.hairline, androidx.compose.foundation.shape.RoundedCornerShape(2.dp))
                                    .background(if (on) p.paper else p.chip, androidx.compose.foundation.shape.RoundedCornerShape(2.dp))
                                    .clickable { Haptics.tap(view); viewModel.setBackupQuality(q) }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
                val backend = state.storage
                if (backend != null) InfoRow(kindLabel(backend.kind), backend.label.ifBlank { backend.host })
                Spacer(Modifier.height(12.dp))
                Text(stringResource(if (backend != null) R.string.stg_open_set_text else R.string.stg_open_text), style = MaterialTheme.typography.bodySmall, color = p.muted)
                Spacer(Modifier.height(10.dp))
                GhostButton(
                    stringResource(if (backend != null) R.string.stg_open_set else R.string.stg_open),
                    onClick = { viewModel.openStorage() },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(18.dp))
            }
        }
        FilterGroup(stringResource(R.string.acc_zone_settings), 0, "settings" in state.meZonesOpen, { viewModel.toggleMeZone("settings") }) {
            Column {

                // what is read on this phone and what Opensolr reads: the text in the photos, and the PDFs
                SubZone(stringResource(R.string.dp_zone), "set_data" in state.meZonesOpen, { viewModel.toggleMeZone("set_data") }) {
                    Column {
                        Spacer(Modifier.height(10.dp))
                        WhereRead(
                            stringResource(R.string.ocr_zone), stringResource(R.string.ocr_text), state.ocrOnPhone,
                            stringResource(R.string.ocr_on_server_text), stringResource(R.string.ocr_on_phone_text),
                        ) { viewModel.setOcrOnPhone(it) }
                        Spacer(Modifier.height(20.dp))
                        WhereRead(
                            stringResource(R.string.sync_pdfs), stringResource(R.string.dp_pdf_text), state.pdfOnPhone,
                            stringResource(R.string.dp_pdf_on_server_text), stringResource(R.string.dp_pdf_on_phone_text),
                        ) { viewModel.setPdfOnPhone(it) }
                        Spacer(Modifier.height(14.dp))
                        Text(stringResource(R.string.dp_plan_text), style = MaterialTheme.typography.bodySmall, color = p.muted)
                        Spacer(Modifier.height(16.dp))
                    }
                }
                SubZone(stringResource(R.string.acc_feedback), "set_feedback" in state.meZonesOpen, { viewModel.toggleMeZone("set_feedback") }) {
                    Column {
                        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    stringResource(R.string.acc_haptics_text),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = p.muted,
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Switch(
                                checked = state.hapticsEnabled,
                                onCheckedChange = { viewModel.setHaptics(it); Haptics.toggle(view, it) },
                                colors = SwitchDefaults.colors(checkedTrackColor = p.accentFill, checkedThumbColor = p.onAccentFill, uncheckedTrackColor = p.chip, uncheckedBorderColor = p.hairline, uncheckedThumbColor = p.muted),
                            )
                        }
                    }
                }
                SubZone(stringResource(R.string.acc_language), "set_language" in state.meZonesOpen, { viewModel.toggleMeZone("set_language") }) {
                    Column {
                        Spacer(Modifier.height(6.dp))
                        Text(stringResource(R.string.acc_language_text), style = MaterialTheme.typography.bodySmall, color = p.muted)
                        Spacer(Modifier.height(10.dp))
                        val chosenLanguage = remember { com.opensolr.photos.ui.AppLanguage.chosen(context) }
                        androidx.compose.foundation.layout.FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            (listOf("" to stringResource(R.string.acc_language_phone)) + com.opensolr.photos.ui.AppLanguage.SUPPORTED).forEach { (tag, name) ->
                                val on = tag == chosenLanguage
                                Text(
                                    name,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (on) p.accent else p.ink,
                                    modifier = Modifier
                                        .border(if (on) 1.5.dp else 1.dp, if (on) p.accent else p.hairline, androidx.compose.foundation.shape.RoundedCornerShape(2.dp))
                                        .background(if (on) p.paper else p.chip, androidx.compose.foundation.shape.RoundedCornerShape(2.dp))
                                        .clickable {
                                            Haptics.tap(view)
                                            var host: android.content.Context? = context
                                            while (host is android.content.ContextWrapper && host !is android.app.Activity) host = host.baseContext
                                            (host as? android.app.Activity)?.let { com.opensolr.photos.ui.AppLanguage.choose(it, tag) }
                                        }
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                )
                            }
                        }
                    }
                }
                SubZone(stringResource(R.string.acc_places), "set_places" in state.meZonesOpen, { viewModel.toggleMeZone("set_places") }) {
                    Column {
                        val locationAsk = androidx.activity.compose.rememberLauncherForActivityResult(
                            androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()
                        ) { viewModel.refreshPlacesToWrite() }
                        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.acc_place_new), style = MaterialTheme.typography.bodyLarge, color = p.ink)
                                Text(
                                    stringResource(R.string.acc_place_new_text),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = p.muted,
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Switch(
                                checked = state.autoPlace,
                                onCheckedChange = { on ->
                                    Haptics.toggle(view, on)
                                    viewModel.setAutoPlace(on)
                                    // Google Play: say what the location is for, before Android asks for it.
                                    if (on && !state.autoPlaceLocation) discloseLocation = true
                                },
                                colors = SwitchDefaults.colors(checkedTrackColor = p.accentFill, checkedThumbColor = p.onAccentFill, uncheckedTrackColor = p.chip, uncheckedBorderColor = p.hairline, uncheckedThumbColor = p.muted),
                            )
                        }
                        if (discloseLocation) {
                            AlertDialog(
                                onDismissRequest = { discloseLocation = false },
                                title = { Text(stringResource(R.string.acc_loc_title)) },
                                text = { Text(stringResource(R.string.acc_loc_text)) },
                                confirmButton = {
                                    TextButton(onClick = {
                                        discloseLocation = false
                                        locationAsk.launch(arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION))
                                    }) { Text(stringResource(R.string.acc_loc_allow), color = p.accent) }
                                },
                                dismissButton = { TextButton(onClick = { discloseLocation = false }) { Text(stringResource(R.string.acc_loc_not_now), color = p.ink) } },
                                containerColor = p.paper,
                                titleContentColor = p.ink,
                                textContentColor = p.muted,
                            )
                        }
                        if (state.autoPlace && !state.autoPlaceLocation) {
                            Text(
                                stringResource(R.string.acc_place_no_location),
                                style = MaterialTheme.typography.bodySmall,
                                color = p.muted,
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                        if (state.placesToWrite > 0) {
                            val writePlaces = rememberPlaceWriter(viewModel)
                            Text(
                                pluralStringResource(R.plurals.acc_places_pending, state.placesToWrite, Actions.formatCount(state.placesToWrite.toLong())),
                                style = MaterialTheme.typography.bodySmall,
                                color = p.muted,
                            )
                            Spacer(Modifier.height(8.dp))
                            GhostButton(stringResource(R.string.acc_save_places), onClick = writePlaces, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
                SubZone(stringResource(R.string.acc_tuning), "set_tuning" in state.meZonesOpen, { viewModel.toggleMeZone("set_tuning") }) {
                    Column {
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.acc_balance), style = MaterialTheme.typography.bodyLarge, color = p.ink)
                                Text(stringResource(R.string.acc_balance_text), style = MaterialTheme.typography.bodySmall, color = p.muted)
                            }
                            Spacer(Modifier.width(12.dp))
                            GhostButton(
                                stringResource(R.string.acc_reset),
                                onClick = { viewModel.setLexicalWeight(com.opensolr.photos.data.AppPrefs.DEFAULT_LEXICAL_WEIGHT) },
                                enabled = state.lexicalWeight != com.opensolr.photos.data.AppPrefs.DEFAULT_LEXICAL_WEIGHT &&
                                    state.account?.vectorAllowed == true,
                            )
                        }

                        val limits = state.account
                        val balanceUsable = limits != null && limits.vectorAllowed &&
                            (limits.maxAiRequests <= 0 || limits.aiRequestsUsed < limits.maxAiRequests)
                        if (!balanceUsable) {
                            Text(
                                if (limits?.vectorAllowed == true) stringResource(R.string.acc_balance_quota)
                                else stringResource(R.string.acc_balance_plan),
                                style = MaterialTheme.typography.bodySmall, color = p.muted,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                        val balanceView = androidx.compose.ui.platform.LocalView.current
                        var balance by remember(state.lexicalWeight) { mutableStateOf(state.lexicalWeight) }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.acc_semantic), style = MaterialTheme.typography.bodySmall, color = p.muted)
                            androidx.compose.material3.Slider(
                                value = balance,
                                onValueChange = { v ->
                                    val stepped = (Math.round(v * 20) / 20f).coerceIn(0f, 1f)
                                    if (stepped != balance) com.opensolr.photos.ui.Haptics.tick(balanceView, strong = false)
                                    balance = stepped
                                },
                                onValueChangeFinished = { viewModel.setLexicalWeight(balance) },
                                valueRange = 0f..1f,
                                steps = 19,
                                enabled = balanceUsable,
                                colors = androidx.compose.material3.SliderDefaults.colors(thumbColor = p.accentFill, activeTrackColor = p.accentFill, inactiveTrackColor = p.chip, activeTickColor = p.accentFill, inactiveTickColor = p.hairline),
                                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                            )
                            Text(stringResource(R.string.acc_lexical), style = MaterialTheme.typography.bodySmall, color = p.muted)
                            Spacer(Modifier.width(10.dp))
                            Text(String.format(java.util.Locale.US, "%.2f", balance), style = MaterialTheme.typography.bodyLarge, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = p.ink)
                        }
                        // How many of the typed words must match, in three steps.
                        Spacer(Modifier.height(16.dp))
                        Text(stringResource(R.string.acc_match), style = MaterialTheme.typography.bodyLarge, color = p.ink)
                        var level by remember(state.matchLevel) { mutableStateOf(state.matchLevel) }
                        androidx.compose.material3.Slider(
                            value = level.toFloat(),
                            onValueChange = { v ->
                                val next = Math.round(v).coerceIn(0, 2)
                                if (next != level) com.opensolr.photos.ui.Haptics.tick(balanceView, strong = false)
                                level = next
                            },
                            onValueChangeFinished = { viewModel.setMatchLevel(level) },
                            valueRange = 0f..2f,
                            steps = 1,
                            colors = androidx.compose.material3.SliderDefaults.colors(thumbColor = p.accentFill, activeTrackColor = p.accentFill, inactiveTrackColor = p.chip, activeTickColor = p.accentFill, inactiveTickColor = p.hairline),
                        )
                        Row(Modifier.fillMaxWidth()) {
                            listOf(R.string.acc_match_flexible, R.string.acc_match_balanced, R.string.acc_match_strict).forEachIndexed { i, label ->
                                Text(
                                    stringResource(label),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = if (i == level) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Medium,
                                    color = if (i == level) p.accent else p.muted,
                                    textAlign = when (i) { 0 -> androidx.compose.ui.text.style.TextAlign.Start; 1 -> androidx.compose.ui.text.style.TextAlign.Center; else -> androidx.compose.ui.text.style.TextAlign.End },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
                SubZone(stringResource(R.string.acc_cache), "set_cache" in state.meZonesOpen, { viewModel.toggleMeZone("set_cache") }) {
                    Column {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            stringResource(R.string.acc_cache_text),
                            style = MaterialTheme.typography.bodyMedium, color = p.muted,
                        )
                        Spacer(Modifier.height(14.dp))

                        var seconds by remember(state.cacheSeconds) { mutableStateOf(state.cacheSeconds.toString()) }
                        com.opensolr.photos.ui.OutlinedTextBox(
                            value = seconds,
                            onValueChange = { typed -> seconds = typed.filter { it.isDigit() }.take(6) },
                            label = { Text(stringResource(R.string.acc_cache_seconds)) },
                            supportingText = { Text(stringResource(R.string.acc_cache_limits, SearchCache.MIN_SECONDS.toString(), state.cacheSeconds.toString())) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            GhostButton(
                                stringResource(R.string.acc_save),
                                onClick = { viewModel.setCacheSeconds(seconds.toIntOrNull() ?: SearchCache.DEFAULT_SECONDS) },
                                enabled = seconds.toIntOrNull()?.let { it != state.cacheSeconds } ?: false,
                                modifier = Modifier.weight(1f),
                            )
                            GhostButton(
                                if (state.cachedCount > 0) stringResource(R.string.acc_clear_cache_n, state.cachedCount.toString()) else stringResource(R.string.acc_clear_cache),
                                onClick = { viewModel.clearSearchCache() },
                                enabled = state.cachedCount > 0,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
        }
        FilterGroup(stringResource(R.string.acc_advanced), 0, "advanced" in state.meZonesOpen, { viewModel.toggleMeZone("advanced") }) {
            Column {
                Text(
                    stringResource(R.string.acc_regular_index),
                    style = MaterialTheme.typography.bodyMedium, color = p.muted,
                )
                Spacer(Modifier.height(14.dp))
                // The index is managed, and deleted if wanted, in the Opensolr app, or in the control panel without it.
                GhostButton(stringResource(R.string.acc_open_index), onClick = {
                    if (!Actions.openInOpensolrApp(context, state.indexName)) getApp = true
                }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                GhostButton(stringResource(R.string.acc_sign_out), onClick = { confirmSignOut = true }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(18.dp))
            }
        }
        Spacer(Modifier.height(40.dp))
    }

    if (getApp) {
        AlertDialog(
            onDismissRequest = { getApp = false },
            title = { Text(stringResource(R.string.acc_get_app_title)) },
            text = { Text(stringResource(R.string.acc_get_app_text)) },
            confirmButton = { TextButton(onClick = { getApp = false; Actions.openUrl(context, Actions.OPENSOLR_APP_URL) }) { Text(stringResource(R.string.acc_get_app_install), color = p.accent) } },
            dismissButton = { TextButton(onClick = { getApp = false; Actions.openUrl(context, Actions.DASHBOARD_URL) }) { Text(stringResource(R.string.acc_get_app_browser), color = p.ink) } },
            containerColor = p.paper,
            titleContentColor = p.ink,
            textContentColor = p.muted,
        )
    }

    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text(stringResource(R.string.acc_sign_out_q)) },
            text = { Text(stringResource(R.string.acc_sign_out_text)) },
            confirmButton = { TextButton(onClick = { confirmSignOut = false; viewModel.signOut() }) { Text(stringResource(R.string.acc_sign_out), color = p.accent) } },
            dismissButton = { TextButton(onClick = { confirmSignOut = false }) { Text(stringResource(R.string.acc_cancel), color = p.ink) } },
            containerColor = p.paper,
            titleContentColor = p.ink,
            textContentColor = p.muted,
        )
    }
}

@Composable
private fun UpdateButton(state: UiState, newer: com.opensolr.photos.net.UpdateCheck.Update, viewModel: AppViewModel) {
    val context = LocalContext.current
    if (com.opensolr.photos.net.SelfUpdate.fromStore(context)) {
        AccentButton(stringResource(R.string.acc_update_now, newer.version), onClick = { com.opensolr.photos.net.SelfUpdate.openStore(context) }, modifier = Modifier.fillMaxWidth())
        return
    }
    if (com.opensolr.photos.BuildConfig.PLAY_BUILD) {
        AccentButton(stringResource(R.string.acc_update_now, newer.version), onClick = { com.opensolr.photos.net.SelfUpdate.openRelease(context, newer.pageUrl) }, modifier = Modifier.fillMaxWidth())
        return
    }
    val progress = state.updateProgress
    AccentButton(
        if (progress != null) stringResource(R.string.acc_downloading, progress) else stringResource(R.string.acc_update_now, newer.version),
        onClick = { viewModel.installUpdate(context) },
        enabled = progress == null,
        modifier = Modifier.fillMaxWidth(),
    )
    state.updateInstallError?.let {
        Spacer(Modifier.height(8.dp))
        Text(it, style = MaterialTheme.typography.bodySmall, color = LocalPalette.current.muted)
    }
}

/** The album links of the index, read when the zone opens: each with its name, kind, end, address, Copy and Remove. */
@Composable
private fun AlbumLinks(viewModel: AppViewModel) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var links by remember { mutableStateOf<List<com.opensolr.photos.net.OpensolrApi.ShareLink>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf<com.opensolr.photos.net.OpensolrApi.ShareLink?>(null) }
    var reload by remember { mutableStateOf(0) }
    LaunchedEffect(reload) {
        error = null
        try {
            links = viewModel.shareLinks()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            error = context.getString(R.string.sl_could_not_read, e.message ?: e.javaClass.simpleName)
        }
    }
    Column {
        Text(stringResource(R.string.sl_zone_text), style = MaterialTheme.typography.bodySmall, color = p.muted)
        Spacer(Modifier.height(10.dp))
        error?.let { Notice(it, title = stringResource(R.string.sl_zone)); Spacer(Modifier.height(10.dp)) }
        val list = links
        when {
            list == null && error == null -> Text(stringResource(R.string.sl_loading), style = MaterialTheme.typography.bodyMedium, color = p.muted)
            list != null && list.isEmpty() -> Text(stringResource(R.string.sl_none), style = MaterialTheme.typography.bodyMedium, color = p.muted)
            list != null -> list.forEach { link ->
                val now = System.currentTimeMillis()
                val ends = when {
                    link.expiresAt <= 0 -> stringResource(R.string.sl_never)
                    link.expiresAt * 1000 < now -> stringResource(R.string.sl_expired, Actions.formatDate(link.expiresAt * 1000))
                    else -> stringResource(R.string.sl_expires, Actions.formatDate(link.expiresAt * 1000))
                }
                Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                    Text(link.title, style = MaterialTheme.typography.bodyLarge, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = p.ink)
                    Text(stringResource(if (link.album) R.string.sl_kind_album else R.string.sl_kind_items) + " · " + ends, style = MaterialTheme.typography.bodySmall, color = p.muted)
                    Text(link.url, style = MaterialTheme.typography.bodySmall, color = p.accent)
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GhostButton(stringResource(R.string.sl_copy), onClick = { com.opensolr.photos.ui.copyLink(context, link.url) }, modifier = Modifier.weight(1f))
                        GhostButton(stringResource(R.string.sl_remove), onClick = { removing = link }, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
        Spacer(Modifier.height(18.dp))
    }
    removing?.let { link ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text(stringResource(R.string.sl_remove_q)) },
            text = { Text(stringResource(R.string.sl_remove_text, link.title)) },
            confirmButton = {
                TextButton(onClick = {
                    removing = null
                    scope.launch {
                        try {
                            viewModel.removeShareLink(link.token)
                            reload++
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            error = context.getString(R.string.sl_could_not_remove, e.message ?: e.javaClass.simpleName)
                        }
                    }
                }) { Text(stringResource(R.string.sl_remove), color = p.accent) }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text(stringResource(R.string.acc_cancel), color = p.ink) } },
            containerColor = p.paper,
        )
    }
}

/** One kind of reading and where it is done: Opensolr or this phone, with what each choice means. */
@Composable
private fun WhereRead(title: String, what: String, onPhone: Boolean, serverText: String, phoneText: String, onChange: (Boolean) -> Unit) {
    val p = LocalPalette.current
    val view = androidx.compose.ui.platform.LocalView.current
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(2.dp)
    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = p.ink)
    Spacer(Modifier.height(4.dp))
    Text(what, style = MaterialTheme.typography.bodySmall, color = p.muted)
    Spacer(Modifier.height(10.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(false to stringResource(R.string.ocr_on_server), true to stringResource(R.string.ocr_on_phone)).forEach { (phone, name) ->
            val on = onPhone == phone
            Text(
                name,
                style = MaterialTheme.typography.labelMedium,
                color = if (on) p.accent else p.ink,
                modifier = Modifier
                    .border(if (on) 1.5.dp else 1.dp, if (on) p.accent else p.hairline, shape)
                    .background(if (on) p.paper else p.chip, shape)
                    .clickable { Haptics.tap(view); onChange(phone) }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
    Spacer(Modifier.height(8.dp))
    Text(if (onPhone) phoneText else serverText, style = MaterialTheme.typography.bodySmall, color = p.muted)
}

@Composable
internal fun DockIcon(icon: Int) {
    androidx.compose.material3.Icon(androidx.compose.ui.res.painterResource(icon), contentDescription = null, tint = LocalPalette.current.ink, modifier = Modifier.size(20.dp))
}
