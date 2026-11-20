package com.sharesafe.app.ui.review

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.util.LruCache
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sharesafe.app.R
import com.sharesafe.app.data.history.HistoryRepository
import com.sharesafe.app.data.image.ImageInfo
import com.sharesafe.app.data.image.ImageStore
import com.sharesafe.app.data.image.OutputTooLargeException
import com.sharesafe.app.data.ml.MlEngines
import com.sharesafe.app.data.pipeline.RedactionPipeline
import com.sharesafe.app.data.pipeline.Stage
import com.sharesafe.app.data.settings.SettingsRepository
import com.sharesafe.app.data.share.ShareHelper
import com.sharesafe.app.domain.RedactionSettings
import com.sharesafe.app.domain.model.Category
import com.sharesafe.app.domain.ManualBox
import com.sharesafe.app.domain.model.Box
import com.sharesafe.app.domain.model.Detection
import com.sharesafe.app.domain.model.Quad
import com.sharesafe.app.domain.model.SensitiveType
import com.sharesafe.app.domain.perf.PerformanceBudget
import com.sharesafe.app.ui.components.UiText
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

enum class ItemStatus { COPYING, ANALYZING, READY, FAILED }

@Immutable
data class ReviewItem(
    val key: String,
    val source: File? = null,
    val info: ImageInfo? = null,
    val status: ItemStatus = ItemStatus.COPYING,
    val stage: Stage = Stage.DECODING,
    val detections: List<Detection> = emptyList(),
    @StringRes val error: Int? = null,
    val totalMs: Long = 0,
    /** OCR word boxes (image pixels): hand-drawn boxes snap to them. */
    val words: List<Box> = emptyList(),
    /** Draw-mode actions on this image, newest last, for Undo. */
    val drawHistory: List<DrawStep> = emptyList(),
    /** The stamp-in has played (or was skipped) for this image: never replay it. */
    val stamped: Boolean = false,
) {
    val maskedCount get() = detections.count { it.masked }
}

/** One undoable draw-mode action. */
sealed interface DrawStep {
    data class Added(val id: String) : DrawStep
    data class Removed(val detection: Detection, val position: Int) : DrawStep
}

enum class BusyOp(@StringRes val label: Int) { SHARING(R.string.review_busy_sharing), SAVING(R.string.review_busy_saving) }

@Immutable
data class ReviewUiState(
    val items: List<ReviewItem> = emptyList(),
    val busy: BusyOp? = null,
    val settings: RedactionSettings = RedactionSettings(),
    val entityModelMissing: Boolean = false,
) {
    val allDone get() = items.isNotEmpty() && items.all { it.status == ItemStatus.READY || it.status == ItemStatus.FAILED }
    val allReady get() = allDone && items.any { it.status == ItemStatus.READY }
}

sealed interface ReviewEvent {
    data class Share(val intent: Intent) : ReviewEvent
    data class Message(val text: UiText) : ReviewEvent
    data object Finished : ReviewEvent
}

