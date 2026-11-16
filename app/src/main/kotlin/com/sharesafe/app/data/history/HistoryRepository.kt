package com.sharesafe.app.data.history

import android.content.Context
import com.sharesafe.app.domain.model.Category
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class HistoryRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: HistoryDao,
) {
    private val dir get() = File(context.filesDir, "history").apply { mkdirs() }

    val entries: Flow<List<HistoryEntity>> = dao.observeAll()

    /** Copies an already-masked output into private storage and records it. */
    suspend fun record(maskedOutput: File, counts: Map<Category, Int>) = withContext(Dispatchers.IO) {
        val target = File(dir, "masked_${System.currentTimeMillis()}_${maskedOutput.name}")
        maskedOutput.copyTo(target, overwrite = true)
        dao.insert(
            HistoryEntity(
                createdAt = System.currentTimeMillis(),
                counts = encodeCounts(counts),
                maskedImagePath = target.absolutePath,
            ),
        )
    }

    suspend fun get(id: Long) = dao.get(id)

    suspend fun delete(entry: HistoryEntity) = withContext(Dispatchers.IO) {
        File(entry.maskedImagePath).delete()
        dao.delete(entry.id)
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        dao.clear()
        dir.listFiles()?.forEach { it.delete() }
    }

    companion object {
        fun encodeCounts(c: Map<Category, Int>) = c.entries.joinToString(";") { "${it.key.name}=${it.value}" }

        fun decodeCounts(s: String): Map<Category, Int> = s.split(';').mapNotNull { part ->
            val (k, v) = part.split('=').takeIf { it.size == 2 } ?: return@mapNotNull null
            val cat = Category.entries.find { it.name == k } ?: return@mapNotNull null
            cat to (v.toIntOrNull() ?: 0)
        }.toMap()
    }
}
