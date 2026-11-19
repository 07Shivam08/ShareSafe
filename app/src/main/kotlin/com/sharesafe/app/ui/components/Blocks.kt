package com.sharesafe.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sharesafe.app.R
import com.sharesafe.app.ui.theme.Spacing

/*
 * Shared building blocks so each kind of text always looks the same everywhere:
 *   SectionCard title  → labelLarge, onSurfaceVariant  (what this group is; the accent stays for actions)
 *   ListRow title      → titleSmall, onSurface         (one setting / action)
 *   ListRow hint       → bodySmall, onSurfaceVariant   (explains the row)
 *   StatusPill         → labelMedium on a tonal pill   (a state, not a button)
 *   NoticeBanner       → icon + bodySmall on a tinted box (a message from the app)
 */

/** A titled group on one tonal step. The title is a quiet section label, never accent-coloured. */
@Composable
fun SectionCard(
    title: String,
    description: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.large,
        modifier = modifier.fillMaxWidth(),
    ) {
        // Rows add 10dp of their own below, so 16 top / 8 bottom looks even.
        Column(Modifier.padding(start = Spacing.Card, end = Spacing.Card, top = 16.dp, bottom = 8.dp)) {
            SectionLabel(title)
            if (description != null) {
                Text(
                    description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Spacer(Modifier.size(8.dp))
            content()
        }
    }
}

/**
 * One row of a list: optional leading slot (fixed width so titles line up), title + hint, trailing slot.
 * Rows are at least 56 dp tall and the whole row is the touch target.
 */
@Composable
fun ListRow(
    title: String,
    hint: String? = null,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    reserveLeading: Boolean = false,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val lead = leading != null || reserveLeading
        Column(Modifier.weight(1f)) {
            // The dot sits on the title's line (not the middle of the row), and the hint starts under the title.
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (lead) Box(Modifier.width(Spacing.DotLead), contentAlignment = Alignment.CenterStart) { leading?.invoke() }
                Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            }
            if (hint != null) {
                Text(
                    hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp, start = if (lead) Spacing.DotLead else 0.dp),
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(16.dp))
            trailing()
        }
    }
}

/** Sentence-case label naming a section: quiet, so the content and the main action lead. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)
}

/** Trailing ">" for rows that open something; nudged right so the glyph's edge lines up with switches. */
@Composable
fun Chevron() {
    Icon(AppIcons.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.offset(x = 6.dp))
}

/** Thin line between rows, indented to the text when the rows have a leading dot. */
@Composable
fun RowDivider(indented: Boolean = false) {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
        modifier = if (indented) Modifier.padding(start = Spacing.DotLead) else Modifier,
    )
}

/** Small coloured dot used for detection categories. */
@Composable
fun CategoryDot(color: Color, size: Int = 10) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(color))
}

/** A state such as "Ready" or "Not downloaded". Not clickable, so it must not look like a button. */
@Composable
fun StatusPill(text: String, positive: Boolean = false) {
    val c = MaterialTheme.colorScheme
    Surface(
        color = if (positive) c.primaryContainer else c.surfaceContainerHighest,
        contentColor = if (positive) c.onPrimaryContainer else c.onSurfaceVariant,
        shape = CircleShape,
    ) {
        Text(text, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
    }
}

/** A message from the app (info, not an action), visually separate from the content around it. */
@Composable
fun NoticeBanner(text: String, modifier: Modifier = Modifier, icon: ImageVector = AppIcons.Info, onClose: (() -> Unit)? = null) {
    val c = MaterialTheme.colorScheme
    Surface(color = c.secondaryContainer, contentColor = c.onSecondaryContainer, shape = MaterialTheme.shapes.small, modifier = modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(start = 12.dp, end = if (onClose != null) 0.dp else 12.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = if (onClose != null) Alignment.CenterVertically else Alignment.Top,
        ) {
            Icon(icon, null, Modifier.padding(top = 1.dp).size(16.dp))
            Spacer(Modifier.width(10.dp))
            Text(text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            if (onClose != null) {
                IconButton(onClick = onClose, modifier = Modifier.size(40.dp)) { Icon(AppIcons.Close, stringResource(R.string.cd_close_notice), Modifier.size(18.dp)) }
            }
        }
    }
}

/** A bullet list whose wrapped lines stay aligned with the first line's text (hanging indent). */
@Composable
fun BulletText(text: String, modifier: Modifier = Modifier) {
    Row(modifier) {
        Text("•", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(14.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    }
}
