package com.sharesafe.app.data.image

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import com.sharesafe.app.domain.MaskGeometry
import com.sharesafe.app.domain.MaskStyle
import com.sharesafe.app.domain.model.Detection
import com.sharesafe.app.domain.png.PngStreamInspector
import com.sharesafe.app.domain.perf.PerformanceBudget
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.sqrt

/** Size of the image as the user sees it (EXIF rotation applied). */
data class ImageInfo(val width: Int, val height: Int, val rotation: Int, val flipped: Boolean, val mime: String?) {
    val pixels get() = width.toLong() * height
    val needsTransform get() = rotation != 0 || flipped
}

/** A decoded bitmap plus the factor that maps its pixels to full-size image pixels. */
class Decoded(val bitmap: Bitmap, val toFullScale: Float)

class OutputTooLargeException : Exception()
class MetadataFoundException : Exception("Output still contains metadata; not sharing it")

/**
 * All bitmap work. Memory rules for 4–6 GB phones:
 *  - originals are copied as bytes (never decoded) when they arrive;
 *  - detection/preview decodes are subsampled to the [PerformanceBudget];
 *  - the output is decoded ONCE as a mutable bitmap and masked in place (no second copy),
 *    then recycled straight after encoding.
 */
@Singleton
class ImageStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val budget: PerformanceBudget,
) {
    private val inDir get() = File(context.cacheDir, "in").apply { mkdirs() }
    private val outDir get() = File(context.cacheDir, "out").apply { mkdirs() }

    // ---------- intake ----------

    /** The share grant is temporary, so copy the bytes right away. Returns null if unreadable. */
    suspend fun copyToCache(uri: Uri): File? = withContext(Dispatchers.IO) {
        runCatching {
            val f = File(inDir, "orig_${System.nanoTime()}")
            context.contentResolver.openInputStream(uri)!!.use { input ->
                FileOutputStream(f).use { input.copyTo(it, 64 * 1024) }
            }
            if (f.length() == 0L) { f.delete(); null } else f
        }.getOrNull()
    }

    fun info(file: File): ImageInfo? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, o)
        if (o.outWidth <= 0 || o.outHeight <= 0) return null
        val (rot, flip) = orientation(file)
        val swap = rot == 90 || rot == 270
        return ImageInfo(
            width = if (swap) o.outHeight else o.outWidth,
            height = if (swap) o.outWidth else o.outHeight,
            rotation = rot, flipped = flip, mime = o.outMimeType,
        )
    }

    private fun orientation(file: File): Pair<Int, Boolean> = runCatching {
        val exif = ExifInterface(file)
        exif.rotationDegrees to exif.isFlipped
    }.getOrDefault(0 to false)

    // ---------- decoding ----------

    /**
     * Decodes [file] with at most [maxPixels] pixels, EXIF orientation applied.
     * Uses inSampleSize first (cheap: decoder skips pixels), then an exact scale only if needed.
     */
    fun decode(
        file: File,
        info: ImageInfo,
        maxPixels: Long,
        config: Bitmap.Config = Bitmap.Config.ARGB_8888,
        mutable: Boolean = false,
    ): Decoded? {
        val hardware = config == Bitmap.Config.HARDWARE
        // Hardware bitmaps can't be rescaled on the CPU, so they rely on inSampleSize alone
        // (allowing a little over budget, since their pixels sit in GPU memory).
        val slack = if (hardware) 2.5 else 4.0
        var sample = 1
        while (info.pixels / (sample.toLong() * sample) > maxPixels * slack) sample *= 2
        // Huge photos on a busy low-RAM phone: if the decoder can't get memory (null or OOM),
        // retry at half the size instead of failing the whole scan. Up to 3 tries.
        var bmp: Bitmap? = null
        for (attempt in 0 until 3) {
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = config
                inMutable = mutable && !info.needsTransform && !hardware
            }
            bmp = try { BitmapFactory.decodeFile(file.absolutePath, opts) } catch (_: OutOfMemoryError) { null }
            if (bmp != null || opts.outWidth <= 0) break   // decoded, or not an image at all
            sample *= 2
        }
        bmp ?: return null

        // Exact downscale to the pixel budget (keeps aspect ratio).
        val px = bmp.width.toLong() * bmp.height
        if (!hardware && px > maxPixels) {
            val s = sqrt(maxPixels.toDouble() / px).toFloat()
            val scaled = Bitmap.createScaledBitmap(bmp, max(1, (bmp.width * s).toInt()), max(1, (bmp.height * s).toInt()), true)
            if (scaled !== bmp) bmp.recycle()
            bmp = scaled
        }
        if (info.needsTransform) bmp = applyOrientation(bmp, info)
        if (mutable && !bmp.isMutable) {
            val copy = bmp.copy(Bitmap.Config.ARGB_8888, true)
            bmp.recycle()
            bmp = copy
        }
        return Decoded(bmp, info.width.toFloat() / bmp.width)
    }

    private fun applyOrientation(src: Bitmap, info: ImageInfo): Bitmap {
        val m = Matrix()
        if (info.flipped) m.postScale(-1f, 1f)
        m.postRotate(info.rotation.toFloat())
        val swap = info.rotation == 90 || info.rotation == 270
        val w = if (swap) src.height else src.width
        val h = if (swap) src.width else src.height
        // Map the transformed source back into the positive quadrant.
        val r = android.graphics.RectF(0f, 0f, src.width.toFloat(), src.height.toFloat())
        m.mapRect(r)
        m.postTranslate(-r.left, -r.top)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(src, m, Paint(Paint.FILTER_BITMAP_FLAG))
        src.recycle()
        return out
    }

    /** Detection input: ARGB software bitmap (ML Kit needs one), within the tier's pixel budget. */
    fun decodeForDetection(file: File, info: ImageInfo): Decoded? =
        decode(file, info, budget.detectionMaxPixels)

    /**
     * Horizontal strips for very tall (scrolling) screenshots, so text keeps its real size
     * instead of being shrunk to fit the pixel budget. Only one strip is in memory at a time.
     */
    fun tallStrips(info: ImageInfo): List<Rect>? {
        if (info.needsTransform) return null
        val maxH = (info.width * 2.4f).toInt()
        if (info.height <= maxH * 1.15f || info.width > 2000) return null
        val overlap = (info.width * 0.12f).toInt()
        val rects = ArrayList<Rect>()
        var top = 0
        while (top < info.height) {
            val bottom = minOf(info.height, top + maxH)
            rects += Rect(0, top, info.width, bottom)
            if (bottom == info.height) break
            top = bottom - overlap
        }
        return rects
    }

    fun decodeRegion(file: File, rect: Rect): Bitmap? = runCatching {
        val decoder = if (Build.VERSION.SDK_INT >= 31) BitmapRegionDecoder.newInstance(file.absolutePath)
        else @Suppress("DEPRECATION") BitmapRegionDecoder.newInstance(file.absolutePath, false)
        try {
            decoder?.decodeRegion(rect, BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 })
        } finally { decoder?.recycle() }
    }.getOrNull()

    /**
     * Preview for the review screen. When no rotation is needed it is a HARDWARE bitmap:
     * pixels live in GPU memory, not the app's RAM, and draw fastest.
     */
    fun decodePreview(file: File, info: ImageInfo): Decoded? {
        val longEdge = max(info.width, info.height)
        val s = minOf(1f, budget.previewMaxLongEdge.toFloat() / longEdge)
        val maxPx = (info.pixels * s * s).toLong().coerceAtLeast(1)
        val config = when {
            !info.needsTransform -> Bitmap.Config.HARDWARE
            budget.previewUseRgb565 -> Bitmap.Config.RGB_565
            else -> Bitmap.Config.ARGB_8888
        }
        return runCatching { decode(file, info, maxPx, config) }.getOrNull()
            ?: decode(file, info, maxPx, Bitmap.Config.ARGB_8888)
    }

    fun decodeThumbnail(path: String, maxEdge: Int = 360): Bitmap? {
        val f = File(path)
        val i = info(f) ?: return null
        val s = minOf(1f, maxEdge.toFloat() / max(i.width, i.height))
        return runCatching { decode(f, i, (i.pixels * s * s).toLong().coerceAtLeast(1), Bitmap.Config.HARDWARE)?.bitmap }
            .getOrNull() ?: decode(f, i, (i.pixels * s * s).toLong().coerceAtLeast(1), Bitmap.Config.RGB_565)?.bitmap
    }

    // ---------- masking + output ----------

    data class Rendered(val file: File, val downscaled: Boolean)

    /**
     * Paints solid masks (never blur) on a full-resolution copy and writes a PNG.
     * Re-encoding from pixels drops every EXIF field (GPS included); we then verify the PNG has no
     * metadata chunks and refuse to hand it over if it does (fail closed).
     */
    suspend fun renderMasked(source: File, detections: List<Detection>, style: MaskStyle): Rendered =
        withContext(Dispatchers.Default) {
            val info = info(source) ?: error("Unreadable image")
            val decoded = decode(source, info, budget.outputMaxPixels, mutable = true) ?: throw OutputTooLargeException()
            val bmp = decoded.bitmap
            try {
                val scale = 1f / decoded.toFullScale
                paintMasks(Canvas(bmp), detections.filter { it.masked }, style, scale)
                val out = File(outDir, "sharesafe_${System.currentTimeMillis()}_${(0..999).random()}.png")
                FileOutputStream(out).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                if (out.inputStream().use { PngStreamInspector.hasMetadata(it) }) {
                    out.delete(); throw MetadataFoundException()
                }
                Rendered(out, downscaled = decoded.toFullScale > 1.001f)
            } finally {
                bmp.recycle()
            }
        }

    private fun paintMasks(canvas: Canvas, detections: List<Detection>, style: MaskStyle, scale: Float) {
        val fill = Paint().apply {
            isAntiAlias = false // hard edges: no half-transparent pixels that could leak strokes
            this.style = Paint.Style.FILL
            color = if (style == MaskStyle.BRAND) BRAND_COLOR else Color.BLACK
        }
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        for (d in detections) {
            for (q in d.quads) {
                val p = MaskGeometry.paddedQuad(q.scaled(scale))
                val path = Path().apply {
                    moveTo(p.tl.x, p.tl.y); lineTo(p.tr.x, p.tr.y); lineTo(p.br.x, p.br.y); lineTo(p.bl.x, p.bl.y); close()
                }
                canvas.drawPath(path, fill)
                // Also fill the axis-aligned bounds of rotated quads: belt and braces against slivers.
                val b = p.bounds
                if (b.width > 0 && kotlin.math.abs(p.tl.y - p.tr.y) > 2f) {
                    canvas.drawRect(b.left, b.top, b.right, b.bottom, fill)
                }
                if (style == MaskStyle.LABELLED) {
                    val label = d.category.maskLabel
                    text.textSize = (b.height * 0.55f).coerceIn(8f, 64f)
                    if (text.measureText(label) < b.width * 0.92f) {
                        val y = b.top + b.height / 2f - (text.descent() + text.ascent()) / 2f
                        canvas.drawText(label, b.left + b.width / 2f, y, text)
                    }
                }
            }
        }
    }

    /** Saves an already-masked PNG to Pictures/ShareSafe. No permission needed on Android 10+. */
    suspend fun saveToGallery(masked: File): Uri? = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, masked.name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= 29) {
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/ShareSafe")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            } else {
                @Suppress("DEPRECATION")
                val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "ShareSafe")
                dir.mkdirs()
                @Suppress("DEPRECATION")
                put(MediaStore.Images.Media.DATA, File(dir, masked.name).absolutePath)
            }
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@withContext null
        runCatching {
            resolver.openOutputStream(uri)!!.use { out -> masked.inputStream().use { it.copyTo(out) } }
            if (Build.VERSION.SDK_INT >= 29) {
                resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
            }
            uri
        }.getOrElse { resolver.delete(uri, null, null); null }
    }

    // ---------- cleanup ----------

    fun deleteOriginal(file: File) { if (file.parentFile == inDir) file.delete() }

    private val createdAt = System.currentTimeMillis()

    /**
     * Originals never outlive a session; outputs are kept briefly so the receiving app can read them.
     * Only originals from before this process started are removed, so a share arriving right now is safe.
     */
    fun cleanStaleFiles(maxOutputAgeMs: Long = 60 * 60 * 1000L) {
        inDir.listFiles()?.filter { it.lastModified() < createdAt - 1000 }?.forEach { it.delete() }
        val cutoff = System.currentTimeMillis() - maxOutputAgeMs
        outDir.listFiles()?.filter { it.lastModified() < cutoff }?.forEach { it.delete() }
    }

    companion object {
        const val BRAND_COLOR = 0xFF0F5C4D.toInt()
    }
}
