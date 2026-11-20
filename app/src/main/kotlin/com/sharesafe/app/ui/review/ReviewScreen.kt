package com.sharesafe.app.ui.review

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sharesafe.app.R
import com.sharesafe.app.domain.model.Category
import com.sharesafe.app.domain.model.Confidence
import com.sharesafe.app.domain.model.Detection
import com.sharesafe.app.domain.model.SensitiveType
import com.sharesafe.app.ui.components.AppIcons
import com.sharesafe.app.ui.components.BulletText
import com.sharesafe.app.ui.components.CategoryDot
import com.sharesafe.app.ui.components.NoticeBanner
import com.sharesafe.app.ui.components.StatusPill
import com.sharesafe.app.ui.components.WindowInfo
import com.sharesafe.app.ui.components.labelRes
import com.sharesafe.app.ui.components.resolve
import com.sharesafe.app.ui.components.rememberWindowInfo
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.material3.FilledTonalIconToggleButton
import com.sharesafe.app.ui.theme.MonoNumbers
import com.sharesafe.app.ui.theme.Spacing
import com.sharesafe.app.ui.theme.color
import kotlinx.coroutines.launch
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.semantics
import com.sharesafe.app.ui.components.RollingNumber
import com.sharesafe.app.ui.components.StaggerTimeline
import com.sharesafe.app.ui.components.SWEEP_HALF_MS
import kotlinx.coroutines.delay
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.RadioButton
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.Role
import com.sharesafe.app.data.image.MaskPainter
import com.sharesafe.app.data.image.MaskSpec
import com.sharesafe.app.domain.MaskStyle
import com.sharesafe.app.domain.model.Box
import com.sharesafe.app.ui.components.pressScale
import com.sharesafe.app.ui.components.rememberPressScale
import com.sharesafe.app.ui.components.toggle
import com.sharesafe.app.ui.theme.AppShape
import com.sharesafe.app.ui.theme.LocalReducedMotion
import com.sharesafe.app.ui.theme.Motion
import com.sharesafe.app.ui.theme.heroNumber
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewScreen(
    vm: ReviewViewModel,
    session: String,
    uris: List<Uri>,
    onClose: () -> Unit,
    onFinished: () -> Unit,
) {
    LaunchedEffect(session) { vm.start(session, uris) }
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var drawMode by rememberSaveable { mutableStateOf(false) }
    var zoomed by remember { mutableStateOf(false) }
    var details by remember { mutableStateOf<Pair<String, Detection>?>(null) }
    var stylePicker by remember { mutableStateOf(false) }
    val pager = rememberPagerState { state.items.size }

    val shareLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        vm.onShareSheetClosed()
    }
    // Snackbars are shown from coroutines, so their text is looked up here, not inside them.
    val storageMessage = stringResource(R.string.review_storage_permission)
    val resources = LocalResources.current
    val storagePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) vm.save() else scope.launch { snackbar.showSnackbar(storageMessage) }
    }

    LaunchedEffect(Unit) {
        vm.eventFlow.collect { e ->
            when (e) {
                is ReviewEvent.Share -> shareLauncher.launch(e.intent)
                is ReviewEvent.Message -> snackbar.showSnackbar(e.text.resolve(resources))
                ReviewEvent.Finished -> onFinished()
            }
        }
    }

    // Masked boxes that have landed so far on the image being stamped (keyed by image).
    val landing = remember { mutableStateMapOf<String, Int>() }
    val currentItem = state.items.getOrNull(pager.currentPage)
    val shownCount = state.items.sumOf { item ->
        landing[item.key]
            ?: if (item.key == currentItem?.key && item.status == ItemStatus.READY && !item.stamped) 0 else item.maskedCount
    }
    val window = rememberWindowInfo()
    // Short screen or large system font: one row of buttons, so the screenshot keeps the space.
    // Phones held sideways are short too: their side panel gets the same one-row buttons.
    val compact = if (window.twoPane) window.short || LocalDensity.current.fontScale >= 1.3f
    else window.heightDp < 700 || LocalDensity.current.fontScale >= 1.3f
    var noticeClosed by rememberSaveable { mutableStateOf(false) }
    val controls: @Composable () -> Unit = {
        val current = state.items.getOrNull(pager.currentPage)
        ReviewControls(
            compact = compact,
            drawMode = drawMode,
            onDrawMode = { drawMode = it },
            canUndo = current?.drawHistory?.isNotEmpty() == true,
            onUndo = { current?.let { vm.undoDraw(it.key) } },
            enabled = state.allReady && state.busy == null,
            busyLabel = state.busy?.let { stringResource(it.label) },
            // Grows by one each time an image finishes its stamp-in: the Share button answers it.
            readyPulse = state.items.count { it.stamped },
            onShare = vm::share,
            onStyle = { stylePicker = true },
            onSave = {
                if (android.os.Build.VERSION.SDK_INT < 29) storagePermission.launch(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                else vm.save()
            },
        )
    }
    val notice: @Composable (Modifier) -> Unit = { m ->
        if (state.entityModelMissing && !noticeClosed) {
            NoticeBanner(
                stringResource(if (compact) R.string.review_notice_short else R.string.review_notice_long),
                modifier = m,
                onClose = { noticeClosed = true },
            )
        }
    }
    val pages: @Composable (Modifier) -> Unit = { m ->
        HorizontalPager(
            state = pager,
            // Only the visible page is composed: one preview bitmap in memory on low-end phones.
            beyondViewportPageCount = 0,
            userScrollEnabled = !drawMode && !zoomed,
            key = { state.items.getOrNull(it)?.key ?: it },
            modifier = m,
        ) { page ->
            val item = state.items.getOrNull(page) ?: return@HorizontalPager
            ReviewPage(
                item = item,
                vm = vm,
                drawMode = drawMode,
                onLongPress = { details = item.key to it },
                onZoomChanged = { zoomed = it },
                onLanding = { n -> if (n == null) landing.remove(item.key) else landing[item.key] = n },
                maskStyle = state.settings.maskStyle,
            )
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        // Includes the camera cutout, which sits at the side in landscape.
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                navigationIcon = { IconButton(onClick = onClose) { Icon(AppIcons.Close, stringResource(R.string.cd_close)) } },
                title = {
                    val scanningNow = currentItem == null ||
                        currentItem.status == ItemStatus.COPYING || currentItem.status == ItemStatus.ANALYZING ||
                        // Results are in but the visible scan pass has not finished yet.
                        (currentItem.status == ItemStatus.READY && !currentItem.stamped && landing[currentItem.key] == null)
                    when {
                        scanningNow -> Text(stringResource(R.string.review_scanning), style = MaterialTheme.typography.titleLarge)
                        state.allDone && !state.allReady -> Text(stringResource(R.string.review_open_failed), style = MaterialTheme.typography.titleLarge)
                        shownCount == 0 && currentItem.stamped -> Text(stringResource(R.string.review_nothing_found), style = MaterialTheme.typography.titleLarge)
                        // The count rolls up as boxes land: brand numerals, tabular.
                        else -> Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics(mergeDescendants = true) {}) {
                            RollingNumber(shownCount, MaterialTheme.typography.heroNumber)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                pluralStringResource(R.plurals.review_hidden_suffix, shownCount),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                actions = {
                    if (state.items.size > 1) {
                        Text(
                            stringResource(R.string.review_page_counter, pager.currentPage + 1, state.items.size),
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(end = 16.dp),
                        )
                    }
                },
            )
        },
        bottomBar = {
            if (!window.twoPane) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = AppShape.SheetTop) {
                    // On a tablet in portrait the buttons stay at reading width instead of stretching.
                    Box(Modifier.fillMaxWidth().navigationBarsPadding(), contentAlignment = Alignment.Center) {
                        Box(Modifier.widthIn(max = WindowInfo.MAX_CONTENT.dp).padding(horizontal = Spacing.Gutter, vertical = if (compact) 10.dp else 16.dp)) { controls() }
                    }
                }
            }
        },
    ) { padding ->
        if (window.twoPane) {
            // Landscape phones and wide tablets: the screenshot gets the full height, controls sit beside it.
            Row(Modifier.padding(padding).fillMaxSize()) {
                pages(Modifier.weight(1f).fillMaxHeight())
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = AppShape.SheetStart,
                    // Same 8dp top/bottom inset as the image card, so both edges line up.
                    modifier = Modifier.padding(vertical = 8.dp).width(if (window.widthDp >= 1000) 380.dp else 320.dp).fillMaxHeight(),
                ) {
                    // Notice + chips scroll in the space left over; the buttons are pinned below them and
                    // always fully visible, even on a phone held sideways.
                    Column(Modifier.fillMaxSize().padding(Spacing.Gutter)) {
                        Column(
                            Modifier.weight(1f).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            notice(Modifier)
                            CategoryChips(state.items.flatMap { it.detections }, vm::setCategory, wrap = true)
                        }
                        Box(Modifier.padding(top = 12.dp)) { controls() }
                    }
                }
            }
        } else {
            Column(Modifier.padding(padding).fillMaxSize()) {
                notice(Modifier.padding(horizontal = window.gutter, vertical = 4.dp))
                // The chip row's height is kept while scanning, so the image never jumps when results land.
                Box(Modifier.fillMaxWidth().heightIn(min = 56.dp), contentAlignment = Alignment.CenterStart) {
                    CategoryChips(state.items.flatMap { it.detections }, vm::setCategory, gutter = window.gutter)
                }
                pages(Modifier.weight(1f).fillMaxWidth())
            }
        }
    }

    if (stylePicker) {
        // Opens fully: all seven styles visible at once, none hidden below the fold.
        ModalBottomSheet(onDismissRequest = { stylePicker = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            StylePicker(state.settings.maskStyle) { vm.setMaskStyle(it); stylePicker = false }
        }
    }

    details?.let { (key, det) ->
        val live = state.items.find { it.key == key }?.detections?.find { it.id == det.id } ?: det
        ModalBottomSheet(onDismissRequest = { details = null }) {
            DetailsSheet(
                d = live,
                showText = state.settings.showDetails,
                onToggle = { vm.toggle(key, live.id) },
                onRemove = if (live.type == SensitiveType.MANUAL) ({ vm.remove(key, live.id); details = null }) else null,
            )
        }
    }
}

