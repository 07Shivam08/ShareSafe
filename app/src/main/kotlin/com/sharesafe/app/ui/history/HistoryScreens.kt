package com.sharesafe.app.ui.history

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sharesafe.app.data.history.HistoryEntity
import com.sharesafe.app.data.history.HistoryRepository
import com.sharesafe.app.data.share.ShareHelper
import com.sharesafe.app.ui.AppViewModel
import com.sharesafe.app.ui.components.AppIcons
import com.sharesafe.app.ui.components.rememberImageStore
import com.sharesafe.app.ui.components.rememberThumbnailLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(vm: AppViewModel, onBack: () -> Unit, onOpen: (Long) -> Unit) {
    val entries by vm.history.collectAsStateWithLifecycle()
    val loader = rememberThumbnailLoader()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("History") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(AppIcons.Back, "Back") } },
            )
        },
    ) { padding ->
        if (entries.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding).padding(32.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(AppIcons.History, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.outline)
                    Spacer(Modifier.height(12.dp))
                    Text("Nothing here yet", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Masked copies you share or save appear here. Originals are never kept.",
                        textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            return@Scaffold
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(120.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(entries, key = { it.id }) { e ->
                val thumb by produceState<ImageBitmap?>(null, e.maskedImagePath) {
                    value = withContext(Dispatchers.IO) { loader(e.maskedImagePath)?.asImageBitmap() }
                }
                Column(Modifier.clickable { onOpen(e.id) }) {
                    Box(Modifier.fillMaxWidth().aspectRatio(0.62f).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                        thumb?.let { Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                    }
                    Text(
                        DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(e.createdAt)),
                        style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 6.dp, start = 4.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryDetailScreen(vm: AppViewModel, id: Long, onBack: () -> Unit) {
    val entries by vm.history.collectAsStateWithLifecycle()
    val entry: HistoryEntity = entries.find { it.id == id } ?: return
    val context = LocalContext.current
    val store = rememberImageStore()
    val image by produceState<ImageBitmap?>(null, entry.maskedImagePath) {
        value = withContext(Dispatchers.IO) { store.decodeThumbnail(entry.maskedImagePath, 1600)?.asImageBitmap() }
    }
    val counts = HistoryRepository.decodeCounts(entry.counts)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(entry.createdAt))) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(AppIcons.Back, "Back") } },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).padding(16.dp).fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                image?.let { Image(it, "Masked image", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp))) }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                if (counts.isEmpty()) "Nothing was hidden" else counts.entries.joinToString(" · ") { "${it.value} ${it.key.label.lowercase()}" },
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = { vm.deleteHistory(entry); onBack() }) {
                    Icon(AppIcons.Delete, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Delete")
                }
                Button(
                    onClick = { context.startActivity(ShareHelper.shareIntent(context, listOf(File(entry.maskedImagePath)))) },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(AppIcons.Share, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Share again")
                }
            }
        }
    }
}
