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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sharesafe.app.domain.model.Category
import com.sharesafe.app.domain.model.Confidence
import com.sharesafe.app.domain.model.Detection
import com.sharesafe.app.domain.model.SensitiveType
import com.sharesafe.app.ui.components.AppIcons
import com.sharesafe.app.ui.components.BulletText
import com.sharesafe.app.ui.components.CategoryDot
import com.sharesafe.app.ui.components.NoticeBanner
import com.sharesafe.app.ui.components.StatusPill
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
    val storagePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) vm.save() else scope.launch { snackbar.showSnackbar("Storage permission is needed to save on this Android version") }
    }

    LaunchedEffect(Unit) {
        vm.eventFlow.collect { e ->
            when (e) {
                is ReviewEvent.Share -> shareLauncher.launch(e.intent)
                is ReviewEvent.Message -> snackbar.showSnackbar(e.text)
                ReviewEvent.Finished -> onFinished()
            }
        }
    }

    val current = state.items.getOrNull(pager.currentPage)
    val totalMasked = state.items.sumOf { it.maskedCount }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                navigationIcon = { IconButton(onClick = onClose) { Icon(AppIcons.Close, "Close") } },
                title = {
                    Column {
                        Text("Review", style = MaterialTheme.typography.titleLarge)
                        Text(
                            when {
                                !state.allDone -> "Scanning on your phone…"
                                !state.allReady -> "Couldn't open the image"
                                totalMasked == 0 -> "Nothing sensitive found"
                                else -> "$totalMasked ${if (totalMasked == 1) "item" else "items"} hidden"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    if (state.items.size > 1) {
                        Text(
                            "${pager.currentPage + 1} / ${state.items.size}",
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(end = 16.dp),
                        )
                    }
                },
            )
        },
        bottomBar = {
            ReviewBottomBar(
                drawMode = drawMode,
                onDrawMode = { drawMode = it },
                enabled = state.allReady && state.busy == null,
                busyLabel = state.busy?.label,
                onShare = vm::share,
                onSave = {
                    if (android.os.Build.VERSION.SDK_INT < 29) storagePermission.launch(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    else vm.save()
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (state.entityModelMissing) {
                NoticeBanner(
                    "Address detection is getting ready. Card, account, ID, OTP, phone and email checks already work.",
                    modifier = Modifier.padding(horizontal = Spacing.Gutter, vertical = 4.dp),
                )
            }
            CategoryChips(state.items.flatMap { it.detections }, vm::setCategory)

            Box(Modifier.weight(1f).fillMaxWidth()) {
                HorizontalPager(
                    state = pager,
                    // Only the visible page is composed: one preview bitmap in memory on low-end phones.
                    beyondViewportPageCount = 0,
                    userScrollEnabled = !drawMode && !zoomed,
                    key = { state.items.getOrNull(it)?.key ?: it },
                    modifier = Modifier.fillMaxSize(),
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
                onZoomChanged = onZoomChanged,
                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)),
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
                    Text(item.stage.label, color = MaterialTheme.colorScheme.inverseOnSurface, style = MaterialTheme.typography.labelLarge)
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
                    item.error ?: "Couldn't open this image",
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(12.dp),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun CategoryChips(all: List<Detection>, onSet: (Category, Boolean) -> Unit) {
    val groups = all.groupBy { it.category }.toSortedMap(compareBy { it.ordinal })
    if (groups.isEmpty()) return
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Spacing.Gutter, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        groups.forEach { (cat, ds) ->
            val allMasked = ds.all { it.masked }
            FilterChip(
                selected = allMasked,
                onClick = { onSet(cat, !allMasked) },
                label = { Text("${cat.label} · ${ds.size}") },
                leadingIcon = { CategoryDot(cat.color()) },
                trailingIcon = {
                    Icon(if (allMasked) AppIcons.VisibilityOff else AppIcons.Visibility, null, Modifier.size(16.dp))
                },
                colors = FilterChipDefaults.filterChipColors(),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReviewBottomBar(
    drawMode: Boolean,
    onDrawMode: (Boolean) -> Unit,
    enabled: Boolean,
    busyLabel: String?,
    onShare: () -> Unit,
    onSave: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = Spacing.Gutter, vertical = 16.dp)) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = !drawMode, onClick = { onDrawMode(false) },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                    label = { Text("Tap to hide / show") },
                )
                SegmentedButton(
                    selected = drawMode, onClick = { onDrawMode(true) },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                    icon = { Icon(AppIcons.Edit, null, Modifier.size(18.dp)) },
                    label = { Text("Draw box") },
                )
            }
            Spacer(Modifier.height(12.dp))
            if (busyLabel != null) {
                LinearProgressIndicator(Modifier.fillMaxWidth().clip(CircleShape))
                Spacer(Modifier.height(8.dp))
                Text(busyLabel, style = MaterialTheme.typography.bodySmall, modifier = Modifier.align(Alignment.CenterHorizontally))
                Spacer(Modifier.height(8.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilledTonalIconButton(onClick = onSave, enabled = enabled, modifier = Modifier.size(56.dp)) {
                    Icon(AppIcons.Download, "Save to gallery")
                }
                Spacer(Modifier.width(12.dp))
                Button(
                    onClick = onShare,
                    enabled = enabled,
                    modifier = Modifier.weight(1f).height(56.dp),
                    contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
                ) {
                    Icon(AppIcons.Share, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("Share safely", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

@Composable
private fun DetailsSheet(d: Detection, showText: Boolean, onToggle: () -> Unit, onRemove: (() -> Unit)?) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 32.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CategoryDot(d.category.color(), size = 14)
            Spacer(Modifier.width(10.dp))
            Text(d.type.label, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            StatusPill(if (d.masked) "Hidden" else "Visible", positive = d.masked)
        }
        Spacer(Modifier.height(16.dp))
        Text("Why it was found", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        d.reasons.forEach { BulletText(it, Modifier.padding(top = 4.dp)) }
        if (d.confidence == Confidence.UNCERTAIN) {
            Text(
                "Uncertain: hidden to be safe. Tap below to show it if it isn't sensitive.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        if (showText && d.text != null) {
            Spacer(Modifier.height(16.dp))
            Text("Detected text (only on this screen)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Text(peek(d.text), style = MaterialTheme.typography.bodyMedium.merge(MonoNumbers), modifier = Modifier.padding(top = 4.dp))
        }
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = onToggle, modifier = Modifier.weight(1f)) {
                Text(if (d.masked) "Show this item" else "Hide this item")
            }
            if (onRemove != null) {
                OutlinedButton(onClick = onRemove) { Text("Remove box") }
            }
        }
    }
}

/** Never print a full secret on screen, even in developer view: keep the last 4 characters. */
private fun peek(s: String): String {
    val t = s.replace('\n', ' ')
    return if (t.length <= 4) "•".repeat(t.length) else "•".repeat((t.length - 4).coerceAtMost(16)) + t.takeLast(4)
}
