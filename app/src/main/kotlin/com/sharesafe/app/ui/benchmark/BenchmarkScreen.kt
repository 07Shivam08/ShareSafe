package com.sharesafe.app.ui.benchmark

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import com.sharesafe.app.ui.components.CategoryDot
import com.sharesafe.app.ui.components.NoticeBanner
import com.sharesafe.app.ui.components.RowDivider
import com.sharesafe.app.ui.components.SectionCard
import com.sharesafe.app.ui.components.rememberWindowInfo
import com.sharesafe.app.ui.theme.Spacing
import com.sharesafe.app.ui.theme.color
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.sharesafe.app.benchmark.BenchmarkRunner
import com.sharesafe.app.domain.bench.Summary
import com.sharesafe.app.ui.components.AppIcons
import com.sharesafe.app.ui.theme.MonoNumbers
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

data class BenchmarkUi(
    val running: Boolean = false,
    val progress: BenchmarkRunner.Progress? = null,
    val report: BenchmarkRunner.Report? = null,
    val message: String? = null,
)

@HiltViewModel
class BenchmarkViewModel @Inject constructor(private val runner: BenchmarkRunner) : ViewModel() {
    private val _ui = MutableStateFlow(BenchmarkUi())
    val ui: StateFlow<BenchmarkUi> = _ui
    private var job: Job? = null

    val defaultDirPath: String get() = "${runner.privateDir.absolutePath}\nor ${runner.defaultDir.absolutePath}"

    fun run(tree: Uri?) {
        if (job?.isActive == true) return
        job = viewModelScope.launch {
            _ui.value = BenchmarkUi(running = true)
            runCatching { runner.run(tree) { p -> _ui.update { it.copy(progress = p) } } }
                .onSuccess { r -> _ui.update { it.copy(running = false, report = r, message = null) } }
                .onFailure { e -> _ui.update { it.copy(running = false, message = e.message ?: "Benchmark failed") } }
        }
    }

    fun export() {
        val r = _ui.value.report ?: return
        viewModelScope.launch {
            val msg = runCatching { "Saved to ${runner.exportCsv(r)}" }.getOrElse { "Export failed: ${it.message}" }
            _ui.update { it.copy(message = msg) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BenchmarkScreen(vm: BenchmarkViewModel, onBack: () -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> if (uri != null) vm.run(uri) }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Benchmark") }, navigationIcon = { IconButton(onClick = onBack) { Icon(AppIcons.Back, "Back") } })
        },
    ) { padding ->
        val gutter = rememberWindowInfo().gutter
        LazyColumn(
            contentPadding = PaddingValues(start = gutter, end = gutter, top = padding.calculateTopPadding() + 4.dp, bottom = padding.calculateBottomPadding() + 24.dp),
            verticalArrangement = Arrangement.spacedBy(Spacing.Section),
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                Column {
                    Text(
                        "Runs every labelled image (image + .json) through the full pipeline on this phone and reports " +
                            "recall, precision, leak rate and time per stage.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        "Default folders",
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                    )
                    // File paths look like code, so they can't be mistaken for the sentence above.
                    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            vm.defaultDirPath,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        )
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = { vm.run(null) }, enabled = !ui.running, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Run default") }
                    OutlinedButton(onClick = { folder.launch(null) }, enabled = !ui.running, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Choose folder") }
                }
            }
            ui.progress?.takeIf { ui.running }?.let { p ->
                item {
                    Column {
                        LinearProgressIndicator(progress = { if (p.total == 0) 0f else p.done.toFloat() / p.total }, modifier = Modifier.fillMaxWidth())
                        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                            Text(p.current, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, modifier = Modifier.weight(1f))
                            Text("${p.done} / ${p.total}", style = MaterialTheme.typography.labelMedium.merge(MonoNumbers))
                        }
                    }
                }
            }
            ui.message?.let { item { NoticeBanner(it) } }
            ui.report?.let { r ->
                item { SummaryCard("Tuning set (${r.tuning.images} images)", r.tuning) }
                item { SummaryCard("Held-out set (${r.holdout.images} images)", r.holdout) }
                item { Button(onClick = vm::export, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Export CSV to Downloads") } }
            }
        }
    }
}

@Composable
private fun SummaryCard(title: String, s: Summary) {
    fun pct(d: Double) = if (d.isNaN()) "–" else String.format(Locale.US, "%.1f%%", d * 100)
    SectionCard(title) {
        if (s.images == 0) { Text("No images", style = MaterialTheme.typography.bodyMedium); return@SectionCard }
        val t = s.avgTimings
        val rows = listOf(
            "Leak rate" to pct(s.leakRate),
            "Recall" to pct(s.recall),
            "Precision" to pct(s.precision),
            "False masks / image" to (if (s.falseMasksPerImage.isNaN()) "–" else String.format(Locale.US, "%.2f", s.falseMasksPerImage)),
            "Time / image" to "${t.totalMs} ms",
        )
        rows.forEach { (k, v) -> MetricRow(k, v) }
        Text(
            "OCR ${t.ocrMs} ms · entities ${t.entityMs} ms · rules ${t.detectorsMs} ms · faces/QR ${t.visualMs} ms",
            style = MaterialTheme.typography.bodySmall.merge(MonoNumbers), color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp),
        )

        // Small table: category | recall | precision, numbers right-aligned in fixed columns.
        Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 4.dp)) {
            Text("Category", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
            Text("Recall", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.End, modifier = Modifier.width(96.dp))
            Text("Precision", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.End, modifier = Modifier.width(96.dp))
        }
        RowDivider()
        s.perCategory.forEach { c ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                CategoryDot(c.category.color(), size = 8)
                Spacer(Modifier.width(8.dp))
                Text(c.category.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Column(Modifier.width(96.dp), horizontalAlignment = Alignment.End) {
                    Text(pct(c.recall), style = MaterialTheme.typography.bodyMedium.merge(MonoNumbers))
                    Text("${c.found}/${c.labels}", style = MaterialTheme.typography.bodySmall.merge(MonoNumbers), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column(Modifier.width(96.dp), horizontalAlignment = Alignment.End) {
                    Text(pct(c.precision), style = MaterialTheme.typography.bodyMedium.merge(MonoNumbers))
                    Text("${c.correctMasks}/${c.masks}", style = MaterialTheme.typography.bodySmall.merge(MonoNumbers), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun MetricRow(name: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.titleSmall.merge(MonoNumbers))
    }
}
