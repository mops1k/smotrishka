package com.mops1k.smotrishka.tv.ui.player

import com.google.common.truth.Truth.assertThat
import com.mops1k.smotrishka.tv.core.model.ArchiveInfo
import com.mops1k.smotrishka.tv.core.model.CatchupMode
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

/**
 * TDD-спецификация архивного воспроизведения на уровне контроллера.
 *
 * Контроллер не зависит от OSD: окно продвигается по событию плеера, а не по видимости меню.
 * Поэтому несколько окон подряд проверяются обычными вызовами, без Compose.
 */
class PlayerArchiveControllerTest {

    private val programmeStart: Instant = Instant.parse("2026-11-02T12:00:00Z")
    private val programmeEnd: Instant = Instant.parse("2026-11-02T13:00:00Z")
    private val now: Instant = Instant.parse("2026-11-02T20:00:00Z")
    private val clock: Clock = Clock.fixed(now, ZoneOffset.UTC)

    private val streamUrl = "http://example.com/arch/index.m3u8?token=abc"

    private fun controller(
        mode: CatchupMode = CatchupMode.DEFAULT,
        source: String? = null,
        days: Int = 7,
    ) = PlayerArchiveController(
        archive = ArchiveInfo(mode = mode, source = source, days = days),
        streamUrl = streamUrl,
        programmeStart = programmeStart,
        programmeEnd = programmeEnd,
        clock = clock,
    )

    @Test
    fun `начальный адрес содержит utc, utcend, lutc и сохраняет токен`() {
        val state = controller().state.value

        assertThat(state.url).isEqualTo(
            "$streamUrl&utc=${programmeStart.epochSecond}" +
                "&utcend=${programmeEnd.epochSecond}&lutc=${now.epochSecond}",
        )
        assertThat(state.windowOffsetSeconds).isEqualTo(0L)
        assertThat(state.seekInsideWindowMs).isEqualTo(0L)
        assertThat(state.error).isNull()
    }

    @Test
    fun `несколько закончившихся окон подряд сдвигают запрос`() {
        val controller = controller()

        controller.onWindowEnded(60_000L)
        controller.onWindowEnded(60_000L)

        val state = controller.state.value
        assertThat(state.windowOffsetSeconds).isEqualTo(120L)
        assertThat(state.seekInsideWindowMs).isEqualTo(0L)
        assertThat(state.url).contains("utc=${programmeStart.epochSecond + 120}")
        assertThat(state.url).contains("utcend=${programmeEnd.epochSecond}")
        assertThat(state.url).contains("lutc=${now.epochSecond}")
    }

    @Test
    fun `нулевая длительность окна не откатывает архив`() {
        val controller = controller()

        controller.onWindowEnded(0L)

        assertThat(controller.state.value.windowOffsetSeconds)
            .isEqualTo(PlayerArchiveController.MIN_WINDOW_MS / 1000L)
    }

    @Test
    fun `переход вглубь передачи берёт окно с запасом перед целью`() {
        val controller = controller()

        controller.seekTo(120_000L)

        val state = controller.state.value
        assertThat(state.windowOffsetSeconds).isEqualTo(108L)
        assertThat(state.seekInsideWindowMs).isEqualTo(12_000L)
        assertThat(state.url).contains("utc=${programmeStart.epochSecond + 108}")
    }

    @Test
    fun `переход в начало передачи не уводит старт за цель`() {
        val controller = controller()

        controller.seekTo(5_000L)

        val state = controller.state.value
        assertThat(state.windowOffsetSeconds).isEqualTo(0L)
        assertThat(state.seekInsideWindowMs).isEqualTo(5_000L)
    }

    @Test
    fun `режим append получает путь архива и сохраняет токен`() {
        val state = controller(mode = CatchupMode.APPEND).state.value

        assertThat(state.url).isEqualTo(
            "http://example.com/arch/index.m3u8/${programmeStart.epochSecond}/" +
                "${programmeEnd.epochSecond}?token=abc",
        )
    }

    @Test
    fun `неизвестный режим даёт ошибку вместо адреса`() {
        val state = controller(mode = CatchupMode.UNKNOWN).state.value

        assertThat(state.url).isNull()
        assertThat(state.error).contains("формат")
    }
}
