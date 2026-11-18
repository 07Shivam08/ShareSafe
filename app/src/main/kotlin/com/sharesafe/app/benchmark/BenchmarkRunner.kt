package com.sharesafe.app.benchmark

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.sharesafe.app.BuildConfig
import com.sharesafe.app.data.device.DeviceSpecsReader
import com.sharesafe.app.data.image.ImageStore
import com.sharesafe.app.data.pipeline.RedactionPipeline
import com.sharesafe.app.data.settings.SettingsRepository
import com.sharesafe.app.domain.MaskGeometry
import com.sharesafe.app.domain.bench.ImageResult
import com.sharesafe.app.domain.bench.LabelItem
import com.sharesafe.app.domain.bench.MaskItem
import com.sharesafe.app.domain.bench.Metrics
import com.sharesafe.app.domain.bench.Summary
import com.sharesafe.app.domain.model.Box
import com.sharesafe.app.domain.model.Category
import com.sharesafe.app.domain.perf.DeviceSpecs
import com.sharesafe.app.domain.perf.PerformanceBudget
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

/**
 * PRD FR12 / section 8. Test-set layout (one folder):
 *   bank_01.png + bank_01.json   ← {"image":"bank_01.png","holdout":false,
 *                                    "items":[{"category":"CARD","box":[l,t,r,b]}, …]}
 * Put it in Android/data/<package>/files/benchmark (adb push) or pick any folder.
 */
