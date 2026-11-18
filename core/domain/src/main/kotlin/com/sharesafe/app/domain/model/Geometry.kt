package com.sharesafe.app.domain.model

import kotlin.math.max
import kotlin.math.min

data class Pt(val x: Float, val y: Float) {
    operator fun plus(o: Pt) = Pt(x + o.x, y + o.y)
    operator fun minus(o: Pt) = Pt(x - o.x, y - o.y)
    operator fun times(f: Float) = Pt(x * f, y * f)
}

/** Axis-aligned rectangle in image pixels. */
data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width get() = right - left
    val height get() = bottom - top
    val area get() = if (width <= 0f || height <= 0f) 0f else width * height
    val isEmpty get() = width <= 0f || height <= 0f

    fun intersect(o: Box): Box? {
        val l = max(left, o.left); val t = max(top, o.top)
        val r = min(right, o.right); val b = min(bottom, o.bottom)
        return if (r > l && b > t) Box(l, t, r, b) else null
    }

    fun intersectionArea(o: Box): Float = intersect(o)?.area ?: 0f

    fun union(o: Box) = Box(min(left, o.left), min(top, o.top), max(right, o.right), max(bottom, o.bottom))

    fun iou(o: Box): Float {
        val i = intersectionArea(o)
        val u = area + o.area - i
        return if (u <= 0f) 0f else i / u
    }

    /** Share of THIS box covered by [o] (0..1). */
    fun coveredBy(o: Box): Float = if (area <= 0f) 0f else intersectionArea(o) / area

    fun padded(p: Float) = Box(left - p, top - p, right + p, bottom + p)

    fun scaled(s: Float) = Box(left * s, top * s, right * s, bottom * s)

    fun clampTo(w: Float, h: Float) = Box(left.coerceIn(0f, w), top.coerceIn(0f, h), right.coerceIn(0f, w), bottom.coerceIn(0f, h))

    fun contains(p: Pt) = p.x in left..right && p.y in top..bottom

    fun toQuad() = Quad(Pt(left, top), Pt(right, top), Pt(right, bottom), Pt(left, bottom))

    companion object {
        fun of(points: List<Pt>): Box = Box(
            points.minOf { it.x }, points.minOf { it.y }, points.maxOf { it.x }, points.maxOf { it.y },
        )
    }
}

/**
 * Four corners in reading order: top-left, top-right, bottom-right, bottom-left.
 * Text in photos can be rotated, so masks are painted as this polygon, not just its bounding box.
 */
data class Quad(val tl: Pt, val tr: Pt, val br: Pt, val bl: Pt) {
    val points get() = listOf(tl, tr, br, bl)
    val bounds get() = Box.of(points)

    /**
     * Sub-quad between fractions [from] and [to] (0..1) along the reading direction.
     * Used to cut one word's box down to the characters a regex matched.
     */
    fun slice(from: Float, to: Float): Quad {
        val f = from.coerceIn(0f, 1f); val t = to.coerceIn(f, 1f)
        fun lerp(a: Pt, b: Pt, k: Float) = a + (b - a) * k
        return Quad(lerp(tl, tr, f), lerp(tl, tr, t), lerp(bl, br, t), lerp(bl, br, f))
    }

    /** Grows the quad outward by [p] pixels on every side (approximate for rotated quads). */
    fun padded(p: Float): Quad {
        val cx = points.sumOf { it.x.toDouble() }.toFloat() / 4f
        val cy = points.sumOf { it.y.toDouble() }.toFloat() / 4f
        fun push(pt: Pt): Pt {
            val dx = pt.x - cx; val dy = pt.y - cy
            val len = kotlin.math.sqrt(dx * dx + dy * dy)
            if (len == 0f) return pt
            // Move each corner diagonally so each edge moves out by about p.
            val k = p * 1.4142135f / len
            return Pt(pt.x + dx * k, pt.y + dy * k)
        }
        return Quad(push(tl), push(tr), push(br), push(bl))
    }

    /**
     * Grows the quad by [along] pixels in the reading direction (both ends) and [across] pixels
     * perpendicular to it, so a rotated word grows along its own axes.
     */
    fun padded(along: Float, across: Float): Quad {
        fun unit(a: Pt, b: Pt): Pt {
            val d = b - a
            val len = kotlin.math.sqrt(d.x * d.x + d.y * d.y)
            return if (len == 0f) Pt(0f, 0f) else d * (1f / len)
        }
        val u = unit(tl, tr) * along
        val v = unit(tl, bl) * across
        return Quad(tl - u - v, tr + u - v, br + u + v, bl - u + v)
    }

    /** Text height: distance between the top and bottom edge (not the axis-aligned bounds). */
    val height: Float
        get() {
            val d = bl - tl
            return kotlin.math.sqrt(d.x * d.x + d.y * d.y)
        }

    fun scaled(s: Float) = Quad(tl * s, tr * s, br * s, bl * s)

    companion object {
        /** Joins quads of words on one line into one quad (first word's left edge → last word's right edge). */
        fun span(first: Quad, last: Quad) = Quad(first.tl, last.tr, last.br, first.bl)
    }
}
