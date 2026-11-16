package com.sharesafe.app.ui.benchmark

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                Text(
                    "Runs every labelled image (image + .json) through the full pipeline on this phone and reports recall, " +
                        "precision, leak rate and time per stage. Default folders:\n${vm.defaultDirPath}",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = { vm.run(null) }, enabled = !ui.running) { Text("Run default folder") }
                    OutlinedButton(onClick = { folder.launch(null) }, enabled = !ui.running) { Text("Choose folder") }
                }
            }
            ui.progress?.takeIf { ui.running }?.let { p ->
                item {
                    Column {
                        LinearProgressIndicator(progress = { if (p.total == 0) 0f else p.done.toFloat() / p.total }, modifier = Modifier.fillMaxWidth())
                        Text("${p.done} / ${p.total}  ${p.current}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
            ui.message?.let { item { Text(it, color = MaterialTheme.colorScheme.primary) } }
            ui.report?.let { r ->
                item { SummaryCard("Tuning set (${r.tuning.images} images)", r.tuning) }
                item { SummaryCard("Held-out set (${r.holdout.images} images)", r.holdout) }
                item { Button(onClick = vm::export, modifier = Modifier.fillMaxWidth()) { Text("Export CSV to Downloads") } }
            }
        }
    }
}

@Composable
private fun SummaryCard(title: String, s: Summary) {
    fun pct(d: Double) = if (d.isNaN()) "–" else String.format(Locale.US, "%.1f%%", d * 100)
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(20.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (s.images == 0) { Text("No images"); return@Column }
            val rows = listOf(
                "Leak rate" to pct(s.leakRate),
                "Recall" to pct(s.recall),
                "Precision" to pct(s.precision),
                "False masks / image" to (if (s.falseMasksPerImage.isNaN()) "–" else String.format(Locale.US, "%.2f", s.falseMasksPerImage)),
                "Time / image" to "${s.avgTimings.totalMs} ms (OCR ${s.avgTimings.ocrMs}, entities ${s.avgTimings.entityMs}, rules ${s.avgTimings.detectorsMs}, faces/QR ${s.avgTimings.visualMs})",
            )
            rows.forEach { (k, v) ->
                Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    Text(k, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Text(v, style = MaterialTheme.typography.bodyMedium.merge(MonoNumbers))
                }
            }
            Text("Per category", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp))
            s.perCategory.forEach { c ->
                Text(
                    "${c.category.label}: recall ${pct(c.recall)} (${c.found}/${c.labels}) · precision ${pct(c.precision)} (${c.correctMasks}/${c.masks})",
                    style = MaterialTheme.typography.bodySmall.merge(MonoNumbers), modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}
