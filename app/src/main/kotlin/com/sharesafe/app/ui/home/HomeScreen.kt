package com.sharesafe.app.ui.home

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sharesafe.app.R
import com.sharesafe.app.data.history.HistoryEntity
import com.sharesafe.app.data.history.HistoryRepository
import com.sharesafe.app.data.ml.ModelState
import com.sharesafe.app.domain.perf.DeviceTier
import com.sharesafe.app.ui.AppViewModel
import com.sharesafe.app.ui.components.AppIcons
import com.sharesafe.app.ui.components.DocArt
import com.sharesafe.app.ui.components.DocIllustration
import com.sharesafe.app.ui.components.SectionLabel
import com.sharesafe.app.ui.components.pressScale
import com.sharesafe.app.ui.components.rememberPressScale
import com.sharesafe.app.ui.components.rememberThumbnailLoader
import com.sharesafe.app.ui.components.rememberWindowInfo
import com.sharesafe.app.ui.navigation.historyImageKey
import com.sharesafe.app.ui.navigation.sharedImage
import com.sharesafe.app.ui.theme.AppShape
import com.sharesafe.app.ui.theme.AppTheme
import com.sharesafe.app.ui.theme.Spacing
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
                // The name is the brandmark: brand typeface, ink colour.
                title = { Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall) },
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
                top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.Section),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "hero") {
                Hero(
                    glow = vm.budget.tier != DeviceTier.LOW,
                    onPick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                )
            }
            if (model != ModelState.NOT_SUPPORTED && model != ModelState.READY) {
                item(key = "model") { ModelCard(model, vm::prepareModels) }
            }
            if (history.isNotEmpty()) {
                item(key = "recent") {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SectionLabel(stringResource(R.string.home_recent), Modifier.weight(1f))
                            // Offset by the button's own inner padding so its text lines up with the right edge.
                            TextButton(onClick = onHistory, modifier = Modifier.offset(x = 12.dp)) { Text(stringResource(R.string.home_see_all)) }
                        }
                        RecentRow(history.take(10), onHistoryItem)
                    }
                }
            }
            item(key = "steps") { StepsStrip() }
        }
    }
}

/**
 * The focal point: an ink panel on the paper page (the redaction desk), with the stamped-document
 * mark, one short line and the one main action in mint. A soft glow sits behind the mark (not behind
 * the text); it is skipped on low-RAM phones.
 */
@Composable
private fun Hero(glow: Boolean, onPick: () -> Unit) {
    val x = AppTheme.colors
    val touch = remember { MutableInteractionSource() }
    Box(
        Modifier
            .fillMaxWidth()
            .clip(AppShape.Hero)
            .background(x.heroPanel)
            .padding(Spacing.Hero),
    ) {
        Column {
            Text(stringResource(R.string.home_hero_title), style = MaterialTheme.typography.headlineMedium, color = x.onHeroPanel)
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.home_hero_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = x.onHeroPanelVariant,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(12.dp))
                DocIllustration(
                    DocArt.STAMPED,
                    Modifier
                        .size(72.dp)
                        .then(
                            // The glow sits behind the mark only; the hero's clip keeps it inside.
                            if (glow) Modifier.drawBehind {
                                val r = 110.dp.toPx()
                                drawCircle(Brush.radialGradient(listOf(x.glow.copy(alpha = 0.22f), Color.Transparent), center, r), r, center)
                            } else Modifier,
                        ),
                    tiltDegrees = 6f,
                    paperColor = x.onHeroPanel,
                )
            }
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = onPick,
                interactionSource = touch,
                colors = ButtonDefaults.buttonColors(containerColor = x.heroAction, contentColor = x.onHeroAction),
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).pressScale(rememberPressScale(touch)),
            ) {
                Icon(AppIcons.Photo, null, Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.home_choose_screenshots), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

/** The share-menu route in three pictures and a few words each (onboarding explains it fully). */
@Composable
private fun StepsStrip() {
    Column {
        SectionLabel(stringResource(R.string.home_steps_title))
        Spacer(Modifier.height(12.dp))
        Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(
                DocArt.SHARE to R.string.home_step_share,
                DocArt.SCAN to R.string.home_step_pick,
                DocArt.STAMPED to R.string.home_step_send,
            ).forEach { (art, label) ->
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(MaterialTheme.shapes.large)
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(vertical = 16.dp, horizontal = 8.dp)
                        .semantics(mergeDescendants = true) {},
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    DocIllustration(art, Modifier.size(48.dp))
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

/** Shown only while the address model is not ready. A secondary action, so tonal, not primary. */
@Composable
private fun ModelCard(state: ModelState, onPrepare: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.large) {
        Row(Modifier.padding(horizontal = Spacing.Card, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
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
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            Spacer(Modifier.width(16.dp))
            if (state == ModelState.DOWNLOADING) CircularProgressIndicator(Modifier.size(28.dp))
            else FilledTonalButton(onClick = onPrepare) {
                Text(stringResource(if (state == ModelState.NOT_DOWNLOADED) R.string.action_download else R.string.action_retry))
            }
        }
    }
}

@Composable
private fun RecentRow(entries: List<HistoryEntity>, onOpen: (Long) -> Unit) {
    val loader = rememberThumbnailLoader()
    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 8.dp)) {
        items(entries, key = { it.id }) { e ->
            val thumb by produceState<ImageBitmap?>(null, e.maskedImagePath) {
                value = withContext(Dispatchers.IO) { loader(e.maskedImagePath)?.asImageBitmap() }
            }
            val total = HistoryRepository.decodeCounts(e.counts).values.sum()
            val touch = remember { MutableInteractionSource() }
            Column(
                Modifier
                    .width(104.dp)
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
                Text(
                    pluralStringResource(R.plurals.home_recent_hidden, total, total), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}
