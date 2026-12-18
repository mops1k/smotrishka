package com.mops1k.smotrishka.tv.core.vod.domain.port

import com.mops1k.smotrishka.tv.core.vod.domain.VodFavorites
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

/**
 * Хранилище избранного медиатеки.
 *
 * Хранится снапшот карточки: избранное показывается и без связи с порталом.
 */
interface VodFavoritesPort {

    /** Текущее избранное в порядке показа. */
    val favorites: Flow<VodFavorites>

    /**
     * Заменяет избранное целиком — так его сохраняет use case после переключения.
     *
     * @param favorites новое состояние.
     */
    suspend fun replace(favorites: VodFavorites)

    /**
     * Атомарно читает и заменяет избранное.
     *
     * Нужно для переключения карточки: два параллельных переключения не должны затирать
     * изменения друг друга. Реализация сериализует вызов; по умолчанию — чтение и замена.
     *
     * @param transform преобразование текущего состояния;
     * @return новое состояние.
     */
    suspend fun update(transform: suspend (VodFavorites) -> VodFavorites): VodFavorites {
        val updated = transform(favorites.first())
        replace(updated)
        return updated
    }

    /** Очищает избранное — при смене или отключении портала. */
    suspend fun clear()
}