@Singleton
class BenchmarkRunner @Inject constructor(
    @ApplicationContext private val context: Context,
    private val pipeline: RedactionPipeline,
    private val images: ImageStore,
    private val settingsRepo: SettingsRepository,
    private val specs: DeviceSpecs,
    private val budget: PerformanceBudget,
) {
    private class Case(val name: String, val holdout: Boolean, val labels: List<LabelItem>, val open: suspend () -> File?)

    /** Shared-storage folder (reachable from a file manager; adb-created files there may be unreadable). */
    val defaultDir: File get() = File(context.getExternalFilesDir(null), "benchmark").apply { mkdirs() }

    /** Private folder; adb fills it reliably with `run-as com.sharesafe.app` (debug builds). */
    val privateDir: File get() = File(context.filesDir, "benchmark").apply { mkdirs() }

    data class Progress(val done: Int, val total: Int, val current: String)

    data class Report(val results: List<ImageResult>, val tuning: Summary, val holdout: Summary, val all: Summary)

    suspend fun run(treeUri: Uri?, onProgress: (Progress) -> Unit): Report = withContext(Dispatchers.Default) {
        val cases = if (treeUri != null) casesFromTree(treeUri)
        else (casesFromDir(privateDir) + casesFromDir(defaultDir)).distinctBy { it.name }
        require(cases.isNotEmpty()) { "No labelled images found (need image + .json pairs that this app can read)" }
        val settings = settingsRepo.current().copy(
            // Benchmark everything the app can find; the policy toggles are a UI preference.
            enabledCategories = Category.entries.toSet(),
        )
        val results = ArrayList<ImageResult>()
        cases.forEachIndexed { i, c ->
            coroutineContext.ensureActive()
            onProgress(Progress(i, cases.size, c.name))
            val file = c.open() ?: return@forEachIndexed
            try {
                val r = pipeline.analyze(file, settings)
                val result = ImageResult(
                    name = c.name, holdout = c.holdout, labels = c.labels,
                    masks = r.detections.filter { it.masked }.flatMap { d -> MaskGeometry.paintedBoxes(d).map { MaskItem(d.category, it) } },
                    timings = r.timings,
                )
                results += result
                if (BuildConfig.DEBUG) logMisses(result, r)
            } finally {
                if (treeUri != null) file.delete()
            }
        }
        onProgress(Progress(cases.size, cases.size, ""))
        Report(
            results = results,
            tuning = Metrics.summarize(results.filter { !it.holdout }),
            holdout = Metrics.summarize(results.filter { it.holdout }),
            all = Metrics.summarize(results),
        )
    }

    /**
     * Debug builds only (test sets contain fake data): explains each leak and false mask in logcat,
     * tag "ShareSafeBench", so detectors can be tuned. Never compiled into release behaviour.
     */
    private fun logMisses(result: ImageResult, r: com.sharesafe.app.data.pipeline.AnalysisResult) {
        for (l in result.labels) {
            val ocr = r.lines.filter { (_, b) -> b.intersectionArea(l.box) > 0f }.joinToString(" / ") { "\"${it.first}\" ${it.second}" }
            val cov = Metrics.coverage(l.box, result.masks.map { it.box })
            // PARTIAL: counted as found (≥ 90 %) but a sliver of the item is still visible.
            val kind = when {
                cov < Metrics.FOUND_COVERAGE -> "LEAK"
                cov < 0.99 -> "PARTIAL"
                else -> continue
            }
            val dets = r.detections.filter { d -> d.bounds.intersectionArea(l.box) > 0f }
                .joinToString(" / ") { d -> "${d.type} \"${d.text}\" ${d.sources} ${d.bounds}" }
            android.util.Log.i(TAG, "$kind ${result.name} ${l.category} ${l.box} cov=${"%.2f".format(cov)} ocr=${ocr.ifEmpty { "<nothing read>" }} det=$dets")
        }
        for (d in r.detections.filter { it.masked }) {
            val boxes = MaskGeometry.paintedBoxes(d)
            if (boxes.all { Metrics.isCorrect(MaskItem(d.category, it), result.labels) }) continue
            android.util.Log.i(TAG, "FALSE ${result.name} ${d.type} \"${d.text}\" ${d.sources} ${d.reasons} boxes=$boxes")
        }
    }

    private companion object { const val TAG = "ShareSafeBench" }

    private fun parseLabels(json: String): Triple<String, Boolean, List<LabelItem>> {
        // Labels made with Windows tools often start with a UTF-8 byte-order mark; JSONObject rejects it.
        val o = JSONObject(json.removePrefix("\uFEFF"))
        val items = o.optJSONArray("items")
        val labels = (0 until (items?.length() ?: 0)).mapNotNull { i ->
            val it = items!!.getJSONObject(i)
            val cat = Category.entries.find { c -> c.name == it.optString("category").uppercase() } ?: Category.OTHER
            val b = it.getJSONArray("box")
            LabelItem(cat, Box(b.getDouble(0).toFloat(), b.getDouble(1).toFloat(), b.getDouble(2).toFloat(), b.getDouble(3).toFloat()))
        }
        return Triple(o.getString("image"), o.optBoolean("holdout", false), labels)
    }

    private fun casesFromDir(dir: File): List<Case> =
        dir.listFiles { f -> f.extension.equals("json", true) }.orEmpty().sortedBy { it.name }.mapNotNull { jf ->
            runCatching {
                val (image, holdout, labels) = parseLabels(jf.readText())
                val img = File(dir, image)
                if (!img.exists()) null else Case(image, holdout, labels) { img }
            }.getOrNull()
        }

    private suspend fun casesFromTree(tree: Uri): List<Case> = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val docs = HashMap<String, Uri>()
        resolver.query(
            children,
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext()) docs[c.getString(1)] = DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0))
        }
        docs.keys.filter { it.endsWith(".json", true) }.sorted().mapNotNull { name ->
            runCatching {
                val json = resolver.openInputStream(docs.getValue(name))!!.bufferedReader().use { it.readText() }
                val (image, holdout, labels) = parseLabels(json)
                val imgUri = docs[image] ?: return@runCatching null
                Case(image, holdout, labels) { images.copyToCache(imgUri) }
            }.getOrNull()
        }
    }

    // ---------- CSV ----------

    fun toCsv(report: Report): String {
        val sb = StringBuilder()
        val ram = String.format(Locale.US, "%.1f", specs.totalRamBytes / (1024.0 * 1024 * 1024))
        val flavour = if (BuildConfig.AIRGAPPED) "airgapped" else "standard"
        val device = "\"${DeviceSpecsReader.deviceName()}\",\"${DeviceSpecsReader.androidVersion()}\",$ram,${budget.tier},$flavour"
        sb.appendLine("section,device,android,ram_gib,tier,flavour,image,holdout,category,labels,found,masks,correct_masks,recall,precision,leak_rate,false_masks_per_image,decode_ms,ocr_ms,entity_ms,detectors_ms,visual_ms,total_ms")
        for (r in report.results) {
            val s = Metrics.summarize(listOf(r))
            val t = r.timings
            sb.appendLine("image,$device,${r.name},${r.holdout},all,${s.labels},${s.labels - s.leaked},${s.masks},${s.masks - s.falseMasks},${f(s.recall)},${f(s.precision)},${f(s.leakRate)},${s.falseMasks},${t.decodeMs},${t.ocrMs},${t.entityMs},${t.detectorsMs},${t.visualMs},${t.totalMs}")
        }
        for ((label, s) in listOf("tuning" to report.tuning, "holdout" to report.holdout, "all" to report.all)) {
            val t = s.avgTimings
            sb.appendLine("summary_$label,$device,,,all,${s.labels},${s.labels - s.leaked},${s.masks},${s.masks - s.falseMasks},${f(s.recall)},${f(s.precision)},${f(s.leakRate)},${f(s.falseMasksPerImage)},${t.decodeMs},${t.ocrMs},${t.entityMs},${t.detectorsMs},${t.visualMs},${t.totalMs}")
            for (c in s.perCategory) {
                sb.appendLine("category_$label,$device,,,${c.category},${c.labels},${c.found},${c.masks},${c.correctMasks},${f(c.recall)},${f(c.precision)},,,,,,,,")
            }
        }
        return sb.toString()
    }

    private fun f(d: Double) = if (d.isNaN()) "" else String.format(Locale.US, "%.4f", d)

    /** Writes to Downloads (Android 10+) or the app's files dir (older), both reachable with `adb pull`. */
    suspend fun exportCsv(report: Report): String = withContext(Dispatchers.IO) {
        val name = "sharesafe_benchmark_${Build.MODEL.replace(Regex("[^A-Za-z0-9]"), "_")}_${System.currentTimeMillis()}.csv"
        val csv = toCsv(report)
        if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, "text/csv")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }
            val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("Could not create file in Downloads")
            context.contentResolver.openOutputStream(uri)!!.use { it.write(csv.toByteArray()) }
            "Downloads/$name"
        } else {
            val f = File(context.getExternalFilesDir(null), name)
            f.writeText(csv)
            f.absolutePath
        }
    }
}
