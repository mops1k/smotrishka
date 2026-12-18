package com.mops1k.smotrishka.tv.core.vod.data.storage

import com.mops1k.smotrishka.tv.core.vod.domain.VodPlaybackProgress
import com.mops1k.smotrishka.tv.core.vod.domain.model.VodTitleId
import com.mops1k.smotrishka.tv.core.vod.domain.port.VodPlaybackProgressPort
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * История просмотра медиатеки поверх Room.
 *
 * Изменения сериализуются мьютексом: параллельные сохранения позиции и переходы к сериям
 * не должны откатывать изменения друг друга.
 *
 * @param dao доступ к таблице истории.
 */
class VodProgressStore(private val dao: VodProgressDao) : VodPlaybackProgressPort {

    private val mutex = Mutex()

    override val progress: Flow<List<VodPlaybackProgress>> =
        dao.observeAll().map { entities -> entities.map { it.toDomain() } }

    override suspend fun save(progress: VodPlaybackProgress) {
        mutex.withLock { dao.upsert(progress.toEntity()) }
    }

    override suspend fun update(
        titleId: VodTitleId,
        transform: suspend (VodPlaybackProgress?) -> VodPlaybackProgress,
    ): VodPlaybackProgress = mutex.withLock {
        val existing = dao.getByTitleId(titleId.value)?.toDomain()
        val updated = transform(existing)
        dao.upsert(updated.toEntity())
        updated
    }

    override suspend fun clear() {
        mutex.withLock { dao.clear() }
    }
}
