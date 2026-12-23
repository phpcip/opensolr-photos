package com.opensolr.photos.ui.screens

import com.opensolr.photos.ui.readable
import com.opensolr.photos.ui.shrinkToFit
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.ui.unit.Dp
import androidx.compose.animation.rememberSplineBasedDecay
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import android.app.Activity
import android.os.Build
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.DisposableEffect
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.RowScope
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import com.opensolr.photos.ui.clearOfNavBar
import com.opensolr.photos.ui.clearOfStatusBar
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import com.opensolr.photos.ui.Haptics
import dev.chrisbanes.haze.haze
import com.opensolr.photos.ui.glass
import com.opensolr.photos.ui.gridPicture
import com.opensolr.photos.ui.pinchSizes
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material.icons.filled.Face
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.launch
import androidx.compose.ui.draw.scale
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import com.opensolr.photos.ui.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import kotlin.math.roundToInt
import com.opensolr.photos.ui.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.opensolr.photos.R
import com.opensolr.photos.search.FacetValue
import com.opensolr.photos.search.NearFilter
import com.opensolr.photos.search.PhotoHit
import com.opensolr.photos.search.DateRange
import com.opensolr.photos.search.SearchFilters
import com.opensolr.photos.ui.AccentButton
import com.opensolr.photos.ui.Actions
import com.opensolr.photos.ui.AppViewModel
import com.opensolr.photos.ui.PullSheetHost
import com.opensolr.photos.ui.GhostButton
import com.opensolr.photos.ui.InfoRow
import com.opensolr.photos.ui.MapFocus
import com.opensolr.photos.ui.Notice
import com.opensolr.photos.ui.Screen
import com.opensolr.photos.ui.SectionLabel
import com.opensolr.photos.ui.UiState
import com.opensolr.photos.ui.theme.LocalPalette
import android.content.ContentUris
import android.net.Uri
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import android.provider.MediaStore
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.composed
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.unit.IntOffset

private val Corner = RoundedCornerShape(2.dp)

// five actions in the selection dock: tighter sides so they fit a narrow phone
private val DOCK_PAD_X = 8.dp

