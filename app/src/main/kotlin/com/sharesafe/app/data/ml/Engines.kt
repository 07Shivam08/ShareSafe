package com.sharesafe.app.data.ml

import android.graphics.Bitmap
import android.graphics.Point
import android.graphics.Rect
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetector
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.sharesafe.app.domain.model.OcrBlock
import com.sharesafe.app.domain.model.OcrLine
import com.sharesafe.app.domain.model.OcrPage
import com.sharesafe.app.domain.model.OcrWord
import com.sharesafe.app.domain.model.Pt
import com.sharesafe.app.domain.model.Quad
import com.sharesafe.app.domain.model.SensitiveType
import kotlinx.coroutines.tasks.await
import java.io.Closeable
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Holds one ML Kit client lazily and lets the app drop it under memory pressure.
 * A client is never closed while a call is running on it.
 */
abstract class LazyClient<T : Closeable> {
    private var client: T? = null
    private val inUse = AtomicInteger(0)
    private var releaseRequested = false

    protected abstract fun create(): T

    protected suspend fun <R> use(block: suspend (T) -> R): R {
        val c = synchronized(this) {
            inUse.incrementAndGet()
            releaseRequested = false
            client ?: create().also { client = it }
        }
        try {
            return block(c)
        } finally {
            synchronized(this) {
                if (inUse.decrementAndGet() == 0 && releaseRequested) closeNow()
            }
        }
    }

    fun release() = synchronized(this) {
        if (inUse.get() == 0) closeNow() else releaseRequested = true
    }

    private fun closeNow() {
        runCatching { client?.close() }
        client = null
        releaseRequested = false
    }
}

private fun cornersToQuad(points: Array<Point>?, box: Rect?, scale: Float, dx: Float, dy: Float): Quad? {
    if (points != null && points.size == 4) {
        val p = points.map { Pt(it.x * scale + dx, it.y * scale + dy) }
        return Quad(p[0], p[1], p[2], p[3])
    }
    box ?: return null
    return Quad(
        Pt(box.left * scale + dx, box.top * scale + dy), Pt(box.right * scale + dx, box.top * scale + dy),
        Pt(box.right * scale + dx, box.bottom * scale + dy), Pt(box.left * scale + dx, box.bottom * scale + dy),
    )
}

/**
 * ML Kit Text Recognition v2, bundled Latin model (works offline from first launch, no Play services).
 * [scale]/[dx]/[dy] map the analysed bitmap back to full-size image pixels.
 */
@Singleton
class OcrEngine @Inject constructor() : LazyClient<TextRecognizer>() {
    override fun create(): TextRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    suspend fun recognize(bitmap: Bitmap, scale: Float, dx: Float = 0f, dy: Float = 0f): List<OcrBlock> = use { c ->
        val text = c.process(InputImage.fromBitmap(bitmap, 0)).await()
        text.textBlocks.map { block ->
            OcrBlock(
                block.lines.map { line ->
                    OcrLine(
                        line.elements.mapNotNull { el ->
                            cornersToQuad(el.cornerPoints, el.boundingBox, scale, dx, dy)?.let { OcrWord(el.text, it) }
                        },
                    )
                },
            )
        }
    }

    companion object {
        fun page(blocks: List<OcrBlock>, w: Int, h: Int) = OcrPage(blocks, w, h)
    }
}

data class VisualHit(val type: SensitiveType, val quad: Quad, val reason: String)

@Singleton
class FaceEngine @Inject constructor() : LazyClient<FaceDetector>() {
    override fun create(): FaceDetector = FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_NONE)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_NONE)
            .setMinFaceSize(0.04f) // chat profile photos are small
            .build(),
    )

    suspend fun detect(bitmap: Bitmap, scale: Float, dx: Float = 0f, dy: Float = 0f): List<VisualHit> = use { c ->
        c.process(InputImage.fromBitmap(bitmap, 0)).await().mapNotNull { face ->
            cornersToQuad(null, face.boundingBox, scale, dx, dy)?.let { VisualHit(SensitiveType.FACE, it, "Face · ML Kit face detection") }
        }
    }
}

@Singleton
class BarcodeEngine @Inject constructor() : LazyClient<BarcodeScanner>() {
    override fun create(): BarcodeScanner = BarcodeScanning.getClient(
        BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS).build(),
    )

    suspend fun detect(bitmap: Bitmap, scale: Float, dx: Float = 0f, dy: Float = 0f): List<VisualHit> = use { c ->
        c.process(InputImage.fromBitmap(bitmap, 0)).await().mapNotNull { b ->
            val quad = cornersToQuad(b.cornerPoints, b.boundingBox, scale, dx, dy) ?: return@mapNotNull null
            val raw = b.rawValue.orEmpty()
            when {
                isPaymentCode(raw) -> VisualHit(SensitiveType.PAYMENT_QR, quad, "Payment code · ${paymentKind(raw)} (always masked)")
                b.format == Barcode.FORMAT_QR_CODE || b.format == Barcode.FORMAT_AZTEC || b.format == Barcode.FORMAT_DATA_MATRIX ->
                    VisualHit(SensitiveType.QR_CODE, quad, "QR code · ML Kit barcode scanning")
                else -> VisualHit(SensitiveType.BARCODE, quad, "Barcode · ML Kit barcode scanning")
            }
        }
    }

    companion object {
        fun isPaymentCode(raw: String): Boolean {
            val r = raw.trim().lowercase()
            return r.startsWith("upi://") || r.startsWith("upi:") ||
                r.startsWith("bcd\n") || r.startsWith("bcd\r\n") || // EPC / SEPA credit transfer QR
                r.startsWith("bitcoin:") || r.startsWith("ethereum:") || r.startsWith("lightning:") ||
                r.contains("paypal.me/") || r.startsWith("https://qr.paytm") || r.contains("pay?pa=")
        }

        fun paymentKind(raw: String): String {
            val r = raw.trim().lowercase()
            return when {
                r.startsWith("upi") || r.contains("pay?pa=") -> "UPI"
                r.startsWith("bcd") -> "SEPA / EPC"
                r.startsWith("bitcoin") || r.startsWith("ethereum") || r.startsWith("lightning") -> "crypto"
                else -> "payment link"
            }
        }
    }
}

/** Text-span result from ML Kit Entity Extraction, as offsets into the text we passed in. */
data class EntitySpan(val start: Int, val end: Int, val type: SensitiveType)

/**
 * The optional address model is Google's free ML Kit entity model. The app downloads it by itself;
 * the user never picks or supplies a model.
 */
enum class ModelState {
    NOT_SUPPORTED, NOT_DOWNLOADED, DOWNLOADING, READY,
    /** No internet right now; the app retries by itself when the phone is back online. */
    OFFLINE,
    FAILED,
}

/** Implemented per flavour: real ML Kit in "standard", a no-op in "airgapped". */
interface EntityEngine {
    val supported: Boolean
    suspend fun isReady(): Boolean
    /** Downloads the model if needed. Returns READY, OFFLINE or FAILED. */
    suspend fun prepare(): ModelState
    /** Returns empty if the model isn't ready; never downloads during analysis. */
    suspend fun annotate(text: String): List<EntitySpan>
    fun release()
}

@Singleton
class MlEngines @Inject constructor(
    val ocr: OcrEngine,
    val faces: FaceEngine,
    val barcodes: BarcodeEngine,
    val entities: EntityEngine,
) {
    fun releaseAll() {
        ocr.release(); faces.release(); barcodes.release(); entities.release()
    }
}
