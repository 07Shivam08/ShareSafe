package com.sharesafe.app.data.pipeline

import android.graphics.Bitmap
import android.os.SystemClock
import com.sharesafe.app.data.image.ImageInfo
import com.sharesafe.app.data.image.ImageStore
import com.sharesafe.app.data.ml.MlEngines
import com.sharesafe.app.data.ml.VisualHit
import com.sharesafe.app.domain.DetectionMerger
import com.sharesafe.app.domain.Policy
import com.sharesafe.app.domain.RedactionSettings
import com.sharesafe.app.domain.bench.StageTimings
import com.sharesafe.app.domain.detectors.DetectorRegistry
import com.sharesafe.app.domain.detectors.EntityGate
import com.sharesafe.app.domain.model.Category
import com.sharesafe.app.domain.model.Confidence
import com.sharesafe.app.domain.model.Detection
import com.sharesafe.app.domain.model.DetectionSource
import com.sharesafe.app.domain.model.OcrBlock
import com.sharesafe.app.domain.model.OcrPage
import com.sharesafe.app.domain.model.Quad
import com.sharesafe.app.domain.perf.DeviceTier
import com.sharesafe.app.domain.perf.PerformanceBudget
import com.sharesafe.app.domain.text.TextIndex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

data class AnalysisResult(
    val info: ImageInfo,
    val detections: List<Detection>,
    val timings: StageTimings,
    /** OCR lines (text + box). Used only by the debug benchmark log to explain misses. */
    val lines: List<Pair<String, com.sharesafe.app.domain.model.Box>> = emptyList(),
    /** Every OCR word box, so a box drawn by hand can snap to whole words. */
    val words: List<com.sharesafe.app.domain.model.Box> = emptyList(),
)

enum class Stage(val label: String) {
    DECODING("Opening image…"),
    READING_TEXT("Reading text…"),
    CHECKING("Checking numbers…"),
    LOOKING("Looking for faces and codes…"),
    DONE("Done"),
}

/**
 * PRD pipeline: decode → OCR → [entities + checksum detectors] ∥ [faces + QR] → merge → policy.
 *
 * Low-RAM behaviour: the number of ML models running at once comes from [PerformanceBudget]
 * (one at a time on 4 GB phones), the detection bitmap is recycled as soon as the models are done,
 * and very tall screenshots are analysed in strips instead of one shrunken image.
 */
