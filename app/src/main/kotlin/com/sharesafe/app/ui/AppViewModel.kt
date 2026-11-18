package com.sharesafe.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sharesafe.app.data.history.HistoryEntity
import com.sharesafe.app.data.history.HistoryRepository
import com.sharesafe.app.data.ml.MlEngines
import com.sharesafe.app.data.ml.ModelState
import com.sharesafe.app.data.settings.SettingsRepository
import com.sharesafe.app.domain.MaskStyle
import com.sharesafe.app.domain.RedactionSettings
import com.sharesafe.app.domain.detectors.Region
import com.sharesafe.app.domain.model.Category
import com.sharesafe.app.domain.perf.DeviceSpecs
import com.sharesafe.app.domain.perf.PerformanceBudget
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Shared state for home, settings and history (small, activity-scoped). */
@HiltViewModel
class AppViewModel @Inject constructor(
    private val settingsRepo: SettingsRepository,
    private val historyRepo: HistoryRepository,
    private val ml: MlEngines,
    val budget: PerformanceBudget,
    val specs: DeviceSpecs,
) : ViewModel() {

    /** null until DataStore has been read, so the first frame doesn't flash onboarding. */
    val settings: StateFlow<RedactionSettings?> =
        settingsRepo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val history: StateFlow<List<HistoryEntity>> =
        historyRepo.entries.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _model = MutableStateFlow(if (ml.entities.supported) ModelState.NOT_DOWNLOADED else ModelState.NOT_SUPPORTED)
    val modelState: StateFlow<ModelState> = _model
    // Declared before init{} on purpose: properties initialise in order, so a later "= null" would wipe the job.
    private var prepareJob: Job? = null

    init {
        // The address model is fetched automatically on first launch (PRD FR3): nobody has to find,
        // pick or "connect" a model. The Retry button only appears if this fails.
        prepareModels()
    }

    /** One-time "Preparing offline models…" step. Safe to call repeatedly. */
    fun prepareModels() {
        if (!ml.entities.supported || prepareJob?.isActive == true || _model.value == ModelState.READY) return
        prepareJob = viewModelScope.launch {
            // Check first so the home screen doesn't flash "Preparing…" when the model is already there.
            if (ml.entities.isReady()) { _model.value = ModelState.READY; return@launch }
            _model.value = ModelState.DOWNLOADING
            _model.value = ml.entities.prepare()
            ml.entities.release()
        }
    }

    fun finishOnboarding() = viewModelScope.launch { settingsRepo.setOnboardingDone() }
    fun setRegion(r: Region, on: Boolean) = edit { s -> settingsRepo.setRegions(if (on) s.regions + r else (s.regions - r).ifEmpty { setOf(r) }) }
    fun setCategory(c: Category, on: Boolean) = edit { s -> settingsRepo.setCategories(if (on) s.enabledCategories + c else s.enabledCategories - c) }
    fun setMaskStyle(m: MaskStyle) = edit { settingsRepo.setMaskStyle(m) }
    fun setShowDetails(v: Boolean) = edit { settingsRepo.setShowDetails(v) }
    fun setHistory(v: Boolean) = edit { settingsRepo.setHistory(v); if (!v) historyRepo.clear() }
    fun setMaskAmounts(v: Boolean) = edit { settingsRepo.setMaskAmounts(v) }
    fun setMaskTracking(v: Boolean) = edit { settingsRepo.setMaskTracking(v) }
    fun setMaskReferences(v: Boolean) = edit { settingsRepo.setMaskReferences(v) }
    fun clearHistory() = viewModelScope.launch { historyRepo.clear() }
    fun deleteHistory(e: HistoryEntity) = viewModelScope.launch { historyRepo.delete(e) }

    private fun edit(block: suspend (RedactionSettings) -> Unit) = viewModelScope.launch {
        block(settings.value ?: settingsRepo.current())
    }
}
