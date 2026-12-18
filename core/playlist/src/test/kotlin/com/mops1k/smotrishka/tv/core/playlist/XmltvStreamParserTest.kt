package com.mops1k.smotrishka.tv.core.playlist

import com.google.common.truth.Truth.assertThat
import com.mops1k.smotrishka.tv.core.model.Programme
import org.junit.Test
import java.io.ByteArrayInputStream
import java.time.Instant
import java.time.ZoneId

/**
 * TDD-спецификация потокового разбора XMLTV.
 *
 * Потоковый парсер — тот же контракт времени, что и обычный: не теряет 12-значные
 * значения и не отбрасывает явное смещение после пробела.
 */
class XmltvStreamParserTest {

    private val zone: ZoneId = ZoneId.of("Europe/Moscow")

    @Test
    fun `сохраняет смещение и двенадцатизначное время`() {
        val xml = """
            <tv>
              <channel id="one"><display-name>Первый</display-name></channel>
              <programme start="202611021200" stop="202611021300" channel="one">
                <title>Без секунд</title>
              </programme>
              <programme start="20261102120000 +0300" stop="20261102130000 +0300" channel="one">
                <title>Со смещением</title>
              </programme>
              <programme start="20261102120000" stop="20261102130000" channel="one">
                <title>Без зоны</title>
              </programme>
            </tv>
        """.trimIndent()

        val programmes = mutableListOf<Programme>()
        val parser = XmltvStreamParser(batchSize = 100, zoneId = zone)
        val parsed = parser.parse(
            input = ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)),
            onBatch = { batch, _ -> programmes += batch },
        )

        val expected = Instant.parse("2026-11-02T09:00:00Z")
        assertThat(parsed).isEqualTo(3)
        assertThat(programmes.map { it.title })
            .containsExactly("Без секунд", "Со смещением", "Без зоны").inOrder()
        assertThat(programmes.map { it.start }).containsExactly(expected, expected, expected)
        assertThat(programmes.map { it.end }).containsExactly(
            Instant.parse("2026-11-02T10:00:00Z"),
            Instant.parse("2026-11-02T10:00:00Z"),
            Instant.parse("2026-11-02T10:00:00Z"),
        )
    }
}
