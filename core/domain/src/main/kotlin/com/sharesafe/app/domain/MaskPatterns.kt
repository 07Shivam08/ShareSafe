package com.sharesafe.app.domain

import com.sharesafe.app.domain.model.Box
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Geometry and colours for the decorative mask styles (Safe mosaic, Frosted, Erase).
 *
 * Safety rule: nothing here depends on the pixels inside a mask. Real pixelation and blur keep
 * enough of the hidden text to read it back (Unredacter, UnPixel), so these styles only *look*
 * like that. Their patterns come from a seed (the mask's position in the list, never its content);
 * the only thing read from the image is the colour of a thin ring strictly outside the mask.
 */
object MaskPatterns {

    const val MOSAIC_MIN = 70
    const val MOSAIC_MAX = 190

    /** One mosaic square: pixel rectangle and its grey level. */
    data class Tile(val left: Float, val top: Float, val right: Float, val bottom: Float, val grey: Int)

    /** One soft spot of the frosted look; [shade] -1 (darker) .. 1 (lighter) than the base colour. */
    data class Blob(val cx: Float, val cy: Float, val radius: Float, val shade: Float)

    /**
     * The seed for a mask's pattern: from its position only (which the image shows anyway), never
     * from what it hides. A seed derived from the hidden text would let someone test guesses
     * (every phone number, say) against the pattern.
     */
    fun seedFor(imageBounds: Box): Int =
        (imageBounds.left.toInt() * 73856093) xor (imageBounds.top.toInt() * 19349663) xor (imageBounds.width.toInt() * 83492791)

    /** Squares covering [b] exactly, a third of the text height each (at least 3 px), random greys. */
    fun mosaic(b: Box, seed: Int): List<Tile> {
        val size = max(3f, b.height / 3f)
        val rnd = Random(seed)
        val out = ArrayList<Tile>()
        var y = b.top
        while (y < b.bottom) {
            var x = b.left
            val y2 = min(y + size, b.bottom)
            while (x < b.right) {
                val x2 = min(x + size, b.right)
                out += Tile(x, y, x2, y2, rnd.nextInt(MOSAIC_MIN, MOSAIC_MAX + 1))
                x = x2
            }
            y = y2
        }
        return out
    }

    /** Soft spots for the frosted look, centred inside [b]; roughly two per text-height of width. */
    fun frostBlobs(b: Box, seed: Int): List<Blob> {
        val h = max(b.height, 1f)
        val rnd = Random(seed)
        val count = (b.width / h * 2f).roundToInt().coerceIn(4, 80)
        return List(count) {
            Blob(
                cx = b.left + rnd.nextFloat() * b.width,
                cy = b.top + rnd.nextFloat() * b.height,
                radius = h * (0.35f + rnd.nextFloat() * 0.35f),
                shade = rnd.nextFloat() * 2f - 1f,
            )
        }
    }

    /**
     * Pixels of a thin ring just outside [b]: a gap of 15% of the height (at least 2 px) keeps it
     * off anti-aliased text edges. Clipped to the image; never inside the mask.
     */
    fun ringPoints(b: Box, imageW: Int, imageH: Int): List<Pair<Int, Int>> {
        val gap = max(2f, b.height * 0.15f)
        val l = (b.left - gap).toInt() - 1
        val t = (b.top - gap).toInt() - 1
        val r = (b.right + gap).toInt() + 1
        val btm = (b.bottom + gap).toInt() + 1
        val perimeter = 2 * ((r - l) + (btm - t))
        val step = max(1, perimeter / RING_SAMPLES)
        val out = ArrayList<Pair<Int, Int>>(RING_SAMPLES + 8)
        fun add(x: Int, y: Int) {
            if (x !in 0 until imageW || y !in 0 until imageH) return
            if (x >= b.left && x <= b.right && y >= b.top && y <= b.bottom) return
            out += x to y
        }
        for (x in l..r step step) { add(x, t); add(x, btm) }
        for (y in t..btm step step) { add(l, y); add(r, y) }
        return out
    }

    /**
     * The background colour around [b]: the per-channel median of the ring, so a few pixels of
     * neighbouring text do not tint it. Null when the ring lies entirely outside the image.
     */
    fun surroundColor(b: Box, imageW: Int, imageH: Int, pixel: (Int, Int) -> Int): Int? {
        val pts = ringPoints(b, imageW, imageH)
        if (pts.isEmpty()) return null
        val rs = IntArray(pts.size)
        val gs = IntArray(pts.size)
        val bs = IntArray(pts.size)
        pts.forEachIndexed { i, (x, y) ->
            val c = pixel(x, y)
            rs[i] = (c shr 16) and 0xFF
            gs[i] = (c shr 8) and 0xFF
            bs[i] = c and 0xFF
        }
        rs.sort(); gs.sort(); bs.sort()
        val m = pts.size / 2
        return (0xFF shl 24) or (rs[m] shl 16) or (gs[m] shl 8) or bs[m]
    }

    /** [argb] moved toward white (amount > 0) or black (amount < 0); alpha unchanged. */
    fun shade(argb: Int, amount: Float): Int {
        val a = amount.coerceIn(-1f, 1f)
        fun ch(v: Int) = if (a >= 0) (v + (255 - v) * a).roundToInt() else (v * (1 + a)).roundToInt()
        val r = ch((argb shr 16) and 0xFF)
        val g = ch((argb shr 8) and 0xFF)
        val bl = ch(argb and 0xFF)
        return (argb and 0xFF000000.toInt()) or (r shl 16) or (g shl 8) or bl
    }

    private const val RING_SAMPLES = 96
}
