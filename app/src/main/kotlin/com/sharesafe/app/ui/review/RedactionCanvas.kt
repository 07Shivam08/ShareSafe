package com.sharesafe.app.ui.review

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.sharesafe.app.domain.MaskGeometry
import com.sharesafe.app.domain.model.Detection
import com.sharesafe.app.domain.model.Pt
import com.sharesafe.app.domain.model.Quad
import com.sharesafe.app.ui.theme.color
import kotlin.math.max
import kotlin.math.min

/**
 * One image with its detection boxes, drawn in a single Canvas (cheap to recompose).
 * - pinch to zoom, two-finger pan (one-finger swipes go to the pager when not zoomed);
 * - tap a box to mask/unmask, long-press for details;
 * - in draw mode, drag to add a manual box.
 * All coordinates handed back are full-size image pixels.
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
    onZoomChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var dragStart by remember { mutableStateOf<Offset?>(null) }
    var dragEnd by remember { mutableStateOf<Offset?>(null) }
    val latestDetections by rememberUpdatedState(detections)
    val density = LocalDensity.current
    val stroke = with(density) { 2f * this.density }
    val dash = remember(stroke) { PathEffect.dashPathEffect(floatArrayOf(stroke * 4, stroke * 3)) }

    BoxWithConstraints(modifier) {
        val boxW = constraints.maxWidth.toFloat()
        val boxH = constraints.maxHeight.toFloat()
        val fit = if (imageWidth > 0 && imageHeight > 0) min(boxW / imageWidth, boxH / imageHeight) else 1f
        val fitOffset = Offset((boxW - imageWidth * fit) / 2f, (boxH - imageHeight * fit) / 2f)
        val center = Offset(boxW / 2f, boxH / 2f)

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

        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(imageWidth, imageHeight, drawMode, boxW, boxH) {
                    if (drawMode) return@pointerInput
                    detectTapGestures(
                        onTap = { p -> hit(p)?.let(onTap) },
                        onLongPress = { p -> hit(p)?.let(onLongPress) },
                        onDoubleTap = {
                            zoom = if (zoom > 1.01f) 1f else 2.5f
                            pan = Offset.Zero
                            onZoomChanged(zoom > 1.01f)
                        },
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
                                val z = event.calculateZoom()
                                val p = event.calculatePan()
                                val c = event.calculateCentroid()
                                val newZoom = (zoom * z).coerceIn(1f, 6f)
                                // Keep the point under the fingers steady while zooming.
                                val k = newZoom / zoom
                                val anchored = (pan - (c - center)) * k + (c - center) + p
                                zoom = newZoom
                                pan = if (newZoom <= 1.01f) Offset.Zero else clampPan(newZoom, anchored)
                                onZoomChanged(zoom > 1.01f)
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }
                .pointerInput(drawMode, imageWidth, imageHeight, boxW, boxH) {
                    if (!drawMode) return@pointerInput
                    detectDragGestures(
                        onDragStart = { dragStart = it; dragEnd = it },
                        onDrag = { change, _ -> change.consume(); dragEnd = change.position },
                        onDragEnd = {
                            val a = dragStart; val b = dragEnd
                            if (a != null && b != null) {
                                val p1 = screenToImage(a); val p2 = screenToImage(b)
                                val l = min(p1.x, p2.x).coerceIn(0f, imageWidth.toFloat())
                                val r = max(p1.x, p2.x).coerceIn(0f, imageWidth.toFloat())
                                val t = min(p1.y, p2.y).coerceIn(0f, imageHeight.toFloat())
                                val btm = max(p1.y, p2.y).coerceIn(0f, imageHeight.toFloat())
                                if (r - l > 4 && btm - t > 4) onDraw(Quad(Pt(l, t), Pt(r, t), Pt(r, btm), Pt(l, btm)))
                            }
                            dragStart = null; dragEnd = null
                        },
                        onDragCancel = { dragStart = null; dragEnd = null },
                    )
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
                for (d in detections) {
                    val c = d.category.color()
                    for (raw in d.quads) {
                        // Same padded shape the renderer paints, so the preview matches the output.
                        val q = MaskGeometry.paddedQuad(raw)
                        val path = Path().apply {
                            val pts = q.points.map { Offset(fitOffset.x + it.x * fit, fitOffset.y + it.y * fit) }
                            moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) }; close()
                        }
                        if (d.masked) {
                            drawPath(path, Color.Black.copy(alpha = 0.92f))
                            drawPath(path, c, style = Stroke(width = w))
                        } else {
                            drawPath(path, c.copy(alpha = 0.12f))
                            drawPath(path, c, style = Stroke(width = w, pathEffect = dash))
                        }
                    }
                }
            }
            val a = dragStart; val b = dragEnd
            if (a != null && b != null) {
                val tl = Offset(min(a.x, b.x), min(a.y, b.y))
                val size = Size(kotlin.math.abs(a.x - b.x), kotlin.math.abs(a.y - b.y))
                drawRect(Color.Black.copy(alpha = 0.6f), tl, size)
                drawRect(Color.White, tl, size, style = Stroke(width = stroke))
            }
        }
    }
}