/** How long the grid must hold still before the photos on the screen are asked for. */
private const val GRID_SETTLE_MS = 140L

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(state: UiState, viewModel: AppViewModel) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val latestState by androidx.compose.runtime.rememberUpdatedState(state)
    var showFilters by remember { mutableStateOf(false) }
    var details by remember { mutableStateOf<PhotoHit?>(null) }

    var viewing by remember { mutableStateOf<PhotoHit?>(null) }
    val view = LocalView.current


    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) viewModel.refreshPlacesToWrite()
        }
        lifecycle.lifecycle.addObserver(observer)
        onDispose { lifecycle.lifecycle.removeObserver(observer) }
    }

    // the room of the bars, there or hidden for a photo: the screen under the photo stays as it is
    val systemBars = WindowInsets.systemBarsIgnoringVisibility.asPaddingValues()
    val topInset = systemBars.calculateTopPadding()
    val bottomInset = systemBars.calculateBottomPadding()
    var editing by remember { mutableStateOf<PhotoHit?>(null) }
    var scanning by remember { mutableStateOf(false) }
    if (scanning) ScanDialog(viewModel.syncedFolders(), topInset, bottomInset, onClose = { scanning = false })

    var bulkTagging by remember { mutableStateOf(false) }
    var shareFor by remember { mutableStateOf<List<PhotoHit>?>(null) }
    var albumLink by remember { mutableStateOf<Pair<org.json.JSONObject, String>?>(null) }
    var shareLinkFor by remember { mutableStateOf<List<PhotoHit>?>(null) }
    var pdfFor by remember { mutableStateOf<List<PhotoHit>?>(null) }
    val gridState = com.opensolr.photos.ui.rememberSteadyGridState()
    // a photo open over the list, or the list under a finger: the list is not read again under it
    LaunchedEffect(gridState) { androidx.compose.runtime.snapshotFlow { viewing != null || gridState.isScrollInProgress }.collect { viewModel.listHeld(it) } }

    val gridWords = GridWords(stringResource(R.string.best_matches), stringResource(R.string.also_similar), stringResource(R.string.of_the_same))

    val selectLabel = stringResource(R.string.cd_select_photo)
    // what is shown was asked for: a PDF's cell says which of its pages answer
    val searched = state.searchedQuery.isNotBlank() || state.filters.count > 0
    // asked to be read again and not answered yet: they turn as the new ones do
    val resyncing by com.opensolr.photos.sync.Resyncing.ids.collectAsState()
    val rows = remember(state.hits, state.searchedQuery, state.duplicateGroups, state.collapsedHeadings, state.skeleton, state.duplicatesMode, state.skippedMode, state.resultGroups) {
        if (state.resultGroups.isNotEmpty() && (!state.duplicatesMode || state.similarToId != null) && !state.skippedMode) {
            buildResultGroupRows(state.resultGroups, state.hits, state.collapsedHeadings)
        } else if (state.skeleton.isNotEmpty() && state.searchedQuery.isBlank() && state.duplicateGroups.isEmpty() && !state.duplicatesMode && !state.skippedMode) {
            buildSkeletonRows(state.skeleton, state.hits, state.collapsedHeadings)
        } else buildRows(state.hits, byDate = state.searchedQuery.isBlank(), groups = state.duplicateGroups, collapsed = state.collapsedHeadings, words = gridWords)
    }

    var searchOpen by remember { mutableStateOf(false) }

    val searchBarVisible = searchOpen || state.query.isNotBlank()
    val searchFocus = remember { FocusRequester() }

    var suggestionsHidden by remember { mutableStateOf(false) }
    LaunchedEffect(state.query) { suggestionsHidden = false }
    val outside = com.opensolr.photos.ui.rememberOutsideTap(onOutside = { suggestionsHidden = true })

    var pendingDelete by remember { mutableStateOf(emptySet<String>()) }
    var confirmDelete by remember { mutableStateOf(false) }
    var showOperators by remember { mutableStateOf(false) }
    val deleteLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) viewModel.removeDeleted(pendingDelete)
        pendingDelete = emptySet()
    }
    // files of items deleted on another device that Android lets go only with the owner's yes: asked once, here
    var askIds by remember { mutableStateOf<List<String>>(emptyList()) }
    val askLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { _ ->
        val done = askIds
        askIds = emptyList()
        Thread { com.opensolr.photos.storage.Deletions.promptsDone(context, done) }.start()
    }
    val cloneTick by com.opensolr.photos.data.CloneChanges.tick.collectAsState()
    val netHeld by com.opensolr.photos.data.NetHold.held.collectAsState()
    LaunchedEffect(cloneTick) {
        if (askIds.isNotEmpty()) return@LaunchedEffect
        val waiting = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.opensolr.photos.data.PhotoCache.of(context).promptDeleted() }
        if (waiting.isEmpty()) return@LaunchedEffect
        val sender = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val where = com.opensolr.photos.storage.Deletions.waitingMedia(context)
            val uris = waiting.mapNotNull { id -> where[id]?.takeIf { it > 0 }?.let { android.content.ContentUris.withAppendedId(android.provider.MediaStore.Files.getContentUri("external"), it) } }.distinct()
            Actions.deleteRequest(context, uris)
        }
        if (sender != null) { askIds = waiting; askLauncher.launch(IntentSenderRequest.Builder(sender).build()) }
        else Thread { com.opensolr.photos.storage.Deletions.promptsDone(context, waiting) }.start()
    }
    // Move to the cloud: offered only when every ticked item is a photo the backup already holds and that
    // still sits here at full size. One ticked clip, PDF, or photo already moved, and the action is gone.
    var confirmMove by remember { mutableStateOf(false) }
    var moveAsked by remember { mutableStateOf<List<String>>(emptyList()) }
    val moveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { _ ->
        val done = moveAsked
        moveAsked = emptyList()
        viewModel.spaceSaverDone(done)
    }
    LaunchedEffect(state.selectedIds, state.selecting) {
        viewModel.refreshMovable(if (state.selecting) state.selectedIds else emptySet())
    }

    val deleteScope = rememberCoroutineScope()
    val deleteSelected = {
        val chosen = viewModel.photosToTag()
        pendingDelete = chosen.map { it.id }.toSet()

        deleteScope.launch {
            val sender = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                Actions.deleteRequest(context, Actions.contentUris(context, chosen))
            }
            if (sender != null) {
                deleteLauncher.launch(IntentSenderRequest.Builder(sender).build())
            } else {

                viewModel.removeDeleted(pendingDelete)
                pendingDelete = emptySet()
            }
        }
        Unit
    }

    val selectedItems by remember(state.selectedIds, state.hits) {
        derivedStateOf {
            val known = state.hits.filter { it.id in state.selectedIds }
            Actions.shareItems(known).size + (state.selectedIds.size - known.size)
        }
    }
    val nearEnd by remember(rows) {
        derivedStateOf {
            val last = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0

            rows.lastOrNull() is GridRow.Photo && last >= gridState.layoutInfo.totalItemsCount - PREFETCH_REMAINING
        }
    }

    var restored by remember { mutableStateOf(false) }
    LaunchedEffect(state.restoreGeneration) {
        if (rows.isEmpty()) return@LaunchedEffect

        // the very top stays the very top: what came in above the row that was first is shown, not skipped
        val wasTop = state.gridIndex == 0 && state.gridOffset == 0
        val byKey = if (wasTop) null else state.gridKey?.let { key -> rows.indexOfFirst { it.key == key } }?.takeIf { it >= 0 }

        val target = if (wasTop) 0 else byKey ?: state.gridIndex.takeIf { it <= rows.lastIndex } ?: 0
        gridState.scrollToItem(target.coerceAtLeast(0), if (byKey != null) state.gridOffset else 0)
        restored = true
    }

    // Someone sitting at the very top keeps seeing the newest photos as they come in: the grid
    // otherwise holds on to the row that was first and a new group lands above the screen.
    var pinnedTop by remember { mutableStateOf(true) }
    LaunchedEffect(gridState) {
        snapshotFlow { gridState.isScrollInProgress }.collect { scrolling ->
            if (!scrolling) pinnedTop = gridState.firstVisibleItemIndex == 0 && gridState.firstVisibleItemScrollOffset == 0
        }
    }
    val firstKey = rows.firstOrNull()?.key
    LaunchedEffect(firstKey) {
        // asked for whatever the grid says of itself: it has not been laid out with the new rows yet
        if (pinnedTop) gridState.scrollToItem(0)
    }

    val drag = remember { DragPick() }
    LaunchedEffect(drag) { drag.keepCounts() }
    val currentRows by rememberUpdatedState(rows)
    LaunchedEffect(restored) {
        if (!restored) return@LaunchedEffect
        snapshotFlow { gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset }
            .collect { (index, offset) -> viewModel.rememberGridPosition(currentRows.getOrNull(index)?.key, index, offset) }
    }
    LaunchedEffect(nearEnd, state.hits.size) {
        if (nearEnd && state.hits.isNotEmpty() && !state.endReached && !state.searching) {
            viewModel.search(reset = false)
        }
    }

    LaunchedEffect(gridState) {
        snapshotFlow { gridState.isScrollInProgress && !gridState.canScrollForward }
            .collect { pushedAtBottom ->
                val now = latestState
                if (pushedAtBottom && now.hits.isNotEmpty() && !now.endReached && !now.searching) {
                    viewModel.search(reset = false)
                }
            }
    }

    Box(with(outside) { Modifier.fillMaxSize().root() }) {
    Column(Modifier.fillMaxSize()) {

        com.opensolr.photos.ui.Dock(
            Modifier.readable().fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        ) {

            HeaderItem(stringResource(R.string.nav_me), onClick = { viewModel.open(Screen.Account) }) {
                Icon(Icons.Filled.AccountCircle, contentDescription = stringResource(R.string.cd_account), tint = p.ink, modifier = Modifier.size(20.dp))
            }
            HeaderItem(stringResource(R.string.nav_sync), active = state.sync.busy, onClick = { viewModel.open(Screen.Sync) }) {
                SyncIcon(running = state.sync.busy)
            }
            HeaderItem(stringResource(R.string.nav_scan), onClick = { scanning = true }) {
                Icon(painterResource(R.drawable.ic_scan), contentDescription = stringResource(R.string.nav_scan), tint = p.ink, modifier = Modifier.size(20.dp))
            }
            HeaderItem(stringResource(R.string.nav_stats), onClick = { viewModel.openStats() }) {
                Icon(painterResource(R.drawable.ic_stats), contentDescription = stringResource(R.string.nav_stats), tint = p.ink, modifier = Modifier.size(20.dp))
            }
            HeaderItem(stringResource(R.string.nav_map), onClick = { viewModel.openMap() }) {
                Icon(painterResource(R.drawable.ic_map), contentDescription = stringResource(R.string.nav_map), tint = p.ink, modifier = Modifier.size(20.dp))
            }

            HeaderItem(stringResource(R.string.nav_search), active = searchOpen || state.filters.count > 0, onClick = {
                if (searchOpen) {
                    searchOpen = false
                    keyboard?.hide()
                    if (state.query.isNotBlank()) { viewModel.onQueryChange(""); viewModel.search(reset = true) }
                } else {
                    searchOpen = true
                }
            }) {
                Icon(Icons.Filled.Search, contentDescription = if (searchOpen) stringResource(R.string.cd_close_search) else stringResource(R.string.nav_search), tint = if (searchOpen || state.filters.count > 0) p.accent else p.ink, modifier = Modifier.size(20.dp))
            }
        }

        if (searchBarVisible) {
            LaunchedEffect(searchOpen) { if (searchOpen) searchFocus.requestFocus() }
            Row(
                with(outside) { Modifier.readable().keep("search") }
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .height(36.dp)
                    .clip(Corner)
                    .background(p.paper)
                    .border(1.dp, p.hairline, Corner)
                    .padding(start = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Search, contentDescription = null, tint = p.muted, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(8.dp))
                com.opensolr.photos.ui.TextBox(
                    value = state.query,
                    onValueChange = { viewModel.onQueryChange(it) },
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(searchFocus)
                        .onPreviewKeyEvent { event ->

                            if (event.key != Key.Enter && event.key != Key.NumPadEnter) return@onPreviewKeyEvent false
                            if (event.type == KeyEventType.KeyUp) { keyboard?.hide(); viewModel.search(reset = true) }
                            true
                        },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = p.ink),
                    cursorBrush = SolidColor(p.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    onImeAction = { keyboard?.hide(); viewModel.search(reset = true) },
                    decorator = { field ->
                        if (state.query.isEmpty()) {
                            Text(stringResource(R.string.search_hint), style = MaterialTheme.typography.bodyMedium, color = p.muted, maxLines = 1)
                        }
                        field()
                    },
                )
                if (state.query.isNotEmpty()) {
                    Icon(
                        Icons.Filled.Clear, contentDescription = stringResource(R.string.cd_clear), tint = p.muted,
                        modifier = Modifier
                            .size(28.dp)
                            .combinedClickableCompat { viewModel.onQueryChange(""); viewModel.search(reset = true) }
                            .padding(6.dp),
                    )
                }
                Icon(
                    painterResource(R.drawable.ic_help), contentDescription = stringResource(R.string.cd_search_help), tint = p.muted,
                    modifier = Modifier
                        .size(34.dp)
                        .combinedClickableCompat { focusManager.clearFocus(); keyboard?.hide(); showOperators = true }
                        .padding(8.dp),
                )
            }
        }

        if (searchBarVisible && !suggestionsHidden && state.suggestions.isNotEmpty() && state.query.isNotBlank()) {
            Column(
                with(outside) { Modifier.readable().keep("suggestions") }
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .background(p.paper, Corner)
                    .border(1.dp, p.hairline, Corner)
            ) {
                state.suggestions.take(8).forEachIndexed { index, term ->
                    if (index > 0) HorizontalDivider(color = p.hairline)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .combinedClickableCompat { keyboard?.hide(); viewModel.applySuggestion(term) }
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.Search, contentDescription = null, tint = p.muted, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(10.dp))
                        Text(term, style = MaterialTheme.typography.bodyMedium, color = p.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        if (state.filters.count > 0) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ActiveFilterChips(state.filters, onRemove = { viewModel.setFilters(it) }, modifier = Modifier.weight(1f))
            }
        }

        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {

            val countText = when {

                state.searching && state.hits.isEmpty() -> stringResource(R.string.count_searching)

                state.skippedMode ->
                    pluralStringResource(R.plurals.unreadable_count, state.hits.size, Actions.formatCount(state.hits.size.toLong()))
                state.duplicatesMode && state.similarToId != null ->
                    stringResource(R.string.similar_count, Actions.formatCompact(state.hits.size.toLong()))
                state.duplicatesMode ->

                    pluralStringResource(R.plurals.photos_count, state.hits.size, Actions.formatCount(state.hits.size.toLong()))

                else -> Actions.formatCompact(state.numFound)
            }

            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    modifier = if (state.selecting) Modifier.combinedClickable(onClick = {
                        Haptics.tick(view, strong = false)
                        viewModel.setSelecting(false)
                    }).padding(vertical = 6.dp, horizontal = 2.dp) else Modifier,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (state.selecting) {
                        Icon(Icons.Filled.Check, contentDescription = stringResource(R.string.cd_end_selection), tint = p.accent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                    }
                    if (state.selecting) SweptCount(drag, state.selectedIds, selectedItems)
                    else Text(countText, style = MaterialTheme.typography.bodySmall, color = p.muted)
                }
            }

            if (state.query.isNotBlank()) {

                val aiUsable = state.account?.let { a -> a.vectorAllowed && (a.maxAiRequests <= 0 || a.aiRequestsUsed < a.maxAiRequests) } == true
                Text(
                    stringResource(R.string.ai),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (state.wordsOnly || !aiUsable) p.muted else p.accent,
                    modifier = Modifier.padding(end = 2.dp),
                )
                // no taller than the buttons beside it: the row keeps its height when the switch appears
                Box(Modifier.size(width = 52.dp, height = 36.dp), contentAlignment = Alignment.Center) {
                    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalMinimumInteractiveComponentSize provides 0.dp) {
                        Switch(
                            checked = aiUsable && !state.wordsOnly,
                            enabled = aiUsable,
                            onCheckedChange = { Haptics.toggle(view, it); viewModel.setWordsOnly(!it) },
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = p.accentFill,
                                checkedThumbColor = p.onAccentFill,
                                uncheckedTrackColor = p.chip,
                                uncheckedBorderColor = p.hairline,
                                uncheckedThumbColor = p.muted,
                            ),
                            modifier = Modifier.requiredSize(52.dp, 32.dp).scale(0.7f),
                        )
                    }
                }
                Spacer(Modifier.width(2.dp))
            }

            com.opensolr.photos.ui.Dock(Modifier.padding(start = 8.dp), fill = false) {
                if (!state.skippedMode && (!state.duplicatesMode || state.similarToId != null)) {
                    val browsing = !state.duplicatesMode && state.query.isBlank() && state.filters.count == 0
                    GroupByButton(
                        current = if (browsing && state.groupBy == com.opensolr.photos.ui.GroupBy.RELEVANCE) com.opensolr.photos.ui.GroupBy.DATE else state.groupBy,
                        options = if (browsing) com.opensolr.photos.ui.GroupBy.entries - com.opensolr.photos.ui.GroupBy.RELEVANCE else com.opensolr.photos.ui.GroupBy.entries,
                        onPick = { viewModel.setGroupBy(it) },
                    )
                }

                IconAction(
                    icon = R.drawable.ic_filters,
                    label = stringResource(R.string.filters),
                    active = state.filters.count > 0,
                    badge = state.filters.count,
                    onClick = { showFilters = true },
                )

                IconAction(
                    icon = R.drawable.ic_duplicates,
                    label = if (!state.duplicatesMode) stringResource(R.string.dup_open) else stringResource(R.string.back_all),
                    active = state.duplicatesMode,
                    onClick = { viewModel.showDuplicates() },
                )

                if (state.skippedCount > 0 || state.skippedMode) {
                    IconAction(
                        icon = R.drawable.ic_skipped,
                        label = if (!state.skippedMode) stringResource(R.string.skipped_open) else stringResource(R.string.back_all),
                        active = state.skippedMode,
                        danger = true,
                        onClick = { viewModel.showSkipped() },
                    )
                }

                IconAction(
                    icon = R.drawable.ic_reload,
                    label = stringResource(R.string.reload),
                    accent = true,
                    enabled = !state.searching,
                    onClick = { viewModel.forceRefresh() },
                )

                // while selecting: a link of the chosen items; otherwise what is shown (the words and filters) as an
                // album that keeps up with new photos, only for a search or a filter (never the whole library)
                if (viewModel.canLink && !state.duplicatesMode && !state.skippedMode && (state.selecting || state.searchedQuery.isNotBlank() || state.filters.count > 0)) {
                    IconAction(
                        icon = R.drawable.ic_link,
                        label = stringResource(R.string.sl_toolbar),
                        onClick = {
                            if (state.selecting) shareLinkFor = viewModel.photosSynced().takeIf { it.isNotEmpty() }
                            else viewModel.albumSpec()?.let { albumLink = it to viewModel.albumTitle() }
                        },
                    )
                }

                val headingKeys = remember(rows) { rows.filterIsInstance<GridRow.Heading>().map { it.key }.toSet() }
                if (headingKeys.isNotEmpty()) {
                    val anyCollapsed = state.collapsedHeadings.any { it in headingKeys }
                    IconAction(
                        icon = if (anyCollapsed) R.drawable.ic_expand_all else R.drawable.ic_collapse_all,
                        label = if (anyCollapsed) stringResource(R.string.expand_all) else stringResource(R.string.collapse_all),
                        onClick = {
                            viewModel.setAllHeadings(if (anyCollapsed) emptySet() else headingKeys)
                        },
                    )
                }
            }
        }

        if (state.duplicatesMode && state.similarToId != null) {
            TextButton(
                onClick = { viewModel.backToSearch() },
                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp),
                modifier = Modifier.padding(horizontal = 20.dp).height(30.dp),
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = p.accent, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    stringResource(R.string.back_to_search),
                    style = MaterialTheme.typography.labelMedium,
                    color = p.accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        // What comes and goes inside the screen slides in and fades, the same 180 ms as a screen change
        androidx.compose.animation.AnimatedVisibility(
            visible = state.duplicatesMode,
            enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(PANEL_MS)) + androidx.compose.animation.expandVertically(androidx.compose.animation.core.tween(PANEL_MS)),
            exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(PANEL_MS)) + androidx.compose.animation.shrinkVertically(androidx.compose.animation.core.tween(PANEL_MS)),
        ) {
            DuplicateLevelSlider(
                level = state.duplicateLevel,
                firstStop = if (state.similarToId != null) 0 else com.opensolr.photos.search.SearchRepository.FIRST_LIBRARY_LEVEL,
                onLevel = { viewModel.setDuplicateLevel(it) },
                canSelect = state.duplicateGroups.isNotEmpty(),

                showSelectOneOfEach = state.similarToId == null,
                onSelectOneOfEach = { viewModel.selectOneOfEachDuplicate() },
            )
        }
        androidx.compose.animation.AnimatedVisibility(
            visible = state.searching,
            enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(PANEL_MS)),
            exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(PANEL_MS)),
        ) {
            LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp), color = p.accent, trackColor = p.chip)
        }

        if (state.bulkTagging) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
                Text(
                    if (state.bulkTagTotal > 0)
                        stringResource(R.string.tagging_progress, Actions.formatCount(state.bulkTagDone.toLong()), Actions.formatCount(state.bulkTagTotal.toLong()))
                    else stringResource(R.string.tagging),
                    style = MaterialTheme.typography.bodySmall, color = p.accent,
                )
                Spacer(Modifier.height(6.dp))
                if (state.bulkTagTotal > 0) {
                    LinearProgressIndicator(
                        progress = { state.bulkTagDone.toFloat() / state.bulkTagTotal },
                        modifier = Modifier.fillMaxWidth().height(3.dp),
                        color = p.accent, trackColor = p.chip, strokeCap = StrokeCap.Butt, gapSize = 0.dp, drawStopIndicator = {},
                    )
                } else {
                    LinearProgressIndicator(Modifier.fillMaxWidth().height(3.dp), color = p.accent, trackColor = p.chip)
                }
            }
        }

        if (!state.selecting) {
            SuggestedFacets(state, onPick = { field, value -> viewModel.setFilters(state.filters.toggled(field, value)) })
        }

        state.didYouMean?.takeIf { state.query.isNotBlank() }?.let { corrected ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .combinedClickableCompat { viewModel.applySuggestion(corrected) }
                    .padding(horizontal = 20.dp, vertical = 6.dp),
            ) {
                Text(stringResource(R.string.did_you_mean), style = MaterialTheme.typography.bodyMedium, color = p.muted)

                Spacer(Modifier.width(4.dp))
                Text(corrected, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = p.accent)
                Text("?", style = MaterialTheme.typography.bodyMedium, color = p.muted)
            }
        }
        androidx.compose.animation.AnimatedVisibility(
            visible = state.searchNotice != null,
            enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(PANEL_MS)) + androidx.compose.animation.expandVertically(androidx.compose.animation.core.tween(PANEL_MS)),
            exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(PANEL_MS)) + androidx.compose.animation.shrinkVertically(androidx.compose.animation.core.tween(PANEL_MS)),
        ) {
            state.searchNotice?.let { Notice(it, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) }
        }

        state.flash?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = p.muted,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
        }
        if (state.selectingGroup) {
            Text(
                stringResource(R.string.ticking_group),
                style = MaterialTheme.typography.bodySmall,
                color = p.muted,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
        }
        state.searchError?.let { Notice(it, title = stringResource(R.string.search_failed_title), modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) }

        if (!state.searching && state.hits.isEmpty() && state.skeleton.isEmpty() && state.resultGroups.isEmpty() && state.searchError == null) {
            EmptyResults(state)
        }

        var pulled by remember { mutableStateOf(false) }
        val pullBusy = state.pulling || state.searching
        LaunchedEffect(pullBusy) { if (!pullBusy) pulled = false }
        val pullState = rememberPullToRefreshState()
        PullToRefreshBox(
            isRefreshing = pulled && pullBusy,

            onRefresh = { Haptics.thud(view); pulled = true; viewModel.pullRefresh() },
            state = pullState,
            modifier = Modifier.fillMaxSize(),
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = pullState,
                    isRefreshing = pulled && pullBusy,
                    modifier = Modifier.align(Alignment.TopCenter),
                    containerColor = p.paper,
                    color = p.accent,
                )
            },
        ) {
            val touch = remember { GridTouch() }
            LaunchedEffect(gridState) {
                androidx.compose.runtime.snapshotFlow { gridState.isScrollInProgress }.collect { moving ->
                    GridMotion.flinging.value = moving
                }
            }
            // Held still for a moment: what is on the screen is asked for, even with the finger still down
            LaunchedEffect(gridState) {
                androidx.compose.runtime.snapshotFlow { gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset }
                    .collect {
                        GridMotion.settled.value = false
                        kotlinx.coroutines.delay(GRID_SETTLE_MS)
                        GridMotion.settled.value = true
                    }
            }
            androidx.compose.runtime.DisposableEffect(Unit) { onDispose { GridMotion.flinging.value = false; GridMotion.scroller.value = false } }
            val gridMarks = rememberGridMarks()
            val gridZoom = com.opensolr.photos.ui.rememberGridZoom()
            LazyVerticalGrid(
                columns = com.opensolr.photos.ui.SizedCells(gridZoom.level),
                state = gridState,
                modifier = Modifier.fillMaxSize().pinchSizes(
                    gridZoom, gridState, gap = 2.dp, side = 2.dp, onBegin = { touch.blocked = true }, onLevel = { Haptics.tick(view, strong = false) },
                ).dragSelect(
                    touch = touch,
                    gridState = gridState,
                    canStart = { currentRows.getOrNull(it) is GridRow.Photo },
                    onStart = { at ->
                        Haptics.tick(view, strong = true)
                        (currentRows.getOrNull(at) as? GridRow.Photo)?.let { row ->
                            val unticks = viewModel.beginDragSelect(row.all.map { it.id })
                            drag.begin(viewModel.state.value.selectedIds, unticks, at, row)
                        }
                    },
                    onRange = { range, felt -> if (felt) Haptics.tick(view, strong = false); drag.sweep(range) { currentRows.getOrNull(it) } },
                    onEnd = { viewModel.endDragSelect(drag.result()) },
                ),

                contentPadding = PaddingValues(start = 2.dp, end = 2.dp, bottom = if (state.selecting) 96.dp else 24.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items(
                    rows,
                    key = { row -> row.key },
                    span = { row -> if (row is GridRow.Heading) GridItemSpan(maxLineSpan) else GridItemSpan(1) },
                    // a cell that leaves the screen is used again for one of its kind, instead of a new one built for every photo
                    contentType = { row -> if (row is GridRow.Heading) row.level else -1 },
                ) { row ->
                    when (row) {
                        is GridRow.Heading -> {
                            // Asked for before anything is drawn, so a group the scroller came to rest on fills
                            // in with the finger still down. A group merely flown past is never asked for.
                            // a group flown past is never loaded: only one the grid came to rest on
                            val resting = GridMotion.settled.value
                            if (resting && !row.collapsed && row.range != null && row.ids.size < row.count) {
                                LaunchedEffect(row.key, row.count, row.ids.size) {
                                    viewModel.loadGroupPhotos(row.key, row.range.first, row.range.second, row.ids.size, row.count)
                                }
                            }

                            if (resting && row.missing) {
                                LaunchedEffect(row.key) {
                                    viewModel.loadResultGroup(row.name, row.ids)
                                }
                            }

                            // the scroller held: the title alone, same size, so the place is readable and nothing else is built
                            if (GridMotion.scroller.value) {
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(start = 8.dp + (row.level * 12).dp, end = 8.dp, top = if (row.level > 0) 5.dp else 10.dp, bottom = 5.dp)
                                        .glass(com.opensolr.photos.ui.ButtonShape, headingBand(row.level), p.hairline)
                                        .padding(start = 8.dp, end = 10.dp, top = 5.dp, bottom = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Spacer(Modifier.size(if (row.level > 0) 20.dp else 22.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(row.text, style = headingStyle(row.level), fontWeight = FontWeight.Bold, color = p.ink, modifier = Modifier.weight(1f))
                                }
                                return@items
                            }

                            val band = headingBand(row.level)
                            val onBand = p.ink
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        start = 8.dp + (row.level * 12).dp,
                                        end = 8.dp,
                                        top = if (row.level > 0) 5.dp else 10.dp,
                                        bottom = 5.dp,
                                    )
                                    .glass(com.opensolr.photos.ui.ButtonShape, band, p.hairline)
                                    .combinedClickable(

                                        onClick = {
                                            if (touch.blocked) return@combinedClickable
                                            Haptics.tick(view, strong = false)
                                            if (state.selecting && row.selectable) viewModel.toggleSelectedGroup(row.key, row.ids, row.range)
                                            else viewModel.toggleHeading(row.key)
                                        },
                                        onLongClick = {
                                            if (row.selectable && !touch.blocked) {
                                                if (!state.selecting) Haptics.tick(view, strong = true)
                                                viewModel.toggleSelectedGroup(row.key, row.ids, row.range)
                                            }
                                        },
                                    )

                                    .padding(start = 8.dp, end = 10.dp, top = 5.dp, bottom = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    if (row.collapsed) Icons.Filled.KeyboardArrowRight else Icons.Filled.KeyboardArrowDown,
                                    contentDescription = if (row.collapsed) stringResource(R.string.open_group) else stringResource(R.string.fold_group),
                                    tint = p.accent,
                                    modifier = Modifier.size(if (row.level > 0) 20.dp else 22.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    row.text,
                                    style = headingStyle(row.level),
                                    fontWeight = FontWeight.Bold,
                                    color = onBand,
                                    modifier = Modifier.weight(1f),
                                )
                                // the group as an album link (a date, a place, a person, a tag)
                                if (!state.selecting && row.part != null && viewModel.canLink && !state.duplicatesMode && !state.skippedMode) {
                                    val spec = remember(row.part, state.filters, state.searchedQuery) { viewModel.albumSpec(row.part) }
                                    if (spec != null) {
                                        Icon(
                                            painterResource(R.drawable.ic_link),
                                            contentDescription = stringResource(R.string.sl_album_title),
                                            tint = p.ink,
                                            modifier = Modifier
                                                .padding(end = FAST_SCROLL_WIDTH)
                                                .size(32.dp)
                                                .clip(Corner)
                                                .clickable { Haptics.tap(view); albumLink = spec to row.title }
                                                .padding(6.dp),
                                        )
                                    }
                                }
                                if (state.selecting && row.selectable) {

                                    SweptTick(
                                        picked = remember(state.selectedIds, row.ids, row.key in state.selectedGroups) {
                                            val whole = row.key in state.selectedGroups
                                            val selection = state.selectedIds
                                            val group = derivedStateOf { whole || drag.holdsAll(selection, row.ids) };
                                            { group.value }
                                        },
                                        onClick = { viewModel.toggleSelectedGroup(row.key, row.ids, row.range) },
                                        modifier = Modifier.padding(end = FAST_SCROLL_WIDTH),
                                        dense = true,
                                    )
                                }
                            }
                        }
                        is GridRow.Photo -> {
                            // the scroller held: the picture and nothing else. No click handling, no selection,
                            // no borders are built until it is let go, and the picture itself is only the one
                            // the phone already keeps (see Thumbnail), so dragging stays as light as it was.
                            if (GridMotion.scroller.value) {
                                Thumbnail(hit = row.hit, modifier = Modifier)
                                return@items
                            }
                            val hit = row.hit
                            val anchor = state.duplicatesMode && hit.id == state.similarToId
                            Box(
                                when {
                                    state.skippedMode -> Modifier.border(2.dp, SkippedRed)
                                    anchor -> Modifier.border(2.dp, p.accent)
                                    else -> Modifier
                                },
                            ) {
                                val at = fileAt(hit)
                                val resyncs = hit.pending || (resyncing.isNotEmpty() && row.all.any { it.id in resyncing })
                                // a clip and a document say more than signs: theirs are built below
                                val drawn = !state.skippedMode && !resyncs && !hit.isPdfPage && !hit.isVideo
                                Thumbnail(
                                    hit = hit,
                                    at = at,
                                    marks = gridMarks,
                                    signs = if (!drawn) 0 else (if (at != FileAt.HERE) GridMarks.CLOUD else 0) or (if (!hit.location.isNullOrBlank()) GridMarks.PLACE else 0) or
                                        (if (hit.persons.isNotBlank()) GridMarks.PEOPLE else 0) or (if (hit.customTags.isNotEmpty()) GridMarks.TAGS else 0),
                                    // while picking, the signs stay, under the tick
                                    signsTop = if (state.selecting) TICK_CLEARANCE else 4.dp,
                                    modifier = Modifier
                                        .combinedClickable(
                                            onClick = {
                                                if (touch.blocked) return@combinedClickable
                                                if (state.selecting) { val on = hit.id !in state.selectedIds; Haptics.toggle(view, on); viewModel.setSelected(row.all.map { it.id }, on) } else viewing = hit
                                            },
                                        )
                                        .semantics {
                                            onLongClick(label = selectLabel) {
                                                if (!state.selecting) viewModel.setSelecting(true)
                                                viewModel.toggleSelected(hit.id)
                                                true
                                            }
                                        },
                                )

                                if (state.skippedMode && !state.selecting) {
                                    Box(
                                        Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(4.dp)
                                            .size(20.dp)
                                            .background(SkippedRed, androidx.compose.foundation.shape.CircleShape),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text("!", color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                                    }
                                    Text(
                                        "${hit.fileName} · ${hit.meaning}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .fillMaxWidth()
                                            .background(MarkGround)
                                            .padding(horizontal = 4.dp, vertical = 2.dp),
                                    )
                                }
                                if (resyncs && !state.skippedMode) {
                                    if (netHeld) WaitingMark(Modifier.align(Alignment.TopEnd).padding(4.dp)) else SyncingMark(Modifier.align(Alignment.TopEnd).padding(4.dp))
                                } else if (!state.skippedMode && !drawn) {
                                    PhotoMarks(
                                        hasPlace = !hit.location.isNullOrBlank(),
                                        hasPeople = hit.persons.isNotBlank(),
                                        hasTags = hit.customTags.isNotEmpty(),
                                        cloud = at != FileAt.HERE,
                                        label = when {
                                            // in a search, the pages it found; otherwise how many there are
                                            hit.isPdfPage && searched && hit.pages > 1 && row.extra.size + 1 < hit.pages -> stringResource(R.string.mark_found_pages, pagesFound(row.all))
                                            hit.isPdfPage && hit.pages > 1 -> stringResource(R.string.mark_pages, Actions.formatCount(hit.pages.toLong()))
                                            hit.isPdfPage -> "PDF"
                                            else -> null
                                        },
                                        labelIcon = if (hit.isPdfPage) R.drawable.ic_pdf else null,
                                        modifier = Modifier.align(Alignment.TopEnd).padding(start = 4.dp, end = 4.dp, bottom = 4.dp, top = if (state.selecting) TICK_CLEARANCE else 4.dp),
                                    )
                                    // a clip says how long it is in its own corner
                                    if (hit.isVideo) LabelMark(com.opensolr.photos.ui.Images.duration(hit.durationMs), R.drawable.ic_play, Modifier.align(Alignment.BottomEnd).padding(4.dp))
                                }
                                if (anchor) {
                                    Text(
                                        stringResource(R.string.this_one),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = p.onAccentFill,
                                        maxLines = 1,
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(4.dp)
                                            .background(p.accentFill, Corner)
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                                if (state.selecting) {
                                    SweptTick(
                                        picked = remember(state.selectedIds, hit.id) {
                                            val swept = drag.switchOf(hit.id)
                                            val selection = state.selectedIds;
                                            { drag.holds(selection, hit.id, swept.value) }
                                        },
                                        onClick = { if (!touch.blocked) viewModel.setSelected(row.all.map { it.id }, hit.id !in state.selectedIds) },
                                        modifier = Modifier.align(Alignment.TopEnd),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            FastScroller(gridState, rows)
        }
    }

    if (confirmMove) {
        val chosen = state.movable.toList()
        AlertDialog(
            onDismissRequest = { confirmMove = false },
            title = { Text(stringResource(R.string.sv_confirm_title)) },
            text = { com.opensolr.photos.ui.KeyboardBack()
                Text(stringResource(R.string.sv_confirm_text, Actions.formatCount(chosen.size.toLong())))
            },
            confirmButton = {
                com.opensolr.photos.ui.DialogDock {
                    TextButton(onClick = { confirmMove = false }) { Text(stringResource(R.string.cancel), color = p.ink) }
                    TextButton(onClick = {
                    confirmMove = false
                    viewModel.setSelecting(false)
                    viewModel.spaceSaverMove(chosen) { ready ->
                        val sender = Actions.deleteRequest(context, com.opensolr.photos.storage.SpaceSaver.urisOf(context, ready))
                        if (sender != null) {
                            moveAsked = ready
                            moveLauncher.launch(IntentSenderRequest.Builder(sender).build())
                        } else {
                            viewModel.spaceSaverDone(ready)
                        }
                    }
                }) { Text(stringResource(R.string.sv_confirm_ok), color = p.accent) }
                }
            },
            containerColor = p.paper,
        )
    }

    if (state.selecting) {
        SelectionDock(
            count = state.selectedIds.size,
            synced = remember(state.selectedIds, state.hits, state.selectedOffscreen) { viewModel.photosSynced().size },
            drag = drag,
            selection = state.selectedIds,
            modifier = Modifier.align(Alignment.BottomCenter),
            canMove = state.movable.isNotEmpty(),
            onShare = { shareFor = viewModel.photosToTag() },
            onPdf = { pdfFor = viewModel.photosToTag() },

            onDelete = { confirmDelete = true },
            onResync = { viewModel.resyncSelected() },

            onTag = { bulkTagging = true },
            onMove = { confirmMove = true },
        )
    }
    }

    if (showOperators) {
        SearchOperatorsDialog(onDismiss = { showOperators = false })
    }

    if (confirmDelete) {
        // the title names what goes: photos, clips, documents (a PDF counts once, whatever its pages), or items when mixed
        val picked = remember(state.selectedIds) { viewModel.photosToTag() }
        val items = remember(picked) { Actions.shareItems(picked) }
        val chosen = items.size.takeIf { it > 0 } ?: state.selectedIds.size
        val kinds = items.map { it.mediaKind }.toSet()
        val titleRes = when (kinds) {
            setOf(com.opensolr.photos.media.Kind.PDF) -> R.plurals.delete_title_docs
            setOf(com.opensolr.photos.media.Kind.VIDEO) -> R.plurals.delete_title_clips
            setOf(com.opensolr.photos.media.Kind.PHOTO), emptySet<com.opensolr.photos.media.Kind>() -> R.plurals.delete_title
            else -> R.plurals.delete_title_items
        }
        com.opensolr.photos.ui.CountedDelete(
            title = pluralStringResource(titleRes, chosen, Actions.formatCount(chosen.toLong())), text = stringResource(R.string.delete_text), count = chosen,
            onDismiss = { confirmDelete = false }, onDelete = { confirmDelete = false; deleteSelected() },
        )
    }

    if (showFilters) {
        FilterSheet(
            facets = state.facets,
            current = state.filters,
            count = state.numFound,
            open = state.openFilterSections,
            onToggleSection = { viewModel.toggleFilterSection(it) },
            onChange = { viewModel.setFilters(it) },
            onRemovePerson = { viewModel.removePerson(it, selected = false) },
            onRenamePerson = { person, to -> viewModel.renamePerson(person, to, selected = false) },
            onDismiss = { showFilters = false },
        )
    }

    if (bulkTagging) {
        BulkTagSheet(state = state, viewModel = viewModel, onDismiss = { bulkTagging = false })
    }

    shareFor?.let { photos -> com.opensolr.photos.ui.ShareChooser(photos, viewModel = viewModel) { shareFor = null } }
    // an album link of what is shown, or of one group: the spec and the name it starts with
    albumLink?.let { (spec, name) -> com.opensolr.photos.ui.ShareLinkDialog(spec, name, live = true, viewModel = viewModel) { albumLink = null } }
    shareLinkFor?.let { picked ->
        val once = remember(picked) { Actions.shareItems(picked) }
        val name = if (once.size == 1) once[0].fileName.ifBlank { stringResource(R.string.sl_default_name) } else pluralStringResource(R.plurals.sl_items, once.size, Actions.formatCount(once.size.toLong()))
        com.opensolr.photos.ui.ShareLinkDialog(viewModel.itemsSpec(picked), name, live = false, viewModel = viewModel) { shareLinkFor = null }
    }
    pdfFor?.let { photos -> com.opensolr.photos.ui.PdfExport(photos) { pdfFor = null } }

    viewing?.let { hit ->

        val viewerHits = remember(rows, state.hits, state.resultGroups) {
            if (state.resultGroups.isEmpty()) state.hits
            else rows.filterIsInstance<GridRow.Photo>().flatMap { it.all }.distinctBy { it.id }
        }
        val startAt = remember(hit.id, viewerHits) { viewerHits.indexOfFirst { it.id == hit.id }.coerceAtLeast(0) }
        PhotoViewer(
            hits = viewerHits,
            start = startAt,
            onClose = { viewing = null },

            onDetails = { photo, close, openEdit ->
                DetailsBody(hit = photo, viewModel = viewModel, onDismiss = close, onEdit = { openEdit(it); close() })
            },
            onEditSheet = { photo, close -> EditSheet(hit = photo, state = state, viewModel = viewModel, onDismiss = close) },
            topInset = topInset,
            bottomInset = bottomInset,
            onNeedMore = { if (!state.endReached && !state.searching) viewModel.search(reset = false) },
            viewModel = viewModel,
            foundBy = remember(state.searchedQuery, searched) { if (searched) com.opensolr.photos.search.Excerpt.wordsOf(state.searchedQuery) else null },
            onDelete = { one ->
                val sender = Actions.deleteRequest(context, Actions.contentUris(context, listOf(one)))
                pendingDelete = setOf(one.id)
                if (sender != null) {
                    deleteLauncher.launch(IntentSenderRequest.Builder(sender).build())
                } else {
                    viewModel.removeDeleted(pendingDelete)
                    pendingDelete = emptySet()
                }
                viewing = null
            },
        )
    }

    details?.let { hit ->
        DetailsSheet(hit = hit, viewModel = viewModel, onDismiss = { details = null }, onEdit = { editing = it; details = null })
    }
    editing?.let { hit ->
        EditSheet(hit = hit, state = state, viewModel = viewModel, onDismiss = { editing = null })
    }
}

/** The same Search Operators help as on search.opensolr.com; the syntax itself is untranslated. */
@Composable
private fun SearchOperatorsDialog(onDismiss: () -> Unit) {
    val p = LocalPalette.current
    val code = SpanStyle(fontFamily = FontFamily.Monospace, color = p.accent, fontWeight = FontWeight.SemiBold)

    @Composable
    fun Heading(label: String, syntax: String?) {
        Text(
            buildAnnotatedString {
                append(label)
                if (syntax != null) { append("  "); withStyle(code) { append(syntax) } }
            },
            style = MaterialTheme.typography.labelLarge, color = p.ink,
        )
    }

    @Composable
    fun Line(lead: String?, syntax: String, rest: String) {
        Text(
            buildAnnotatedString {
                if (lead != null) { append(lead); append(" ") }
                withStyle(code) { append(syntax) }
                append("  ")
                append(rest)
            },
            style = MaterialTheme.typography.bodyMedium, color = p.muted,
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(stringResource(R.string.ops_title))
                Text(stringResource(R.string.ops_sub), style = MaterialTheme.typography.bodyMedium, color = p.muted)
            }
        },
        text = { com.opensolr.photos.ui.KeyboardBack();
            val example = stringResource(R.string.ops_example)
            val phraseToo = stringResource(R.string.ops_phrase_too)
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Heading(stringResource(R.string.ops_phrase_h), "\"word1 word2\"")
                Text(stringResource(R.string.ops_phrase_b), style = MaterialTheme.typography.bodyMedium, color = p.ink)
                Line(example, "\"machine learning\"", stringResource(R.string.ops_phrase_ex))
                Text(stringResource(R.string.ops_phrase_ai), style = MaterialTheme.typography.bodyMedium, color = p.muted)

                Spacer(Modifier.height(8.dp))
                Heading(stringResource(R.string.ops_req_h), "+word")
                Text(stringResource(R.string.ops_req_b), style = MaterialTheme.typography.bodyMedium, color = p.ink)
                Line(example, "+laptop 15 inch gaming", stringResource(R.string.ops_req_ex))
                Line(phraseToo, "+\"13 inch\"", stringResource(R.string.ops_req_phrase))

                Spacer(Modifier.height(8.dp))
                Heading(stringResource(R.string.ops_exc_h), "-word")
                Text(stringResource(R.string.ops_exc_b), style = MaterialTheme.typography.bodyMedium, color = p.ink)
                Line(example, "laptop -refurbished", stringResource(R.string.ops_exc_ex))
                Line(phraseToo, "-\"open box\"", stringResource(R.string.ops_exc_phrase))

                Spacer(Modifier.height(8.dp))
                Heading(stringResource(R.string.ops_comb_h), null)
                Text(stringResource(R.string.ops_comb_b), style = MaterialTheme.typography.bodyMedium, color = p.ink)
                Line(example, "+laptop +\"13 inch\" -refurbished", stringResource(R.string.ops_comb_ex))

                Spacer(Modifier.height(8.dp))
                Heading(stringResource(R.string.ops_why_h), null)
                Text(stringResource(R.string.ops_why_b), style = MaterialTheme.typography.bodyMedium, color = p.ink)
            }
        },
        confirmButton = {
            com.opensolr.photos.ui.DialogDock {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.ops_close), color = p.accent) }
            }
        },
        containerColor = p.paper,
        titleContentColor = p.ink,
        textContentColor = p.ink,
    )
}

@Composable
private fun SuggestedFacets(state: UiState, onPick: (String, String) -> Unit) {
    if (state.query.isBlank()) return
    val source = state.queryFacets
    val picks = remember(source, state.filters) {
        val lists = STRIP_FIELDS.map { field ->
            (source[field] ?: emptyList())
                .asSequence()

                .filter { it.count >= 2 && it.value !in state.filters.values(field) }
                .sortedByDescending { it.count }
                .take(PER_FIELD)
                .map { field to it }
                .toList()
        }

        (0 until PER_FIELD).flatMap { rank -> lists.mapNotNull { it.getOrNull(rank) } }.take(10)
    }
    if (picks.isEmpty()) return
    LazyRow(
        Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 6.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items(picks, key = { (field, value) -> "$field:${value.value}" }) { (field, value) ->

            Pill(
                label = facetLabel(LocalContext.current, field, value.value),
                onClick = { onPick(field, value.value) },
            )
        }
    }
}

private val STRIP_FIELDS = listOf("custom_tags", "labels", "city", "country", "year", "camera_model")

private const val PER_FIELD = 3

@Composable
private fun Pill(label: String, onClick: () -> Unit, accent: Boolean = false, trailingClose: Boolean = false) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(50)
    Row(
        Modifier
            .clip(shape)
            .background(p.chip)
            .combinedClickableCompat(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = if (accent) p.accent else p.muted, maxLines = 1)
        if (trailingClose) {
            Spacer(Modifier.size(5.dp))
            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.cd_remove), tint = if (accent) p.accent else p.muted, modifier = Modifier.size(12.dp))
        }
    }
}

@Composable
private fun SelectionDock(
    count: Int,
    // how many of them the index already holds: words and re-reading are for those
    synced: Int,
    drag: DragPick,
    selection: Set<String>,
    modifier: Modifier = Modifier,
    canMove: Boolean,
    onShare: () -> Unit,
    onPdf: () -> Unit,
    onDelete: () -> Unit,
    onResync: () -> Unit,
    onTag: () -> Unit,
    onMove: () -> Unit,
) {
    com.opensolr.photos.ui.Dock(
        modifier
            .readable()
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .clearOfNavBar()
            .padding(bottom = 14.dp),
    ) {
        // with what the finger sweeping over the grid adds or takes
        val here = synced + drag.syncedMore(selection)
        DockAction(R.drawable.ic_tag, stringResource(R.string.dock_tag_n, Actions.formatCompact(here.toLong())), enabled = here > 0, padX = DOCK_PAD_X, onClick = onTag)
        DockAction(R.drawable.ic_share, stringResource(R.string.act_share), enabled = count > 0, padX = DOCK_PAD_X, onClick = onShare)
        DockAction(R.drawable.ic_pdf, stringResource(R.string.dock_pdf), enabled = count > 0, padX = DOCK_PAD_X, onClick = onPdf)
        DockAction(R.drawable.ic_sync, if (here > 0) stringResource(R.string.dock_resync_n, Actions.formatCompact(here.toLong())) else stringResource(R.string.dock_resync), enabled = here > 0, accent = true, padX = DOCK_PAD_X, onClick = onResync)

        // only when every ticked item is a photo the backup already holds and that still sits here at full size
        if (canMove) {
            DockAction(R.drawable.ic_cloud, stringResource(R.string.sv_dock), enabled = count > 0, padX = DOCK_PAD_X, onClick = onMove)
        }
        DockAction(R.drawable.ic_delete, stringResource(R.string.dock_delete), enabled = count > 0, padX = DOCK_PAD_X, onClick = onDelete)
    }
}

@Composable
internal fun DockAction(icon: Int, label: String, enabled: Boolean, accent: Boolean = false, padX: androidx.compose.ui.unit.Dp = 12.dp, onClick: () -> Unit) {
    val p = LocalPalette.current
    val tint = when {
        !enabled -> p.hairline
        accent -> p.accent
        else -> p.ink
    }
    com.opensolr.photos.ui.DockCell(enabled = enabled, onClick = onClick) {
        Column(Modifier.padding(horizontal = 2.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(painterResource(icon), contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
            Spacer(Modifier.size(4.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = tint, maxLines = 1, softWrap = false, modifier = Modifier.shrinkToFit())
        }
    }
}

private sealed interface GridRow {

    val key: String

    data class Heading(

        val text: String,
        val ids: List<String>,
        val collapsed: Boolean = false,

        val name: String = text,

        val level: Int = 0,

        val range: Pair<Long, Long>? = null,

        val count: Int = ids.size,

        val exact: Boolean = false,

        val missing: Boolean = false,

        /** The group as a filter, for an album link of it; [title] is its name without the count. */
        val part: com.opensolr.photos.ui.AlbumPart? = null,
        val title: String = text,
    ) : GridRow {
        override val key: String get() = "h:$name"

        val selectable: Boolean get() = exact || range != null || (ids.isNotEmpty() && name.contains(" of the same"))
    }

    /** [extra]: the following pages of the same PDF, folded into this cell; they still open in the viewer. */
    data class Photo(val hit: PhotoHit, val group: String? = null, val extra: List<PhotoHit> = emptyList()) : GridRow {
        override val key: String get() = if (group == null) hit.id else "g:$group|${hit.id}"
        val all: List<PhotoHit> get() = if (extra.isEmpty()) listOf(hit) else listOf(hit) + extra
    }
}

/** Photos as cells; the pages of one PDF are one cell, where the first of them stands: in a search, the best one. */
private fun MutableList<GridRow>.addPhotos(photos: List<PhotoHit>, group: String? = null) {
    val pages = photos.filter { it.isPdfPage && it.parentId != null }.groupBy { it.parentId!! }
    val placed = HashSet<String>()
    photos.forEach { hit ->
        val mine = if (hit.isPdfPage) pages[hit.parentId] else null
        if (mine == null) this += GridRow.Photo(hit, group)
        else if (placed.add(hit.parentId!!)) this += GridRow.Photo(hit, group, mine.filter { it.id != hit.id }.sortedBy { it.page })
    }
}

/** Which pages of a PDF a search found, as its cell says it: "2, 5, 7 / 8", or the page shown, the best one, and how many more: "52 +24". */
private fun pagesFound(all: List<PhotoHit>): String {
    val numbers = all.map { it.page }.distinct()
    return if (numbers.size > PAGES_NAMED) "${all[0].page} +${Actions.formatCount((numbers.size - 1).toLong())}" else numbers.sorted().joinToString(", ") + " / " + Actions.formatCount(all[0].pages.toLong())
}

private const val PAGES_NAMED = 3

private fun buildSkeletonRows(
    skeleton: List<com.opensolr.photos.ui.DateGroup>,
    hits: List<PhotoHit>,
    collapsed: Set<String>,
): List<GridRow> {
    val rows = ArrayList<GridRow>(hits.size + skeleton.size)

    val byName = HashMap<String, MutableList<PhotoHit>>()
    val names = com.opensolr.photos.ui.DayNames()
    hits.forEach { hit ->
        val at = hit.takenMs
        if (at == null) {
            rows += GridRow.Photo(hit)
            return@forEach
        }
        val n = names.of(at)
        n.recent?.let { byName.getOrPut(it) { ArrayList() } += hit; return@forEach }
        byName.getOrPut(n.year) { ArrayList() } += hit
        byName.getOrPut(n.month) { ArrayList() } += hit
        byName.getOrPut(n.day) { ArrayList() } += hit
    }

    val withChildren = HashSet<String>()
    for (i in skeleton.indices) {
        val next = skeleton.getOrNull(i + 1) ?: continue
        if (next.level > skeleton[i].level) withChildren += skeleton[i].name
    }
    var yearFolded = false
    var monthFolded = false
    skeleton.forEach { group ->
        if (group.level >= 1 && yearFolded) return@forEach
        if (group.level == 2 && monthFolded) return@forEach
        val folded = "h:${group.name}" in collapsed
        if (group.level == 0) { yearFolded = folded; monthFolded = false }
        if (group.level == 1) monthFolded = folded
        val mine = byName[group.name] ?: emptyList()
        rows += GridRow.Heading(
            text = if (folded) "${group.text} (${Actions.formatCount(group.count.toLong())})" else group.text,
            ids = mine.map { it.id },
            collapsed = folded,
            name = group.name,
            level = group.level,
            range = group.from to group.to,
            count = group.count,
            part = com.opensolr.photos.ui.AlbumPart(span = group.from to group.to),
            title = group.text,
        )
        if (folded) return@forEach

        if (group.name in withChildren) return@forEach
        rows.addPhotos(mine)
    }
    return rows
}

private fun buildResultGroupRows(
    groups: List<com.opensolr.photos.ui.ResultGroup>,
    hits: List<PhotoHit>,
    collapsed: Set<String>,
): List<GridRow> {
    val byId = HashMap<String, PhotoHit>(hits.size * 2)
    hits.forEach { byId[it.id] = it }
    val rows = ArrayList<GridRow>(hits.size + groups.size)
    var foldedAt = Int.MAX_VALUE
    groups.forEachIndexed { i, group ->
        if (group.level > foldedAt) return@forEachIndexed
        foldedAt = Int.MAX_VALUE
        val folded = "h:${group.name}" in collapsed
        if (folded) foldedAt = group.level
        val leaf = (groups.getOrNull(i + 1)?.level ?: -1) <= group.level
        val photos = if (!folded && leaf) group.ids.mapNotNull { byId[it] } else emptyList()
        rows += GridRow.Heading(
            text = if (folded) "${group.text} (${Actions.formatCount(group.ids.size.toLong())})" else "${group.text} · ${Actions.formatCount(group.ids.size.toLong())}",
            ids = group.ids,
            collapsed = folded,
            name = group.name,
            level = group.level,
            count = group.ids.size,
            exact = true,
            missing = !folded && leaf && photos.size < group.ids.size,
            part = group.part,
            title = group.text,
        )
        rows.addPhotos(photos, group.name)
    }
    return rows
}

private data class GridWords(val best: String, val similar: String, val ofTheSame: String)

private fun buildRows(
    hits: List<PhotoHit>,
    byDate: Boolean,
    groups: List<Int> = emptyList(),
    collapsed: Set<String> = emptySet(),
    words: GridWords,
): List<GridRow> {
    if (hits.isEmpty()) return emptyList()

    fun MutableList<GridRow>.addGroup(
        name: String,
        photos: List<PhotoHit>,
        text: String = name,
        level: Int = 0,
        range: Pair<Long, Long>? = null,
    ): Boolean {
        val folded = "h:$name" in collapsed

        this += GridRow.Heading(
            text = if (folded) "$text (${Actions.formatCount(photos.size.toLong())})" else text,
            ids = photos.map { it.id },
            collapsed = folded,
            name = name,
            level = level,
            range = range,
        )
        if (!folded) addPhotos(photos)
        return folded
    }

    if (groups.isNotEmpty()) {

        val rows = ArrayList<GridRow>(hits.size + groups.size)
        var from = 0
        groups.forEachIndexed { index, size ->
            val group = hits.drop(from).take(size)
            if (group.isEmpty()) return@forEachIndexed

            // The heading says what these photos have in common, not only how many: the reading they
            // all share, or the words they all carry. A group with neither falls back to the count.
            val shared = group.map { photo -> photo.labels.map { it.trim() }.filter { it.isNotEmpty() } }
                .reduce { a, b -> a.filter { word -> b.any { it.equals(word, ignoreCase = true) } } }
                .take(GROUP_WORDS)
            val reading = group.first().meaning.trim().trimEnd('.')
                .takeIf { it.isNotBlank() && group.all { photo -> photo.meaning.trim().trimEnd('.') == it } }
            // One reading shared by the whole group says the most, so it wins; otherwise the words
            // they all carry.
            val what = reading ?: shared.joinToString(", ")
            rows.addGroup(
                "${group.size} of the same · ${index + 1}",
                group,
                text = if (what.isBlank()) String.format(words.ofTheSame, Actions.formatCount(group.size.toLong()))
                       else "$what · ${Actions.formatCount(group.size.toLong())}",
            )
            from += size
        }
        return rows
    }
    if (!byDate) {
        // A ranked list with scores close together (no clear fall) is all best matches: the grouping is always
        // there. A list with no scores (browsing, nothing typed) has no ranking to group.
        val cut = scoreCut(hits) ?: if (hits.first().score > 0.0) hits.size else return ArrayList<GridRow>(hits.size).apply { addPhotos(hits) }
        val rows = ArrayList<GridRow>(hits.size + 2)
        // a PDF with a page among the best keeps all its pages there
        val here = hits.take(cut).mapNotNullTo(HashSet()) { if (it.isPdfPage) it.parentId else null }
        val (more, rest) = hits.drop(cut).partition { it.isPdfPage && it.parentId in here }
        rows.addGroup("Best matches", hits.take(cut) + more, text = words.best)
        if (rest.isNotEmpty()) rows.addGroup("Also similar", rest, text = words.similar)
        return rows
    }

    val recent = LinkedHashMap<String, MutableList<PhotoHit>>()
    val years = LinkedHashMap<String, LinkedHashMap<String, MutableList<PhotoHit>>>()
    val loose = ArrayList<PhotoHit>()

    var lastYear: String? = null
    var lastMonth: String? = null
    var lastRecent: String? = null
    val names = com.opensolr.photos.ui.DayNames()
    hits.forEach { hit ->
        val millis = hit.takenMs
        val n = millis?.let { names.of(it) }
        when {
            n?.recent != null -> {
                val heading = n.recent
                recent.getOrPut(heading) { ArrayList() } += hit
                lastRecent = heading
                lastYear = null
                lastMonth = null
            }
            n != null -> {
                val year = n.year
                val month = n.month
                years.getOrPut(year) { LinkedHashMap() }.getOrPut(month) { ArrayList() } += hit
                lastYear = year
                lastMonth = month
                lastRecent = null
            }
            lastYear != null && lastMonth != null -> years[lastYear]?.get(lastMonth)?.add(hit)
            lastRecent != null -> recent[lastRecent]?.add(hit)
            else -> loose += hit
        }
    }

    val rows = ArrayList<GridRow>(hits.size + years.size * 2)
    rows.addPhotos(loose)

    recent.forEach { (heading, photos) ->
        val millis = photos.firstNotNullOfOrNull { it.takenMs }
        rows.addGroup(heading, photos, level = 0, range = millis?.let { Actions.daySpan(it) })
    }
    years.forEach { (year, months) ->
        val yearPhotos = months.values.flatten()
        val yearMillis = yearPhotos.firstNotNullOfOrNull { it.takenMs }
        // the cells a group added are taken off by how many it added: pages of one PDF share a cell
        val yearCells = rows.size + 1
        if (rows.addGroup(year, yearPhotos, level = 0, range = yearMillis?.let { Actions.yearSpan(it) })) return@forEach

        while (rows.size > yearCells) rows.removeAt(rows.size - 1)
        months.forEach { (monthKey, monthPhotos) ->
            val monthMillis = monthPhotos.firstNotNullOfOrNull { it.takenMs }
            val monthText = monthMillis?.let { Actions.monthHeading(it) } ?: monthKey
            val monthCells = rows.size + 1
            if (rows.addGroup(monthKey, monthPhotos, text = monthText, level = 1, range = monthMillis?.let { Actions.monthSpan(it) })) return@forEach
            val days = LinkedHashMap<String, MutableList<PhotoHit>>()
            monthPhotos.forEach { hit ->
                val key = hit.takenMs?.let { names.of(it).day } ?: days.keys.lastOrNull()
                if (key == null) days.getOrPut("") { ArrayList() } += hit else days.getOrPut(key) { ArrayList() } += hit
            }

            if (days.keys.any { it.isEmpty() }) return@forEach
            while (rows.size > monthCells) rows.removeAt(rows.size - 1)
            days.forEach { (dayKey, dayPhotos) ->
                val millis = dayPhotos.firstNotNullOfOrNull { it.takenMs }
                rows.addGroup(dayKey, dayPhotos, text = millis?.let { Actions.dayHeading(it) } ?: dayKey, level = 2, range = millis?.let { Actions.daySpan(it) })
            }
        }
    }
    return rows
}

private fun scoreCut(hits: List<PhotoHit>): Int? {
    if (hits.size < MIN_HITS_TO_CUT) return null
    val top = hits.first().score
    if (top <= 0.0) return null
    var cut = -1
    var biggest = 0.0
    for (i in MIN_BEST_MATCHES until hits.size) {
        val fall = hits[i - 1].score - hits[i].score
        if (fall > biggest && hits[i].score < top * ALSO_SIMILAR_SHARE) {
            biggest = fall
            cut = i
        }
    }
    return cut.takeIf { it > 0 }
}

private const val MIN_HITS_TO_CUT = 8

private const val VIEWER_SWIPE_UP = 90f

/** How far the finger goes before it is clear which way it means, in dp. */
private const val PULL_DECIDES_DP = 10f

/**
 * Up for the details or down to close, settled once for the whole touch. No finger goes perfectly straight: it dips as it
 * lands and as it leaves, and the photo must not dip with it. Until the way is clear, and all the way up, the photo stays.
 */
private class ViewerPull(private val decides: Float) {
    private var run = 0f
    private var way = 0

    val up: Boolean get() = way < 0

    /** How far up the finger is. */
    val far: Float get() = if (way < 0) -run else 0f

    /** How far up what follows the finger is to stand: it starts from nothing once the way is clear. */
    val lift: Float get() = (far - decides).coerceAtLeast(0f)

    fun start() { run = 0f; way = 0 }

    /** The finger moved [amount]; how far down the photo is to stand now. */
    fun move(amount: Float): Float {
        run += amount
        if (way == 0 && kotlin.math.abs(run) >= decides) way = if (run < 0) -1 else 1
        return if (way > 0) (run - decides).coerceAtLeast(0f) else 0f
    }
}

/** A photo rests this long before its details are made ready. */
private const val DETAILS_READY_MS = 350L

private const val VIEWER_DISMISS_SHARE = 0.18f
private const val TABLET_FROM_DP = 600

private const val VIEWER_DOUBLE_TAP_MS = 260

private const val VIEWER_DOUBLE_TAP_SCALE = 3f

@Composable
internal fun viewerWindowOverflow(): Dp {
    val view = LocalView.current
    val density = LocalDensity.current
    var overflowPx by remember { mutableIntStateOf(0) }
    val window = (view.parent as? DialogWindowProvider)?.window
    SideEffect {
        window?.let { w ->
            w.setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT)
            // full screen photo: no status bar; a swipe from the top shows it for a moment
            androidx.core.view.WindowCompat.getInsetsController(w, w.decorView).apply {
                systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(androidx.core.view.WindowInsetsCompat.Type.statusBars())
            }
            // the window stands on the whole screen, bars or no bars: a sheet over the photo brings the status bar back for a
            // moment, and a window kept under that bar would go down with it and up again, the photo with it
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && w.attributes.fitInsetsTypes != 0) {
                w.attributes = w.attributes.apply { fitInsetsTypes = 0 }
            }
            // the window paints behind the navigation bar itself, so a sheet reaches the bottom: left to Android it is a black strip
            w.addFlags(android.view.WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
            @Suppress("DEPRECATION")
            w.navigationBarColor = android.graphics.Color.TRANSPARENT
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) w.isNavigationBarContrastEnforced = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val attrs = w.attributes
                val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
                    android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                else android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                if (attrs.layoutInDisplayCutoutMode != mode) {
                    attrs.layoutInDisplayCutoutMode = mode
                    w.attributes = attrs
                }
            }
        }
    }
    DisposableEffect(view) {
        val listener = android.view.ViewTreeObserver.OnGlobalLayoutListener {
            val location = IntArray(2)
            view.getLocationOnScreen(location)
            val screenHeight = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                view.context.getSystemService(android.view.WindowManager::class.java).currentWindowMetrics.bounds.height()
            } else {
                @Suppress("DEPRECATION")
                android.util.DisplayMetrics().also { view.display?.getRealMetrics(it) }.heightPixels
            }
            val past = (location[1] + view.height - screenHeight).coerceAtLeast(0)
            if (screenHeight > 0 && past != overflowPx) overflowPx = past
        }
        view.viewTreeObserver.addOnGlobalLayoutListener(listener)
        onDispose { view.viewTreeObserver.removeOnGlobalLayoutListener(listener) }
    }
    return with(density) { overflowPx.toDp() }
}

