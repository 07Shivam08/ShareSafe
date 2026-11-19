package com.sharesafe.app.ui.history

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.Surface
import com.sharesafe.app.ui.components.CategoryDot
import com.sharesafe.app.ui.components.rememberWindowInfo
import androidx.compose.foundation.layout.fillMaxHeight
import com.sharesafe.app.ui.theme.Spacing
import com.sharesafe.app.ui.theme.color
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sharesafe.app.R
import com.sharesafe.app.data.history.HistoryEntity
import com.sharesafe.app.data.history.HistoryRepository
import com.sharesafe.app.data.share.ShareHelper
import com.sharesafe.app.ui.AppViewModel
import com.sharesafe.app.ui.components.AppIcons
import com.sharesafe.app.ui.components.labelRes
import com.sharesafe.app.ui.components.rememberImageStore
import com.sharesafe.app.ui.components.rememberThumbnailLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.remember
import com.sharesafe.app.ui.components.DocArt
import com.sharesafe.app.ui.components.DocIllustration
import com.sharesafe.app.ui.components.cachedThumbnail
import com.sharesafe.app.ui.components.pressScale
import com.sharesafe.app.ui.components.rememberPressScale
import com.sharesafe.app.ui.navigation.historyImageKey
import com.sharesafe.app.ui.navigation.sharedImage
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(vm: AppViewModel, onBack: () -> Unit, onOpen: (Long) -> Unit, onImagesPicked: (List<Uri>) -> Unit) {
    val entries by vm.history.collectAsStateWithLifecycle()
    val loader = rememberThumbnailLoader()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { uris ->
        if (uris.isNotEmpty()) onImagesPicked(uris)
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.history_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(AppIcons.Back, stringResource(R.string.cd_back)) } },
            )
        },
    ) { padding ->
        if (entries.isEmpty()) {
            // Empty state: what will appear here, and the one action that makes it appear.
            Box(Modifier.fillMaxSize().padding(padding).padding(32.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    DocIllustration(DocArt.STAMPED, Modifier.size(96.dp), tiltDegrees = -4f)
                    Spacer(Modifier.height(16.dp))
                    Text(stringResource(R.string.history_empty_title), style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.history_empty_body),
                        textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(24.dp))
                    Button(
                        onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text(stringResource(R.string.home_choose_screenshots)) }
                }
            }
            return@Scaffold
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(100.dp),
            contentPadding = PaddingValues(start = Spacing.Gutter, end = Spacing.Gutter, top = padding.calculateTopPadding() + 4.dp, bottom = padding.calculateBottomPadding() + 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(entries, key = { it.id }) { e ->
                val thumb by produceState<ImageBitmap?>(null, e.maskedImagePath) {
                    value = withContext(Dispatchers.IO) { loader(e.maskedImagePath)?.asImageBitmap() }
                }
                val touch = remember { MutableInteractionSource() }
                Column(
                    Modifier
                        .pressScale(rememberPressScale(touch))
                        .clickable(interactionSource = touch, indication = null) { onOpen(e.id) },
                ) {
                    Box(
                        Modifier.fillMaxWidth().aspectRatio(0.62f)
                            .sharedImage(historyImageKey(e.id))
                            .clip(MaterialTheme.shapes.medium)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium),
                    ) {
                        thumb?.let { Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                    }
                    // Two lines with two roles: what happened (label), when (smaller, muted).
                    val total = HistoryRepository.decodeCounts(e.counts).values.sum()
                    Text(
                        if (total == 0) stringResource(R.string.history_nothing_hidden)
                        else pluralStringResource(R.plurals.history_hidden, total, total),
                        style = MaterialTheme.typography.labelMedium, maxLines = 1,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                    // Date and time on their own lines: never cut off on narrow tiles or with large fonts.
                    Text(
                        DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(e.createdAt)).substringBeforeLast(','),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(e.createdAt)),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HistoryDetailScreen(vm: AppViewModel, id: Long, onBack: () -> Unit) {
    val entries by vm.history.collectAsStateWithLifecycle()
    val entry: HistoryEntity = entries.find { it.id == id } ?: return
    val context = LocalContext.current
    val store = rememberImageStore()
    // Start from the list's thumbnail (already decoded) so the picture is there at once, then sharpen.
    val image by produceState(cachedThumbnail(entry.maskedImagePath)?.asImageBitmap(), entry.maskedImagePath) {
        value = withContext(Dispatchers.IO) { store.decodeThumbnail(entry.maskedImagePath, 1600)?.asImageBitmap() }
    }
    val counts = HistoryRepository.decodeCounts(entry.counts)
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(stringResource(R.string.history_detail_title), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(entry.createdAt)),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                navigationIcon = { IconButton(onClick = onBack) { Icon(AppIcons.Back, stringResource(R.string.cd_back)) } },
            )
        },
    ) { padding ->
        val window = rememberWindowInfo()
        val picture: @Composable (Modifier) -> Unit = { m ->
            Box(m, contentAlignment = Alignment.Center) {
                image?.let {
                    Image(
                        it, stringResource(R.string.cd_masked_image), contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().sharedImage(historyImageKey(entry.id)).clip(MaterialTheme.shapes.large),
                    )
                }
            }
        }
        val summary: @Composable () -> Unit = {
            if (counts.isEmpty()) {
                Text(stringResource(R.string.history_detail_nothing_hidden), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                // One pill per category, with the same colour dot as on the review screen.
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    counts.entries.forEach { (cat, n) ->
                        Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = CircleShape) {
                            Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                CategoryDot(cat.color(), size = 8)
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.history_category_count, n, stringResource(cat.labelRes()).lowercase()), style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }
        val actions: @Composable () -> Unit = {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = { vm.deleteHistory(entry); onBack() }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Icon(AppIcons.Delete, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.action_delete))
                }
                Button(
                    onClick = { context.startActivity(ShareHelper.shareIntent(context, listOf(File(entry.maskedImagePath)))) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) {
                    Icon(AppIcons.Share, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.history_share_again))
                }
            }
        }
        if (window.twoPane) {
            // Landscape / wide tablet: image on the left at full height, details and buttons on the right.
            Row(Modifier.padding(padding).padding(horizontal = Spacing.Gutter, vertical = 8.dp).fillMaxSize()) {
                picture(Modifier.weight(1f).fillMaxHeight())
                Spacer(Modifier.width(Spacing.Section))
                Column(Modifier.width(320.dp).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                    summary()
                    actions()
                }
            }
        } else {
            Column(Modifier.padding(padding).padding(horizontal = window.gutter, vertical = 8.dp).fillMaxSize()) {
                picture(Modifier.weight(1f).fillMaxWidth())
                Spacer(Modifier.height(12.dp))
                summary()
                Spacer(Modifier.height(12.dp))
                actions()
            }
        }
    }
}
