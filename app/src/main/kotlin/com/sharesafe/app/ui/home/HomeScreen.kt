package com.sharesafe.app.ui.home

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sharesafe.app.BuildConfig
import com.sharesafe.app.data.history.HistoryEntity
import com.sharesafe.app.data.history.HistoryRepository
import com.sharesafe.app.data.ml.ModelState
import com.sharesafe.app.domain.perf.DeviceTier
import com.sharesafe.app.ui.AppViewModel
import com.sharesafe.app.ui.components.AppIcons
import com.sharesafe.app.ui.components.rememberThumbnailLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    vm: AppViewModel,
    onImagesPicked: (List<Uri>) -> Unit,
    onSettings: () -> Unit,
    onHistory: () -> Unit,
    onHistoryItem: (Long) -> Unit,
) {
    val history by vm.history.collectAsStateWithLifecycle()
    val model by vm.modelState.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { uris ->
        if (uris.isNotEmpty()) onImagesPicked(uris)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(AppIcons.Shield, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("ShareSafe")
                    }
                },
                actions = {
                    IconButton(onClick = onHistory) { Icon(AppIcons.History, "History") }
                    IconButton(onClick = onSettings) { Icon(AppIcons.Settings, "Settings") }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = padding.calculateTopPadding() + 4.dp, bottom = padding.calculateBottomPadding() + 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item { Hero(onPick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) }
            item { HowItWorks() }
            if (model != ModelState.NOT_SUPPORTED && model != ModelState.READY) {
                item { ModelCard(model, vm::prepareModels) }
            }
            item { PrivacyRow(vm.budget.tier) }
            if (history.isNotEmpty()) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Recent", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        TextButton(onClick = onHistory) { Text("See all") }
                    }
                }
                item { RecentRow(history.take(10), onHistoryItem) }
            }
        }
    }
}

@Composable
private fun Hero(onPick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(32.dp))
            .background(Brush.linearGradient(listOf(c.primaryContainer, c.tertiaryContainer)))
            .padding(24.dp),
    ) {
        Column {
            Text("Hide what matters\nbefore you share.", style = MaterialTheme.typography.headlineMedium, color = c.onPrimaryContainer)
            Spacer(Modifier.height(8.dp))
            Text(
                "Card and account numbers, IDs, OTPs, phone numbers, addresses, faces and payment QR codes: found and covered on your phone.",
                style = MaterialTheme.typography.bodyMedium, color = c.onPrimaryContainer.copy(alpha = 0.8f),
            )
            Spacer(Modifier.height(20.dp))
            Button(onClick = onPick, modifier = Modifier.height(52.dp)) {
                Icon(AppIcons.Photo, null, Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Choose screenshots")
            }
        }
    }
}

@Composable
private fun HowItWorks() {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(20.dp)) {
            Text("Fastest way: from any app", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            listOf(
                "Take a screenshot or open a photo",
                "Tap Share and pick \"Redact with ShareSafe\"",
                "Check the boxes, then tap Share safely",
            ).forEachIndexed { i, s ->
                Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(28.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center,
                    ) { Text("${i + 1}", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelLarge) }
                    Spacer(Modifier.width(12.dp))
                    Text(s, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

@Composable
private fun ModelCard(state: ModelState, onPrepare: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    when (state) {
                        ModelState.DOWNLOADING -> "Preparing offline models…"
                        ModelState.FAILED -> "Couldn't prepare the address model"
                        else -> "One-time setup"
                    },
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    if (state == ModelState.FAILED) "Everything else works. Check your connection and retry."
                    else "Downloads a small language model once so addresses can be found. Your images never leave the phone.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Spacer(Modifier.width(12.dp))
            if (state == ModelState.DOWNLOADING) CircularProgressIndicator(Modifier.size(28.dp))
            else Button(onClick = onPrepare) { Text(if (state == ModelState.FAILED) "Retry" else "Prepare") }
        }
    }
}

@Composable
private fun PrivacyRow(tier: DeviceTier) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val chips = buildList {
            add("100% on-device")
            add("No uploads, no accounts")
            add("Location data removed")
            add("Solid masks, never blur")
            if (BuildConfig.AIRGAPPED) add("No internet permission")
            add(
                when (tier) {
                    DeviceTier.LOW -> "Light mode for this phone"
                    DeviceTier.MID -> "Balanced mode"
                    DeviceTier.HIGH -> "Full-speed mode"
                },
            )
        }
        items(chips) { AssistChip(onClick = {}, label = { Text(it) }, leadingIcon = { Icon(AppIcons.Check, null, Modifier.size(16.dp)) }) }
    }
}

@Composable
private fun RecentRow(entries: List<HistoryEntity>, onOpen: (Long) -> Unit) {
    val loader = rememberThumbnailLoader()
    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(entries, key = { it.id }) { e ->
            val thumb by produceState<ImageBitmap?>(null, e.maskedImagePath) {
                value = withContext(Dispatchers.IO) { loader(e.maskedImagePath)?.asImageBitmap() }
            }
            val total = HistoryRepository.decodeCounts(e.counts).values.sum()
            Column(Modifier.width(112.dp).clickable { onOpen(e.id) }) {
                Box(
                    Modifier.fillMaxWidth().aspectRatio(0.62f).clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                ) {
                    thumb?.let { Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                }
                Text(
                    "$total hidden", style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 6.dp, start = 4.dp),
                )
            }
        }
    }
}
