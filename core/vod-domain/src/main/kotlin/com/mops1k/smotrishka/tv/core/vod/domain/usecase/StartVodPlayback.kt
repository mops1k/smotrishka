package com.mops1k.smotrishka.tv.core.vod.domain.usecase

import com.mops1k.smotrishka.tv.core.vod.domain.VodPlaybackProgress
import com.mops1k.smotrishka.tv.core.vod.domain.event.VodPlaybackStarted
import com.mops1k.smotrishka.tv.core.vod.domain.model.VodEpisodeNumber
import com.mops1k.smotrishka.tv.core.vod.domain.model.VodTitleId
import com.mops1k.smotrishka.tv.core.vod.domain.port.VodClock
import com.mops1k.smotrishka.tv.core.vod.domain.port.VodEventBus
import com.mops1k.smotrishka.tv.core.vod.domain.port.VodPlaybackProgressPort

/**
 * Отмечает начало просмотра и запоминает серию.
 *
 * Позиция той же незавершённой серии сохраняется: открытие карточки не должно обнулять
 * «Продолжить с …». Переход на другую серию и повторный запуск досмотренного фильма
 * начинаются с нуля: иначе следующая серия стартовала бы с конца прошлой, а досмотренный
 * фильм сразу упирался бы в конец.
 *
 * @param progressPort история просмотра;
 * @param eventBus шина событий;
 * @param clock время для события.
 */
class StartVodPlayback(
    private val progressPort: VodPlaybackProgressPort,
    private val eventBus: VodEventBus,
    private val clock: VodClock,
) {

    /**
     * Фиксирует старт просмотра.
     *
     * @param titleId карточка;
     * @param episodeId серия, если смотрят сезон;
     * @param episodeNumber номер серии.
     */
    suspend operator fun invoke(
        titleId: VodTitleId,
        episodeId: VodTitleId? = null,
        episodeNumber: VodEpisodeNumber? = null,
    ) {
        val now = clock.nowMillis()
        val updated = progressPort.update(titleId) { existing ->
            val episodeChanged = existing != null && existing.episodeId != episodeId
            val restart = existing != null && (existing.isFinished || episodeChanged)
            val identitySource = if (episodeChanged) null else existing
            (if (restart) VodPlaybackProgress(titleId = titleId) else existing ?: VodPlaybackProgress(titleId = titleId))
                .copy(
                    episodeId = episodeId ?: identitySource?.episodeId,
                    episodeNumber = episodeNumber ?: identitySource?.episodeNumber,
                    updatedAtMillis = now,
                )
        }
        eventBus.publish(
            VodPlaybackStarted(
                titleId = titleId,
                episodeId = updated.episodeId,
                occurredAtMillis = now,
            ),
        )
    }
}