@Singleton
class RedactionPipeline @Inject constructor(
    private val images: ImageStore,
    private val ml: MlEngines,
    private val budget: PerformanceBudget,
) {
    private val ids = AtomicLong()

    suspend fun analyze(
        file: File,
        settings: RedactionSettings,
        onStage: (Stage) -> Unit = {},
    ): AnalysisResult = withContext(Dispatchers.Default) {
        val t0 = SystemClock.elapsedRealtime()
        onStage(Stage.DECODING)
        val info = images.info(file) ?: error("This file isn't an image ShareSafe can read")
        val gate = Semaphore(budget.mlParallelism)
        // Faces are off by default; on 4 GB phones skip the model entirely unless the user wants faces.
        val runFaces = Category.FACE in settings.enabledCategories || budget.tier != DeviceTier.LOW

        val blocks = ArrayList<OcrBlock>()
        val visual = ArrayList<VisualHit>()
        var decodeMs = 0L; var ocrMs = 0L; var visualMs = 0L

        suspend fun analyseBitmap(bmp: Bitmap, scale: Float, dy: Float) = coroutineScope {
            onStage(Stage.READING_TEXT)
            val ocr = async { gate.withPermit { timed { ml.ocr.recognize(bmp, scale, 0f, dy) } } }
            val codes = async { gate.withPermit { timed { ml.barcodes.detect(bmp, scale, 0f, dy) } } }
            val faces = if (runFaces) async { gate.withPermit { timed { ml.faces.detect(bmp, scale, 0f, dy) } } } else null
            val (o, oMs) = ocr.await()
            onStage(Stage.LOOKING)
            val (c, cMs) = codes.await()
            val f = faces?.await()
            blocks += o; visual += c; f?.let { visual += it.first }
            ocrMs += oMs; visualMs += cMs + (f?.second ?: 0)
        }

        val strips = images.tallStrips(info)
        if (strips == null) {
            val (decoded, dMs) = timed { images.decodeForDetection(file, info) }
            decodeMs += dMs
            decoded ?: error("Could not decode image")
            try { analyseBitmap(decoded.bitmap, decoded.toFullScale, 0f) } finally { decoded.bitmap.recycle() }
        } else {
            for (r in strips) {
                val (bmp, dMs) = timed { images.decodeRegion(file, r) }
                decodeMs += dMs
                bmp ?: continue
                try { analyseBitmap(bmp, 1f, r.top.toFloat()) } finally { bmp.recycle() }
            }
        }

        onStage(Stage.CHECKING)
        val page = OcrPage(if (strips == null) blocks else dedupeStripOverlap(blocks), info.width, info.height)
        val index = TextIndex(page)

        val (entityDetections, entityMs) = timed {
            ml.entities.annotate(index.text).mapNotNull { span ->
                if (!EntityGate.keep(index, span.start, span.end, span.type)) return@mapNotNull null
                val quads = index.quadsFor(span.start, span.end)
                if (quads.isEmpty()) null else Detection(
                    id = nextId(), type = span.type, quads = quads,
                    reasons = listOf("${span.type.label} · ML Kit entity extraction"),
                    sources = setOf(DetectionSource.ML_ENTITY), confidence = Confidence.MEDIUM,
                    text = index.text.substring(span.start, span.end),
                )
            }
        }
        val (textDetections, detectorsMs) = timed {
            DetectorRegistry.runAll(index, settings.regions).mapNotNull { m ->
                val quads = index.quadsFor(m.start, m.end)
                if (quads.isEmpty()) null else Detection(
                    id = nextId(), type = m.type, quads = quads, reasons = listOf(m.reason),
                    sources = setOf(m.source), confidence = m.confidence,
                    text = index.text.substring(m.start, m.end),
                )
            }
        }
        val visualDetections = visual.map {
            Detection(
                id = nextId(), type = it.type, quads = listOf(it.quad), reasons = listOf(it.reason),
                sources = setOf(if (it.type == com.sharesafe.app.domain.model.SensitiveType.FACE) DetectionSource.ML_FACE else DetectionSource.ML_BARCODE),
                confidence = Confidence.HIGH,
            )
        }

        val merged = DetectionMerger.merge(textDetections + entityDetections + visualDetections)
        val final = Policy.apply(merged, settings)
        onStage(Stage.DONE)
        AnalysisResult(
            info = info,
            detections = final,
            timings = StageTimings(
                decodeMs = decodeMs, ocrMs = ocrMs, entityMs = entityMs, detectorsMs = detectorsMs,
                visualMs = visualMs, totalMs = SystemClock.elapsedRealtime() - t0,
            ),
            lines = index.lines.map { it.text to it.bounds },
            words = index.wordBoxes,
        )
    }

    /** Lines read twice in the overlap between strips: keep the first copy. */
    private fun dedupeStripOverlap(blocks: List<OcrBlock>): List<OcrBlock> {
        val kept = ArrayList<Pair<String, Quad>>()
        return blocks.mapNotNull { b ->
            val lines = b.lines.filter { line ->
                val key = line.words.joinToString(" ") { it.text }
                val box = line.words.map { it.quad.bounds }.reduceOrNull { a, c -> a.union(c) } ?: return@filter false
                val dup = kept.any { (k, q) -> k == key && q.bounds.iou(box) > 0.5f }
                if (!dup) kept += key to box.toQuad()
                !dup
            }
            if (lines.isEmpty()) null else OcrBlock(lines)
        }
    }

    fun newManualDetection(quad: Quad) = Detection(
        id = nextId(), type = com.sharesafe.app.domain.model.SensitiveType.MANUAL, quads = listOf(quad),
        reasons = listOf("Drawn by you"), sources = setOf(DetectionSource.MANUAL), confidence = Confidence.HIGH,
    )

    private fun nextId() = "d${ids.incrementAndGet()}"

    private inline fun <T> timed(block: () -> T): Pair<T, Long> {
        val s = SystemClock.elapsedRealtime()
        val r = block()
        return r to (SystemClock.elapsedRealtime() - s)
    }
}