@HiltViewModel
class ReviewViewModel @Inject constructor(
    @ApplicationContext private val context: android.content.Context,
    private val images: ImageStore,
    private val pipeline: RedactionPipeline,
    private val settingsRepo: SettingsRepository,
    private val history: HistoryRepository,
    private val ml: MlEngines,
    budget: PerformanceBudget,
) : ViewModel() {

    private val _state = MutableStateFlow(ReviewUiState())
    val state: StateFlow<ReviewUiState> = _state

    private val events = Channel<ReviewEvent>(Channel.BUFFERED)
    val eventFlow = events.receiveAsFlow()

    private var sessionId: String? = null
    private var job: Job? = null
    private var pendingOutputs: List<File> = emptyList()

    /** Small cache: on 4 GB phones only the visible image's preview stays decoded. */
    private val previews = LruCache<String, Bitmap>(budget.previewCacheSize)

    fun start(session: String, uris: List<Uri>) {
        if (session == sessionId) return
        discard()
        sessionId = session
        val keys = uris.indices.map { "$session-$it" }
        _state.value = ReviewUiState(items = keys.map { ReviewItem(it) })
        job = viewModelScope.launch {
            val settings = settingsRepo.current()
            val modelMissing = ml.entities.supported && !ml.entities.isReady()
            _state.update { it.copy(settings = settings, entityModelMissing = modelMissing) }
            // Copy everything first: the share grant from the sending app is temporary.
            val files = uris.mapIndexed { i, uri ->
                val f = images.copyToCache(uri)
                updateItem(keys[i]) {
                    if (f == null) it.copy(status = ItemStatus.FAILED, error = R.string.review_read_failed)
                    else it.copy(source = f, info = images.info(f), status = ItemStatus.ANALYZING)
                }
                f
            }
            // Then analyse ONE image at a time: peak memory stays at one image, whatever the count.
            files.forEachIndexed { i, f ->
                f ?: return@forEachIndexed
                val key = keys[i]
                runCatching {
                    pipeline.analyze(f, settings) { stage -> updateItem(key) { it.copy(stage = stage) } }
                }.onSuccess { r ->
                    updateItem(key) {
                        it.copy(info = r.info, detections = r.detections, status = ItemStatus.READY, totalMs = r.timings.totalMs, words = r.words)
                    }
                }.onFailure { e ->
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    // Local logcat only (never uploaded); the exception carries no image content.
                    android.util.Log.w("ShareSafe", "Scan failed: ${e.javaClass.simpleName}", e)
                    updateItem(key) {
                        it.copy(
                            status = if (it.info != null) ItemStatus.READY else ItemStatus.FAILED,
                            error = if (e is OutOfMemoryError) R.string.review_scan_oom else R.string.review_scan_failed,
                        )
                    }
                }
            }
        }
    }

    private fun updateItem(key: String, f: (ReviewItem) -> ReviewItem) =
        _state.update { s -> s.copy(items = s.items.map { if (it.key == key) f(it) else it }) }

    private fun updateDetections(key: String, f: (List<Detection>) -> List<Detection>) =
        updateItem(key) { it.copy(detections = f(it.detections)) }

    /** The Review screen finished (or skipped) the stamp-in for this image. */
    fun markStamped(key: String) = updateItem(key) { if (it.stamped) it else it.copy(stamped = true) }

    // ---------- editing ----------

    /** Hiding style for this share (preview and output); the default stays in Settings. */
    fun setMaskStyle(style: com.sharesafe.app.domain.MaskStyle) =
        _state.update { it.copy(settings = it.settings.copy(maskStyle = style)) }

    fun toggle(key: String, id: String) = updateDetections(key) { ds ->
        ds.map { if (it.id == id) it.copy(masked = !it.masked) else it }
    }

    /** Category chip: applies to every image in the batch ("turn all phone numbers off"). */
    fun setCategory(category: Category, masked: Boolean) = _state.update { s ->
        s.copy(items = s.items.map { item ->
            item.copy(detections = item.detections.map { if (it.category == category) it.copy(masked = masked) else it })
        })
    }

    /** Adds a hand-drawn box, grown to cover every word it touches (see [ManualBox]). */
    fun addManual(key: String, quad: Quad) = updateItem(key) { item ->
        val d = pipeline.newManualDetection(ManualBox.snap(quad.bounds, item.words).toQuad())
        item.copy(detections = item.detections + d, drawHistory = item.drawHistory + DrawStep.Added(d.id))
    }

    /** Removes a box; boxes drawn by hand can be brought back with [undoDraw]. */
    fun remove(key: String, id: String) = updateItem(key) { item ->
        val i = item.detections.indexOfFirst { it.id == id }
        if (i < 0) return@updateItem item
        val d = item.detections[i]
        val history = if (d.type == SensitiveType.MANUAL) item.drawHistory + DrawStep.Removed(d, i) else item.drawHistory
        item.copy(detections = item.detections.filterNot { it.id == id }, drawHistory = history)
    }

    /** Undoes the last draw-mode action on this image: removes the last drawn box, or restores a removed one. */
    fun undoDraw(key: String) = updateItem(key) { item ->
        val step = item.drawHistory.lastOrNull() ?: return@updateItem item
        val ds = when (step) {
            is DrawStep.Added -> item.detections.filterNot { it.id == step.id }
            is DrawStep.Removed -> item.detections.toMutableList().apply { add(step.position.coerceAtMost(size), step.detection) }
        }
        item.copy(detections = ds, drawHistory = item.drawHistory.dropLast(1))
    }

    // ---------- previews ----------

    suspend fun preview(item: ReviewItem): Bitmap? {
        previews.get(item.key)?.let { return it }
        val f = item.source ?: return null
        val info = item.info ?: return null
        return withContext(Dispatchers.IO) {
            runCatching { images.decodePreview(f, info)?.bitmap }.getOrNull()
        }?.also { previews.put(item.key, it) }
    }

    // ---------- output ----------

    private suspend fun renderAll(): List<Pair<ReviewItem, File>> {
        val s = _state.value
        val out = ArrayList<Pair<ReviewItem, File>>()
        var reduced = false
        for (item in s.items) {
            val src = item.source ?: continue
            if (item.status != ItemStatus.READY) continue
            // Rendered one at a time; each full-size bitmap is recycled before the next.
            val r = images.renderMasked(src, item.detections, s.settings.maskStyle)
            reduced = reduced || r.downscaled
            out += item to r.file
        }
        if (reduced) events.send(ReviewEvent.Message(UiText.Res(R.string.review_downscaled)))
        return out
    }

    private suspend fun recordHistory(rendered: List<Pair<ReviewItem, File>>) {
        if (!_state.value.settings.historyEnabled) return
        for ((item, file) in rendered) {
            val counts = item.detections.filter { it.masked }.groupingBy { it.category }.eachCount()
            runCatching { history.record(file, counts) }
        }
    }

    fun share() = runOutput(BusyOp.SHARING) {
        val rendered = renderAll()
        if (rendered.isEmpty()) { events.send(ReviewEvent.Message(UiText.Res(R.string.review_nothing_to_share))); return@runOutput }
        pendingOutputs = rendered.map { it.second }
        recordHistory(rendered)
        events.send(ReviewEvent.Share(ShareHelper.shareIntent(context, pendingOutputs)))
    }

    fun save() = runOutput(BusyOp.SAVING) {
        val rendered = renderAll()
        var ok = 0
        for ((_, f) in rendered) if (images.saveToGallery(f) != null) ok++
        recordHistory(rendered)
        events.send(ReviewEvent.Message(if (ok > 0) UiText.Plural(R.plurals.review_saved, ok) else UiText.Res(R.string.review_save_failed)))
    }

    private fun runOutput(op: BusyOp, block: suspend () -> Unit) {
        if (_state.value.busy != null) return
        viewModelScope.launch {
            _state.update { it.copy(busy = op) }
            try {
                block()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: OutOfMemoryError) {
                events.send(ReviewEvent.Message(UiText.Res(R.string.review_render_oom)))
            } catch (_: OutputTooLargeException) {
                events.send(ReviewEvent.Message(UiText.Res(R.string.review_too_large)))
            } catch (_: Exception) {
                events.send(ReviewEvent.Message(UiText.Res(R.string.review_output_failed)))
            } finally {
                _state.update { it.copy(busy = null) }
            }
        }
    }

    /** Called when the share sheet closes: originals are deleted right away (PRD FR8). */
    fun onShareSheetClosed() {
        viewModelScope.launch {
            deleteOriginals()
            events.send(ReviewEvent.Finished)
        }
    }

    private suspend fun deleteOriginals() = withContext(Dispatchers.IO) {
        _state.value.items.forEach { it.source?.let(images::deleteOriginal) }
    }

    /** Leaving the review screen: stop work, drop bitmaps, delete originals. */
    fun discard() {
        job?.cancel()
        previews.evictAll()
        val items = _state.value.items
        sessionId = null
        _state.value = ReviewUiState()
        viewModelScope.launch(Dispatchers.IO) { items.forEach { it.source?.let(images::deleteOriginal) } }
    }

    override fun onCleared() {
        previews.evictAll()
        _state.value.items.forEach { it.source?.let(images::deleteOriginal) }
    }
}
