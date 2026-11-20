package com.sharesafe.app.data.image

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import com.sharesafe.app.domain.MaskPatterns
import com.sharesafe.app.domain.MaskStyle
import com.sharesafe.app.domain.model.Quad
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random

/**
 * One mask to paint: its padded [quad] in the canvas's own coordinates, the [label] for the
 * labelled style, the pattern [seed] (from the mask's position, see [MaskPatterns.seedFor]) and
 * the [surround] colour sampled outside it (Frosted and Erase).
 */
class MaskSpec(val quad: Quad, val label: String, val seed: Int, val surround: Int?)

/**
 * Paints every mask style. The same code draws the review preview and the shared image, so what
 * you see is what gets sent.
 *
 * Every style first covers the whole mask with hard-edged (non anti-aliased) paint, so no pixel of
 * the hidden text survives at the edges; patterns are drawn on top of that cover. One instance per
 * thread: the paints are reused.
 */
class MaskPainter {
    private val cover = Paint().apply { isAntiAlias = false; style = Paint.Style.FILL }
    private val soft = Paint(Paint.ANTI_ALIAS_FLAG)
    private val marker = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = INK
    }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    private val path = Path()
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.5f }

    /** -1 for light colours (go darker), +1 for dark ones (go lighter). */
    private fun awayFrom(c: Int): Float {
        val lum = 0.3f * ((c shr 16) and 0xFF) + 0.59f * ((c shr 8) and 0xFF) + 0.11f * (c and 0xFF)
        return if (lum > 128f) -1f else 1f
    }

    fun paint(canvas: Canvas, m: MaskSpec, style: MaskStyle) {
        val q = m.quad
        path.reset()
        path.moveTo(q.tl.x, q.tl.y); path.lineTo(q.tr.x, q.tr.y); path.lineTo(q.br.x, q.br.y); path.lineTo(q.bl.x, q.bl.y); path.close()
        val b = q.bounds
        val rotated = abs(q.tl.y - q.tr.y) > 2f
        val base = when (style) {
            MaskStyle.BRAND -> BRAND_COLOR
            MaskStyle.MOSAIC -> MOSAIC_BASE
            MaskStyle.MARKER -> INK
            MaskStyle.ERASE -> m.surround ?: FALLBACK_SURROUND
            // A frosted patch reads as glass over the page: a step darker on light pages, lighter on dark.
            MaskStyle.FROSTED -> (m.surround ?: FALLBACK_SURROUND).let { MaskPatterns.shade(it, FROST_STEP * awayFrom(it)) }
            MaskStyle.BLACK, MaskStyle.LABELLED -> Color.BLACK
        }
        // 1) Cover everything, hard-edged. Rotated quads also get their axis-aligned bounds, so
        //    no sliver of text is left between the slanted edge and the pattern on top.
        cover.color = base
        canvas.drawPath(path, cover)
        if (rotated) canvas.drawRect(b.left, b.top, b.right, b.bottom, cover)

        // 2) The style's look, on top of the cover and inside its bounds.
        when (style) {
            MaskStyle.LABELLED -> {
                text.textSize = (b.height * 0.55f).coerceIn(8f, 64f)
                if (text.measureText(m.label) < b.width * 0.92f) {
                    val y = b.top + b.height / 2f - (text.descent() + text.ascent()) / 2f
                    canvas.drawText(m.label, b.left + b.width / 2f, y, text)
                }
            }
            MaskStyle.MOSAIC -> {
                for (t in MaskPatterns.mosaic(b, m.seed)) {
                    cover.color = Color.rgb(t.grey, t.grey, (t.grey + 6).coerceAtMost(255))
                    canvas.drawRect(t.left, t.top, t.right, t.bottom, cover)
                }
            }
            MaskStyle.FROSTED -> {
                val save = canvas.save()
                canvas.clipRect(b.left, b.top, b.right, b.bottom)
                for (blob in MaskPatterns.frostBlobs(b, m.seed)) {
                    val c = MaskPatterns.shade(base, blob.shade * FROST_SPOTS)
                    soft.shader = RadialGradient(
                        blob.cx, blob.cy, blob.radius, c, c and 0x00FFFFFF, Shader.TileMode.CLAMP,
                    )
                    canvas.drawCircle(blob.cx, blob.cy, blob.radius, soft)
                }
                soft.shader = null
                canvas.restoreToCount(save)
                // A faint edge, so the patch reads as frosted glass rather than a smudge.
                edge.color = MaskPatterns.shade(base, 0.2f * awayFrom(base))
                canvas.drawPath(path, edge)
            }
            MaskStyle.MARKER -> drawMarker(canvas, q, m.seed)
            MaskStyle.BLACK, MaskStyle.BRAND, MaskStyle.ERASE -> Unit
        }
    }

    /** A hand-drawn marker look: rounded edges around the cover plus two slightly wobbly strokes. */
    private fun drawMarker(canvas: Canvas, q: Quad, seed: Int) {
        val h = q.height
        // Rounds the corners outward like a felt tip; kept narrow so it doesn't touch neighbouring words.
        marker.strokeWidth = h * 0.24f
        canvas.drawPath(path, marker)
        // Unit vectors along the text and across it.
        val ax = q.tr.x - q.tl.x
        val ay = q.tr.y - q.tl.y
        val len = hypot(ax, ay).coerceAtLeast(1f)
        val ux = ax / len
        val uy = ay / len
        val vx = -uy
        val vy = ux
        val cx0 = (q.tl.x + q.bl.x) / 2f
        val cy0 = (q.tl.y + q.bl.y) / 2f
        val cx1 = (q.tr.x + q.br.x) / 2f
        val cy1 = (q.tr.y + q.br.y) / 2f
        val rnd = Random(seed)
        marker.strokeWidth = h * 0.36f
        for (side in floatArrayOf(-0.2f, 0.2f)) {
            val o0 = h * (side + (rnd.nextFloat() - 0.5f) * 0.1f)
            val o1 = h * (side + (rnd.nextFloat() - 0.5f) * 0.1f)
            val ext = h * 0.08f
            canvas.drawLine(
                cx0 + vx * o0 - ux * ext, cy0 + vy * o0 - uy * ext,
                cx1 + vx * o1 + ux * ext, cy1 + vy * o1 + uy * ext,
                marker,
            )
        }
    }

    companion object {
        const val BRAND_COLOR = 0xFF0F5C4D.toInt()
        private const val INK = 0xFF141414.toInt()
        private const val MOSAIC_BASE = 0xFF828286.toInt()
        private const val FROST_STEP = 0.14f
        private const val FROST_SPOTS = 0.3f
        /** Used for Frosted / Erase when no colour around the mask could be read. */
        private const val FALLBACK_SURROUND = 0xFFE6E4DE.toInt()
    }
}