private val PREFETCH_REMAINING = com.opensolr.photos.search.SearchRepository.PAGE / 2

internal val VIEWER_MIN_BOTTOM = 28.dp

private const val FAST_SCROLL_MIN_ROWS = 60

private val FAST_SCROLL_THUMB = com.opensolr.photos.ui.SCROLL_THUMB_HEIGHT

private val FAST_SCROLL_LABEL_LIFT = 64.dp

private val FAST_SCROLL_WIDTH = 36.dp

private val FAST_SCROLL_LABEL_ROOM = 240.dp

private const val MIN_BEST_MATCHES = 3

private const val ALSO_SIMILAR_SHARE = 0.6

/** One action of a dock: its icon over its name. [lines]: how many the names of this dock take, the same for all of them. */
@Composable
internal fun HeaderItem(label: String, active: Boolean = false, lines: Int = 1, enabled: Boolean = true, onClick: () -> Unit, icon: @Composable () -> Unit) {
    val p = LocalPalette.current
    com.opensolr.photos.ui.DockCell(enabled = enabled, wash = if (active) p.accent.copy(alpha = 0.12f) else Color.Transparent, onClick = onClick) {
    Column(
        Modifier.padding(vertical = 8.dp, horizontal = 2.dp).graphicsLayer { alpha = if (enabled) 1f else 0.4f },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) { icon() }
        Spacer(Modifier.height(3.dp))
        Text(
            label,
            fontSize = 10.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (active) p.accent else p.ink,
            minLines = lines,
            maxLines = lines,
            softWrap = lines > 1,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            overflow = TextOverflow.Clip,
        )
    }
    }
}

