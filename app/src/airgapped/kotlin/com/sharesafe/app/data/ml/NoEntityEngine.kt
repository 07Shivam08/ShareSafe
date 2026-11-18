package com.sharesafe.app.data.ml

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Airgapped flavour: no INTERNET permission, so the entity model can never be downloaded.
 * The app relies on OCR + the plain-code detectors (incl. email/phone fallbacks) instead.
 */
@Singleton
class NoEntityEngine @Inject constructor() : EntityEngine {
    override val supported = false
    override suspend fun isReady() = false
    override suspend fun prepare() = ModelState.NOT_SUPPORTED
    override suspend fun annotate(text: String): List<EntitySpan> = emptyList()
    override fun release() = Unit
}

@Module
@InstallIn(SingletonComponent::class)
abstract class EntityEngineModule {
    @Binds abstract fun bind(impl: NoEntityEngine): EntityEngine
}