@Composable
private fun ReviewPage(
    item: ReviewItem,
    vm: ReviewViewModel,
    drawMode: Boolean,
    onLongPress: (Detection) -> Unit,
    onZoomChanged: (Boolean) -> Unit,
    /** Masked boxes landed so far during the stamp-in; null when it is over. */
    onLanding: (Int?) -> Unit,
    maskStyle: MaskStyle,
) {
    val bitmap by produceState<ImageBitmap?>(null, item.key, item.source, item.info) {
        value = vm.preview(item)?.asImageBitmap()
    }
    val reduced = LocalReducedMotion.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val analysing = item.status == ItemStatus.COPYING || item.status == ItemStatus.ANALYZING
    // The scan is the first half of the signature moment. A fast phone analyses a screenshot in
    // ~0.6 s, which made the line flash past like a camera shutter; so the line always completes
    // one pass (down and back up) once the image is on screen, then the boxes stamp in.
    var scanPassDone by remember(item.key) { mutableStateOf(reduced || item.stamped) }
    LaunchedEffect(item.key, item.info != null) {
        if (scanPassDone || item.info == null) return@LaunchedEffect
        delay(SCAN_PASS_MS)
        scanPassDone = true
    }
    val scanning = analysing || (!scanPassDone && item.status == ItemStatus.READY && !item.stamped)

    // Signature moment (sharesafe-ui brief): boxes land in reading order, once per image.
    val rowPx = (item.info?.height ?: 1000) * 0.015f
    val order = remember(item.detections, rowPx) {
        item.detections
            .sortedWith(compareBy<Detection>({ (it.bounds.top / rowPx).toInt() }, { it.bounds.left }))
            .mapIndexed { i, d -> d.id to i }
            .toMap()
    }
    val timeline = remember(order.size) { StaggerTimeline(order.size) }
    val end = timeline.totalMs.toFloat()
    val clock = remember(item.key) { Animatable(0f) }
    val stamping = item.status == ItemStatus.READY && !item.stamped && scanPassDone
    val latestDetections by rememberUpdatedState(item.detections)
    val latestOnLanding by rememberUpdatedState(onLanding)
    LaunchedEffect(item.key, stamping) {
        if (!stamping) return@LaunchedEffect
        // Results arriving is the heaviest frame (chips, header, boxes appear). Let it and the next
        // one render first, so the stamp-in's first step lands on time instead of skipping ahead.
        if (!reduced && timeline.count > 0) repeat(2) { withFrameNanos { } }
        // Its own job: a tap's snapTo cancels only this animation, not the collector below.
        if (reduced || timeline.count == 0) clock.snapTo(end)
        else launch { clock.animateTo(end, tween(timeline.totalMs, easing = LinearEasing)) }
        var lastLanded = 0
        var ticks = 0
        snapshotFlow { clock.value }
            .map { t ->
                val all = timeline.landed(t)
                val masked = latestDetections.count { d ->
                    d.masked && timeline.progress(t, order[d.id] ?: 0) >= StaggerTimeline.LANDED
                }
                all to masked
            }
            .distinctUntilChanged()
            .onEach { (all, masked) ->
                if (!reduced && all > lastLanded && ticks < MAX_TICKS) {
                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    ticks++
                }
                lastLanded = all
                latestOnLanding(masked)
            }
            .first { it.first == timeline.count } // natural end, or a tap's snap
        if (timeline.count > 0) haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        vm.markStamped(item.key)
        latestOnLanding(null)
    }
    // Swiped away mid-way: the stamp-in counts as played, so coming back never replays it.
    DisposableEffect(item.key, stamping) {
        onDispose {
            if (stamping) vm.markStamped(item.key)
            latestOnLanding(null)
        }
    }
    val stampProgress: ((Detection) -> Float)? = when {
        stamping -> { d -> timeline.progress(clock.value, order[d.id] ?: 0) }
        // Results arrived during the scan pass: keep the boxes back until they stamp in.
        !item.stamped && item.status == ItemStatus.READY -> { _ -> 0f }
        else -> null
    }

    Box(
        Modifier
            .fillMaxSize()
            .padding(horizontal = Spacing.Gutter, vertical = 8.dp)
            .clip(AppShape.Hero)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(8.dp),
        contentAlignment = Alignment.Center,
    ) {
        val info = item.info
        if (info != null) {
            RedactionCanvas(
                image = bitmap,
                imageWidth = info.width,
                imageHeight = info.height,
                detections = item.detections,
                drawMode = drawMode,
                onTap = { d ->
                    haptics.toggle(!d.masked)
                    vm.toggle(item.key, d.id)
                },
                onLongPress = onLongPress,
                onDraw = { vm.addManual(item.key, it) },
                onRemoveManual = { vm.remove(item.key, it.id) },
                onZoomChanged = onZoomChanged,
                modifier = Modifier.fillMaxSize().clip(AppShape.HeroInner),
                words = item.words,
                scanning = scanning,
                maskStyle = maskStyle,
                stampProgress = stampProgress,
                // Any touch during the stamp-in jumps to its end.
                onTouch = { if (stamping) scope.launch { clock.snapTo(end) } },
            )
        }

        AnimatedVisibility(
            visible = scanning,
            enter = fadeIn(Motion.enter()), exit = fadeOut(Motion.exit()),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.inverseSurface,
                modifier = Modifier.padding(bottom = 16.dp),
            ) {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(item.stage.labelRes()), color = MaterialTheme.colorScheme.inverseOnSurface, style = MaterialTheme.typography.labelLarge)
                    // The scan line shows progress; without it (reduced motion, image not open yet) a bar does.
                    if (reduced || info == null) {
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(
                            Modifier.width(120.dp).clip(CircleShape),
                            color = MaterialTheme.colorScheme.inversePrimary,
                            trackColor = MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.2f),
                        )
                    }
                }
            }
        }
        if (item.status == ItemStatus.FAILED || item.error != null) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.align(Alignment.TopCenter).padding(12.dp),
            ) {
                Text(
                    stringResource(item.error ?: R.string.review_image_open_failed),
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(12.dp),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** Haptic ticks while boxes land: the first few only, then quiet until the final confirm. */
private const val MAX_TICKS = 6

/** One full scan pass (down and back up, see [SWEEP_HALF_MS]) before the boxes stamp in. */
private const val SCAN_PASS_MS = 2L * SWEEP_HALF_MS

/** One chip per category. Scrolls sideways under a phone's top bar; wraps onto lines in the side panel. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryChips(all: List<Detection>, onSet: (Category, Boolean) -> Unit, wrap: Boolean = false, gutter: Dp = Spacing.Gutter) {
    val groups = all.groupBy { it.category }.toSortedMap(compareBy { it.ordinal })
    if (groups.isEmpty()) return
    val haptics = LocalHapticFeedback.current
    val chips: @Composable () -> Unit = {
        groups.forEach { (cat, ds) ->
            val allMasked = ds.all { it.masked }
            FilterChip(
                selected = allMasked,
                onClick = {
                    haptics.toggle(!allMasked)
                    onSet(cat, !allMasked)
                },
                label = { Text(stringResource(R.string.review_category_chip, stringResource(cat.labelRes()), ds.size)) },
                leadingIcon = { CategoryDot(cat.color()) },
                trailingIcon = {
                    Icon(if (allMasked) AppIcons.VisibilityOff else AppIcons.Visibility, null, Modifier.size(16.dp))
                },
                colors = FilterChipDefaults.filterChipColors(),
            )
        }
    }
    if (wrap) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { chips() }
    } else {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = gutter, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) { chips() }
    }
}

/**
 * Mode switch + Save + Share. [compact] (short phones, big system fonts) puts everything in one row
 * so the screenshot keeps most of the screen; the draw mode becomes an icon toggle.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReviewControls(
    drawMode: Boolean,
    onDrawMode: (Boolean) -> Unit,
    canUndo: Boolean,
    onUndo: () -> Unit,
    enabled: Boolean,
    busyLabel: String?,
    onShare: () -> Unit,
    onSave: () -> Unit,
    onStyle: () -> Unit,
    compact: Boolean = false,
    readyPulse: Int = 0,
) {
    // End of the signature moment: when an image's boxes have all landed, Share gives one small
    // pop to say "ready". Only on an increase, never on first composition; none with reduced motion.
    val reduced = LocalReducedMotion.current
    val pop = remember { Animatable(1f) }
    var lastPulse by remember { mutableIntStateOf(readyPulse) }
    LaunchedEffect(readyPulse) {
        val grew = readyPulse > lastPulse
        lastPulse = readyPulse
        if (!grew || reduced) return@LaunchedEffect
        pop.animateTo(1.06f, tween(110, easing = Motion.EmphasizedDecelerate))
        pop.animateTo(1f, Motion.playful())
    }
    Column {
        if (!compact) {
            Row(verticalAlignment = Alignment.CenterVertically) {
            SingleChoiceSegmentedButtonRow(Modifier.weight(1f)) {
                SegmentedButton(
                    selected = !drawMode, onClick = { onDrawMode(false) },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                    label = { Text(stringResource(R.string.review_mode_hide_show), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                )
                SegmentedButton(
                    selected = drawMode, onClick = { onDrawMode(true) },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                    icon = { Icon(AppIcons.Edit, null, Modifier.size(18.dp)) },
                    label = { Text(stringResource(R.string.review_mode_draw), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                )
            }
            Spacer(Modifier.width(8.dp))
            FilledTonalIconButton(onClick = onStyle, modifier = Modifier.size(48.dp)) {
                Icon(AppIcons.Style, stringResource(R.string.cd_mask_style))
            }
            }
            Spacer(Modifier.height(12.dp))
        }
        if (drawMode) {
            // Below the image, never on top of it: the hint and Undo must not hide what you check.
            DrawBar(canUndo, onUndo)
            Spacer(Modifier.height(if (compact) 8.dp else 12.dp))
        }
        if (busyLabel != null) {
            LinearProgressIndicator(Modifier.fillMaxWidth().clip(CircleShape))
            Spacer(Modifier.height(8.dp))
            Text(busyLabel, style = MaterialTheme.typography.bodySmall, modifier = Modifier.align(Alignment.CenterHorizontally))
            Spacer(Modifier.height(8.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            val side = if (compact) 48.dp else 56.dp
            val saveTouch = remember { MutableInteractionSource() }
            val shareTouch = remember { MutableInteractionSource() }
            FilledTonalIconButton(
                onClick = onSave,
                enabled = enabled,
                interactionSource = saveTouch,
                modifier = Modifier.size(side).pressScale(rememberPressScale(saveTouch)),
            ) {
                Icon(AppIcons.Download, stringResource(R.string.cd_save_to_gallery))
            }
            if (compact) {
                Spacer(Modifier.width(8.dp))
                FilledTonalIconToggleButton(checked = drawMode, onCheckedChange = onDrawMode, modifier = Modifier.size(side)) {
                    Icon(AppIcons.Edit, stringResource(R.string.cd_draw_box))
                }
                Spacer(Modifier.width(8.dp))
                FilledTonalIconButton(onClick = onStyle, modifier = Modifier.size(side)) {
                    Icon(AppIcons.Style, stringResource(R.string.cd_mask_style))
                }
            }
            Spacer(Modifier.width(if (compact) 8.dp else 12.dp))
            Button(
                onClick = onShare,
                enabled = enabled,
                interactionSource = shareTouch,
                modifier = Modifier.weight(1f).heightIn(min = side).let { m ->
                    val press = rememberPressScale(shareTouch)
                    m.graphicsLayer {
                        val k = press.value * pop.value
                        scaleX = k
                        scaleY = k
                    }
                },
                contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
            ) {
                Icon(AppIcons.Share, null, Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.review_share_safely), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** The hiding styles, each with a small live sample drawn by the same painter as the output. */
@Composable
private fun StylePicker(current: MaskStyle, onPick: (MaskStyle) -> Unit) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 32.dp),
    ) {
        Text(stringResource(R.string.review_style_title), style = MaterialTheme.typography.headlineSmall)
        Text(
            stringResource(R.string.review_style_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
        )
        MaskStyle.entries.forEach { m ->
            val selected = m == current
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .selectable(selected = selected, role = Role.RadioButton, onClick = { onPick(m) })
                    .padding(vertical = 8.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MaskSwatch(m, Modifier.size(width = 72.dp, height = 32.dp))
                Spacer(Modifier.width(16.dp))
                Text(stringResource(m.labelRes()), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                RadioButton(selected = selected, onClick = null)
            }
        }
    }
}

/** A tiny line of "text" with its middle hidden in [style]. */
@Composable
private fun MaskSwatch(style: MaskStyle, modifier: Modifier = Modifier) {
    val painter = remember { MaskPainter() }
    val bg = MaterialTheme.colorScheme.surfaceContainerLowest
    val line = MaterialTheme.colorScheme.outlineVariant
    val edge = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier.clip(MaterialTheme.shapes.small)) {
        drawRect(bg)
        val y = size.height / 2f
        val t = size.height * 0.12f
        drawLine(line, Offset(size.width * 0.08f, y), Offset(size.width * 0.2f, y), strokeWidth = t, cap = StrokeCap.Round)
        drawLine(line, Offset(size.width * 0.8f, y), Offset(size.width * 0.92f, y), strokeWidth = t, cap = StrokeCap.Round)
        val q = Box(size.width * 0.27f, size.height * 0.26f, size.width * 0.73f, size.height * 0.74f).toQuad()
        drawIntoCanvas { painter.paint(it.nativeCanvas, MaskSpec(q, "ID", seed = 7, surround = bg.toArgb()), style) }
        drawRect(edge, style = Stroke(width = 1.dp.toPx()))
    }
}

