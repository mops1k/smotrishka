package com.mops1k.smotrishka.tv.core.vod.domain.port

import com.mops1k.smotrishka.tv.core.vod.domain.VodPlaybackProgress
import com.mops1k.smotrishka.tv.core.vod.domain.model.VodTitleId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

/**
 * Хранилище позиций просмотра медиатеки.
 *
 * Портал историю не отдаёт, поэтому «Продолжить с …» строится только на этом хранилище.
 */
interface VodPlaybackProgressPort {

    /** Все сохранённые позиции. */
    val progress: Flow<List<VodPlaybackProgress>>

    /**
     * Сохраняет позицию карточки (или серии).
     *
     * @param progress позиция просмотра.
     */
    suspend fun save(progress: VodPlaybackProgress)

    /**
     * Атомарно читает и сохраняет позицию карточки.
     *
     * Нужно для параллельных сохранений и перехода к следующей серии: чтение старого состояния
     * и запись не должны терять изменения друг друга. Реализация сериализует вызов; по умолчанию —
     * чтение и сохранение.
     *
     * @param titleId карточка (фильм или сезон);
     * @param transform преобразование текущей позиции карточки или `null`;
     * @return сохранённое состояние.
     */
    suspend fun update(
        titleId: VodTitleId,
        transform: suspend (VodPlaybackProgress?) -> VodPlaybackProgress,
    ): VodPlaybackProgress {
        val updated = transform(progress.first().firstOrNull { it.titleId == titleId })
        save(updated)
        return updated
    }

    /** Очищает историю — при смене или отключении портала. */
    suspend fun clear()
}
