package com.sharesafe.app.data.ml

import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.entityextraction.Entity
import com.google.mlkit.nl.entityextraction.EntityExtraction
import com.google.mlkit.nl.entityextraction.EntityExtractionParams
import com.google.mlkit.nl.entityextraction.EntityExtractionRemoteModel
import com.google.mlkit.nl.entityextraction.EntityExtractor
import com.google.mlkit.nl.entityextraction.EntityExtractorOptions
import com.sharesafe.app.domain.model.SensitiveType
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/**
 * ML Kit Entity Extraction (on-device). Its English model (a few MB) downloads once; after that
 * everything runs offline. Results are only candidates: they still go through merging/policy.
 */
@Singleton
class MlKitEntityEngine @Inject constructor() : LazyClient<EntityExtractor>(), EntityEngine {

    private val model = EntityExtractionRemoteModel.Builder(EntityExtractorOptions.ENGLISH).build()

    override val supported = true

    override fun create(): EntityExtractor =
        EntityExtraction.getClient(EntityExtractorOptions.Builder(EntityExtractorOptions.ENGLISH).build())

    override suspend fun isReady(): Boolean =
        runCatching { RemoteModelManager.getInstance().isModelDownloaded(model).await() }.getOrDefault(false)

    override suspend fun prepare(): Boolean = runCatching {
        use { it.downloadModelIfNeeded().await() }
        true
    }.getOrDefault(false)

    override suspend fun annotate(text: String): List<EntitySpan> {
        if (text.isBlank() || !isReady()) return emptyList()
        return use { c ->
            c.annotate(EntityExtractionParams.Builder(text).build()).await().flatMap { a ->
                a.entities.mapNotNull { e -> map(e.type)?.let { EntitySpan(a.start, a.end, it) } }
            }
        }
    }

    private fun map(type: Int): SensitiveType? = when (type) {
        Entity.TYPE_ADDRESS -> SensitiveType.ADDRESS
        Entity.TYPE_EMAIL -> SensitiveType.EMAIL
        Entity.TYPE_PHONE -> SensitiveType.PHONE
        Entity.TYPE_PAYMENT_CARD -> SensitiveType.CARD_NUMBER
        Entity.TYPE_IBAN -> SensitiveType.IBAN
        Entity.TYPE_MONEY -> SensitiveType.MONEY
        Entity.TYPE_TRACKING_NUMBER -> SensitiveType.TRACKING_NUMBER
        else -> null // URLs, dates, flight numbers, ISBNs: not sensitive by default
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class EntityEngineModule {
    @Binds abstract fun bind(impl: MlKitEntityEngine): EntityEngine
}