@Composable
private fun SyncIcon(running: Boolean) {
    val p = LocalPalette.current
    // at rest nothing turns: an animation asks for a frame at every beat of the screen, seen or not
    if (!running) {
        Icon(painterResource(R.drawable.ic_sync), contentDescription = stringResource(R.string.nav_sync), tint = p.ink, modifier = Modifier.size(20.dp))
        return
    }
    val transition = rememberInfiniteTransition(label = "sync")
    val angle by transition.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Restart),
        label = "angle",
    )
    Icon(
        painterResource(R.drawable.ic_sync),
        contentDescription = stringResource(R.string.cd_sync_running),
        tint = p.accent,
        modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = angle },
    )
}

@Composable
private fun DuplicateLevelSlider(level: Int, firstStop: Int, onLevel: (Int) -> Unit, canSelect: Boolean, showSelectOneOfEach: Boolean, onSelectOneOfEach: () -> Unit) {
    val view = LocalView.current
    val p = LocalPalette.current
    var value by remember { mutableStateOf(level.toFloat()) }
    LaunchedEffect(level) { if (value.roundToInt() != level) value = level.toFloat() }
    val stop = level.coerceIn(firstStop, com.opensolr.photos.search.SearchRepository.DUPLICATE_STOPS.size - 1)

    val dark = p.ink.red > 0.5f
    val loose = if (dark) DUPLICATE_LOOSE_DARK else DUPLICATE_LOOSE_LIGHT
    val green = if (dark) DUPLICATE_GREEN_DARK else DUPLICATE_GREEN_LIGHT
    val colour = when {
        stop == DUPLICATE_EXIF_STOP -> green
        stop < DUPLICATE_EXIF_STOP -> lerp(loose, green, (stop - firstStop) / (DUPLICATE_EXIF_STOP - firstStop).coerceAtLeast(1).toFloat())

        else -> if (dark) DUPLICATE_NEUTRAL_DARK else DUPLICATE_NEUTRAL_LIGHT
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Slider(
            value = value,

            onValueChange = {
                value = it
                val next = if (kotlin.math.abs(it - level) < STOP_SLOP) level else it.roundToInt()
                if (next != level) {
                    Haptics.tick(view, strong = false)
                    onLevel(next)
                }
            },

            onValueChangeFinished = { value = level.toFloat() },
            valueRange = firstStop.toFloat()..(com.opensolr.photos.search.SearchRepository.DUPLICATE_STOPS.size - 1).toFloat(),

            // one tick per stop between the ends, so the stops are visible on the bar
            steps = (com.opensolr.photos.search.SearchRepository.DUPLICATE_STOPS.size - 1 - firstStop - 1).coerceAtLeast(0),
            colors = SliderDefaults.colors(
                thumbColor = colour,
                activeTrackColor = colour,
                inactiveTrackColor = p.chip,
                activeTickColor = colour,
                inactiveTickColor = p.hairline,
            ),
        )
        Text("${stop - firstStop} · ${duplicateKindName(stop)}", style = MaterialTheme.typography.labelMedium, color = colour)

        if (showSelectOneOfEach) {
            TextButton(
                onClick = onSelectOneOfEach,
                enabled = canSelect,
                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp),
                modifier = Modifier.height(30.dp),
            ) {
                Text(stringResource(R.string.select_one_each), style = MaterialTheme.typography.labelMedium, color = if (canSelect) p.accent else p.muted)
            }
        }
    }
}

// The stops' names, in the order of DUPLICATE_STOPS.
@Composable
private fun duplicateKindName(stop: Int): String = stringArrayResource(R.array.dup_kinds)[stop.coerceIn(0, com.opensolr.photos.search.SearchRepository.DUPLICATE_STOPS.size - 1)]

private const val STOP_SLOP = 0.7f

private const val DUPLICATE_EXIF_STOP = 4

private val DUPLICATE_LOOSE_LIGHT = Color(0xFF111111)
private val DUPLICATE_NEUTRAL_LIGHT = Color(0xFF495057)
private val DUPLICATE_GREEN_LIGHT = Color(0xFF2F9E44)

private val DUPLICATE_LOOSE_DARK = Color(0xFFF4F1EC)
private val DUPLICATE_NEUTRAL_DARK = Color(0xFFADB5BD)
private val DUPLICATE_GREEN_DARK = Color(0xFF51CF66)

@Composable
private fun ActiveFilterChips(filters: SearchFilters, onRemove: (SearchFilters) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val chips = buildList {
        SearchFilters.FACETS.forEach { (field, _) ->
            filters.values(field).forEach { value -> add(facetLabel(context, field, value) to filters.toggled(field, value)) }
        }
        filters.folders.sorted().forEach { root -> add(root.trimEnd('/') to filters.copy(folders = filters.folders - root)) }
        if (filters.withLocation) add(context.getString(R.string.chip_with_location) to filters.copy(withLocation = false))
        filters.tagged?.let { add(context.getString(if (it) R.string.chip_tagged else R.string.chip_not_tagged) to filters.copy(tagged = null)) }
        filters.near?.let { add(context.getString(R.string.within, it.radiusText) to filters.copy(near = null)) }
        filters.taken?.let { add(it.label to filters.copy(taken = null)) }
        filters.hasOcr?.let { add(context.getString(if (it) R.string.chip_ocr else R.string.chip_no_ocr) to filters.copy(hasOcr = null)) }
        filters.hasPeople?.let { add(context.getString(if (it) R.string.chip_has_people else R.string.chip_no_people) to filters.copy(hasPeople = null)) }
        filters.kinds.sorted().forEach { kind -> add(context.getString(when (kind) { "video" -> R.string.sw_videos; "pdf" -> R.string.sw_pdfs; else -> R.string.sw_photos }) to filters.toggledKind(kind)) }
        filters.chosenDurations.forEach { d -> add(context.getString(d.label) to filters.toggledDuration(d.key)) }
    }
    LazyRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {

        items(chips) { (label, without) ->

            Pill(label = label, accent = true, trailingClose = true, onClick = { onRemove(without) })
        }
    }
}

@Composable
internal fun IconAction(
    icon: Int,
    label: String,
    active: Boolean = false,
    accent: Boolean = false,
    danger: Boolean = false,
    enabled: Boolean = true,
    badge: Int = 0,
    onClick: () -> Unit,
) {
    val p = LocalPalette.current
    val tint = when {
        !enabled -> p.hairline
        danger -> SkippedRed
        active || accent -> p.accent
        else -> p.ink
    }
    val docked = com.opensolr.photos.ui.LocalDock.current
    val lit = if (danger) SkippedRed else p.accent
    com.opensolr.photos.ui.DockCell(
        modifier = if (docked) Modifier.size(width = 40.dp, height = 38.dp)
        else Modifier
            .padding(start = 6.dp)
            .size(38.dp)
            .glass(com.opensolr.photos.ui.DockSoloShape, p.buttonFill, if (active) lit else p.hairline),
        enabled = enabled,
        wash = if (active) lit.copy(alpha = 0.12f) else Color.Transparent,
        onClick = onClick,
    ) {
        Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
        if (badge > 0) {
            Text(
                "$badge",
                style = MaterialTheme.typography.labelSmall,
                color = p.onAccentFill,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .background(p.accentFill, Corner)
                    .padding(horizontal = 3.dp),
            )
        }
        }
    }
}

@Composable
private fun GroupByButton(
    current: com.opensolr.photos.ui.GroupBy,
    options: List<com.opensolr.photos.ui.GroupBy>,
    onPick: (com.opensolr.photos.ui.GroupBy) -> Unit,
) {
    val p = LocalPalette.current
    var open by remember { mutableStateOf(false) }
    Box {
        IconAction(
            icon = R.drawable.ic_group,
            label = stringResource(R.string.cd_group_results, stringResource(current.labelRes)),
            active = current != options.first(),
            onClick = { open = true },
        )
        androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = p.paper) {
            Text(
                stringResource(R.string.group_by_title),
                style = MaterialTheme.typography.labelSmall,
                color = p.muted,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            options.forEach { how ->
                androidx.compose.material3.DropdownMenuItem(
                    text = {
                        Text(
                            stringResource(how.labelRes),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (how == current) FontWeight.Bold else FontWeight.Normal,
                            color = if (how == current) p.accent else p.ink,
                        )
                    },
                    leadingIcon = {
                        if (how == current) Icon(Icons.Filled.Check, contentDescription = null, tint = p.accent, modifier = Modifier.size(18.dp))
                        else Spacer(Modifier.size(18.dp))
                    },
                    onClick = { open = false; onPick(how) },
                )
            }
        }
    }
}

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit, trailingClose: Boolean = false) {
    val p = LocalPalette.current
    val view = LocalView.current
    Row(
        Modifier
            .glass(com.opensolr.photos.ui.DockSoloShape, if (selected) p.paper else p.chip, if (selected) p.accent else p.hairline)
            .combinedClickableCompat(haptic = false) { Haptics.toggle(view, !selected); onClick() }
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = if (selected) p.accent else p.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (trailingClose) {
            Spacer(Modifier.size(4.dp))
            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.cd_remove), tint = p.accent, modifier = Modifier.size(14.dp))
        }
    }
}

@Composable
private fun PlaceButton(label: String, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier
            .glass(com.opensolr.photos.ui.ButtonShape, p.paper, p.accent)
            .combinedClickableCompat(onClick = onClick)
            .padding(start = 8.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Place, contentDescription = null, tint = p.accent, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = p.accent, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.width(8.dp))
        Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.cd_change_place), tint = p.accent, modifier = Modifier.size(15.dp))
    }
}

/** The file is neither on this phone nor a 720p copy here: another phone's, or not brought back yet. */
internal fun absentHere(hit: PhotoHit): Boolean =
    com.opensolr.photos.storage.LocalFiles.ready.value && !hit.pending &&
        !com.opensolr.photos.storage.CloudFiles.has(hit.id) && !com.opensolr.photos.storage.LocalFiles.has(hit.id)

private const val GRID_THUMB_PX = com.opensolr.photos.ui.Thumbs.LIST_EDGE

/** Whether the grid is moving: while it is, cells that come into view load nothing until it stops. */
internal object GridMotion {
    val flinging = mutableStateOf(false)
    val scroller = mutableStateOf(false)
    val moving: Boolean get() = flinging.value || scroller.value

    /**
     * True once the grid has held still for a moment, with the finger still down or not. The photos of a
     * group are asked for then, so dragging the scroller fills the screen as it goes instead of waiting for
     * the finger to come off, while a group merely flown past is never asked for.
     */
    val settled = mutableStateOf(true)
}

/** Where the file of an item is, for its cell: each cell follows its own item, not every file that comes down. */
private enum class FileAt { HERE, COPY, AWAY }

@Composable
private fun fileAt(hit: PhotoHit): FileAt = remember(hit.id, hit.pending) {
    derivedStateOf { if (com.opensolr.photos.storage.CloudFiles.has(hit.id)) FileAt.COPY else if (absentHere(hit)) FileAt.AWAY else FileAt.HERE }
}.value

/**
 * The picture of an item in the list, with its signs. It is drawn by one node (GridPictures): nothing of its own is
 * started, watched or built for each photo that flies by.
 */
@Composable
private fun Thumbnail(hit: PhotoHit, modifier: Modifier = Modifier, at: FileAt = fileAt(hit), marks: GridMarks? = null, signs: Int = 0, signsTop: Dp = 4.dp) {
    val p = LocalPalette.current
    val label = hit.meaning.ifBlank { hit.fileName }
    if (at == FileAt.AWAY) {
        // never opened by another phone's id: a sign of its kind until it is here
        Box(modifier.aspectRatio(1f).background(p.chip).gridSigns(marks, signs, signsTop), contentAlignment = Alignment.Center) {
            Icon(painterResource(if (hit.isVideo) R.drawable.ic_play else if (hit.isPdfPage) R.drawable.ic_pdf else R.drawable.ic_cloud), contentDescription = hit.fileName, tint = p.muted, modifier = Modifier.size(28.dp))
        }
        return
    }
    val stamp = EditedPhotos.stamp(hit.mediaId)
    // a file whose picture cannot be drawn on this phone shows a sign of its kind instead of an empty square
    val failed = remember(hit.id, stamp, at) { mutableStateOf(false) }
    val onState = remember(failed) { { none: Boolean -> failed.value = none } }
    Box(
        modifier.aspectRatio(1f).background(p.chip).gridPicture(hit, stamp, onState).gridSigns(marks, signs, signsTop)
            .semantics { contentDescription = if (signs == 0 || marks == null) label else label + marks.said(signs) },
        contentAlignment = Alignment.Center,
    ) {
        if (failed.value) Icon(painterResource(if (hit.isVideo) R.drawable.ic_play else if (hit.isPdfPage) R.drawable.ic_pdf else R.drawable.ic_skipped), contentDescription = null, tint = p.muted, modifier = Modifier.size(28.dp))
    }
}

/** The small signs in the corner of a picture, read once for the whole list and drawn, not built, on each photo. */
private class GridMarks(private val signs: List<Triple<Int, androidx.compose.ui.graphics.painter.Painter, String>>, private val sizes: List<Dp>) {

    fun said(which: Int): String = signs.filter { which and it.first != 0 }.joinToString("") { ", " + it.third }

    fun androidx.compose.ui.graphics.drawscope.DrawScope.draw(which: Int, top: Dp) {
        val side = 18.dp.toPx()
        var x = size.width - 4.dp.toPx() - side
        val y = top.toPx()
        val round = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx())
        for (i in signs.indices.reversed()) {
            val (bit, painter, _) = signs[i]
            if (which and bit == 0) continue
            drawRoundRect(MarkGround, androidx.compose.ui.geometry.Offset(x, y), androidx.compose.ui.geometry.Size(side, side), round)
            val icon = sizes[i].toPx()
            translate(x + (side - icon) / 2, y + (side - icon) / 2) { with(painter) { draw(androidx.compose.ui.geometry.Size(icon, icon), colorFilter = WhiteTint) } }
            x -= side + 3.dp.toPx()
        }
    }

    companion object {
        const val CLOUD = 1
        const val PLACE = 2
        const val PEOPLE = 4
        const val TAGS = 8
        private val WhiteTint = androidx.compose.ui.graphics.ColorFilter.tint(Color.White)
    }
}

@Composable
private fun rememberGridMarks(): GridMarks {
    val cloud = painterResource(R.drawable.ic_cloud)
    val place = painterResource(R.drawable.ic_map)
    val people = androidx.compose.ui.graphics.vector.rememberVectorPainter(Icons.Filled.Person)
    val tags = painterResource(R.drawable.ic_tag)
    val said = listOf(stringResource(R.string.stg_mark), stringResource(R.string.cd_has_location), stringResource(R.string.cd_has_people), stringResource(R.string.cd_has_tags))
    return remember(said) {
        GridMarks(
            listOf(Triple(GridMarks.CLOUD, cloud, said[0]), Triple(GridMarks.PLACE, place, said[1]), Triple(GridMarks.PEOPLE, people, said[2]), Triple(GridMarks.TAGS, tags, said[3])),
            listOf(12.dp, 12.dp, 13.dp, 11.dp),
        )
    }
}

private fun Modifier.gridSigns(marks: GridMarks?, which: Int, top: Dp): Modifier =
    if (marks == null || which == 0) this else drawWithContent { drawContent(); with(marks) { draw(which, top) } }

@Composable
private fun EmptyResults(state: UiState) {

    if (state.duplicatesMode || state.skippedMode) return
    val p = LocalPalette.current
    val text = when {
        state.sync.busy && state.query.isBlank() -> stringResource(R.string.empty_indexing)
        state.query.isBlank() && state.filters.count == 0 -> stringResource(R.string.empty_nothing)
        else -> stringResource(R.string.empty_nomatch)
    }
    Text(text, style = MaterialTheme.typography.bodyLarge, color = p.muted, modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp))
}

