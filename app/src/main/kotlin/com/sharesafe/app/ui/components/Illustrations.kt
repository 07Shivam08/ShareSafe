package com.sharesafe.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import com.sharesafe.app.ui.theme.AppTheme

/** What the little document shows. One visual language for the whole app: paper, lines, ink bars. */
enum class DocArt { SHARE, SCAN, STAMPED }

/**
 * ShareSafe's own illustration: a sheet of paper with lines of text, in one of three states
 * (being shared in, being scanned, details stamped out). Drawn from theme colours, so it follows
 * light and dark; decorative only (no semantics).
 */
@Composable
fun DocIllustration(
    art: DocArt,
    modifier: Modifier = Modifier,
    tiltDegrees: Float = 0f,
    paperColor: Color = AppTheme.colors.paper,
) {
    val c = MaterialTheme.colorScheme
    val x = AppTheme.colors
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        // Paper: 72% of the width, portrait, centred.
        val pw = w * 0.72f
        val ph = minOf(h * 0.9f, pw * 1.3f)
        val paper = Rect(Offset((w - pw) / 2f, (h - ph) / 2f), Size(pw, ph))
        val r = CornerRadius(pw * 0.08f)
        val line = pw * 0.07f
        rotate(tiltDegrees, paper.center) {
            drawRoundRect(paperColor, paper.topLeft, paper.size, r)
            drawRoundRect(c.outlineVariant, paper.topLeft, paper.size, r, style = Stroke(width = line * 0.35f))
            // Five lines of "text", of varied length.
            val left = paper.left + pw * 0.16f
            val lengths = floatArrayOf(0.62f, 0.5f, 0.68f, 0.44f, 0.56f)
            val gap = ph * 0.15f
            val top = paper.top + ph * 0.2f
            lengths.forEachIndexed { i, len ->
                val y = top + i * gap
                drawLine(c.outlineVariant, Offset(left, y), Offset(left + pw * len, y), strokeWidth = line, cap = StrokeCap.Round)
                if (art == DocArt.STAMPED && (i == 1 || i == 3)) {
                    // Ink bars over two of the lines: details stamped out.
                    drawRoundRect(
                        x.ink, Offset(left - line * 0.4f, y - line * 1.1f), Size(pw * len + line * 0.8f, line * 2.2f),
                        CornerRadius(line * 0.3f),
                    )
                }
            }
            if (art == DocArt.SCAN) {
                drawScanLine(
                    Rect(paper.left, paper.top, paper.right, paper.bottom), position = 0.52f, color = x.scan,
                    glowPx = ph * 0.14f, linePx = line * 0.45f,
                )
            }
        }
        if (art == DocArt.SHARE) {
            // A share badge arriving at the corner of the sheet.
            val rad = pw * 0.24f
            val centre = Offset(paper.right - rad * 0.3f, paper.bottom - rad * 0.3f)
            drawCircle(c.primary, rad, centre)
            val a = rad * 0.42f
            val arrow = Path().apply {
                moveTo(centre.x - a, centre.y + a); lineTo(centre.x + a, centre.y - a)
                moveTo(centre.x - a * 0.1f, centre.y - a); lineTo(centre.x + a, centre.y - a); lineTo(centre.x + a, centre.y + a * 0.1f)
            }
            drawPath(arrow, c.onPrimary, style = Stroke(width = line * 0.6f, cap = StrokeCap.Round))
        }
    }
}
