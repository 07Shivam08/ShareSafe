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
import androidx.compose.foundation.shape.RoundedCornerShape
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

    val totalMasked = state.items.sumOf { it.maskedCount }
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
            onShare = vm::share,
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
                    Column {
                        Text(stringResource(R.string.review_title), style = MaterialTheme.typography.titleLarge)
                        Text(
                            when {
                                !state.allDone -> stringResource(R.string.review_scanning)
                                !state.allReady -> stringResource(R.string.review_open_failed)
                                totalMasked == 0 -> stringResource(R.string.review_nothing_found)
                                else -> pluralStringResource(R.plurals.review_items_hidden, totalMasked, totalMasked)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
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
                Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)) {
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
                    shape = RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp),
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
                CategoryChips(state.items.flatMap { it.detections }, vm::setCategory, gutter = window.gutter)
                pages(Modifier.weight(1f).fillMaxWidth())
            }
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
) {
    val bitmap by produceState<ImageBitmap?>(null, item.key, item.source, item.info) {
        value = vm.preview(item)?.asImageBitmap()
    }
    Box(
        Modifier
            .fillMaxSize()
            .padding(horizontal = Spacing.Gutter, vertical = 8.dp)
            .clip(MaterialTheme.shapes.medium)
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
                onTap = { vm.toggle(item.key, it.id) },
                onLongPress = onLongPress,
                onDraw = { vm.addManual(item.key, it) },
                onRemoveManual = { vm.remove(item.key, it.id) },
                onZoomChanged = onZoomChanged,
                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)),
                words = item.words,
            )
        }

        AnimatedVisibility(
            visible = item.status == ItemStatus.COPYING || item.status == ItemStatus.ANALYZING,
            enter = fadeIn(), exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.inverseSurface,
                modifier = Modifier.padding(bottom = 16.dp),
            ) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.inversePrimary)
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(item.stage.labelRes()), color = MaterialTheme.colorScheme.inverseOnSurface, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        if (item.status == ItemStatus.FAILED || item.error != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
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

/** One chip per category. Scrolls sideways under a phone's top bar; wraps onto lines in the side panel. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryChips(all: List<Detection>, onSet: (Category, Boolean) -> Unit, wrap: Boolean = false, gutter: Dp = Spacing.Gutter) {
    val groups = all.groupBy { it.category }.toSortedMap(compareBy { it.ordinal })
    if (groups.isEmpty()) return
    val chips: @Composable () -> Unit = {
        groups.forEach { (cat, ds) ->
            val allMasked = ds.all { it.masked }
            FilterChip(
                selected = allMasked,
                onClick = { onSet(cat, !allMasked) },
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
    compact: Boolean = false,
) {
    Column {
        if (!compact) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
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
            FilledTonalIconButton(onClick = onSave, enabled = enabled, modifier = Modifier.size(side)) {
                Icon(AppIcons.Download, stringResource(R.string.cd_save_to_gallery))
            }
            if (compact) {
                Spacer(Modifier.width(8.dp))
                FilledTonalIconToggleButton(checked = drawMode, onCheckedChange = onDrawMode, modifier = Modifier.size(side)) {
                    Icon(AppIcons.Edit, stringResource(R.string.cd_draw_box))
                }
            }
            Spacer(Modifier.width(if (compact) 8.dp else 12.dp))
            Button(
                onClick = onShare,
                enabled = enabled,
                modifier = Modifier.weight(1f).heightIn(min = side),
                contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
            ) {
                Icon(AppIcons.Share, null, Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.review_share_safely), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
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