@Composable
private fun FilterActions(count: Long, onClear: () -> Unit, onDone: () -> Unit) {
    val view = LocalView.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        com.opensolr.photos.ui.Dock(fill = false) {
            GhostButton(stringResource(R.string.clear_all), onClick = { Haptics.tick(view, strong = false); onClear() })
            com.opensolr.photos.ui.AccentButton(stringResource(R.string.done_count, Actions.formatCount(count)), onClick = { Haptics.tick(view, strong = true); onDone() })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun FilterSheet(
    facets: Map<String, List<FacetValue>>,
    current: SearchFilters,
    count: Long,
    open: Set<String>,
    onToggleSection: (String) -> Unit,
    onChange: (SearchFilters) -> Unit,
    onRemovePerson: (String) -> Unit,
    onRenamePerson: (String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val p = LocalPalette.current
    val context = LocalContext.current

    val draft = current
    // a screen of its own: it closes on Done or back, never by a swipe
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        com.opensolr.photos.ui.KeyboardBack()
        com.opensolr.photos.ui.WholeScreenWindow()
        Column(
            Modifier
                .fillMaxSize()
                .background(p.paper)
                .readable()
                .padding(horizontal = 20.dp)
                .clearOfStatusBar()
                .clearOfNavBar()
                .imePadding()
        ) {
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.filters), style = MaterialTheme.typography.headlineSmall, color = p.ink)

            Spacer(Modifier.height(8.dp))
            FilterActions(count, onClear = { onChange(SearchFilters()) }, onDone = onDismiss)
            Spacer(Modifier.height(12.dp))

            // the groups move between the title and the buttons, which are always in sight
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            val facetTitles = SearchFilters.FACETS.toMap()
            val facet: @Composable (String) -> Unit = { field ->
                facetTitles[field]?.let { title ->
                    val values = facets[field]
                    val chosen = draft.values(field)
                    if (!values.isNullOrEmpty() || chosen.isNotEmpty()) {
                        FilterGroup(facetTitle(field), chosen.size, title in open, { onToggleSection(title) }) {
                            FacetValues(values, chosen, label = { facetLabel(context, field, it) }, cap = if (field == "labels") MEANING_ROWS else Int.MAX_VALUE, onRemove = if (field == "persons_ss") onRemovePerson else null, onRename = if (field == "persons_ss") onRenamePerson else null) { onChange(draft.toggled(field, it)) }
                        }
                    }
                }
            }

            val years = draft.values("year").mapNotNull { it.toIntOrNull() }
            if (draft.taken == null) {
                facet("year")
            } else {
                FilterGroup(stringResource(R.string.facet_year), 0, "Year" in open, { onToggleSection("Year") }) {
                    Text(
                        stringResource(R.string.year_set_by_days),
                        style = MaterialTheme.typography.bodySmall,
                        color = p.muted,
                        modifier = Modifier.padding(bottom = 18.dp),
                    )
                }
            }

            FilterGroup(stringResource(R.string.taken_between), if (draft.taken != null) 1 else 0, "Taken between" in open, { onToggleSection("Taken between") }) {
                DateRangeValues(draft.taken, years) { onChange(draft.copy(taken = it, fields = if (it != null) draft.fields - "year" else draft.fields)) }
            }

            FilterGroup(stringResource(R.string.filter_type), draft.kinds.size, "Type" in open, { onToggleSection("Type") }) {
                FilterSwitch(stringResource(R.string.sw_photos), stringResource(R.string.sw_photos_hint), "photo" in draft.kinds) { onChange(draft.toggledKind("photo")) }
                FilterSwitch(stringResource(R.string.sw_videos), stringResource(R.string.sw_videos_hint), "video" in draft.kinds) { onChange(draft.toggledKind("video")) }
                FilterSwitch(stringResource(R.string.sw_pdfs), stringResource(R.string.sw_pdfs_hint), "pdf" in draft.kinds) { onChange(draft.toggledKind("pdf")) }
                Spacer(Modifier.height(12.dp))
            }

            val lengths = facets[SearchFilters.DURATION]
            if (!lengths.isNullOrEmpty() || draft.durations.isNotEmpty()) {
                FilterGroup(stringResource(R.string.filter_clip_length), draft.durations.size, "Clip length" in open, { onToggleSection("Clip length") }) {
                    val labels = SearchFilters.DURATIONS.associate { it.key to it.label }
                    FacetValues(lengths, draft.durations, label = { key -> labels[key]?.let { context.getString(it) } ?: key }) { onChange(draft.toggledDuration(it)) }
                }
            }

            val switchesOn = listOf(draft.hasOcr == true, draft.tagged == true, draft.hasPeople == true, draft.withLocation).count { it }
            FilterGroup(stringResource(R.string.photo_has), switchesOn, "Photo has" in open, { onToggleSection("Photo has") }) {
                FilterSwitch(stringResource(R.string.sw_ocr), stringResource(R.string.sw_ocr_hint), draft.hasOcr == true) { onChange(draft.copy(hasOcr = if (it) true else null)) }
                FilterSwitch(stringResource(R.string.sw_tagged), stringResource(R.string.sw_tagged_hint), draft.tagged == true) { onChange(draft.copy(tagged = if (it) true else null)) }
                FilterSwitch(stringResource(R.string.sw_people), stringResource(R.string.sw_people_hint), draft.hasPeople == true) { onChange(draft.copy(hasPeople = if (it) true else null)) }
                FilterSwitch(stringResource(R.string.sw_location), stringResource(R.string.sw_location_hint), draft.withLocation) { onChange(draft.copy(withLocation = it)) }
                Spacer(Modifier.height(12.dp))
            }

            facet("labels")

            facet("persons_ss")
            facet("custom_tags")
            facet("city")
            facet("country")

            val roots = facets[SearchFilters.FOLDER_ROOTS]
            if (!roots.isNullOrEmpty() || draft.folders.isNotEmpty()) {
                FilterGroup(stringResource(R.string.folder), draft.folders.size, "Folder" in open, { onToggleSection("Folder") }) {
                    FacetValues(roots, draft.folders, label = { it.trimEnd('/') }) { root ->
                        onChange(draft.copy(folders = if (root in draft.folders) draft.folders - root else draft.folders + root))
                    }
                }
            }
            SearchFilters.FACETS.map { it.first }
                .filter { it !in setOf("year", "labels", "custom_tags", "persons_ss", "city", "country") }
                .forEach { facet(it) }

            draft.near?.let { near ->

                val title = "Distance from " + String.format(java.util.Locale.US, "%.4f, %.4f", near.lat, near.lon)
                FilterGroup(stringResource(R.string.distance_from, String.format(java.util.Locale.US, "%.4f, %.4f", near.lat, near.lon)), 1, title in open, { onToggleSection(title) }) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val choices = (NearFilter.RADII + near.radiusKm).distinct().sorted()
                        choices.forEach { km ->
                            Chip(
                                label = near.copy(radiusKm = km).radiusText,
                                selected = km == near.radiusKm,
                                onClick = { onChange(draft.copy(near = near.copy(radiusKm = km))) },
                            )
                        }
                        Chip(label = stringResource(R.string.anywhere), selected = false, onClick = { onChange(draft.copy(near = null)) })
                    }
                    Spacer(Modifier.height(18.dp))
                }
            }

            }
            HorizontalDivider(color = p.hairline)
            Spacer(Modifier.height(10.dp))
            FilterActions(count, onClear = { onChange(SearchFilters()) }, onDone = onDismiss)
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
internal fun FilterGroup(title: String, active: Int, open: Boolean, onToggle: () -> Unit, content: @Composable () -> Unit) {
    val p = LocalPalette.current
    val view = LocalView.current
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 10.dp, bottom = 4.dp)
                .glass(com.opensolr.photos.ui.ButtonShape, headingBand(0), p.hairline)
                .combinedClickableCompat { onToggle() }
                .padding(start = 8.dp, end = 10.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                if (open) Icons.Filled.KeyboardArrowDown else Icons.Filled.KeyboardArrowRight,
                contentDescription = if (open) stringResource(R.string.fold_group) else stringResource(R.string.open_group),
                tint = p.accent,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(title, style = headingStyle(0), fontWeight = FontWeight.Bold, color = p.ink, modifier = Modifier.weight(1f))
            if (active > 0) {
                Text(
                    active.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = p.onAccentFill,
                    modifier = Modifier
                        .clip(Corner)
                        .background(p.accentFill)
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                )
            }
        }
        if (open) {
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

private val HELD_SETTLING = -1 to -1

/** The share of the way left that the list goes at every frame while the scroller is held. */
private const val SCROLLER_GLIDE = 0.5f
private const val LIST_BEAT_NS = 15_000_000L

@Composable
private fun BoxScope.FastScroller(gridState: LazyGridState, rows: List<GridRow>) {
    val p = LocalPalette.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val total = rows.size
    var dragging by remember { mutableStateOf(false) }
    // the grid draws nothing new while the scroller is held
    LaunchedEffect(dragging) { GridMotion.scroller.value = dragging }

    var aimed by remember { mutableIntStateOf(-1) }
    // where the finger holds the handle, 0..1; after the finger lifts the handle stays there until the list moves
    var fingerAt by remember { mutableFloatStateOf(-1f) }
    var heldAt by remember { mutableStateOf<Pair<Int, Int>?>(null) }

    var lastInto by remember { mutableFloatStateOf(0f) }
    val tickedAt = remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    var scrollJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    val currentRows by rememberUpdatedState(rows)

    if (total < FAST_SCROLL_MIN_ROWS) return

    val alpha = com.opensolr.photos.ui.scrollThumbAlpha(dragging || gridState.isScrollInProgress)

    val density = LocalDensity.current
    val learned = remember { mutableStateMapOf<Int, Float>() }
    LaunchedEffect(gridState) {
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo }
            .collect { items ->
                items.forEach { item ->
                    val row = currentRows.getOrNull(item.index) ?: return@forEach
                    if (item.size.height <= 0) return@forEach
                    // a row and the gap after it: over thousands of photos the gaps alone are screens
                    val gap = gridState.layoutInfo.mainAxisItemSpacing
                    val height = item.size.height + gap

                    val key = if (row is GridRow.Heading) row.level.coerceIn(0, HEADING_HEIGHTS.lastIndex) else -1
                    // the pictures change size under two fingers and when the screen turns: theirs is followed, not learned once
                    if (row is GridRow.Heading) { if (!learned.containsKey(key)) learned[key] = height.toFloat() }
                    else {
                        if (learned[-1] != height.toFloat()) learned[-1] = height.toFloat()
                        // how many fit side by side: the gaps between them are as wide as the ones between rows
                        val wide = ((gridState.layoutInfo.viewportSize.width + gap) / (item.size.width + gap).coerceAtLeast(1)).coerceAtLeast(1).toFloat()
                        if (learned[-2] != wide) learned[-2] = wide
                    }
                }
            }
    }
    val fallbackCell = with(density) { 114.dp.toPx() }
    val fallbackHeadings = with(density) { HEADING_HEIGHTS.map { it.toPx() } }

    val heightsKey = learned.entries.sortedBy { it.key }.joinToString { "${it.key}:${it.value}" }
    var heights by remember { mutableStateOf<Map<Int, Float>>(emptyMap()) }
    LaunchedEffect(heightsKey, dragging) { if (!dragging) heights = learned.toMap() }
    val cellPx = heights[-1] ?: fallbackCell

    val columns = (heights[-2] ?: 3f).toInt().coerceAtLeast(1)
    val tops = remember(rows, columns, heights, cellPx) {
        val out = FloatArray(rows.size + 1)
        var y = 0f
        var inLine = 0
        rows.forEachIndexed { i, row ->
            if (row is GridRow.Heading) {

                if (inLine > 0) { y += cellPx; inLine = 0 }
                out[i] = y
                val level = row.level.coerceIn(0, HEADING_HEIGHTS.lastIndex)
                y += heights[level] ?: fallbackHeadings[level]
            } else {

                out[i] = y
                inLine++
                if (inLine >= columns) { y += cellPx; inLine = 0 }
            }
        }
        if (inLine > 0) y += cellPx
        out[rows.size] = y
        out
    }

    // read through derived state: the scroller recomposes when the viewport changes, not on every scrolled frame
    val viewportPx by remember(gridState) { derivedStateOf { gridState.layoutInfo.viewportSize.height.toFloat() } }
    val paddingPx by remember(gridState) { derivedStateOf { gridState.layoutInfo.let { (it.beforeContentPadding + it.afterContentPadding).toFloat() } } }
    val travelledPx = tops[rows.size] + paddingPx - viewportPx
    val scrollable = travelledPx > 1f
    val scrollablePx = travelledPx.coerceAtLeast(1f)
    val topsNow by rememberUpdatedState(tops)
    val scrollableNow by rememberUpdatedState(scrollablePx)
    val cellNow by rememberUpdatedState(cellPx)
    val canTravel by rememberUpdatedState(scrollable)

    val fraction = remember(gridState) {
        derivedStateOf {
            val map = topsNow
            if (!canTravel || map.size < 2) 0f
            else {
                val lastRow = map.size - 2
                val held = heldAt
                val still = held == HELD_SETTLING || held == (gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset)
                if (fingerAt >= 0f && (dragging || still)) fingerAt
                else {
                    val px = map[gridState.firstVisibleItemIndex.coerceIn(0, lastRow)] + gridState.firstVisibleItemScrollOffset
                    (px / scrollableNow).coerceIn(0f, 1f)
                }
            }
        }
    }

    BoxWithConstraints(
        Modifier
            .align(Alignment.CenterEnd)
            .fillMaxHeight()

            .width(FAST_SCROLL_LABEL_ROOM),
    ) {
        val travel = maxHeight - FAST_SCROLL_THUMB
        val density = LocalDensity.current
        val travelPx = with(density) { travel.toPx() }
        val halfThumbPx = with(density) { FAST_SCROLL_THUMB.toPx() } / 2f
        val labelLiftPx = with(density) { FAST_SCROLL_LABEL_LIFT.toPx() }

        fun aimAt(y: Float) {
            val now = currentRows
            if (now.isEmpty()) return
            val last = now.lastIndex
            val at = if (travelPx <= 0f) 0f else ((y - halfThumbPx) / travelPx).coerceIn(0f, 1f)
            fingerAt = at

            val tops = topsNow
            val wanted = at * scrollableNow
            var lo = 0
            var hi = minOf(last, tops.size - 2)
            while (lo < hi) {
                val mid = (lo + hi + 1) / 2
                if (tops[mid] <= wanted) lo = mid else hi = mid - 1
            }
            var target = lo.coerceIn(0, last)

            val mapped = minOf(last, tops.size - 2)
            val near = (target - SNAP_ROWS).coerceAtLeast(0)..(target + SNAP_ROWS).coerceAtMost(mapped)
            near.minByOrNull { i ->
                if (now.getOrNull(i) !is GridRow.Heading) Float.MAX_VALUE else kotlin.math.abs(tops[i] - wanted)
            }?.let { i -> if (now.getOrNull(i) is GridRow.Heading && kotlin.math.abs(tops[i] - wanted) <= cellNow) target = i }
            // the handle at the very bottom is the end of the list, whatever was measured on the way
            if (at >= 1f) target = last
            val into = if (at >= 1f) 0f else (wanted - tops[target]).coerceAtLeast(0f)

            if (target == aimed && kotlin.math.abs(into - lastInto) < 2f) return
            lastInto = into

            if (target != aimed) {
                val from = if (aimed < 0) target else aimed.coerceAtMost(last)
                // every day, month and year passed is felt
                val passed = (minOf(from, target)..maxOf(from, target)).any { i -> i != from && now[i] is GridRow.Heading }
                val at = android.os.SystemClock.uptimeMillis()
                if (passed && at - tickedAt.longValue >= com.opensolr.photos.ui.SCROLL_TICK_GAP_MS) { tickedAt.longValue = at; Haptics.tick(view, strong = false) }
            }
            aimed = target

            scrollJob?.cancel()
            scrollJob = scope.launch { gridState.scrollToItem(target, into.roundToInt()) }
        }

        // where the handle is wanted, and where the list is on its way there: it glides, once a frame, instead of jumping at every touch
        val wantedAt = remember { mutableFloatStateOf(0f) }
        val grip = remember { com.opensolr.photos.ui.HandleGrip() }
        var settling by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
        val fine = remember(travelPx) { com.opensolr.photos.ui.FineDrag(density.density, halfThumbPx, halfThumbPx + travelPx) }
        LaunchedEffect(dragging) {
            if (!dragging) return@LaunchedEffect
            var now = wantedAt.floatValue
            var last = 0L
            var placed = 0L
            while (true) {
                val frame = androidx.compose.runtime.withFrameNanos { it }
                val ms = if (last == 0L) 8f else ((frame - last) / 1_000_000f).coerceIn(1f, 50f)
                last = frame
                wantedAt.floatValue = fine.onward(wantedAt.floatValue, travelPx * grip.shown(fraction.value) + halfThumbPx, ms)
                val left = wantedAt.floatValue - now
                now = if (kotlin.math.abs(left) < 0.2f) wantedAt.floatValue else now + left * SCROLLER_GLIDE
                // the handle moves at every beat of the screen; the list, whole screens of it at a time, sixty times a second
                if (frame - placed >= LIST_BEAT_NS) { placed = frame; aimAt(now) }
            }
        }

        // the finger lifts: the handle stays where it was let go, and the list where it was taken; only a scroll of the list moves them again
        fun letGo() {
            aimAt(wantedAt.floatValue)
            heldAt = HELD_SETTLING
            dragging = false
            aimed = -1
            val last = scrollJob
            scope.launch {
                last?.join()
                settling = scope.launch { grip.release { fraction.value } }
                heldAt = gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset
            }
        }

        // only the visible handle answers the finger; the rest of the edge belongs to the grid
        if (dragging || alpha > 0f) Box(
            Modifier
                .align(Alignment.TopEnd)
                .offset { IntOffset(0, (travelPx * grip.shown(fraction.value)).roundToInt()) }
                .width(com.opensolr.photos.ui.SCROLL_TRACK)
                .height(FAST_SCROLL_THUMB)
                .pointerInput(travelPx) {
                    var finger = 0f
                    var taken = 0f
                    try {
                        detectVerticalDragGestures(
                            onDragStart = { offset ->
                                // taken where it stands: the handle does not move until the finger does
                                settling?.cancel()
                                taken = offset.y
                                finger = travelPx * grip.shown(fraction.value) + offset.y
                                wantedAt.floatValue = travelPx * fraction.value + halfThumbPx
                                grip.hold((finger - taken) / travelPx)
                                dragging = true
                            },
                            onDragEnd = { letGo() },
                            onDragCancel = { letGo() },
                            onVerticalDrag = { change, amount ->
                                change.consume()
                                finger += amount
                                grip.hold((finger - taken) / travelPx)
                                wantedAt.floatValue = fine.move(wantedAt.floatValue, travelPx * grip.shown(fraction.value) + halfThumbPx, amount, change.uptimeMillis - change.previousUptimeMillis)
                            },
                        )
                    } finally {
                        if (dragging) letGo()
                    }
                },
        )

        com.opensolr.photos.ui.ScrollThumb(
            dragging, alpha,
            Modifier.offset { IntOffset(0, (travelPx * grip.shown(fraction.value)).roundToInt()) }.align(Alignment.TopEnd).padding(end = 4.dp),
        )

        if (dragging) {

            var heading: String? = null
            var day: String? = null
            var walk = aimed.coerceAtLeast(0).coerceAtMost(rows.lastIndex)
            while (walk >= 0 && (heading == null || day == null)) {
                val row = rows[walk]
                if (row is GridRow.Heading) {

                    if (row.level == 0 && heading == null) heading = headingLabel(row)

                    if (row.level == 1 && day == null) day = headingLabel(row)
                }
                walk--
            }
            if (!heading.isNullOrBlank()) {
                Box(
                    Modifier

                        .offset { IntOffset(0, (travelPx * grip.shown(fraction.value) - labelLiftPx).roundToInt().coerceAtLeast(0)) }
                        .align(Alignment.TopEnd)
                        .padding(end = com.opensolr.photos.ui.SCROLL_THUMB_WIDTH + 12.dp)
                        .background(p.accentFill, Corner)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(heading, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = p.onAccentFill, maxLines = 1)
                        if (!day.isNullOrBlank()) {
                            Text(
                                day,
                                style = MaterialTheme.typography.labelSmall,
                                color = p.onAccentFill.copy(alpha = 0.75f),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun DateRangeValues(current: DateRange?, years: List<Int> = emptyList(), onChange: (DateRange?) -> Unit) {
    val p = LocalPalette.current
    var picking by remember { mutableStateOf(false) }

    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Chip(label = current?.label ?: stringResource(R.string.choose_dates), selected = current != null, onClick = { picking = true })
        if (current != null) {
            Chip(label = stringResource(R.string.any_date), selected = false, onClick = { onChange(null) })
        }
    }
    Spacer(Modifier.height(18.dp))

    if (picking) {

        val allowed = remember(years) {
            object : androidx.compose.material3.SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    if (years.isEmpty()) return true
                    val c = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
                    c.timeInMillis = utcTimeMillis
                    return c.get(java.util.Calendar.YEAR) in years
                }

                override fun isSelectableYear(year: Int): Boolean = years.isEmpty() || year in years
            }
        }

        val openAt = remember(years, current) {
            current?.fromUtcMillis ?: years.maxOrNull()?.let { year ->
                java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
                    clear()
                    set(year, java.util.Calendar.JANUARY, 1)
                }.timeInMillis
            }
        }
        val state = rememberDateRangePickerState(
            initialSelectedStartDateMillis = current?.fromUtcMillis,
            initialSelectedEndDateMillis = current?.toUtcMillis,
            initialDisplayedMonthMillis = openAt,
            selectableDates = allowed,
        )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            colors = DatePickerDefaults.colors(containerColor = p.paper),
            confirmButton = {
                com.opensolr.photos.ui.DialogDock {
                    TextButton(onClick = { picking = false }) { Text(stringResource(R.string.cancel), color = p.muted) }
                    TextButton(

                    enabled = state.selectedStartDateMillis != null,
                    onClick = {
                        val from = state.selectedStartDateMillis
                        val to = state.selectedEndDateMillis ?: from
                        if (from != null && to != null) onChange(DateRange(minOf(from, to), maxOf(from, to)))
                        picking = false
                    },
                ) { Text(stringResource(R.string.apply), color = p.accent) }
                }
            },
        ) {
            DateRangePicker(
                state = state,
                title = { Text(stringResource(R.string.taken_between), style = MaterialTheme.typography.titleMedium, color = p.ink, modifier = Modifier.padding(start = 20.dp, top = 16.dp)) },
                showModeToggle = false,
                colors = DatePickerDefaults.colors(
                    containerColor = p.paper,
                    selectedDayContainerColor = p.accentFill,
                    selectedDayContentColor = p.onAccentFill,
                    dayInSelectionRangeContainerColor = p.chip,
                    todayDateBorderColor = p.accent,
                ),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun FilterSwitch(title: String, hint: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val p = LocalPalette.current
    val view = LocalView.current
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = p.ink)
            Text(hint, style = MaterialTheme.typography.bodySmall, color = p.muted)
        }
        Switch(
            checked = checked,
            onCheckedChange = { Haptics.toggle(view, it); onChange(it) },
            colors = SwitchDefaults.colors(checkedTrackColor = p.accentFill, checkedThumbColor = p.onAccentFill, uncheckedTrackColor = p.chip, uncheckedBorderColor = p.hairline, uncheckedThumbColor = p.muted),
        )
    }
}

/** The viewer's items: one per photo or clip, one per PDF with its pages in order (those in the list). */
private fun viewerItems(hits: List<PhotoHit>, allPages: Map<String, List<PhotoHit>>): List<List<PhotoHit>> {
    // the pages of one PDF are one item where its first page in the list stands, wherever the others are
    val pagesOf = hits.filter { it.isPdfPage && it.parentId != null }.groupBy { it.parentId!! }
    val out = ArrayList<List<PhotoHit>>()
    val placed = HashSet<String>()
    for (hit in hits) {
        val parent = hit.parentId
        if (!hit.isPdfPage || parent == null) { out += listOf(hit); continue }
        if (!placed.add(parent)) continue
        out += allPages[parent] ?: pagesOf.getValue(parent).sortedBy { it.page }
    }
    return out
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PhotoViewer(
    hits: List<PhotoHit>,
    start: Int,
    onClose: () -> Unit,

    /** What its details show: the photo, how they are put away, and how its words are edited. */
    onDetails: @Composable (PhotoHit, () -> Unit, (PhotoHit) -> Unit) -> Unit,
    onEditSheet: @Composable (PhotoHit, () -> Unit) -> Unit,

    topInset: Dp,
    bottomInset: Dp,
    onNeedMore: () -> Unit,
    onDelete: (PhotoHit) -> Unit,

    viewModel: AppViewModel,
    /** The words of the search that found these, empty for one by filters alone; null when nothing was searched. */
    foundBy: List<String>? = null,
) {
    val context = LocalContext.current
    // one swipe = one item: the pages of a PDF are one item, turned only by the page arrows of the toolbar
    // a search hands over only the pages that matched: every page of the file is read, so the arrows turn through all of it
    var allPages by remember { mutableStateOf<Map<String, List<PhotoHit>>>(emptyMap()) }
    val items = remember(hits, allPages) { viewerItems(hits, allPages) }
    // the page shown of each PDF, by its file's id
    val pageOf = remember { androidx.compose.runtime.mutableStateMapOf<String, Int>() }
    LaunchedEffect(hits) {
        val more = viewModel.pdfPagesOf(hits, allPages.keys)
        if (more.isEmpty()) return@LaunchedEffect
        // the page on screen stays on screen: its place in the whole file is set with the file's pages
        val shown = items.associate { item -> item[0].parentId to item.getOrNull(item[0].parentId?.let { pageOf[it] } ?: 0)?.id }
        more.forEach { (parent, pages) -> pages.indexOfFirst { it.id == shown[parent] }.takeIf { it >= 0 }?.let { pageOf[parent] = it } }
        allPages = allPages + more
    }
    // of each PDF, the pages the search found: the others are there only to be turned to
    val foundPages = remember(hits) { hits.filter { it.isPdfPage && it.parentId != null }.groupBy({ it.parentId!! }, { it.page }).mapValues { (_, pages) -> pages.distinct().sorted() } }
    fun hitAt(i: Int): PhotoHit? = items.getOrNull(i)?.let { item -> item[(item[0].parentId?.let { pageOf[it] } ?: 0).coerceIn(0, item.size - 1)] }
    fun itemOf(id: String?): Int = if (id == null) -1 else items.indexOfFirst { item -> item.any { it.id == id } }
    // the item opened, on the page that was tapped
    val startItem = remember { itemOf(hits.getOrNull(start)?.id).coerceAtLeast(0) }
    remember {
        val item = items.getOrNull(startItem)
        val parent = item?.get(0)?.parentId
        if (item != null && parent != null) pageOf[parent] = item.indexOfFirst { it.id == hits.getOrNull(start)?.id }.coerceAtLeast(0)
        true
    }
    val pager = rememberPagerState(initialPage = startItem) { items.size }
    // the viewer follows the photo, not its position: a list re-read during a sync must not swap the photo on screen
    var shownId by remember { mutableStateOf(hits.getOrNull(start)?.id) }
    val latestHits by androidx.compose.runtime.rememberUpdatedState(hits)
    val latestItems by androidx.compose.runtime.rememberUpdatedState(items)
    // only a swipe changes the photo followed; a page moved by a shorter or reordered list does not
    var swiped by remember { mutableStateOf(false) }
    LaunchedEffect(pager) {
        pager.interactionSource.interactions.collect { if (it is androidx.compose.foundation.interaction.DragInteraction.Start) swiped = true }
    }
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.collect {
            if (swiped && !pager.isScrollInProgress) {
                swiped = false
                val item = latestItems.getOrNull(it)
                shownId = item?.let { one -> one[(one[0].parentId?.let { p -> pageOf[p] } ?: 0).coerceIn(0, one.size - 1)].id } ?: shownId
            }
        }
    }
    LaunchedEffect(items) {
        val id = shownId ?: return@LaunchedEffect
        val at = itemOf(id)
        if (at < 0) return@LaunchedEffect
        items[at][0].parentId?.let { parent -> pageOf[parent] = items[at].indexOfFirst { it.id == id }.coerceAtLeast(0) }
        if (at != pager.currentPage) pager.scrollToPage(at)
    }
    val view = LocalView.current
    var showActions by remember { mutableStateOf(true) }
    // a clip's controls on screen: a sideways drag is the slider's, not the next item
    var videoControls by remember { mutableStateOf(false) }
    // a clip full screen: by its button, or by turning a phone sideways; nothing of the viewer over it
    var videoFull by remember { mutableStateOf(false) }
    // a tablet stands sideways most of the time: there only the button fills the screen
    val sideways = androidx.compose.ui.platform.LocalConfiguration.current.let { it.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE && it.smallestScreenWidthDp < TABLET_FROM_DP }
    // full screen left while the phone is still sideways: the viewer stays until it is turned again
    var leftFull by remember(sideways) { mutableStateOf(false) }
    val viewerActivity = LocalContext.current.let { c -> var x: android.content.Context? = c; while (x is android.content.ContextWrapper && x !is android.app.Activity) x = x.baseContext; x as? android.app.Activity }
    val onClipNow = hitAt(pager.currentPage)?.let { it.isVideo && !absentHere(it) && com.opensolr.photos.storage.CloudFiles.model(LocalContext.current, it.id) == null } == true
    val clipFull = onClipNow && (videoFull || (sideways && !leftFull))
    fun setVideoFull(on: Boolean, portraitClip: Boolean) {
        videoFull = on
        leftFull = !on
        // like other players: a wide clip turns the screen sideways; leaving gives the turn back to the phone
        viewerActivity?.requestedOrientation = if (on && !portraitClip) android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }
    LaunchedEffect(pager.currentPage) { if (videoFull) setVideoFull(false, false); leftFull = false }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { viewerActivity?.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED } }

    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var zoomJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    LaunchedEffect(pager.currentPage, hitAt(pager.currentPage)?.id) { zoomJob?.cancel(); scale = 1f; offset = Offset.Zero }
    val panDecay = rememberSplineBasedDecay<Float>()

    var viewerShare by remember { mutableStateOf<PhotoHit?>(null) }
    var confirmPdfDelete by remember { mutableStateOf<PhotoHit?>(null) }
    var confirmOneDelete by remember { mutableStateOf<PhotoHit?>(null) }
    var wallpaperFor by remember { mutableStateOf<PhotoHit?>(null) }
    var editing by remember { mutableStateOf<PhotoHit?>(null) }
    // faces: shown on demand on the photo on screen, a tap on one names it
    var facesOn by remember { mutableStateOf(false) }
    var faces by remember { mutableStateOf<List<com.opensolr.photos.data.PhotoCache.FaceRow>?>(null) }
    var faceToName by remember { mutableStateOf<com.opensolr.photos.data.PhotoCache.FaceRow?>(null) }
    var faceLit by remember { mutableStateOf<Long?>(null) }
    var facesVersion by remember { mutableIntStateOf(0) }
    // only what this screen shows of the app's state: a sync's count moving must not build the photo's screen again
    val viewerState by remember(viewModel) { viewModel.state.map { ViewerNeeds(it.storage, it.downloading, it.faceReview) }.distinctUntilChanged() }
        .collectAsState(viewModel.state.value.let { ViewerNeeds(it.storage, it.downloading, it.faceReview) })
    // read as a yes or no: the screen is built again when zooming begins and ends, not at every frame of it
    val zoomed by remember { androidx.compose.runtime.derivedStateOf { scale > 1.01f } }
    LaunchedEffect(facesOn, pager.currentPage, facesVersion, hits.size) {
        faces = null
        if (!facesOn) return@LaunchedEffect
        val hit = hitAt(pager.currentPage) ?: return@LaunchedEffect
        faces = runCatching { viewModel.facesFor(hit) }.getOrDefault(emptyList())
    }

    var editFor by remember { mutableStateOf<PhotoHit?>(null) }

    LaunchedEffect(pager.currentPage, items.size) {
        if (pager.currentPage >= items.size - 3) onNeedMore()
    }

    LaunchedEffect(hits.size) { if (hits.isEmpty()) onClose() }

    val dismiss = remember { Animatable(0f) }

    val pull = LocalDensity.current.density.let { dp -> remember(dp) { ViewerPull(PULL_DECIDES_DP * dp) } }
    val scope = rememberCoroutineScope()

    // the details of the photo on screen, made ready out of sight while it rests: pulling them up only moves them
    val details = com.opensolr.photos.ui.rememberPullSheet()
    var detailsOf by remember { mutableStateOf<PhotoHit?>(null) }
    val restsOn = hitAt(pager.settledPage)
    LaunchedEffect(restsOn?.id, restsOn?.pending) {
        if (restsOn == null || restsOn.pending) return@LaunchedEffect
        kotlinx.coroutines.delay(DETAILS_READY_MS)
        if (!details.open) detailsOf = restsOn
    }
    fun openDetails(photo: PhotoHit) { detailsOf = photo; details.show() }

    // up brings the details along with the finger, down lets go of the photo; over a clip ([over]) the pull is
    // seen before the player's controls take the touch, so it works while they show
    fun Modifier.pulls(hit: PhotoHit, closeAt: Float, over: Boolean = false): Modifier = pointerInput(hit.id, hit.pending, closeAt, over) {
        val speed = VelocityTracker()
        val begin = { pull.start(); speed.resetTracking() }
        val move = { change: androidx.compose.ui.input.pointer.PointerInputChange, amount: Float ->
            change.consume()
            speed.addPosition(change.uptimeMillis, change.position)
            val down = pull.move(amount)
            if (pull.up && !hit.pending) {
                if (detailsOf?.id != hit.id) detailsOf = hit
                details.moveTo(pull.lift)
            }
            if (down > 0f || dismiss.value > 0f) scope.launch { dismiss.snapTo(down) }
        }
        val end: () -> Unit = {
            if (pull.up && !hit.pending) { if (pull.far > VIEWER_SWIPE_UP) details.show(-speed.calculateVelocity().y) else details.hide() }
            if (dismiss.value > closeAt) {
                Haptics.tick(view, strong = true)
                scope.launch { dismiss.animateTo(closeAt * 4f, tween(160)); onClose() }
            } else {
                scope.launch { dismiss.animateTo(0f, spring()) }
            }
        }
        val cancel: () -> Unit = {
            if (pull.up) details.hide()
            scope.launch { dismiss.animateTo(0f, spring()) }
        }
        if (!over) {
            detectVerticalDragGestures(onDragStart = { begin() }, onVerticalDrag = { change, amount -> move(change, amount) }, onDragEnd = end, onDragCancel = cancel)
            return@pointerInput
        }
        awaitEachGesture {
            val first = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var gone = Offset.Zero
            var pulling = false
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == first.id }
                if (change == null) { if (pulling) cancel(); break }
                if (!change.pressed) { if (pulling) { change.consume(); end() }; break }
                val step = change.position - change.previousPosition
                if (!pulling) {
                    gone += step
                    // sideways is the slider's or the next item's
                    if (event.changes.size > 1 || (kotlin.math.abs(gone.x) > viewConfiguration.touchSlop && kotlin.math.abs(gone.x) >= kotlin.math.abs(gone.y))) break
                    if (kotlin.math.abs(gone.y) <= viewConfiguration.touchSlop) continue
                    pulling = true
                    begin()
                }
                move(change, step.y)
            }
        }
    }

    // side bars and cutouts in landscape, read from the activity window (the dialog window may report none)
    val sides = WindowInsets.safeDrawing.asPaddingValues()
    val sideLeft = sides.calculateLeftPadding(androidx.compose.ui.unit.LayoutDirection.Ltr)
    val sideRight = sides.calculateRightPadding(androidx.compose.ui.unit.LayoutDirection.Ltr)

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) { com.opensolr.photos.ui.KeyboardBack();
        val overflow = viewerWindowOverflow()
        androidx.compose.runtime.CompositionLocalProvider(com.opensolr.photos.ui.LocalFullScreen provides true) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val closeAt = with(LocalDensity.current) { maxHeight.toPx() } * VIEWER_DISMISS_SHARE

            Box(Modifier.fillMaxSize().drawBehind { drawRect(Color.Black, alpha = (1f - (kotlin.math.abs(dismiss.value) / (closeAt * 2f))).coerceIn(0.35f, 1f)) }) {
            val glass = remember { dev.chrisbanes.haze.HazeState() }
            // made anew, not updated in place: a page just put away must not be asked to draw itself again, it crashes
            fun pageContent(): @Composable (Int) -> Unit = content@{ page ->
                val hit = hitAt(page) ?: return@content
                val cloudFile = com.opensolr.photos.storage.CloudFiles.model(context, hit.id)
                // keyed by the id too: the pages of one PDF share their file, and a page arrow swaps the page in place
                val model: Any = remember(hit.id, hit.mediaId, cloudFile, hit.kind) { cloudFile?.let { android.net.Uri.fromFile(it) } ?: com.opensolr.photos.ui.Images.model(context, hit) }
                val uri: Uri = (model as? Uri) ?: hit.uri
                val edited = EditedPhotos.stamp(hit.mediaId)
                var baseSize by remember(hit.id, hit.mediaId, edited) { mutableStateOf<androidx.compose.ui.geometry.Size?>(null) }
                // a clip on this phone plays; one only the backend has shows its first frame like a photo
                val playable = hit.isVideo && cloudFile == null
                Box(Modifier.fillMaxSize()) {
                if (absentHere(hit)) {
                    // not on this phone: where it is and Download, never another phone's file id
                    Column(Modifier.fillMaxSize().pulls(hit, closeAt).graphicsLayer { translationY = if (page == pager.currentPage) dismiss.value else 0f }, verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(painterResource(if (hit.isVideo) R.drawable.ic_play else if (hit.isPdfPage) R.drawable.ic_pdf else R.drawable.ic_cloud), contentDescription = null, tint = Color.White, modifier = Modifier.size(48.dp))
                        Spacer(Modifier.height(12.dp))
                        Text(stringResource(R.string.stg_not_here), color = Color.White, style = MaterialTheme.typography.bodyMedium)
                        if (viewerState.storage != null) {
                            Spacer(Modifier.height(16.dp))
                            com.opensolr.photos.ui.GhostButton(if (hit.id in viewerState.downloading) stringResource(R.string.stg_downloading) else stringResource(R.string.stg_download), onClick = { viewModel.downloadOriginal(hit) }, enabled = hit.id !in viewerState.downloading)
                        }
                    }
                } else if (hit.noPicture && !hit.isVideo && cloudFile == null) {
                    // this phone cannot draw it: the file opens in an app that can
                    Box(Modifier.fillMaxSize().pulls(hit, closeAt).graphicsLayer { translationY = if (page == pager.currentPage) dismiss.value else 0f }, contentAlignment = Alignment.Center) {
                        com.opensolr.photos.ui.GhostButton(stringResource(R.string.act_open_other_app), onClick = { Actions.openFile(context, hit.uri, hit.mime.ifBlank { "*/*" }) }, modifier = Modifier.padding(24.dp))
                    }
                } else if (playable) {
                    // the player takes every touch: a layer over it gives the clip the same swipes as a photo
                    VideoPage(uri, still = model, active = page == pager.currentPage, full = clipFull, onFull = { on, portrait -> setVideoFull(on, portrait) }, onTap = { shown -> showActions = shown }, onControls = { shown -> if (page == pager.currentPage) videoControls = shown }, gestures = Modifier.pulls(hit, closeAt, over = true).graphicsLayer { translationY = if (page == pager.currentPage) dismiss.value else 0f })
                } else
                AsyncImage(

                    model = ImageRequest.Builder(context).data(model).setParameter("bytes", hit.sizeBytes).setParameter("edited", edited).crossfade(true).build(),
                    contentDescription = hit.meaning.ifBlank { hit.fileName },
                    contentScale = ContentScale.Fit,
                    onSuccess = { baseSize = it.painter.intrinsicSize },
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(hit.id) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                // a touch stops a glide still going
                                zoomJob?.cancel()
                                val tracker = VelocityTracker()
                                var panned = false
                                do {
                                    val event = awaitPointerEvent()
                                    if (event.changes.size > 1) {

                                        tracker.resetTracking()
                                        panned = false
                                        val next = (scale * event.calculateZoom()).coerceAtLeast(1f)
                                        if (next <= 1.01f) {
                                            scale = 1f
                                            offset = Offset.Zero
                                        } else {
                                            val k = next / scale
                                            val centre = Offset(size.width / 2f, size.height / 2f)
                                            val d = event.calculateCentroid(useCurrent = true) - centre
                                            val moved = d * (1f - k) + offset * k + event.calculatePan()
                                            val limitX = size.width * (next - 1f) / 2f
                                            val limitY = size.height * (next - 1f) / 2f
                                            scale = next
                                            offset = Offset(
                                                moved.x.coerceIn(-limitX, limitX),
                                                moved.y.coerceIn(-limitY, limitY),
                                            )
                                        }
                                        event.changes.forEach { it.consume() }
                                    } else if (scale > 1f) {

                                        event.changes.firstOrNull()?.let { tracker.addPosition(it.uptimeMillis, it.position) }
                                        val pan = event.calculatePan()
                                        if (pan != Offset.Zero) {
                                            val limitX = size.width * (scale - 1f) / 2f
                                            val limitY = size.height * (scale - 1f) / 2f
                                            offset = Offset(
                                                (offset.x + pan.x).coerceIn(-limitX, limitX),
                                                (offset.y + pan.y).coerceIn(-limitY, limitY),
                                            )
                                            panned = true
                                            event.changes.forEach { it.consume() }
                                        }
                                    }
                                } while (event.changes.any { it.pressed })
                                // let go while panning a zoomed picture: it keeps going and slows down, like a scrolled list
                                if (panned && scale > 1f) {
                                    val velocity = tracker.calculateVelocity()
                                    val limit = Offset(size.width * (scale - 1f) / 2f, size.height * (scale - 1f) / 2f)
                                    zoomJob = scope.launch { com.opensolr.photos.ui.glidePan(velocity, offset, limit, panDecay) { offset = it } }
                                }
                            }
                        }
                        .pointerInput(hit.id) {
                            detectTapGestures(

                                onDoubleTap = { at ->
                                    val fromScale = scale
                                    val fromOffset = offset
                                    val toScale: Float
                                    val toOffset: Offset
                                    if (scale > 1f) {
                                        toScale = 1f
                                        toOffset = Offset.Zero
                                    } else {
                                        toScale = VIEWER_DOUBLE_TAP_SCALE
                                        val centre = Offset(size.width / 2f, size.height / 2f)
                                        val limitX = size.width * (VIEWER_DOUBLE_TAP_SCALE - 1f) / 2f
                                        val limitY = size.height * (VIEWER_DOUBLE_TAP_SCALE - 1f) / 2f
                                        val wanted = (centre - at) * (VIEWER_DOUBLE_TAP_SCALE - 1f)
                                        toOffset = Offset(
                                            wanted.x.coerceIn(-limitX, limitX),
                                            wanted.y.coerceIn(-limitY, limitY),
                                        )
                                    }
                                    zoomJob?.cancel()
                                    zoomJob = scope.launch {
                                        androidx.compose.animation.core.animate(
                                            0f, 1f,
                                            animationSpec = tween(VIEWER_DOUBLE_TAP_MS, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                                        ) { t, _ ->
                                            scale = fromScale + (toScale - fromScale) * t
                                            offset = fromOffset + (toOffset - fromOffset) * t
                                        }
                                    }
                                },
                                onTap = { showActions = !showActions },
                            )
                        }

                        .then(if (zoomed) Modifier else Modifier.pulls(hit, closeAt))

                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y + (if (page == pager.currentPage) dismiss.value else 0f)
                        },
                )
                // zoomed in: the original file's pixels over the screen-sized image (a photo's; a page is rendered sharp already)
                if (hit.mediaKind == com.opensolr.photos.media.Kind.PHOTO) androidx.compose.runtime.key(edited) { ViewerSharpLayer(
                    uri = uri,
                    active = page == pager.currentPage,
                    baseSize = baseSize,
                    scale = { scale },
                    offset = { offset },
                    lift = { if (page == pager.currentPage) dismiss.value else 0f },
                ) }
                if (facesOn && page == pager.currentPage) {
                    faces?.let { shown -> FaceBoxes(baseSize, shown, { scale }, { offset }, faceLit) { faceLit = it.fid; faceToName = it } }
                }
                }
            }
            val latestPage = androidx.compose.runtime.rememberUpdatedState(pageContent())
            HorizontalPager(
                state = pager,

                userScrollEnabled = !zoomed && !videoControls,
                modifier = Modifier.fillMaxSize().haze(glass),
                pageContent = remember(latestPage) { { page -> latestPage.value(page) } },
            )

            val hit = hitAt(pager.currentPage)

            if (showActions && hit != null && hit.isPdfPage) {
                // which page of the document is on screen (changes with the page arrows), the file's name under it on one line
                Column(
                    // clear of the front camera: under the cutout, with room to spare
                    Modifier.align(Alignment.TopCenter).padding(top = maxOf(topInset, WindowInsets.displayCutout.asPaddingValues().calculateTopPadding(), 24.dp) + 28.dp, start = 24.dp + sideLeft, end = 24.dp + sideRight)
                        .background(Color(0xE0000000), androidx.compose.foundation.shape.RoundedCornerShape(2.dp)).padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // a tap on the number: a box to jump to a page
                    fun goTo(n: Int) {
                        val item = items.getOrNull(pager.currentPage).orEmpty()
                        val to = item.indexOfFirst { it.page >= n }.let { if (it < 0) item.size - 1 else it }
                        val parent = hit.parentId
                        if (parent != null && to >= 0) { pageOf[parent] = to; shownId = item[to].id }
                    }
                    com.opensolr.photos.ui.PageJump(hit.page, hit.pages.coerceAtLeast(hit.page), Color.White.copy(alpha = 0.9f)) { n -> goTo(n) }
                    Text(
                        hit.fileName, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.6f),
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp),
                    )
                    val found = foundPages[hit.parentId].orEmpty()
                    if (foundBy != null && found.size in 1 until hit.pages) FoundOnPages(found, hit, foundBy) { goTo(it) }
                }
            }
            if (showActions && hit != null && !clipFull) {

                if (!zoomed) {
                // the hint moves a few times as the photo opens, then rests: moving on, it would draw the whole screen again at every frame
                val rise = remember { Animatable(0f) }
                LaunchedEffect(Unit) { repeat(3) { rise.animateTo(-6f, tween(1100)); rise.animateTo(0f, tween(1100)) } }
                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = maxOf(bottomInset, VIEWER_MIN_BOTTOM) + overflow + 104.dp)
                        .graphicsLayer { translationY = rise.value * density },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    listOf(0.16f, 0.30f, 0.55f).forEach { shade ->
                        Icon(
                            Icons.Filled.KeyboardArrowUp,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = shade),
                            modifier = Modifier.size(20.dp).offset(y = 6.dp),
                        )
                    }
                    Text(
                        stringResource(if (hit.pending) (if (com.opensolr.photos.data.NetHold.held.collectAsState().value) R.string.stg_rs_wifi else R.string.still_syncing) else R.string.details),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.55f),
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                }
                com.opensolr.photos.ui.Dock(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .readable()
                        .fillMaxWidth()
                        .padding(
                            start = 12.dp + sideLeft,
                            end = 12.dp + sideRight,
                            bottom = maxOf(bottomInset, VIEWER_MIN_BOTTOM) + overflow + 12.dp,
                        ),
                    glass = glass,
                ) {

                    // a photo still syncing keeps what is done on the phone alone (edit, share, delete); what needs its document waits;
                    // one only the backend has keeps its words and sharing, the file itself comes with Download
                    val on = !hit.pending
                    val cloud = com.opensolr.photos.storage.CloudFiles.has(hit.id) || absentHere(hit)
                    val photo = hit.mediaKind == com.opensolr.photos.media.Kind.PHOTO
                    if (!hit.isPdfPage) ViewerIconAction(stringResource(R.string.fc_people), Icons.Filled.Face, on) { facesOn = !facesOn }
                    ViewerAction(stringResource(R.string.act_tag), R.drawable.ic_tag, on) { editFor = hit }
                    if (hit.isPdfPage) {
                        // the pages of the file: turned here only, a swipe goes to the next item
                        val item = items.getOrNull(pager.currentPage).orEmpty()
                        val at = item.indexOfFirst { it.id == hit.id }
                        fun turn(to: Int) {
                            val parent = hit.parentId ?: return
                            pageOf[parent] = to
                            shownId = item.getOrNull(to)?.id ?: shownId
                        }
                        ViewerIconAction(stringResource(R.string.act_prev_page), Icons.AutoMirrored.Filled.KeyboardArrowLeft, at > 0) { turn(at - 1) }
                        ViewerIconAction(stringResource(R.string.act_next_page), Icons.AutoMirrored.Filled.KeyboardArrowRight, at in 0 until item.size - 1) { turn(at + 1) }
                        if (!cloud) ViewerAction(stringResource(R.string.act_open_pdf), R.drawable.ic_pdf) { Actions.openFile(context, hit.uri, "application/pdf") }
                    }
                    if (cloud) {
                        // an edit is made on the original: it comes down first, then the editor opens on it
                        if (photo && viewerState.storage != null) ViewerAction(stringResource(R.string.act_edit), R.drawable.ic_edit, on && hit.id !in viewerState.downloading) { viewModel.downloadOriginal(hit) { editing = hit } }
                        ViewerAction(stringResource(R.string.stg_download), R.drawable.ic_open, on && hit.id !in viewerState.downloading) { viewModel.downloadOriginal(hit) }
                    } else if (photo) {
                        ViewerAction(stringResource(R.string.act_edit), R.drawable.ic_edit) { editing = hit }
                        ViewerAction(stringResource(R.string.act_wallpaper), R.drawable.ic_wallpaper) { wallpaperFor = hit }
                    }
                    ViewerAction(stringResource(R.string.act_similar), R.drawable.ic_duplicates, on) { onClose(); viewModel.showSimilar(hit) }
                    ViewerAction(stringResource(R.string.act_share), R.drawable.ic_share) { viewerShare = hit }
                    hit.latLon?.let { (lat, lon) ->
                        ViewerAction(stringResource(R.string.act_map), R.drawable.ic_map, on) { onClose(); viewModel.openMap(MapFocus(lat, lon, 19.0)) }
                        ViewerIconAction(stringResource(R.string.act_nearby), Icons.Filled.LocationOn, on) { onClose(); viewModel.searchNear(lat, lon, 5.0) }
                    }
                    // here or only in the backup: delete takes it off this phone, the index, the other devices and the backup
                    ViewerAction(stringResource(R.string.act_delete), R.drawable.ic_delete) { if (hit.isPdfPage) confirmPdfDelete = hit else confirmOneDelete = hit }
                }
            }

            confirmPdfDelete?.let { one ->
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { confirmPdfDelete = null },
                    title = { Text(stringResource(R.string.pdf_delete_title)) },
                    text = { com.opensolr.photos.ui.KeyboardBack(); Text(pluralStringResource(R.plurals.pdf_delete_text, one.pages.coerceAtLeast(1), one.fileName, Actions.formatCount(one.pages.coerceAtLeast(1).toLong()))) },
                    confirmButton = {
                        com.opensolr.photos.ui.DialogDock {
                            com.opensolr.photos.ui.TextButton(onClick = { confirmPdfDelete = null }) { Text(stringResource(R.string.cancel), color = LocalPalette.current.ink) }
                            com.opensolr.photos.ui.TextButton(onClick = { confirmPdfDelete = null; onDelete(one) }) { Text(stringResource(R.string.act_delete), color = LocalPalette.current.accent) }
                        }
                    },
                    containerColor = LocalPalette.current.paper,
                )
            }

            confirmOneDelete?.let { one ->
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { confirmOneDelete = null },
                    title = { Text(pluralStringResource(if (one.isVideo) R.plurals.delete_title_clips else R.plurals.delete_title, 1, Actions.formatCount(1L))) },
                    text = { com.opensolr.photos.ui.KeyboardBack(); Text(stringResource(R.string.delete_text)) },
                    confirmButton = {
                        com.opensolr.photos.ui.DialogDock {
                            com.opensolr.photos.ui.TextButton(onClick = { confirmOneDelete = null }) { Text(stringResource(R.string.cancel), color = LocalPalette.current.ink) }
                            com.opensolr.photos.ui.TextButton(onClick = { confirmOneDelete = null; onDelete(one) }) { Text(stringResource(R.string.act_delete), color = LocalPalette.current.accent) }
                        }
                    },
                    containerColor = LocalPalette.current.paper,
                    titleContentColor = LocalPalette.current.ink,
                    textContentColor = LocalPalette.current.muted,
                )
            }

            // composed inside the viewer's window, so the choice shows above the photo
            viewerShare?.let { one -> com.opensolr.photos.ui.ShareChooser(listOf(one), fullScreen = true, viewModel = viewModel) { viewerShare = null } }
            wallpaperFor?.let { one ->
                com.opensolr.photos.ui.WallpaperChooser(ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, one.mediaId)) { wallpaperFor = null }
            }
            editing?.let { one ->
                PhotoEditorScreen(one, viewModel.syncedFolders(), topInset, bottomInset, onClose = { editing = null }, onSaved = { overwrote -> viewModel.photoEdited(if (overwrote) one.id else null) })
            }

            // what the face finder saw: the people as a strip of faces with their names, or that it is still looking
            if (facesOn && showActions) {
                val shown = faces
                if (!shown.isNullOrEmpty()) {
                    FaceStrip(
                        shown, faceLit,
                        onTap = { faceLit = it.fid; faceToName = it },
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = maxOf(topInset, 24.dp) + 8.dp),
                    )
                } else {
                    Text(
                        stringResource(if (shown == null) R.string.fc_reading else R.string.fc_no_faces), color = Color.White, style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = maxOf(topInset, 24.dp) + 8.dp)
                            .background(Color(0xCC000000), androidx.compose.foundation.shape.RoundedCornerShape(2.dp)).padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
            detailsOf?.let { held ->
                val photo = remember(hits, held) { hits.firstOrNull { it.id == held.id } ?: held }
                val closed = { Haptics.tick(view, strong = true) }
                PullSheetHost(details, topRoom = maxOf(topInset, 24.dp) + 8.dp, onClosed = closed) {
                    onDetails(photo, { details.hide(); closed() }, { editFor = it })
                }
            }
            faceToName?.let { face ->
                val hit = hits.firstOrNull { it.id == face.photoId }
                FaceNameDialog(
                    face = face,
                    suggest = { typed -> viewModel.personSuggestions(typed, emptyList()) },
                    onSave = { name -> faceToName = null; faceLit = null; if (hit != null) viewModel.nameFace(hit, face, name) { facesVersion++ } },
                    onClear = { faceToName = null; faceLit = null; if (hit != null) viewModel.nameFace(hit, face, null) { facesVersion++ } },
                    onFindMore = { name -> faceToName = null; viewModel.reviewPerson(name) },
                    onDismiss = { faceToName = null; faceLit = null },
                )
            }
            viewerState.faceReview?.let { review ->
                FaceReviewPanel(
                    review,
                    topPad = maxOf(topInset, 24.dp),
                    bottomPad = maxOf(bottomInset, VIEWER_MIN_BOTTOM) + overflow,
                    onConfirm = { viewModel.confirmFaceReview(it) { facesVersion++ } },
                    onDismiss = { viewModel.closeFaceReview() },
                )
            }

            editFor?.let { held ->
                val photo = hits.firstOrNull { it.id == held.id } ?: held
                onEditSheet(photo) {
                    editFor = null
                    openDetails(photo)
                }
            }
            }
        }
        }
    }
}

