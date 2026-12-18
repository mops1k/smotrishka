package com.mops1k.smotrishka.tv.core.playlist

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

/**
 * TDD-спецификация времени XMLTV.
 *
 * Явное смещение — точный момент; время без смещения — местное время пояса устройства
 * на момент импорта. Смена пояса меняет результат, но не требует ручного сдвига EPG.
 */
class XmltvTimeTest {

    private val moscow: ZoneId = ZoneId.of("Europe/Moscow")
    private val yekaterinburg: ZoneId = ZoneId.of("Asia/Yekaterinburg")

    @Test
    fun `явное смещение задаёт точный момент`() {
        assertThat(XmltvTime.parse("20261102120000 +0300", moscow))
            .isEqualTo(Instant.parse("2026-11-02T09:00:00Z"))
    }

    @Test
    fun `нулевое смещение задаёт точный момент`() {
        assertThat(XmltvTime.parse("20261102120000 +0000", moscow))
            .isEqualTo(Instant.parse("2026-11-02T12:00:00Z"))
    }

    @Test
    fun `время без смещения толкуется в поясе импорта`() {
        assertThat(XmltvTime.parse("20261102120000", moscow))
            .isEqualTo(Instant.parse("2026-11-02T09:00:00Z"))
    }

    @Test
    fun `время без секунд разбирается в поясе импорта`() {
        assertThat(XmltvTime.parse("202611021200", moscow))
            .isEqualTo(Instant.parse("2026-11-02T09:00:00Z"))
    }

    @Test
    fun `смена пояса меняет момент времени без смещения`() {
        assertThat(XmltvTime.parse("20261102120000", yekaterinburg))
            .isEqualTo(Instant.parse("2026-11-02T07:00:00Z"))
    }

    @Test
    fun `iso время с явным смещением считается точным`() {
        assertThat(XmltvTime.parse("2026-11-02T12:00:00+03:00", yekaterinburg))
            .isEqualTo(Instant.parse("2026-11-02T09:00:00Z"))
    }
}
