package com.sharesafe.app.ui.settings

import androidx.annotation.StringRes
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
import androidx.compose.ui.platform.LocalHapticFeedback
import com.sharesafe.app.ui.components.toggle
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sharesafe.app.BuildConfig
import com.sharesafe.app.R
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
import com.sharesafe.app.ui.components.labelRes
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
    val haptics = LocalHapticFeedback.current
    /** Every switch and chip in Settings gives the same on/off haptic. */
    fun flip(on: Boolean): Boolean {
        haptics.toggle(on)
        return on
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(AppIcons.Back, stringResource(R.string.cd_back)) } },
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
                SectionCard(stringResource(R.string.settings_regions_title), stringResource(R.string.settings_regions_hint)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 4.dp, bottom = 10.dp),
                    ) {
                        Region.entries.forEach { r ->
                            val on = r in s.regions
                            FilterChip(
                                selected = on,
                                onClick = { vm.setRegion(r, flip(!on)) },
                                label = { Text(stringResource(r.labelRes())) },
                                leadingIcon = if (on) ({ Icon(AppIcons.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }) else null,
                            )
                        }
                    }
                }
            }
            item {
                SectionCard(stringResource(R.string.settings_auto_title), stringResource(R.string.settings_auto_hint)) {
                    val cats = Category.entries.filter { it != Category.OTHER }
                    cats.forEachIndexed { i, c ->
                        if (i > 0) RowDivider(indented = true)
                        ListRow(
                            title = stringResource(c.labelRes()),
                            hint = categoryHint(c)?.let { stringResource(it) },
                            leading = { CategoryDot(c.color()) },
                            onClick = { vm.setCategory(c, flip(c !in s.enabledCategories)) },
                            trailing = { Switch(checked = c in s.enabledCategories, onCheckedChange = { vm.setCategory(c, flip(it)) }) },
                        )
                    }
                    RowDivider(indented = true)
                    ListRow(
                        title = stringResource(R.string.settings_tracking_title),
                        hint = stringResource(R.string.settings_tracking_hint),
                        reserveLeading = true,
                        onClick = { vm.setMaskTracking(flip(!s.maskTracking)) },
                        trailing = { Switch(checked = s.maskTracking, onCheckedChange = { vm.setMaskTracking(flip(it)) }) },
                    )
                    RowDivider(indented = true)
                    ListRow(
                        title = stringResource(R.string.settings_references_title),
                        hint = stringResource(R.string.settings_references_hint),
                        reserveLeading = true,
                        onClick = { vm.setMaskReferences(flip(!s.maskReferences)) },
                        trailing = { Switch(checked = s.maskReferences, onCheckedChange = { vm.setMaskReferences(flip(it)) }) },
                    )
                    RowDivider(indented = true)
                    ListRow(
                        title = stringResource(R.string.settings_amounts_title),
                        hint = stringResource(R.string.settings_amounts_hint),
                        reserveLeading = true,
                        onClick = { vm.setMaskAmounts(flip(!s.maskAmounts)) },
                        trailing = { Switch(checked = s.maskAmounts, onCheckedChange = { vm.setMaskAmounts(flip(it)) }) },
                    )
                }
            }
            item {
                SectionCard(stringResource(R.string.settings_mask_title), stringResource(R.string.settings_mask_hint)) {
                    MaskStyle.entries.forEachIndexed { i, m ->
                        if (i > 0) RowDivider()
                        val selected = s.maskStyle == m
                        ListRow(
                            title = stringResource(m.labelRes()),
                            hint = stringResource(maskHint(m)),
                            modifier = Modifier.selectable(selected = selected, role = Role.RadioButton, onClick = { vm.setMaskStyle(m) }),
                            trailing = { RadioButton(selected = selected, onClick = null) },
                        )
                    }
                }
            }
            item {
                SectionCard(stringResource(R.string.settings_privacy_title)) {
                    ListRow(
                        title = stringResource(R.string.settings_keep_history_title),
                        hint = stringResource(R.string.settings_keep_history_hint),
                        onClick = { vm.setHistory(flip(!s.historyEnabled)) },
                        trailing = { Switch(checked = s.historyEnabled, onCheckedChange = { vm.setHistory(flip(it)) }) },
                    )
                    RowDivider()
                    ListRow(
                        title = stringResource(R.string.settings_clear_history_title),
                        hint = stringResource(R.string.settings_clear_history_hint),
                        onClick = { confirmClear = true },
                        trailing = { Chevron() },
                    )
                }
            }
            if (!BuildConfig.AIRGAPPED) {
                item {
                    SectionCard(stringResource(R.string.model_section_title), stringResource(R.string.model_section_hint)) {
                        ListRow(
                            title = stringResource(R.string.model_row_title),
                            hint = stringResource(
                                when (model) {
                                    ModelState.READY -> R.string.model_row_ready
                                    ModelState.DOWNLOADING -> R.string.model_row_downloading
                                    ModelState.OFFLINE -> R.string.model_row_offline
                                    ModelState.FAILED -> R.string.model_row_failed
                                    else -> R.string.model_row_idle
                                },
                            ),
                            trailing = {
                                when (model) {
                                    ModelState.READY -> StatusPill(stringResource(R.string.model_ready), positive = true)
                                    ModelState.DOWNLOADING -> StatusPill(stringResource(R.string.model_downloading))
                                    else -> FilledTonalButton(onClick = vm::prepareModels) {
                                        Text(stringResource(if (model == ModelState.NOT_DOWNLOADED) R.string.action_download else R.string.action_retry))
                                    }
                                }
                            },
                        )
                    }
                }
            }
            item {
                SectionCard(stringResource(R.string.settings_developer_title)) {
                    ListRow(
                        title = stringResource(R.string.settings_details_title),
                        hint = stringResource(R.string.settings_details_hint),
                        onClick = { vm.setShowDetails(flip(!s.showDetails)) },
                        trailing = { Switch(checked = s.showDetails, onCheckedChange = { vm.setShowDetails(flip(it)) }) },
                    )
                    RowDivider()
                    ListRow(
                        title = stringResource(R.string.settings_benchmark_title),
                        hint = stringResource(R.string.settings_benchmark_hint),
                        onClick = onBenchmark,
                        trailing = { Chevron() },
                    )
                    RowDivider()
                    val gib = vm.specs.totalRamBytes / (1024.0 * 1024 * 1024)
                    val mode = stringResource(
                        when (vm.budget.tier.name) {
                            "LOW" -> R.string.settings_phone_mode_low
                            "MID" -> R.string.settings_phone_mode_mid
                            else -> R.string.settings_phone_mode_high
                        },
                    )
                    val parallel = vm.budget.mlParallelism
                    ListRow(
                        title = stringResource(R.string.settings_phone_title, String.format(Locale.US, "%.1f", gib)),
                        hint = stringResource(
                            if (BuildConfig.AIRGAPPED) R.string.settings_phone_hint_airgapped else R.string.settings_phone_hint,
                            mode,
                            pluralStringResource(R.plurals.settings_phone_parallelism, parallel, parallel),
                            BuildConfig.VERSION_NAME,
                        ),
                    )
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.settings_clear_dialog_title)) },
            text = { Text(stringResource(R.string.settings_clear_dialog_body)) },
            confirmButton = { TextButton(onClick = { vm.clearHistory(); confirmClear = false }) { Text(stringResource(R.string.action_clear)) } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@StringRes
private fun categoryHint(c: Category): Int? = when (c) {
    Category.CARD -> R.string.settings_hint_card
    Category.ACCOUNT -> R.string.settings_hint_account
    Category.ID -> R.string.settings_hint_id
    Category.NAME -> R.string.settings_hint_name
    Category.OTP -> R.string.settings_hint_otp
    Category.CONTACT -> R.string.settings_hint_contact
    Category.ADDRESS -> R.string.settings_hint_address
    Category.FACE -> R.string.settings_hint_face
    Category.QR -> R.string.settings_hint_qr
    Category.OTHER -> null
}

@StringRes
private fun maskHint(m: MaskStyle): Int = when (m) {
    MaskStyle.BLACK -> R.string.settings_mask_hint_black
    MaskStyle.BRAND -> R.string.settings_mask_hint_brand
    MaskStyle.LABELLED -> R.string.settings_mask_hint_labelled
    MaskStyle.MOSAIC -> R.string.settings_mask_hint_mosaic
    MaskStyle.FROSTED -> R.string.settings_mask_hint_frosted
    MaskStyle.MARKER -> R.string.settings_mask_hint_marker
    MaskStyle.ERASE -> R.string.settings_mask_hint_erase
}
