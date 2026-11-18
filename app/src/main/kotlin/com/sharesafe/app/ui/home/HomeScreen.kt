package com.sharesafe.app.ui.home

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sharesafe.app.BuildConfig
import com.sharesafe.app.data.history.HistoryEntity
import com.sharesafe.app.data.history.HistoryRepository
import com.sharesafe.app.R
import com.sharesafe.app.data.ml.ModelState
import com.sharesafe.app.domain.perf.DeviceTier
import com.sharesafe.app.ui.AppViewModel
import com.sharesafe.app.ui.components.AppIcons
import com.sharesafe.app.ui.components.SectionCard
import com.sharesafe.app.ui.components.rememberWindowInfo
import com.sharesafe.app.ui.theme.Spacing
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
    // Each time home is shown, quietly retry a model download that failed or had no internet.
    LifecycleStartEffect(Unit) {
        vm.prepareModels()
        onStopOrDispose { }
    }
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
                        Text(stringResource(R.string.app_name))
                    }
                },
                actions = {
                    IconButton(onClick = onHistory) { Icon(AppIcons.History, stringResource(R.string.cd_history)) }
                    IconButton(onClick = onSettings) { Icon(AppIcons.Settings, stringResource(R.string.cd_settings)) }
                },
            )
        },
    ) { padding ->
        val gutter = rememberWindowInfo().gutter
        LazyColumn(
            contentPadding = PaddingValues(
                start = gutter, end = gutter,
                top = padding.calculateTopPadding() + 4.dp, bottom = padding.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.Section),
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
                    Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.home_recent), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                        // Offset by the button's own inner padding so its text lines up with the right edge.
                        TextButton(onClick = onHistory, modifier = Modifier.offset(x = 12.dp)) { Text(stringResource(R.string.home_see_all)) }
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
            .clip(MaterialTheme.shapes.large)
            .background(Brush.linearGradient(listOf(c.primaryContainer, c.tertiaryContainer)))
            .padding(Spacing.Card),
    ) {
        Column {
            Text(stringResource(R.string.home_hero_title), style = MaterialTheme.typography.headlineMedium, color = c.onPrimaryContainer)
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.home_hero_body),
                style = MaterialTheme.typography.bodyMedium, color = c.onPrimaryContainer.copy(alpha = 0.8f),
            )
            Spacer(Modifier.height(20.dp))
            Button(onClick = onPick, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Icon(AppIcons.Photo, null, Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.home_choose_screenshots))
            }
        }
    }
}

@Composable
private fun HowItWorks() {
    SectionCard(stringResource(R.string.home_how_title), stringResource(R.string.home_how_hint)) {
        Column(Modifier.padding(top = 4.dp, bottom = 10.dp)) {
            listOf(
                R.string.home_how_step_1,
                R.string.home_how_step_2,
                R.string.home_how_step_3,
            ).forEachIndexed { i, s ->
                // Badge and first text line share one 24dp line, so wrapped lines stay aligned to the text.
                Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
                    Box(
                        Modifier.size(24.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center,
                    ) { Text("${i + 1}", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelMedium) }
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(s), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ModelCard(state: ModelState, onPrepare: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        shape = MaterialTheme.shapes.large,
    ) {
        Row(Modifier.padding(horizontal = Spacing.Card, vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(
                        when (state) {
                            ModelState.DOWNLOADING -> R.string.model_title_downloading
                            ModelState.OFFLINE -> R.string.model_title_offline
                            ModelState.FAILED -> R.string.model_title_failed
                            else -> R.string.model_title_setup
                        },
                    ),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    stringResource(
                        when (state) {
                            ModelState.OFFLINE -> R.string.model_body_offline
                            ModelState.FAILED -> R.string.model_body_failed
                            else -> R.string.model_body_downloading
                        },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            Spacer(Modifier.width(16.dp))
            if (state == ModelState.DOWNLOADING) CircularProgressIndicator(Modifier.size(28.dp))
            else Button(onClick = onPrepare) {
                Text(stringResource(if (state == ModelState.NOT_DOWNLOADED) R.string.action_download else R.string.action_retry))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PrivacyRow(tier: DeviceTier) {
    // Facts, not buttons: tonal pills with no border or ripple, wrapping to a second line instead of
    // running off the screen edge.
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val chips = buildList {
            add(R.string.home_chip_on_device)
            add(R.string.home_chip_no_uploads)
            add(R.string.home_chip_location_removed)
            add(R.string.home_chip_solid_masks)
            if (BuildConfig.AIRGAPPED) add(R.string.home_chip_no_internet)
            add(
                when (tier) {
                    DeviceTier.LOW -> R.string.home_chip_mode_low
                    DeviceTier.MID -> R.string.home_chip_mode_mid
                    DeviceTier.HIGH -> R.string.home_chip_mode_high
                },
            )
        }
        chips.forEach { label ->
            Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(50)) {
                Row(Modifier.padding(start = 10.dp, end = 12.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(AppIcons.Check, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(label), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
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
            Column(Modifier.width(104.dp).clickable { onOpen(e.id) }) {
                Box(
                    Modifier.fillMaxWidth().aspectRatio(0.62f).clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
                ) {
                    thumb?.let { Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                }
                Text(
                    pluralStringResource(R.plurals.home_recent_hidden, total, total), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}