/** Draw mode: how to draw, and Undo for the last box drawn or removed on this image. */
@Composable
private fun DrawBar(canUndo: Boolean, onUndo: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(R.string.review_draw_hint),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f).padding(end = 12.dp),
        )
        FilledTonalButton(
            onClick = onUndo,
            enabled = canUndo,
            contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Icon(AppIcons.Undo, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.review_undo))
        }
    }
}

@Composable
private fun DetailsSheet(d: Detection, showText: Boolean, onToggle: () -> Unit, onRemove: (() -> Unit)?) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 32.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CategoryDot(d.category.color(), size = 14)
            Spacer(Modifier.width(10.dp))
            Text(stringResource(d.type.labelRes()), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            StatusPill(stringResource(if (d.masked) R.string.review_status_hidden else R.string.review_status_visible), positive = d.masked)
        }
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.review_why_found), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        d.reasons.forEach { BulletText(it, Modifier.padding(top = 4.dp)) }
        if (d.confidence == Confidence.UNCERTAIN) {
            Text(
                stringResource(R.string.review_uncertain),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        val found = d.text
        if (showText && found != null) {
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.review_detected_text), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Text(peek(found), style = MaterialTheme.typography.bodyMedium.merge(MonoNumbers), modifier = Modifier.padding(top = 4.dp))
        }
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = onToggle, modifier = Modifier.weight(1f)) {
                Text(stringResource(if (d.masked) R.string.review_show_item else R.string.review_hide_item))
            }
            if (onRemove != null) {
                OutlinedButton(onClick = onRemove) { Text(stringResource(R.string.review_remove_box)) }
            }
        }
    }
}

/** Never print a full secret on screen, even in developer view: keep the last 4 characters. */
private fun peek(s: String): String {
    val t = s.replace('\n', ' ')
    return if (t.length <= 4) "•".repeat(t.length) else "•".repeat((t.length - 4).coerceAtMost(16)) + t.takeLast(4)
}
