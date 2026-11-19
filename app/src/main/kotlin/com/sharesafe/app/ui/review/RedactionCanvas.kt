package com.sharesafe.app.ui.review

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.EaseOutBack
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.sharesafe.app.domain.ManualBox
import com.sharesafe.app.domain.MaskGeometry
import com.sharesafe.app.domain.model.Box
import com.sharesafe.app.domain.model.Detection
import com.sharesafe.app.domain.model.SensitiveType
import com.sharesafe.app.domain.model.Pt
import com.sharesafe.app.domain.model.Quad
import com.sharesafe.app.ui.components.drawScanLine
import com.sharesafe.app.ui.components.rememberSweep
import com.sharesafe.app.ui.theme.AppTheme
import com.sharesafe.app.ui.theme.LocalReducedMotion
import com.sharesafe.app.ui.theme.Motion
import com.sharesafe.app.ui.theme.color
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min

/**
 * One image with its detection boxes, drawn in a single Canvas (cheap to recompose).
 * - pinch to zoom, two-finger pan (one-finger swipes go to the pager when not zoomed);
 * - tap a box to mask/unmask, long-press for details;
 * - in draw mode: one finger drags a box (previewed already snapped to the words it touches),
 *   two fingers zoom/pan (and cancel a half-drawn box), tap a box you drew to remove it,
 *   double-tap to zoom in or out.
 * All coordinates handed back are full-size image pixels.
 *
 * Motion (sharesafe-ui brief): while [scanning], a scan line sweeps over the image (status);
 * [stampProgress] lands each box with a small overshoot (the signature moment, read in draw);
 * a box shown/hidden fades between solid and outline (feedback). [onTouch] fires on every finger
 * down, so the screen can skip the stamp-in to its end.
 */
