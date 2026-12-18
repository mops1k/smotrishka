package com.mops1k.smotrishka.tv.ui.player

import com.mops1k.smotrishka.tv.core.model.ArchiveInfo
import com.mops1k.smotrishka.tv.core.playlist.ArchiveRequest
import com.mops1k.smotrishka.tv.core.playlist.ArchiveUrlBuilder
import com.mops1k.smotrishka.tv.core.playlist.ArchiveUrlResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Clock
import java.time.Instant

/**
 * Архивное воспроизведение передачи: адрес текущего окна и позиция внутри него.
 *
 * Контроллер не знает про OSD и не зависит от него: окно продвигается по событию окончания
 * воспроизведения, а не по видимости меню. URL строит общий [ArchiveUrlBuilder], поэтому
 * режимы catchup и токен в query работают одинаково во всех местах.
 *
 * @param archive параметры архива канала;
 * @param streamUrl живой адрес канала вместе с query;
 * @param programmeStart начало передачи;
 * @param programmeEnd конец передачи;
 * @param clock текущее время для `now`-параметров и глубины архива;
 * @param builder общий построитель архивных адресов.
 */
class PlayerArchiveController(
    private val archive: ArchiveInfo?,
    private val streamUrl: String,
    private val programmeStart: Instant?,
    private val programmeEnd: Instant?,
    private val clock: Clock = Clock.systemUTC(),
    private val builder: ArchiveUrlBuilder = ArchiveUrlBuilder(),
) {

    private val _state = MutableStateFlow(ArchiveState())

    /** Текущее окно архива и его позиция для экрана. */
    val state: StateFlow<ArchiveState> = _state.asStateFlow()

    init {
        buildWindow(offsetSeconds = 0L, seekInsideMs = 0L)
    }

    /**
     * Окно провайдера доиграло: следующее начинается с его конца.
     *
     * @param windowDurationMs длительность доигранного окна.
     */
    fun onWindowEnded(windowDurationMs: Long) {
        val duration = windowDurationMs.coerceAtLeast(MIN_WINDOW_MS)
        buildWindow(
            offsetSeconds = state.value.windowOffsetSeconds + duration / 1000L,
            seekInsideMs = 0L,
        )
    }

    /**
     * Переход на позицию передачи.
     *
     * Окно берётся чуть раньше цели: иначе старт попадает в середину GOP и картинка остаётся
     * чёрной, пока плеер не дойдёт до ключевого кадра. У самого начала передачи запас
     * урезается, чтобы не выйти за её пределы.
     *
     * @param targetOffsetMs позиция от начала передачи.
     */
    fun seekTo(targetOffsetMs: Long) {
        val target = targetOffsetMs.coerceAtLeast(0L)
        val offsetSeconds = (target / 1000L - SEEK_PAD_SECONDS).coerceAtLeast(0L)
        buildWindow(
            offsetSeconds = offsetSeconds,
            seekInsideMs = (target - offsetSeconds * 1000L).coerceAtLeast(0L),
        )
    }

    private fun buildWindow(offsetSeconds: Long, seekInsideMs: Long) {
        val start = programmeStart?.plusSeconds(offsetSeconds)
        val result = builder.build(
            ArchiveRequest(
                streamUrl = streamUrl,
                archive = archive,
                programmeStart = start,
                programmeEnd = programmeEnd,
                now = clock.instant(),
            ),
        )
        _state.value = when (result) {
            is ArchiveUrlResult.Available -> ArchiveState(
                url = result.url,
                windowOffsetSeconds = offsetSeconds,
                seekInsideWindowMs = seekInsideMs,
            )

            is ArchiveUrlResult.Unavailable -> ArchiveState(
                url = null,
                windowOffsetSeconds = offsetSeconds,
                seekInsideWindowMs = 0L,
                error = result.reason,
            )
        }
    }

    /**
     * Состояние архивного окна.
     *
     * @param url адрес окна, `null` — архив недоступен;
     * @param windowOffsetSeconds сдвиг окна от начала передачи, секунды;
     * @param seekInsideWindowMs позиция старта внутри окна, миллисекунды;
     * @param error причина недоступности.
     */
    data class ArchiveState(
        val url: String? = null,
        val windowOffsetSeconds: Long = 0L,
        val seekInsideWindowMs: Long = 0L,
        val error: String? = null,
    )

    companion object {
        /** Минимальная длительность окна: нулевая длительность не должна откатывать архив. */
        const val MIN_WINDOW_MS = 30_000L

        /** Запас перед целью перемотки, секунды. */
        private const val SEEK_PAD_SECONDS = 12L
    }
}