/** The pages of the PDF on screen the search found, a tap going to each, and on a found page the words searched for where they stand. */
@Composable
private fun FoundOnPages(pages: List<Int>, hit: PhotoHit, words: List<String>, onPage: (Int) -> Unit) {
    val view = LocalView.current
    val accent = LocalPalette.current.accentFill
    // the page on screen is always among those seen
    val chips = rememberLazyListState(pages.indexOf(hit.page).coerceAtLeast(0))
    LaunchedEffect(hit.id) {
        val at = pages.indexOf(hit.page)
        if (at >= 0 && chips.layoutInfo.visibleItemsInfo.none { it.index == at && it.offset >= 0 && it.offset + it.size <= chips.layoutInfo.viewportEndOffset }) chips.animateScrollToItem(at)
    }
    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.found_on), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.9f), maxLines = 1)
        LazyRow(Modifier.weight(1f, fill = false), state = chips, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(pages, key = { it }) { n ->
                val on = n == hit.page
                Text(
                    n.toString(), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Color.White,
                    modifier = Modifier
                        .background(if (on) accent else Color.Transparent, Corner)
                        .border(1.dp, if (on) accent else Color.White.copy(alpha = 0.55f), Corner)
                        .clickable { Haptics.tap(view); onPage(n) }
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                )
            }
        }
    }
    val piece = remember(hit.id, hit.ocrText, words) { if (hit.page in pages) com.opensolr.photos.search.Excerpt.of(hit.ocrText, words) else null } ?: return
    Text(
        androidx.compose.ui.text.buildAnnotatedString {
            append(piece.text)
            piece.marks.forEach { addStyle(androidx.compose.ui.text.SpanStyle(color = Color(0xFFFFC9A8), fontWeight = FontWeight.Bold), it.first, it.last + 1) }
        },
        style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.9f), maxLines = 3, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(top = 6.dp),
    )
}

