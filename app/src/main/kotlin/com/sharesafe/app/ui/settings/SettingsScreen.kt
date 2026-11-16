package com.sharesafe.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sharesafe.app.BuildConfig
import com.sharesafe.app.data.ml.ModelState
import com.sharesafe.app.domain.MaskStyle
import com.sharesafe.app.domain.detectors.Region
import com.sharesafe.app.domain.model.Category
import com.sharesafe.app.ui.AppViewModel
import com.sharesafe.app.ui.components.AppIcons
import com.sharesafe.app.ui.components.CategoryDot
import com.sharesafe.app.ui.components.Chevron
import com.sharesafe.app.ui.components.ListRow
import com.sharesafe.app.ui.components.RowDivider
import com.sharesafe.app.ui.components.SectionCard
import com.sharesafe.app.ui.components.StatusPill
import com.sharesafe.app.ui.components.rememberWindowInfo
import com.sharesafe.app.ui.theme.Spacing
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
        val gutter = rememberWindowInfo().gutter
        LazyColumn(
            contentPadding = PaddingValues(
                start = gutter, end = gutter,
                top = padding.calculateTopPadding() + 4.dp, bottom = padding.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.Section),
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                SectionCard("Region packs", "Turn on the ID and bank formats you deal with. More than one is fine.") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 4.dp, bottom = 10.dp),
                    ) {
                        Region.entries.forEach { r ->
                            val on = r in s.regions
                            FilterChip(
                                selected = on,
                                onClick = { vm.setRegion(r, !on) },
                                label = { Text(r.label) },
                                leadingIcon = if (on) ({ Icon(AppIcons.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }) else null,
                            )
                        }
                    }
                }
            }
            item {
                SectionCard("Hide automatically", "You can still show or hide anything on the review screen.") {
                    val cats = Category.entries.filter { it != Category.OTHER }
                    cats.forEachIndexed { i, c ->
                        if (i > 0) RowDivider(indented = true)
                        ListRow(
                            title = c.label,
                            hint = categoryHint(c),
                            leading = { CategoryDot(c.color()) },
                            onClick = { vm.setCategory(c, c !in s.enabledCategories) },
                            trailing = { Switch(checked = c in s.enabledCategories, onCheckedChange = { vm.setCategory(c, it) }) },
                        )
                    }
                    RowDivider(indented = true)
                    ListRow(
                        title = "Tracking numbers",
                        hint = "Parcel and shipment tracking IDs",
                        reserveLeading = true,
                        onClick = { vm.setMaskTracking(!s.maskTracking) },
                        trailing = { Switch(checked = s.maskTracking, onCheckedChange = vm::setMaskTracking) },
                    )
                    RowDivider(indented = true)
                    ListRow(
                        title = "Money amounts",
                        hint = "Balances and transaction amounts",
                        reserveLeading = true,
                        onClick = { vm.setMaskAmounts(!s.maskAmounts) },
                        trailing = { Switch(checked = s.maskAmounts, onCheckedChange = vm::setMaskAmounts) },
                    )
                }
            }
            item {
                SectionCard("Mask style", "Always a solid fill: blurred text can sometimes be recovered.") {
                    MaskStyle.entries.forEachIndexed { i, m ->
                        if (i > 0) RowDivider()
                        val selected = s.maskStyle == m
                        ListRow(
                            title = m.label,
                            hint = maskHint(m),
                            modifier = Modifier.selectable(selected = selected, role = Role.RadioButton, onClick = { vm.setMaskStyle(m) }),
                            trailing = { RadioButton(selected = selected, onClick = null) },
                        )
                    }
                }
            }
            item {
                SectionCard("Privacy") {
                    ListRow(
                        title = "Keep history",
                        hint = "Saves the masked copy only, never the original",
                        onClick = { vm.setHistory(!s.historyEnabled) },
                        trailing = { Switch(checked = s.historyEnabled, onCheckedChange = vm::setHistory) },
                    )
                    RowDivider()
                    ListRow(
                        title = "Clear history",
                        hint = "Delete every saved masked copy from this phone",
                        onClick = { confirmClear = true },
                        trailing = { Chevron() },
                    )
                }
            }
            if (!BuildConfig.AIRGAPPED) {
                item {
                    SectionCard("Offline models", "Downloads once, then works without internet.") {
                        ListRow(
                            title = "Address model",
                            hint = when (model) {
                                ModelState.READY -> "Ready: addresses are detected"
                                ModelState.DOWNLOADING -> "Downloading…"
                                ModelState.FAILED -> "Download failed. Check your connection."
                                else -> "Needed to find street addresses"
                            },
                            trailing = {
                                when (model) {
                                    ModelState.READY -> StatusPill("Ready", positive = true)
                                    ModelState.DOWNLOADING -> StatusPill("Downloading")
                                    else -> FilledTonalButton(onClick = vm::prepareModels) {
                                        Text(if (model == ModelState.FAILED) "Retry" else "Download")
                                    }
                                }
                            },
                        )
                    }
                }
            }
            item {
                SectionCard("Developer") {
                    ListRow(
                        title = "Detection details",
                        hint = "Show the last 4 characters of what was found in each box's details",
                        onClick = { vm.setShowDetails(!s.showDetails) },
                        trailing = { Switch(checked = s.showDetails, onCheckedChange = vm::setShowDetails) },
                    )
                    RowDivider()
                    ListRow(
                        title = "Benchmark",
                        hint = "Run the labelled test set and export a CSV",
                        onClick = onBenchmark,
                        trailing = { Chevron() },
                    )
                    RowDivider()
                    val gib = vm.specs.totalRamBytes / (1024.0 * 1024 * 1024)
                    val mode = when (vm.budget.tier.name) { "LOW" -> "Light"; "MID" -> "Balanced"; else -> "Full-speed" }
                    ListRow(
                        title = String.format(Locale.US, "This phone: %.1f GB RAM", gib),
                        hint = buildString {
                            append("$mode mode · ${vm.budget.mlParallelism} ML model")
                            if (vm.budget.mlParallelism != 1) append('s')
                            append(" at a time\nVersion ${BuildConfig.VERSION_NAME}")
                            if (BuildConfig.AIRGAPPED) append(" · no internet permission")
                        },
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

private fun maskHint(m: MaskStyle) = when (m) {
    MaskStyle.BLACK -> "Plain black boxes"
    MaskStyle.BRAND -> "ShareSafe teal boxes, easy to spot as redacted"
    MaskStyle.LABELLED -> "Black boxes that say what was hidden, like \"CARD\""
}
