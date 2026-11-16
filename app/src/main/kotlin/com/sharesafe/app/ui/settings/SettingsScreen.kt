package com.sharesafe.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sharesafe.app.BuildConfig
import com.sharesafe.app.data.ml.ModelState
import com.sharesafe.app.domain.MaskStyle
import com.sharesafe.app.domain.detectors.Region
import com.sharesafe.app.domain.model.Category
import com.sharesafe.app.ui.AppViewModel
import com.sharesafe.app.ui.components.AppIcons
import com.sharesafe.app.ui.theme.color
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(vm: AppViewModel, onBack: () -> Unit, onBenchmark: () -> Unit) {
    val s = vm.settings.collectAsStateWithLifecycle().value ?: return
    val model by vm.modelState.collectAsStateWithLifecycle()
    var confirmClear by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(AppIcons.Back, "Back") } },
            )
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                Section("Region packs", "Turn on the ID and bank formats you deal with. More than one is fine.") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Region.entries.forEach { r ->
                            FilterChip(selected = r in s.regions, onClick = { vm.setRegion(r, r !in s.regions) }, label = { Text(r.label) })
                        }
                    }
                }
            }
            item {
                Section("Hide automatically", "Anything can still be shown or hidden on the review screen.") {
                    Category.entries.filter { it != Category.OTHER }.forEach { c ->
                        ToggleRow(
                            title = c.label,
                            subtitle = categoryHint(c),
                            checked = c in s.enabledCategories,
                            dot = c,
                            onChange = { vm.setCategory(c, it) },
                        )
                    }
                    ToggleRow("Tracking numbers", null, s.maskTracking, onChange = vm::setMaskTracking)
                    ToggleRow("Money amounts and balances", null, s.maskAmounts, onChange = vm::setMaskAmounts)
                }
            }
            item {
                Section("Mask style", "Always a solid fill: blurred text can sometimes be recovered.") {
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        MaskStyle.entries.forEachIndexed { i, m ->
                            SegmentedButton(
                                selected = s.maskStyle == m, onClick = { vm.setMaskStyle(m) },
                                shape = SegmentedButtonDefaults.itemShape(i, MaskStyle.entries.size),
                                label = { Text(m.label, maxLines = 1) },
                            )
                        }
                    }
                }
            }
            item {
                Section("Privacy", null) {
                    ToggleRow("Keep history", "Saves the masked copy only, never the original", s.historyEnabled, onChange = vm::setHistory)
                    TextButton(onClick = { confirmClear = true }) { Text("Clear history") }
                }
            }
            if (!BuildConfig.AIRGAPPED) {
                item {
                    Section("Offline models", "The address model downloads once, then works offline.") {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                when (model) {
                                    ModelState.READY -> "Ready"
                                    ModelState.DOWNLOADING -> "Downloading…"
                                    ModelState.FAILED -> "Download failed"
                                    else -> "Not downloaded yet"
                                },
                                modifier = Modifier.weight(1f),
                            )
                            if (model != ModelState.READY && model != ModelState.DOWNLOADING) {
                                TextButton(onClick = vm::prepareModels) { Text("Download") }
                            }
                        }
                    }
                }
            }
            item {
                Section("Developer", null) {
                    ToggleRow("Detection details", "Show the detected text (last 4 characters) in each box's details", s.showDetails, onChange = vm::setShowDetails)
                    Row(Modifier.fillMaxWidth().clickable(onClick = onBenchmark).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(AppIcons.Speed, null)
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Benchmark", style = MaterialTheme.typography.bodyLarge)
                            Text("Run the labelled test set, export CSV", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    HorizontalDivider()
                    val gib = vm.specs.totalRamBytes / (1024.0 * 1024 * 1024)
                    Text(
                        String.format(
                            Locale.US, "This phone: %.1f GB RAM · %s mode · %d ML model%s at a time\nVersion %s%s",
                            gib, vm.budget.tier.name.lowercase(), vm.budget.mlParallelism, if (vm.budget.mlParallelism == 1) "" else "s",
                            BuildConfig.VERSION_NAME, if (BuildConfig.AIRGAPPED) " · no internet permission" else "",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear history?") },
            text = { Text("All saved masked copies will be deleted from this phone.") },
            confirmButton = { TextButton(onClick = { vm.clearHistory(); confirmClear = false }) { Text("Clear") } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
    }
}

private fun categoryHint(c: Category) = when (c) {
    Category.CARD -> "Checked with the Luhn algorithm"
    Category.ACCOUNT -> "IBAN, routing, IFSC, UPI and labelled account numbers"
    Category.ID -> "SSN, Aadhaar, PAN, passport and ID numbers"
    Category.OTP -> "One-time codes near words like OTP or code"
    Category.CONTACT -> "Phone numbers and emails"
    Category.ADDRESS -> "Street addresses"
    Category.FACE -> "Off by default (chat profile photos)"
    Category.QR -> "Payment QR codes are always hidden"
    Category.OTHER -> null
}

@Composable
private fun Section(title: String, subtitle: String?, content: @Composable () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(20.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
            }
            Spacer(Modifier.size(12.dp))
            content()
        }
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String?, checked: Boolean, dot: Category? = null, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (dot != null) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(dot.color()))
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