@Composable
private fun ViewerAction(label: String, icon: Int, enabled: Boolean = true, onClick: () -> Unit) {
    ViewerActionFrame(enabled, onClick) {
        Icon(painterResource(icon), contentDescription = label, tint = Color.White, modifier = Modifier.size(26.dp))
    }
}

@Composable
private fun ViewerIconAction(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, enabled: Boolean = true, onClick: () -> Unit) {
    ViewerActionFrame(enabled, onClick) {
        Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(26.dp))
    }
}

@Composable
private fun ViewerActionFrame(enabled: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) {
    com.opensolr.photos.ui.DockCell(Modifier.alpha(if (enabled) 1f else 0.3f), enabled = enabled, onClick = onClick) {
        Box(Modifier.padding(vertical = 13.dp), contentAlignment = Alignment.Center) { content() }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FacetValues(
    values: List<FacetValue>?,
    selected: Set<String>,
    label: (String) -> String = { it },
    cap: Int = Int.MAX_VALUE,
    onRemove: ((String) -> Unit)? = null,
    onRename: ((String, String) -> Unit)? = null,
    onToggle: (String) -> Unit,
) {
    if (values.isNullOrEmpty() && selected.isEmpty()) return
    val view = LocalView.current
    val all = values.orEmpty().ifEmpty { selected.map { FacetValue(it, 0) } }
    if (all.size > FACET_SEARCH_OVER || onRemove != null) {
        FacetSearch(all, selected, label, cap, onRemove, onRename, onToggle)
        return
    }

    var expanded by remember(values) { mutableStateOf(false) }
    // more values than the preview shows: a box narrows them as it is typed in, Show all still lists every one
    var text by remember(values) { mutableStateOf("") }
    val long = all.size > FACET_PREVIEW
    val folded = remember(all) { if (long) all.map { com.opensolr.photos.data.Words.fold(label(it.value)) } else emptyList() }
    val needle = if (long) com.opensolr.photos.data.Words.fold(text) else ""
    val shown = when {
        needle.isNotEmpty() -> all.filterIndexed { i, facet -> folded[i].contains(needle) || facet.value in selected }
        expanded || !long -> all
        else -> all.take(FACET_PREVIEW) + all.drop(FACET_PREVIEW).filter { it.value in selected }
    }
    if (long) {
        FacetBox(text, all.size) { text = it }
        Spacer(Modifier.height(8.dp))
        if (shown.isEmpty()) Text(stringResource(R.string.no_value), style = MaterialTheme.typography.bodySmall, color = LocalPalette.current.muted, modifier = Modifier.padding(vertical = 6.dp))
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        shown.forEach { facet ->
            Chip(
                label = if (facet.count > 0) "${label(facet.value)} (${Actions.formatCount(facet.count.toLong())})" else label(facet.value),
                selected = facet.value in selected,
                onClick = {
                    onToggle(facet.value)
                },
            )
        }
        if (long && needle.isEmpty()) {
            Chip(label = if (expanded) stringResource(R.string.show_fewer) else stringResource(R.string.show_all, Actions.formatCount(all.size.toLong())), selected = false, onClick = { expanded = !expanded })
        }
    }
    Spacer(Modifier.height(18.dp))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FacetSearch(
    all: List<FacetValue>,
    selected: Set<String>,
    label: (String) -> String,
    cap: Int,
    onRemove: ((String) -> Unit)?,
    onRename: ((String, String) -> Unit)?,
    onToggle: (String) -> Unit,
) {
    val p = LocalPalette.current
    val view = LocalView.current
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    var text by remember(all) { mutableStateOf("") }
    // the name whose X was tapped: removed only once the owner confirms
    var removing by remember { mutableStateOf<FacetValue?>(null) }
    removing?.let { facet ->
        com.opensolr.photos.ui.CountedDelete(
            title = stringResource(R.string.fc_remove_title, label(facet.value)), text = stringResource(R.string.fc_remove_text, Actions.formatCount(facet.count.toLong())), count = facet.count,
            onDismiss = { removing = null }, okLabel = stringResource(R.string.fc_remove_go),
        ) { Haptics.tick(view, strong = true); removing = null; onRemove?.invoke(facet.value) }
    }
    // the name whose pencil was tapped, and what it becomes on every photo
    var renaming by remember { mutableStateOf<FacetValue?>(null) }
    renaming?.let { facet ->
        com.opensolr.photos.ui.RenamePerson(
            facet.value, facet.count, everywhere = true,
            suggest = { typed -> com.opensolr.photos.data.Words.fold(typed).let { t -> all.filter { t.isEmpty() || com.opensolr.photos.data.Words.fold(it.value).contains(t) } }.sortedByDescending { it.count }.take(RENAME_SUGGESTED).map { it.value } },
            onDismiss = { renaming = null },
        ) { to -> renaming = null; onRename?.invoke(facet.value, to) }
    }
    val folded = remember(all) { all.map { com.opensolr.photos.data.Words.fold(label(it.value)) } }

    val matches = remember(all, text) {
        val needle = com.opensolr.photos.data.Words.fold(text)
        if (needle.isEmpty()) all.sortedByDescending { it.count }
        else all.filterIndexed { i, _ -> folded[i].contains(needle) }
    }
    // the box from the same number of values as everywhere else; the list is always there
    val searchable = all.size > FACET_PREVIEW
    val listCap = minOf(cap, FACET_SEARCH_OVER)
    if (selected.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            selected.forEach { value ->
                val count = all.firstOrNull { it.value == value }?.count ?: 0
                Chip(
                    label = if (count > 0) "${label(value)} (${Actions.formatCount(count.toLong())})" else label(value),
                    selected = true,
                    onClick = {
                        onToggle(value)
                    },
                )
            }
        }
        Spacer(Modifier.height(8.dp))
    }
    if (searchable) FacetBox(text, all.size) { text = it }
    run {
        if (searchable) Spacer(Modifier.height(6.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 300.dp)
                .clip(com.opensolr.photos.ui.ButtonShape)
                .background(p.paper)
                .border(1.dp, p.hairline, com.opensolr.photos.ui.ButtonShape)
                .verticalScroll(rememberScrollState()),
        ) {
            if (matches.isEmpty()) {
                Text(stringResource(R.string.no_value), style = MaterialTheme.typography.bodySmall, color = p.muted, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
            }

            matches.take(listCap).forEach { facet ->
                val on = facet.value in selected
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable {
                            Haptics.tick(view, strong = !on)
                            onToggle(facet.value)
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "${label(facet.value)} (${Actions.formatCount(facet.count.toLong())})",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (on) p.accent else p.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (on) Icon(Icons.Filled.Check, contentDescription = stringResource(R.string.cd_selected), tint = p.accent, modifier = Modifier.size(16.dp))
                    if (onRename != null) {
                        Spacer(Modifier.width(10.dp))
                        NameButton(painterResource(R.drawable.ic_edit), stringResource(R.string.cd_rename_name)) { renaming = facet }
                    }
                    if (onRemove != null) {
                        Spacer(Modifier.width(8.dp))
                        NameButton(androidx.compose.ui.graphics.vector.rememberVectorPainter(Icons.Filled.Close), stringResource(R.string.cd_remove_name)) { removing = facet }
                    }
                }
            }
            if (matches.size > listCap) {
                Text(
                    stringResource(R.string.more_values, Actions.formatCount((matches.size - listCap).toLong())),
                    style = MaterialTheme.typography.bodySmall, color = p.muted,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }
        }
    }
    Spacer(Modifier.height(18.dp))
}

/** The box that narrows a long list of values to the ones holding what is typed. */
@Composable
private fun FacetBox(text: String, count: Int, onText: (String) -> Unit) {
    val p = LocalPalette.current
    val view = LocalView.current
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .glass(com.opensolr.photos.ui.ButtonShape, p.paper, if (open) p.accent else p.hairline, 0.6f)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Search, contentDescription = null, tint = p.muted, modifier = Modifier.size(16.dp))
        Spacer(Modifier.size(8.dp))
        Box(Modifier.weight(1f)) {
            if (text.isEmpty()) {
                Text(stringResource(R.string.search_values, Actions.formatCount(count.toLong())), style = MaterialTheme.typography.bodySmall, color = p.muted)
            }
            com.opensolr.photos.ui.TextBox(
                value = text,
                onValueChange = onText,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall.copy(color = p.ink),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(p.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                onImeAction = { focus.clearFocus() },
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { open = it.isFocused },
            )
        }
        if (open) {
            Text(
                stringResource(R.string.done),
                style = MaterialTheme.typography.labelSmall,
                color = p.accent,
                modifier = Modifier.clickable { Haptics.tap(view); onText(""); focus.clearFocus() }.padding(start = 8.dp),
            )
        }
    }
}

private const val RENAME_SUGGESTED = 30

/** A button beside a name: a bordered square that fills with the accent colour while the finger is on it. */
@Composable
private fun NameButton(icon: androidx.compose.ui.graphics.painter.Painter, description: String, onClick: () -> Unit) {
    val p = LocalPalette.current
    val view = LocalView.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(
        Modifier
            .size(32.dp)
            .glass(com.opensolr.photos.ui.DockSoloShape, if (pressed) p.accentFill else p.chip, if (pressed) p.accentFill else p.hairline)
            .clickable(interactionSource = interaction, indication = null) { Haptics.tick(view, strong = true); onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = if (pressed) p.onAccentFill else p.ink, modifier = Modifier.size(16.dp))
    }
}

private fun facetLabel(context: android.content.Context, field: String, value: String): String = when (field) {
    "folder" -> value.trimEnd('/')
    "orientation" -> when (value) {
        "landscape" -> context.getString(R.string.orientation_landscape)
        "portrait" -> context.getString(R.string.orientation_portrait)
        "square" -> context.getString(R.string.orientation_square)
        else -> value.replaceFirstChar { it.uppercase() }
    }
    else -> value
}

@Composable
private fun facetTitle(field: String): String = when (field) {
    "year" -> stringResource(R.string.facet_year)
    "city" -> stringResource(R.string.facet_city)
    "country" -> stringResource(R.string.facet_country)
    "camera_model" -> stringResource(R.string.facet_camera_model)
    "custom_tags" -> stringResource(R.string.facet_custom_tags)
    "labels" -> stringResource(R.string.facet_labels)
    "orientation" -> stringResource(R.string.facet_orientation)
    "persons_ss" -> stringResource(R.string.facet_persons)
    else -> SearchFilters.FACETS.toMap()[field] ?: field
}

private data class ViewerNeeds(val storage: com.opensolr.photos.data.StorageConfig?, val downloading: Set<String>, val faceReview: com.opensolr.photos.ui.FaceReview?)

private data class DetailsNeeds(val hit: PhotoHit?, val storage: com.opensolr.photos.data.StorageConfig?, val downloading: Set<String>)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun DetailsSheet(hit: PhotoHit, viewModel: AppViewModel, onDismiss: () -> Unit, onEdit: (PhotoHit) -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = LocalPalette.current.paper, shape = Corner) {
        com.opensolr.photos.ui.KeyboardBack()
        DetailsBody(hit, viewModel, onDismiss, onEdit)
    }
}

/** What the details of a photo show, in whatever sheet holds them. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DetailsBody(hit: PhotoHit, viewModel: AppViewModel, onDismiss: () -> Unit, onEdit: (PhotoHit) -> Unit) {
    // the photo as it is NOW: a sync that read it again while this sheet is open replaces the copy
    // behind it, and the sheet has to show the new reading rather than the one it opened with
    @Suppress("NAME_SHADOWING")
    val opened = hit
    val fresh by remember(viewModel, opened.id) {
        viewModel.state.map { s -> DetailsNeeds(s.hits.firstOrNull { photo -> photo.id == opened.id }, s.storage, s.downloading) }.distinctUntilChanged().flowOn(kotlinx.coroutines.Dispatchers.Default)
    }.collectAsState(viewModel.state.value.let { DetailsNeeds(null, it.storage, it.downloading) })
    val hit = fresh.hit?.takeIf { it.id == opened.id } ?: opened
    val p = LocalPalette.current
    val context = LocalContext.current

    var picking by remember { mutableStateOf(false) }
    // the file is never touched: the place goes to the index only
    fun savePlace(lat: Double, lon: Double) {
        picking = false
        viewModel.setPlace(listOf(hit), lat, lon)
        onDismiss()
    }
    val scroll = rememberScrollState()
    LaunchedEffect(opened.id) { scroll.scrollTo(0) }
        if (picking) {
            PlacePickerDialog(start = hit.latLon, viewModel = viewModel, onDismiss = { picking = false }, onPick = { lat, lon -> savePlace(lat, lon) })
        }
        // Everything in the sheet can be selected and copied: the file name, the folder, the date,
        // the camera line, the people, the tags, the reading and the printed text. A long press
        // starts the selection; the buttons in here still answer a plain tap.
        SelectionContainer {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(scroll)
                .padding(horizontal = 20.dp)
                .clearOfNavBar()
        ) {
            val cloudFile = com.opensolr.photos.storage.CloudFiles.model(context, hit.id)
            val uri: Any = com.opensolr.photos.ui.Images.model(context, hit)

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Box(Modifier.size(104.dp).clip(Corner).background(p.chip), contentAlignment = Alignment.Center) {
                    if (absentHere(hit)) {
                        Icon(painterResource(if (hit.isVideo) R.drawable.ic_play else if (hit.isPdfPage) R.drawable.ic_pdf else R.drawable.ic_cloud), contentDescription = null, tint = p.muted, modifier = Modifier.size(32.dp))
                    } else AsyncImage(
                        model = ImageRequest.Builder(context).data(uri).size(360).setParameter("bytes", hit.sizeBytes).setParameter("edited", EditedPhotos.stamp(hit.mediaId)).build(),
                        contentDescription = hit.meaning,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    Text(
                        hit.fileName,
                        style = MaterialTheme.typography.titleMedium,
                        color = p.ink,
                        maxLines = 2,
                        textAlign = TextAlign.End,
                    )
                    Spacer(Modifier.height(4.dp))
                    val plate = listOfNotNull(
                        if (hit.isVideo) stringResource(R.string.kind_video, com.opensolr.photos.ui.Images.duration(hit.durationMs)) else null,
                        if (hit.isPdfPage) stringResource(R.string.kind_pdf_page, Actions.formatCount(hit.page.toLong()), Actions.formatCount(hit.pages.toLong())) else null,
                        hit.folder.trim('/').ifBlank { null },
                        Actions.formatSolrDate(hit.takenAt),
                        listOfNotNull(hit.cameraMake, hit.cameraModel).joinToString(" ").takeIf { it.isNotBlank() },
                        hit.lens,
                        listOfNotNull(
                            if (hit.width != null && hit.height != null) "${hit.width} × ${hit.height}" else null,
                            Actions.formatFileSize(hit.sizeBytes).takeIf { it.isNotBlank() },
                        ).joinToString("  ").takeIf { it.isNotBlank() },
                        listOfNotNull(
                            hit.fNumber?.let { "f/" + String.format(java.util.Locale.US, "%.1f", it) },
                            hit.exposure,
                            hit.iso?.let { "ISO $it" },
                            hit.focalLength?.let { String.format(java.util.Locale.US, "%.0f mm", it) },
                        ).joinToString("  ").takeIf { it.isNotBlank() },
                    )
                    plate.forEach {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodySmall,
                            color = p.muted,
                            maxLines = 2,
                            textAlign = TextAlign.End,
                        )
                        Spacer(Modifier.height(2.dp))
                    }
                }
            }
            Spacer(Modifier.height(16.dp))

            if (hit.isPdfPage && cloudFile == null) {
                com.opensolr.photos.ui.GhostButton(stringResource(R.string.act_open_pdf), onClick = { Actions.openFile(context, hit.uri, "application/pdf") })
                Spacer(Modifier.height(16.dp))
            }

            // where the file is: on this phone (its size, or the 720p copy's) and in the backend (the full copy's size)
            SectionLabel(stringResource(R.string.sec_storage))
            Spacer(Modifier.height(10.dp))
            val hereBytes by androidx.compose.runtime.produceState(-1L, hit.id, cloudFile) {
                value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val media = com.opensolr.photos.storage.LocalFiles.mediaId(hit.id)
                    when {
                        media != null && media > 0 -> runCatching {
                            context.contentResolver.query(
                                android.content.ContentUris.withAppendedId(android.provider.MediaStore.Files.getContentUri("external"), media),
                                arrayOf(android.provider.MediaStore.MediaColumns.SIZE), null, null, null,
                            )?.use { c -> if (c.moveToFirst()) c.getLong(0) else -1L } ?: -1L
                        }.getOrDefault(-1L)
                        cloudFile != null -> -2L
                        else -> -1L
                    }
                }
            }
            val here = when {
                hereBytes >= 0 -> stringResource(R.string.stg_size_here, Actions.formatFileSize(hereBytes).ifBlank { "0 B" })
                hereBytes == -2L -> stringResource(R.string.stg_copy_here, Actions.formatFileSize(cloudFile?.length() ?: 0L).ifBlank { "0 B" })
                else -> stringResource(R.string.stg_not_here)
            }
            Text(here, style = MaterialTheme.typography.bodyMedium, color = p.ink)
            fresh.storage?.let { storage ->
                Spacer(Modifier.height(4.dp))
                val where = storage.label.ifBlank { storage.host }
                val bytes by androidx.compose.runtime.produceState(0L, hit.id) {
                    value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.opensolr.photos.data.PhotoCache.of(context).remote(hit.id)?.bytes ?: 0L }
                }
                Text(
                    if (bytes > 0) stringResource(R.string.stg_original_in, where, Actions.formatFileSize(bytes)) else stringResource(R.string.stg_not_backed_up),
                    style = MaterialTheme.typography.bodyMedium, color = p.ink,
                )
            }
            if (cloudFile != null || absentHere(hit)) {
                Spacer(Modifier.height(10.dp))
                val downloading = hit.id in fresh.downloading
                com.opensolr.photos.ui.GhostButton(if (downloading) stringResource(R.string.stg_downloading) else stringResource(R.string.stg_download), onClick = { viewModel.downloadOriginal(hit) }, enabled = !downloading)
            }
            Spacer(Modifier.height(16.dp))

            SectionLabel(stringResource(R.string.sec_place))
            Spacer(Modifier.height(10.dp))
            PlaceButton(hit.placeLabel ?: stringResource(R.string.add_place), onClick = { picking = true })
            Spacer(Modifier.height(16.dp))

            val people = hit.persons.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            if (people.isNotEmpty()) {
                SectionLabel(stringResource(R.string.sec_people))
                Spacer(Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    people.forEach { Chip(label = it, selected = true, onClick = { onEdit(hit) }) }
                }
                Spacer(Modifier.height(16.dp))
            }
            if (hit.customTags.isNotEmpty()) {
                SectionLabel(stringResource(R.string.sec_my_tags))
                Spacer(Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    hit.customTags.forEach { Chip(label = it, selected = true, onClick = { onEdit(hit) }) }
                }
                Spacer(Modifier.height(16.dp))
            }

            // a page of text is described by its own first words: they are right below, not said twice
            val said = remember(hit.id, hit.meaning, hit.ocrText) { com.opensolr.photos.search.Excerpt.isFrom(hit.meaning, hit.ocrText) }
            if (!said) {
                SectionLabel(stringResource(R.string.sec_shows))
                Text(hit.meaning.ifBlank { stringResource(R.string.no_words_yet) }, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = p.ink, modifier = Modifier.padding(vertical = 12.dp))
            }

            if (hit.ocrText.isNotBlank()) {
                SectionLabel(stringResource(R.string.sec_printed))
                // a long text shows its start, the rest on demand
                var whole by remember(hit.id) { mutableStateOf(false) }
                val long = hit.ocrText.length > PRINTED_PREVIEW
                val start = if (long && !whole) hit.ocrText.take(PRINTED_PREVIEW).let { if (it.last().isHighSurrogate()) it.dropLast(1) else it }.trimEnd() + "\u2026" else hit.ocrText
                Text(start, style = MaterialTheme.typography.bodyMedium, color = p.muted, modifier = Modifier.padding(vertical = 12.dp))
                if (long) {
                    GhostButton(stringResource(if (whole) R.string.show_fewer else R.string.text_show_all), onClick = { whole = !whole })
                    Spacer(Modifier.height(12.dp))
                }
            }
            Spacer(Modifier.height(24.dp))
        }
        }
}

/**
 * The tick of a cell or of a group in the grid, following the finger that sweeps over it: it is drawn, not built, so a turn of
 * it costs nothing but its own pixels, and a new row of photos comes in as light while picking as it does otherwise.
 */
@Composable
private fun SweptTick(picked: () -> Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, dense: Boolean = false) {
    val p = LocalPalette.current
    val view = LocalView.current
    Box(
        modifier
            .clickable(interactionSource = null, indication = androidx.compose.material3.ripple()) { Haptics.toggle(view, !picked()); onClick() }
            .padding(horizontal = if (dense) 10.dp else 6.dp, vertical = if (dense) 0.dp else 6.dp)
            .size(22.dp)
            // a layer of its own: the photo under it is not drawn again when the tick turns
            .graphicsLayer()
            .drawWithCache {
                val line = 2.dp.toPx()
                val round = androidx.compose.ui.geometry.CornerRadius(line)
                val inner = androidx.compose.ui.geometry.CornerRadius(line / 2)
                // the same check as the icon's, 16 dp in the middle
                val unit = 16.dp.toPx() / 24f
                val from = (size.width - 16.dp.toPx()) / 2
                val check = androidx.compose.ui.graphics.Path().apply {
                    CHECK_POINTS.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(from + x * unit, from + y * unit) else lineTo(from + x * unit, from + y * unit) }
                    close()
                }
                onDrawBehind {
                    if (picked()) {
                        drawRoundRect(p.accentFill, cornerRadius = round)
                        drawPath(check, p.onAccentFill)
                    } else {
                        drawRoundRect(p.paper.copy(alpha = 0.55f), cornerRadius = round)
                        drawRoundRect(
                            p.ink, topLeft = Offset(line / 2, line / 2), size = androidx.compose.ui.geometry.Size(size.width - line, size.height - line),
                            cornerRadius = inner, style = androidx.compose.ui.graphics.drawscope.Stroke(line),
                        )
                    }
                }
            },
    )
}

private val CHECK_POINTS = listOf(9f to 16.17f, 4.83f to 12f, 3.41f to 13.41f, 9f to 19f, 21f to 7f, 19.59f to 5.59f)

/** How many items are picked, a PDF once whatever its pages: the screen's own count and what the sweeping finger adds to it. */
@Composable
private fun SweptCount(drag: DragPick, selection: Set<String>, items: Int) {
    Text(Actions.formatCompact((items + drag.itemsMore(selection)).toLong()), style = MaterialTheme.typography.bodySmall, color = LocalPalette.current.accent)
}

@Composable
internal fun PickTick(selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, dense: Boolean = false) {
    val p = LocalPalette.current
    val view = LocalView.current
    Box(
        modifier
            .combinedClickableCompat(haptic = false) { Haptics.toggle(view, !selected); onClick() }

            .padding(horizontal = if (dense) 10.dp else 6.dp, vertical = if (dense) 0.dp else 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(22.dp)
                .background(if (selected) p.accentFill else p.paper.copy(alpha = 0.55f), Corner)
                .border(2.dp, if (selected) p.accentFill else p.ink, Corner),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Icon(Icons.Filled.Check, contentDescription = null, tint = p.onAccentFill, modifier = Modifier.size(16.dp))
        }
    }
}

// the tick of a cell (22 dp and its 6 dp padding) plus a small gap: the marks sit under it while picking
private val TICK_CLEARANCE = 36.dp

private const val FACET_PREVIEW = 10

/** How much of the text read from a photo its details show before Show all. */
private const val PRINTED_PREVIEW = 2000

/** Up to this many values are listed; over it a search box finds the rest. */
private const val FACET_SEARCH_OVER = 500

/** Only the meaning list is cut: its words run into the thousands. */
private const val MEANING_ROWS = 500

private val REBUILD_PHASES = setOf("Resetting your index", "Updating the index configuration", "Rebuilding your index")

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Modifier.combinedClickableCompat(haptic: Boolean = true, onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val view = LocalView.current
    return this
        .scale(com.opensolr.photos.ui.pressedScale(source))
        .background(com.opensolr.photos.ui.pressedTint(source), Corner)
        .combinedClickable(interactionSource = source, indication = androidx.compose.material3.ripple(), onClick = { if (haptic) Haptics.tap(view); onClick() })
}

private const val GROUP_WORDS = 6

private const val PANEL_MS = 180

private const val SNAP_ROWS = 4

private val HEADING_HEIGHTS = listOf(38.dp, 32.dp, 30.dp)

private fun headingLabel(row: GridRow.Heading): String =
    row.text.substringBefore(" \u00b7 ").substringBefore(" (").trim().ifBlank { row.name }

/** A few words over a picture, on the same dark ground as its marks. */
@Composable
private fun LabelMark(label: String, icon: Int?, modifier: Modifier = Modifier) {
    Row(modifier.heightIn(min = 18.dp).background(MarkGround, Corner).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        icon?.let { Icon(painterResource(it), contentDescription = null, tint = Color.White, modifier = Modifier.size(11.dp)) }
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White, maxLines = 1)
    }
}

