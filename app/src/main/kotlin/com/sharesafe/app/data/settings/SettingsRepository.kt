package com.sharesafe.app.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.sharesafe.app.domain.MaskStyle
import com.sharesafe.app.domain.RedactionSettings
import com.sharesafe.app.domain.detectors.Region
import com.sharesafe.app.domain.model.Category
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SettingsRepository @Inject constructor(private val store: DataStore<Preferences>) {

    private object Keys {
        val regions = stringSetPreferencesKey("regions")
        val categories = stringSetPreferencesKey("categories")
        /** Every category that existed when [categories] was saved; newer ones start enabled. */
        val categoriesKnown = stringSetPreferencesKey("categories_known")
        val maskStyle = stringPreferencesKey("mask_style")
        val showDetails = booleanPreferencesKey("show_details")
        val history = booleanPreferencesKey("history")
        val amounts = booleanPreferencesKey("mask_amounts")
        val tracking = booleanPreferencesKey("mask_tracking")
        val references = booleanPreferencesKey("mask_references")
        val onboarding = booleanPreferencesKey("onboarding_done")
    }

    val settings: Flow<RedactionSettings> = store.data.map { p ->
        val defaults = RedactionSettings(regions = defaultRegions())
        RedactionSettings(
            regions = p[Keys.regions]?.mapNotNull { n -> Region.entries.find { it.name == n } }?.toSet()
                ?: defaults.regions,
            enabledCategories = p[Keys.categories]?.let { saved -> enabledCategories(saved, p[Keys.categoriesKnown]) }
                ?: defaults.enabledCategories,
            maskStyle = p[Keys.maskStyle]?.let { n -> MaskStyle.entries.find { it.name == n } } ?: defaults.maskStyle,
            showDetails = p[Keys.showDetails] ?: defaults.showDetails,
            historyEnabled = p[Keys.history] ?: defaults.historyEnabled,
            maskAmounts = p[Keys.amounts] ?: defaults.maskAmounts,
            maskTracking = p[Keys.tracking] ?: defaults.maskTracking,
            maskReferences = p[Keys.references] ?: defaults.maskReferences,
            onboardingDone = p[Keys.onboarding] ?: false,
        )
    }

    suspend fun current(): RedactionSettings = settings.first()

    suspend fun setRegions(regions: Set<Region>) = store.edit { it[Keys.regions] = regions.map { r -> r.name }.toSet() }
    suspend fun setCategories(c: Set<Category>) = store.edit {
        it[Keys.categories] = c.map { x -> x.name }.toSet()
        it[Keys.categoriesKnown] = Category.entries.map { x -> x.name }.toSet()
    }
    suspend fun setMaskStyle(s: MaskStyle) = store.edit { it[Keys.maskStyle] = s.name }
    suspend fun setShowDetails(v: Boolean) = store.edit { it[Keys.showDetails] = v }
    suspend fun setHistory(v: Boolean) = store.edit { it[Keys.history] = v }
    suspend fun setMaskAmounts(v: Boolean) = store.edit { it[Keys.amounts] = v }
    suspend fun setMaskTracking(v: Boolean) = store.edit { it[Keys.tracking] = v }
    suspend fun setMaskReferences(v: Boolean) = store.edit { it[Keys.references] = v }
    suspend fun setOnboardingDone() = store.edit { it[Keys.onboarding] = true }

    companion object {
        /**
         * Saved choices plus any category added in a later app version (e.g. NAME), which starts with
         * its default. Saves made before "categories_known" existed knew the original nine categories.
         */
        fun enabledCategories(saved: Set<String>, known: Set<String>?): Set<Category> {
            val knew = known ?: ORIGINAL_CATEGORIES
            return Category.entries.filter { c ->
                if (c.name in knew) c.name in saved else c in RedactionSettings.DEFAULT_CATEGORIES
            }.toSet()
        }

        private val ORIGINAL_CATEGORIES = setOf("CARD", "ACCOUNT", "ID", "OTP", "CONTACT", "ADDRESS", "FACE", "QR", "OTHER")

        private val EU_COUNTRIES = setOf(
            "AT", "BE", "BG", "HR", "CY", "CZ", "DK", "EE", "FI", "FR", "DE", "GR", "HU", "IE", "IT", "LV",
            "LT", "LU", "MT", "NL", "PL", "PT", "RO", "SK", "SI", "ES", "SE", "CH", "NO", "IS", "LI", "GB",
        )

        /**
         * Every pack is on by default. A phone's locale says little about what's in a screenshot
         * (a US-locale phone can show an IBAN), and a leak is worse than a false mask (PRD §3).
         * Users who see too many false masks can switch packs off in Settings.
         */
        @Suppress("UNUSED_PARAMETER")
        fun defaultRegions(country: String = Locale.getDefault().country.uppercase()): Set<Region> = Region.entries.toSet()

        /** Kept for a future "suggest packs for your region" hint. */
        fun isEuCountry(country: String) = country in EU_COUNTRIES
    }
}