@Composable
fun RedactionCanvas(
    image: ImageBitmap?,
    imageWidth: Int,
    imageHeight: Int,
    detections: List<Detection>,
    drawMode: Boolean,
    onTap: (Detection) -> Unit,
    onLongPress: (Detection) -> Unit,
    onDraw: (Quad) -> Unit,
    /** Draw mode: tapped a box the user drew. */
    onRemoveManual: (Detection) -> Unit,
    onZoomChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    /** OCR word boxes (image pixels), for the snapped draw preview. */
    words: List<Box> = emptyList(),
    scanning: Boolean = false,
    /** 0..1 landing progress per box, read in the draw phase; null = every box has landed. */
    stampProgress: ((Detection) -> Float)? = null,
    onTouch: () -> Unit = {},
) {
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var dragStart by remember { mutableStateOf<Offset?>(null) }
    var dragEnd by remember { mutableStateOf<Offset?>(null) }
    val latestDetections by rememberUpdatedState(detections)
    val latestWords by rememberUpdatedState(words)
    val density = LocalDensity.current
    val stroke = with(density) { 2f * this.density }
    val dash = remember(stroke) { PathEffect.dashPathEffect(floatArrayOf(stroke * 4, stroke * 3)) }
    val latestOnTouch by rememberUpdatedState(onTouch)
    val reduced = LocalReducedMotion.current
    val scanColor = AppTheme.colors.scan
    val glowPx = with(density) { 40f * this.density }
    // Status motion: composed only while scanning, so the loop stops by itself.
    val sweep = if (scanning && !reduced) rememberSweep() else null

    // Feedback: a box fades between hidden (1) and shown (0) instead of snapping. One effect for
    // all boxes; a new box starts at its target, so results arriving start no animations at all.
    val levels = remember { HashMap<String, Animatable<Float, AnimationVector1D>>() }
    LaunchedEffect(detections, reduced) {
        val ids = HashSet<String>(detections.size * 2)
        for (d in detections) {
            ids += d.id
            val target = if (d.masked) 1f else 0f
            val level = levels.getOrPut(d.id) { Animatable(target) }
            if (level.value != target) {
                if (reduced) level.snapTo(target) else launch { level.animateTo(target, Motion.effects()) }
            }
        }
        levels.keys.retainAll(ids)
    }

    BoxWithConstraints(modifier) {
        val boxW = constraints.maxWidth.toFloat()
        val boxH = constraints.maxHeight.toFloat()
        val fit = if (imageWidth > 0 && imageHeight > 0) min(boxW / imageWidth, boxH / imageHeight) else 1f
        val fitOffset = Offset((boxW - imageWidth * fit) / 2f, (boxH - imageHeight * fit) / 2f)
        val center = Offset(boxW / 2f, boxH / 2f)
        // Same padded shape the renderer paints, so the preview matches the output. Built once per
        // layout and result set; the draw pass below only reads them.
        val shapes = remember(detections, fit, fitOffset) {
            detections.map { d ->
                val parts = d.quads.map { raw ->
                    val pts = MaskGeometry.paddedQuad(raw).points.map { Offset(fitOffset.x + it.x * fit, fitOffset.y + it.y * fit) }
                    val path = Path().apply {
                        moveTo(pts[0].x, pts[0].y); for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y); close()
                    }
                    path to Offset(pts.sumOf { it.x.toDouble() }.toFloat() / pts.size, pts.sumOf { it.y.toDouble() }.toFloat() / pts.size)
                }
                MaskShape(d, d.category.color(), parts)
            }
        }

        fun screenToImage(p: Offset): Pt {
            val content = center + (p - center - pan) / zoom
            return Pt((content.x - fitOffset.x) / fit, (content.y - fitOffset.y) / fit)
        }

        fun hit(p: Offset): Detection? {
            val ip = screenToImage(p)
            val tol = 12f / (fit * zoom) // ~12 px finger slop, in image pixels
            return latestDetections
                .filter { d -> d.bounds.padded(tol).contains(ip) }
                .minByOrNull { it.bounds.area }
        }

        fun clampPan(z: Float, p: Offset): Offset {
            val maxX = max(0f, (imageWidth * fit * z - boxW) / 2f)
            val maxY = max(0f, (imageHeight * fit * z - boxH) / 2f)
            return Offset(p.x.coerceIn(-maxX, maxX), p.y.coerceIn(-maxY, maxY))
        }

        /** Zoom to [newZoom], keeping the image point under [c] (screen) where it is. */
        fun zoomAround(newZoom: Float, c: Offset, extraPan: Offset = Offset.Zero) {
            val k = newZoom / zoom
            val anchored = (pan - (c - center)) * k + (c - center) + extraPan
            zoom = newZoom
            pan = if (newZoom <= 1.01f) Offset.Zero else clampPan(newZoom, anchored)
            onZoomChanged(zoom > 1.01f)
        }

        /** The finger rectangle in image pixels, clamped to the image. */
        fun drawnBox(a: Offset, b: Offset): Box {
            val p1 = screenToImage(a)
            val p2 = screenToImage(b)
            return Box(
                min(p1.x, p2.x).coerceIn(0f, imageWidth.toFloat()), min(p1.y, p2.y).coerceIn(0f, imageHeight.toFloat()),
                max(p1.x, p2.x).coerceIn(0f, imageWidth.toFloat()), max(p1.y, p2.y).coerceIn(0f, imageHeight.toFloat()),
            )
        }

        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    // Sees every finger down without consuming it (the gestures below still run).
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        latestOnTouch()
                    }
                }
                .pointerInput(imageWidth, imageHeight, drawMode, boxW, boxH) {
                    if (drawMode) return@pointerInput
                    detectTapGestures(
                        onTap = { p -> hit(p)?.let(onTap) },
                        onLongPress = { p -> hit(p)?.let(onLongPress) },
                        onDoubleTap = { p -> zoomAround(if (zoom > 1.01f) 1f else DOUBLE_TAP_ZOOM, p) },
                    )
                }
                .pointerInput(imageWidth, imageHeight, boxW, boxH, drawMode) {
                    // Zoom/pan only for multi-touch or when already zoomed, so the pager keeps swipes.
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.count { it.pressed }
                            if (pressed >= 2 || (zoom > 1.01f && !drawMode)) {
                                // Keep the point under the fingers steady while zooming.
                                val newZoom = (zoom * event.calculateZoom()).coerceIn(1f, MAX_ZOOM)
                                zoomAround(newZoom, event.calculateCentroid(), event.calculatePan())
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }
                .pointerInput(drawMode, imageWidth, imageHeight, boxW, boxH) {
                    if (!drawMode) return@pointerInput
                    var lastTapAt = 0L
                    var lastTapPos = Offset.Zero
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var current = down.position
                        var drawing = false
                        var multiTouch = false
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.changes.count { it.pressed } >= 2) {
                                // A second finger means zoom/pan: drop the half-drawn box.
                                multiTouch = true
                                dragStart = null
                                dragEnd = null
                            }
                            val finger = event.changes.firstOrNull { it.id == down.id }
                            if (finger == null || !finger.pressed) break
                            if (multiTouch) continue
                            current = finger.position
                            if (!drawing && (current - down.position).getDistance() > viewConfiguration.touchSlop) drawing = true
                            if (drawing) {
                                finger.consume()
                                dragStart = down.position
                                dragEnd = current
                            }
                        }
                        dragStart = null
                        dragEnd = null
                        if (multiTouch) return@awaitEachGesture
                        if (drawing) {
                            val box = drawnBox(down.position, current)
                            if (box.width > 4 && box.height > 4) onDraw(box.toQuad())
                            return@awaitEachGesture
                        }
                        // A tap: double-tap zooms; a single tap on a box you drew removes it (Undo brings it back).
                        val doubleTap = down.uptimeMillis - lastTapAt < viewConfiguration.doubleTapTimeoutMillis &&
                            (down.position - lastTapPos).getDistance() < viewConfiguration.touchSlop * 4
                        if (doubleTap) {
                            lastTapAt = 0L
                            zoomAround(if (zoom > 1.01f) 1f else DOUBLE_TAP_ZOOM, down.position)
                        } else {
                            lastTapAt = down.uptimeMillis
                            lastTapPos = down.position
                            hit(down.position)?.takeIf { it.type == SensitiveType.MANUAL }?.let(onRemoveManual)
                        }
                    }
                },
        ) {
            withTransform({
                translate(pan.x, pan.y)
                scale(zoom, zoom, center)
            }) {
                if (image != null) {
                    drawImage(
                        image,
                        dstOffset = IntOffset(fitOffset.x.toInt(), fitOffset.y.toInt()),
                        dstSize = IntSize((imageWidth * fit).toInt(), (imageHeight * fit).toInt()),
                    )
                }
                val w = stroke / zoom
                for (shape in shapes) {
                    val d = shape.detection
                    val p = stampProgress?.invoke(d) ?: 1f
                    if (p <= 0f) continue
                    // Lands from 1.15x with a small overshoot, fading in over the first half.
                    val s = 1.15f - 0.15f * EaseOutBack.transform(p)
                    val appear = (p * 2f).coerceAtMost(1f)
                    val hidden = levels[d.id]?.value ?: if (d.masked) 1f else 0f
                    val c = shape.color
                    for ((path, pivot) in shape.parts) {
                        scale(s, pivot) {
                            if (hidden > 0f) {
                                drawPath(path, Color.Black.copy(alpha = 0.92f * hidden * appear))
                                drawPath(path, c.copy(alpha = hidden * appear), style = Stroke(width = w))
                            }
                            if (hidden < 1f) {
                                drawPath(path, c.copy(alpha = 0.12f * (1f - hidden) * appear))
                                drawPath(path, c.copy(alpha = (1f - hidden) * appear), style = Stroke(width = w, pathEffect = dash))
                            }
                        }
                    }
                }
                if (sweep != null) {
                    val area = Rect(fitOffset, Size(imageWidth * fit, imageHeight * fit))
                    drawScanLine(area, sweep.value, scanColor, glowPx / zoom, stroke / zoom)
                }
            }
            val a = dragStart
            val b = dragEnd
            if (a != null && b != null) {
                // What will really be hidden: the drawn box grown to whole words, with mask padding.
                val snapped = MaskGeometry.paddedQuad(ManualBox.snap(drawnBox(a, b), latestWords).toQuad()).bounds
                withTransform({
                    translate(pan.x, pan.y)
                    scale(zoom, zoom, center)
                }) {
                    val tl = Offset(fitOffset.x + snapped.left * fit, fitOffset.y + snapped.top * fit)
                    val size = Size(snapped.width * fit, snapped.height * fit)
                    drawRect(Color.Black.copy(alpha = 0.7f), tl, size)
                    drawRect(Color.White, tl, size, style = Stroke(width = stroke / zoom))
                }
                // The finger rectangle itself, thin and dashed.
                val tl = Offset(min(a.x, b.x), min(a.y, b.y))
                val size = Size(kotlin.math.abs(a.x - b.x), kotlin.math.abs(a.y - b.y))
                drawRect(Color.White.copy(alpha = 0.8f), tl, size, style = Stroke(width = stroke / 2, pathEffect = dash))
            }
        }
    }
}

/** A box's screen-space paths (one per quad) with the point each lands around. */
private class MaskShape(val detection: Detection, val color: Color, val parts: List<Pair<Path, Offset>>)

private const val MAX_ZOOM = 6f
private const val DOUBLE_TAP_ZOOM = 2.5f