@Composable
private fun PhotoMarks(hasPlace: Boolean, hasPeople: Boolean, hasTags: Boolean, cloud: Boolean = false, label: String? = null, labelIcon: Int? = null, modifier: Modifier = Modifier) {
    if (!hasPlace && !hasPeople && !hasTags && !cloud && label == null) return
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
        if (label != null) LabelMark(label, labelIcon)
        if (cloud) {
            PhotoMark {
                Icon(painterResource(R.drawable.ic_cloud), contentDescription = stringResource(R.string.stg_mark), tint = Color.White, modifier = Modifier.size(12.dp))
            }
        }
        if (hasPlace) {
            PhotoMark {
                Icon(painterResource(R.drawable.ic_map), contentDescription = stringResource(R.string.cd_has_location), tint = Color.White, modifier = Modifier.size(12.dp))
            }
        }
        if (hasPeople) {
            PhotoMark {
                Icon(Icons.Filled.Person, contentDescription = stringResource(R.string.cd_has_people), tint = Color.White, modifier = Modifier.size(13.dp))
            }
        }
        if (hasTags) {
            PhotoMark {
                Icon(painterResource(R.drawable.ic_tag), contentDescription = stringResource(R.string.cd_has_tags), tint = Color.White, modifier = Modifier.size(11.dp))
            }
        }
    }
}

@Composable
private fun SyncingMark(modifier: Modifier = Modifier) {
    // still: one of these sits on every photo in view, and the sync's own icon at the top already turns
    Box(modifier) {
        PhotoMark {
            Icon(
                painterResource(R.drawable.ic_sync),
                contentDescription = stringResource(R.string.still_syncing),
                tint = Color.White,
                modifier = Modifier.size(12.dp),
            )
        }
    }
}

@Composable
private fun WaitingMark(modifier: Modifier = Modifier) {
    Box(modifier) {
        PhotoMark { Icon(painterResource(R.drawable.ic_wifi_wait), contentDescription = stringResource(R.string.stg_rs_wifi), tint = Color.White, modifier = Modifier.size(12.dp)) }
    }
}

@Composable
private fun PhotoMark(icon: @Composable () -> Unit) {
    Box(Modifier.size(18.dp).background(MarkGround, Corner), contentAlignment = Alignment.Center) { icon() }
}

/** What the marks over a picture stand on: dark enough for white signs to read on any photo. */
private val MarkGround = Color(0xD9000000)

private val SkippedRed = Color(0xFFE53E3E)

@Composable
internal fun headingBand(level: Int): Color =
    LocalPalette.current.accent.copy(alpha = when (level) {
        0 -> 0.18f
        1 -> 0.11f
        else -> 0.06f
    })

@Composable
internal fun headingStyle(level: Int): androidx.compose.ui.text.TextStyle =
    when (level) {
        0 -> MaterialTheme.typography.titleMedium.copy(fontSize = 19.sp)
        1 -> MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp)

        else -> MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp)
    }

/** A touch that stops a grid still visibly moving picks nothing and opens nothing; once it barely creeps, the touch is the user's. */
internal class GridTouch {
    @Volatile var blocked = false
    @Volatile var lastMoveNanos = 0L
    @Volatile var speedPxPerSec = 0f
}

/** Held this long without moving, a cell starts a selection. */
private const val SELECT_HOLD_MS = 300L

/** Slower than this the grid reads as stopped, so a tap or a long press on it counts. */
private val GRID_STOPPED_SPEED = 200.dp

/** A speed reading older than this is stale: the grid has not moved since. */
private const val GRID_SPEED_FRESH_NANOS = 60_000_000L

/**
 * Long press on a grid cell, then drag: everything between the first cell and the finger is swept, the grid scrolling at the
 * edges. [onRange] gets the places swept each time they change, the first cell always among them.
 */
internal fun Modifier.dragSelect(
    touch: GridTouch,
    gridState: androidx.compose.foundation.lazy.grid.LazyGridState,
    canStart: (Int) -> Boolean,
    onStart: (Int) -> Unit,
    onRange: (IntRange, Boolean) -> Unit,
    onEnd: (Boolean) -> Unit,
): Modifier = composed {
    val scope = rememberCoroutineScope()
    val mayStart by rememberUpdatedState(canStart)
    val started by rememberUpdatedState(onStart)
    val swept by rememberUpdatedState(onRange)
    val ended by rememberUpdatedState(onEnd)

    val at = remember { mutableStateOf<Offset?>(null) }
    val edgePx = with(LocalDensity.current) { DRAG_EDGE.toPx() }
    val fullSpeed = with(LocalDensity.current) { DRAG_SPEED.toPx() }
    val stoppedPx = with(LocalDensity.current) { GRID_STOPPED_SPEED.toPx() }
    // every scroll step of the grid, fling included, gives its speed
    val speed = remember(touch) {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                val now = System.nanoTime()
                val dt = now - touch.lastMoveNanos
                if (consumed.y != 0f && dt in 1..GRID_SPEED_FRESH_NANOS) touch.speedPxPerSec = kotlin.math.abs(consumed.y) * 1e9f / dt
                if (consumed.y != 0f) touch.lastMoveNanos = now
                return Offset.Zero
            }
        }
    }

    // the cell under the finger; in the gap between two, the one before it
    fun indexAt(point: Offset): Int? {
        val items = gridState.layoutInfo.visibleItemsInfo
        return (items.lastOrNull { it.offset.y <= point.y && it.offset.x <= point.x } ?: items.lastOrNull { it.offset.y <= point.y } ?: items.firstOrNull())?.index
    }

    // pixels a second the grid scrolls with the finger at [point]: nothing in the middle, faster the deeper into an edge
    fun edgeSpeed(point: Offset?): Float {
        if (point == null) return 0f
        val height = gridState.layoutInfo.viewportSize.height
        return when {
            point.y < edgePx -> -(edgePx - point.y) / edgePx * fullSpeed
            point.y > height - edgePx -> (point.y - (height - edgePx)) / edgePx * fullSpeed
            else -> 0f
        }
    }

    this.nestedScroll(speed).pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            touch.blocked = gridState.isScrollInProgress && System.nanoTime() - touch.lastMoveNanos < GRID_SPEED_FRESH_NANOS && touch.speedPxPerSec > stoppedPx
            if (touch.blocked) return@awaitEachGesture

            val left = withTimeoutOrNull(minOf(viewConfiguration.longPressTimeoutMillis, SELECT_HOLD_MS)) {
                var moved = false
                while (!moved) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    // a second finger: the size of the pictures, not a selection
                    if (event.changes.size > 1) return@withTimeoutOrNull true
                    val change = event.changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull true
                    if (!change.pressed) return@withTimeoutOrNull true
                    moved = (change.position - down.position).getDistance() > viewConfiguration.touchSlop
                }
                true
            }
            if (left != null) return@awaitEachGesture
            val anchor = indexAt(down.position) ?: return@awaitEachGesture
            if (!mayStart(anchor)) return@awaitEachGesture
            at.value = down.position
            started(anchor)

            var covered = anchor..anchor
            var movedAway = false
            fun cover(point: Offset, felt: Boolean) {
                val here = indexAt(point) ?: return
                val range = minOf(anchor, here)..maxOf(anchor, here)
                if (range == covered) return
                covered = range
                movedAway = true
                swept(range, felt)
            }

            // one scroll for as long as the finger stays at the edge, moved inside each frame by the time that frame took
            val scrolling = scope.launch {
                while (true) {
                    snapshotFlow { edgeSpeed(at.value) }.first { it != 0f }
                    gridState.scroll {
                        var last = 0L
                        var atEdge = true
                        while (atEdge) androidx.compose.runtime.withFrameNanos { now ->
                            val point = at.value
                            val pace = edgeSpeed(point)
                            atEdge = pace != 0f
                            if (point != null && atEdge && last != 0L) {
                                scrollBy(pace * ((now - last) / 1e9f).coerceAtMost(DRAG_FRAME_MAX))
                                cover(point, false)
                            }
                            last = now
                        }
                    }
                }
            }

            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    change.consume()
                    if (!change.pressed) break
                    at.value = change.position
                    cover(change.position, true)
                }
            } finally {
                scrolling.cancel()
                at.value = null
                ended(movedAway)
            }
        }
    }
}

private val DRAG_EDGE = 72.dp

/** A second of scrolling with the finger at the very edge of the grid. */
private val DRAG_SPEED = 875.dp

/** Frames the counts of a sweep wait after its ticks. */
private const val COUNTS_LATER = 3

/** A frame that came later than this many seconds moves the grid no further than one that took this long. */
private const val DRAG_FRAME_MAX = 0.05f

/**
 * What a finger sweeping over the grid has picked so far. Each tick and each count reads only its own part of it, so a sweep
 * draws what changed and nothing else; the screen's own selection follows once, when the finger is up. It counts only while
 * the screen still has the selection the sweep started from ([basis]).
 */
private class DragPick {
    private var basis by mutableStateOf<Set<String>?>(null)
    private var unpick = false
    private val over = HashSet<String>()
    // one switch per photo, each watched by its own tick alone; a group's tick watches the number of changes
    private val switches = HashMap<String, androidx.compose.runtime.MutableState<Boolean>>()
    private var turns by mutableIntStateOf(0)
    // how many of the swept cells show an id: a photo of two people stands in both their groups
    private val times = HashMap<String, Int>()
    private var range = IntRange.EMPTY
    private var items = 0
    private var synced = 0
    private var moreItems by mutableIntStateOf(0)
    private var moreSynced by mutableIntStateOf(0)
    private val counted = kotlinx.coroutines.channels.Channel<Unit>(kotlinx.coroutines.channels.Channel.CONFLATED)

    fun begin(selection: Set<String>, unticks: Boolean, at: Int, row: GridRow.Photo) {
        over.forEach { switches[it]?.value = false }
        over.clear(); times.clear()
        items = 0; synced = 0
        moreItems = 0; moreSynced = 0
        unpick = unticks
        range = at..at
        row.all.forEach { times[it.id] = 1 }
        basis = selection
    }

    fun sweep(to: IntRange, rowAt: (Int) -> GridRow?) {
        val was = range
        range = to
        for (i in to) if (i !in was) (rowAt(i) as? GridRow.Photo)?.let { take(it, true) }
        for (i in was) if (i !in to) (rowAt(i) as? GridRow.Photo)?.let { take(it, false) }
        turns++
        counted.trySend(Unit)
    }

    /** The counts follow a moment after the ticks: their text is laid out in a frame of its own, not in the one a new row comes in. */
    suspend fun keepCounts() {
        for (change in counted) {
            repeat(COUNTS_LATER) { androidx.compose.runtime.withFrameNanos { } }
            moreItems = items
            moreSynced = synced
        }
    }

    private fun take(row: GridRow.Photo, on: Boolean) {
        val step = if (on != unpick) 1 else -1
        row.all.forEachIndexed { n, hit ->
            val before = times[hit.id] ?: 0
            val now = (before + if (on) 1 else -1).coerceAtLeast(0)
            if (now == 0) times.remove(hit.id) else times[hit.id] = now
            if ((before == 0) == (now == 0)) return@forEachIndexed
            if (on) over += hit.id else over -= hit.id
            switches[hit.id]?.value = on
            // one the selection already had as the sweep leaves it changes no count
            if ((hit.id in basis.orEmpty()) != unpick) return@forEachIndexed
            if (n == 0) items += step
            if (!hit.pending) synced += step
        }
    }

    /** Whether the sweep goes over this photo, for its tick to watch. */
    fun switchOf(id: String): androidx.compose.runtime.State<Boolean> = switches.getOrPut(id) { mutableStateOf(id in over) }

    /** A photo is picked as the screen has it, or as the sweep over it ([swept]) leaves it. */
    fun holds(selection: Set<String>, id: String, swept: Boolean): Boolean = if (swept && basis === selection) !unpick else id in selection

    fun holdsAll(selection: Set<String>, ids: List<String>): Boolean {
        turns
        return ids.isNotEmpty() && ids.all { holds(selection, it, it in over) }
    }

    fun itemsMore(selection: Set<String>): Int = if (basis === selection) moreItems else 0

    fun syncedMore(selection: Set<String>): Int = if (basis === selection) moreSynced else 0

    /** The whole selection as the sweep leaves it, null when it went over nothing but its first cell. */
    fun result(): Set<String>? {
        val from = basis ?: return null
        if (over.isEmpty()) return null
        return if (unpick) from - over else from + over
    }
}


/** The full screen button of the player's controls: the state it shows, and [told] while it only follows the screen. */
private class FullButton { var on = false; var told = false }

/** A clip on this phone, played in place; it starts when its page is the one shown and stops when it is not. */
@Composable
private fun VideoPage(uri: Uri, still: Any, active: Boolean, full: Boolean = false, onFull: (Boolean, Boolean) -> Unit = { _, _ -> }, onTap: (Boolean) -> Unit, onControls: (Boolean) -> Unit = {}, gestures: Modifier = Modifier) {
    val context = LocalContext.current
    // only the clip on screen has a player; the ones next to it show their picture, so no memory goes to them
    if (!active) {
        Box(Modifier.fillMaxSize().then(gestures).background(Color.Black)) {
            AsyncImage(model = still, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
        }
        return
    }
    var failed by remember(uri) { mutableStateOf(false) }
    // while the player's controls show, every touch is theirs: play, seek, the slider
    var controls by remember(uri) { mutableStateOf(false) }
    val player = remember(uri) {
        // a bounded buffer: a few seconds ahead, never the whole clip in memory
        val load = androidx.media3.exoplayer.DefaultLoadControl.Builder()
            .setBufferDurationsMs(2_000, 15_000, 1_000, 2_000)
            .setTargetBufferBytes(24 * 1024 * 1024)
            .setPrioritizeTimeOverSizeThresholds(false)
            .build()
        androidx.media3.exoplayer.ExoPlayer.Builder(context).setLoadControl(load).build().apply {
            setMediaItem(androidx.media3.common.MediaItem.fromUri(uri))
            addListener(object : androidx.media3.common.Player.Listener {
                override fun onPlayerError(error: androidx.media3.common.PlaybackException) { failed = true }
            })
            prepare()
        }
    }
    androidx.compose.runtime.DisposableEffect(player) { onDispose { player.release() } }
    LaunchedEffect(active) {
        player.playWhenReady = active
        if (!active) { player.pause(); return@LaunchedEffect }
        // a clip that never gets ready is not left black: the phone's own player is offered
        kotlinx.coroutines.delay(6000)
        if (player.playbackState != androidx.media3.common.Player.STATE_READY && player.playbackState != androidx.media3.common.Player.STATE_ENDED) failed = true
    }
    val leaveOrFill by androidx.compose.runtime.rememberUpdatedState(onFull)
    // what the player's own button believes, and whether it is only being told
    val button = remember(uri) { FullButton() }
    val playerView = remember(uri) {
        androidx.media3.ui.PlayerView(context).apply {
            this.player = player
            useController = true
            controllerShowTimeoutMs = 3000
            setShowPreviousButton(false)
            setShowNextButton(false)
            setBackgroundColor(android.graphics.Color.BLACK)
            // the controls alone over the clip: no dark veil across the whole picture
            findViewById<android.view.View>(androidx.media3.ui.R.id.exo_controls_background)?.setBackgroundColor(android.graphics.Color.TRANSPARENT)
            // the full screen button of the controls
            setFullscreenButtonClickListener { on -> button.on = on; if (!button.told) leaveOrFill(on, player.videoSize.height > player.videoSize.width) }
            // the player's controls and the viewer's actions show and hide together, however the controls change
            setControllerVisibilityListener(androidx.media3.ui.PlayerView.ControllerVisibilityListener { visibility ->
                val shown = visibility == android.view.View.VISIBLE
                controls = shown
                onTap(shown)
                onControls(shown)
            })
        }
    }
    androidx.compose.runtime.DisposableEffect(uri) { onDispose { onControls(false) } }
    // full screen: the controls go to the bottom edge and the system bars hide; back in the viewer they make room again
    val pageView = LocalView.current
    LaunchedEffect(full) {
        // the clip stays centred on the screen; only the controls make room for the viewer's row of actions
        playerView.setPadding(0, 0, 0, 0)
        // the same room at the top keeps play and pause on the middle of the clip
        val screen = context.resources.displayMetrics
        val room = if (full) 0 else minOf(screen.density * 190, (screen.heightPixels - screen.density * 160) / 2).toInt().coerceAtLeast(0)
        // filled or left another way than by the button: the button follows
        if (button.on != full) {
            button.told = true
            playerView.findViewById<android.view.View>(androidx.media3.ui.R.id.exo_fullscreen)?.performClick()
            button.told = false
        }
        playerView.findViewById<android.view.View>(androidx.media3.ui.R.id.exo_controller)?.setPadding(0, room, 0, room)
        (pageView.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window?.let { w ->
            androidx.core.view.WindowCompat.getInsetsController(w, w.decorView).apply {
                if (full) hide(androidx.core.view.WindowInsetsCompat.Type.navigationBars()) else show(androidx.core.view.WindowInsetsCompat.Type.navigationBars())
            }
        }
    }
    androidx.activity.compose.BackHandler(enabled = full) { onFull(false, false) }
    Box(Modifier.fillMaxSize().then(gestures)) {
        if (failed) {
            // a clip this phone cannot play here: its first frame, and the phone's own player one tap away
            AsyncImage(model = uri, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            com.opensolr.photos.ui.GhostButton(stringResource(R.string.act_open_video), onClick = { Actions.openFile(context, uri, "video/*") }, modifier = Modifier.align(Alignment.Center).padding(24.dp))
        } else {
            androidx.compose.ui.viewinterop.AndroidView(factory = { playerView }, modifier = Modifier.fillMaxSize())
            // controls hidden: a layer over the player gives the clip the viewer's swipes, and a tap shows the controls
            if (!controls) Box(Modifier.fillMaxSize().pointerInput(uri) { detectTapGestures(onTap = { playerView.showController() }) })
        }
    }
}
