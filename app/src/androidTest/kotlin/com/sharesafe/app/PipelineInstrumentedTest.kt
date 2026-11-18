package com.sharesafe.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sharesafe.app.data.device.DeviceSpecsReader
import com.sharesafe.app.data.image.ImageStore
import com.sharesafe.app.data.ml.BarcodeEngine
import com.sharesafe.app.data.ml.EntityEngine
import com.sharesafe.app.data.ml.EntitySpan
import com.sharesafe.app.data.ml.FaceEngine
import com.sharesafe.app.data.ml.MlEngines
import com.sharesafe.app.data.ml.ModelState
import com.sharesafe.app.data.ml.OcrEngine
import com.sharesafe.app.data.pipeline.RedactionPipeline
import com.sharesafe.app.domain.MaskStyle
import com.sharesafe.app.domain.RedactionSettings
import com.sharesafe.app.domain.bench.ImageResult
import com.sharesafe.app.domain.bench.LabelItem
import com.sharesafe.app.domain.bench.MaskItem
import com.sharesafe.app.domain.bench.Metrics
import com.sharesafe.app.domain.detectors.Region
import com.sharesafe.app.domain.model.Box
import com.sharesafe.app.domain.model.Category
import com.sharesafe.app.domain.model.SensitiveType
import com.sharesafe.app.domain.perf.PerformanceBudget
import com.sharesafe.app.domain.png.PngStreamInspector
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Runs the real pipeline (ML Kit OCR + barcode + checksum detectors) on fake screenshots, on the
 * device, with the budget of THIS device (LOW tier on a 4 GB phone). No Hilt: plain constructors.
 */
@RunWith(AndroidJUnit4::class)
class PipelineInstrumentedTest {

    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    private val testCtx = InstrumentationRegistry.getInstrumentation().context
    private val budget = PerformanceBudget.forDevice(DeviceSpecsReader.read(ctx))
    private val store = ImageStore(ctx, budget)
    private val noEntities = object : EntityEngine {
        override val supported = false
        override suspend fun isReady() = false
        override suspend fun prepare() = ModelState.NOT_SUPPORTED
        override suspend fun annotate(text: String) = emptyList<EntitySpan>()
        override fun release() = Unit
    }
    private val pipeline = RedactionPipeline(store, MlEngines(OcrEngine(), FaceEngine(), BarcodeEngine(), noEntities), budget)
    private val settings = RedactionSettings(regions = Region.entries.toSet(), enabledCategories = Category.entries.toSet())

    private fun asset(name: String): File {
        val f = File(ctx.cacheDir, "in/$name").apply { parentFile!!.mkdirs() }
        testCtx.assets.open("testset/$name").use { i -> f.outputStream().use { i.copyTo(it) } }
        return f
    }

    private fun labels(name: String): List<LabelItem> {
        val o = JSONObject(testCtx.assets.open("testset/$name.json").bufferedReader().readText())
        val items = o.getJSONArray("items")
        return (0 until items.length()).map { i ->
            val it = items.getJSONObject(i); val b = it.getJSONArray("box")
            LabelItem(Category.valueOf(it.getString("category")), Box(b.getInt(0).toFloat(), b.getInt(1).toFloat(), b.getInt(2).toFloat(), b.getInt(3).toFloat()))
        }
    }

    @Test fun cardReceipt_cardNumberFoundByLuhn_andMaskedSolid() = runBlocking<Unit> {
        val f = asset("card_1.png")
        val r = pipeline.analyze(f, settings)
        Log.i("ShareSafeTest", "card_1 tier=${budget.tier} ${r.timings} -> ${r.detections.map { "${it.type}:${it.text}" }}")
        val card = r.detections.firstOrNull { it.type == SensitiveType.CARD_NUMBER }
        assertNotNull("card number must be detected", card)
        assertTrue(card!!.masked)
        // The order ID next to it fails Luhn and must NOT be flagged as a card.
        assertEquals(1, r.detections.count { it.type == SensitiveType.CARD_NUMBER })

        val out = store.renderMasked(f, r.detections, MaskStyle.BLACK)
        val bmp = BitmapFactory.decodeFile(out.file.absolutePath)
        val c = card.bounds
        assertEquals("mask centre must be solid black", Color.BLACK, bmp.getPixel(((c.left + c.right) / 2).toInt(), ((c.top + c.bottom) / 2).toInt()))
        assertFalse(out.file.inputStream().use { PngStreamInspector.hasMetadata(it) })
        out.file.delete()
    }

    @Test fun labelledScreens_recallOnDevice() = runBlocking<Unit> {
        val names = listOf("card_1", "eubank_1", "bank_3", "otp_1", "idcard_1", "delivery_2", "chat_1")
        val results = names.map { n ->
            val r = pipeline.analyze(asset("$n.png"), settings)
            Log.i("ShareSafeTest", "$n ${r.timings.totalMs}ms -> ${r.detections.map { "${it.type}:${it.text}" }}")
            ImageResult(n, false, labels(n), r.detections.filter { it.masked }.flatMap { d -> com.sharesafe.app.domain.MaskGeometry.paintedBoxes(d).map { MaskItem(d.category, it) } }, r.timings)
        }
        val s = Metrics.summarize(results)
        Log.i("ShareSafeTest", "SUMMARY tier=${budget.tier} labels=${s.labels} leaked=${s.leaked} recall=${s.recall} precision=${s.precision} avgMs=${s.avgTimings.totalMs} perCat=${s.perCategory}")
        // Addresses need the entity model (not used here), so judge the non-address items.
        val nonAddress = results.map { it.copy(labels = it.labels.filter { l -> l.category != Category.ADDRESS }) }
        val s2 = Metrics.summarize(nonAddress)
        assertTrue("leak rate without addresses was ${s2.leakRate}", s2.leakRate <= 0.15)
    }

    /** PRD FR8: "Add a test that reads the output with ExifInterface and confirms there's no GPS data." */
    @Test fun outputHasNoGpsOrOtherExif() = runBlocking<Unit> {
        val src = File(ctx.cacheDir, "in/gps.jpg").apply { parentFile!!.mkdirs() }
        val bmp = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        src.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        ExifInterface(src).apply {
            setLatLong(48.8584, 2.2945)
            setAttribute(ExifInterface.TAG_MAKE, "FakePhone")
            setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, "2026:01:01 10:00:00")
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            saveAttributes()
        }
        assertNotNull("fixture must have GPS", ExifInterface(src).latLong)

        val out = store.renderMasked(src, emptyList(), MaskStyle.BLACK).file
        val exif = ExifInterface(out)
        assertNull(exif.latLong)
        assertNull(exif.getAttribute(ExifInterface.TAG_GPS_LATITUDE))
        assertNull(exif.getAttribute(ExifInterface.TAG_MAKE))
        assertNull(exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL))
        // Rotation is baked into the pixels, so the output is upright without a tag.
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(out.absolutePath, o)
        assertEquals(300, o.outWidth); assertEquals(400, o.outHeight)
        out.delete()
    }
}
