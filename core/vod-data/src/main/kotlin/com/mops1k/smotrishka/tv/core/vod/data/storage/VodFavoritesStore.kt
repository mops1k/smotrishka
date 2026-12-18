package com.mops1k.smotrishka.tv.core.vod.data.storage

import com.mops1k.smotrishka.tv.core.vod.domain.VodFavorites
import com.mops1k.smotrishka.tv.core.vod.domain.port.VodFavoritesPort
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Избранное медиатеки поверх Room.
 *
 * Агрегат приходит с новым состоянием целиком, поэтому адаптер приводит таблицу к нему:
 * лишние строки удаляются, недостающие добавляются. Набор маленький, так что это дешевле,
 * чем вычислять разницу в use case. Изменения сериализуются мьютексом: параллельные
 * переключения карточек и очистка не затирают друг друга.
 *
 * @param dao доступ к таблице избранного.
 */
class VodFavoritesStore(private val dao: VodFavoritesDao) : VodFavoritesPort {

    private val mutex = Mutex()

    override val favorites: Flow<VodFavorites> = dao.observeAll().map { entities ->
        VodFavorites(entities.map { it.toDomain() })
    }

    override suspend fun replace(favorites: VodFavorites) {
        mutex.withLock { replaceLocked(favorites) }
    }

    override suspend fun update(
        transform: suspend (VodFavorites) -> VodFavorites,
    ): VodFavorites = mutex.withLock {
        val current = VodFavorites(dao.getAll().map { it.toDomain() })
        val updated = transform(current)
        replaceLocked(updated)
        updated
    }

    override suspend fun clear() {
        mutex.withLock { dao.clear() }
    }

    /** Замена под уже взятым мьютексом: удаляем пропавшие и пишем новые карточки. */
    private suspend fun replaceLocked(favorites: VodFavorites) {
        val incoming = favorites.items.associateBy { it.title.id.value }
        val stored = dao.getAll().map { it.titleId }.toSet()
        // Сначала удаляем то, чего больше нет, потом пишем новое: так не остаётся «хвостов».
        (stored - incoming.keys).forEach { dao.delete(it) }
        favorites.items.forEach { dao.upsert(it.toEntity()) }
    }
}
