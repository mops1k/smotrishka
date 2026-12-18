package com.mops1k.smotrishka.tv.core.playlist

import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Разбор времени XMLTV.
 *
 * Формат — `yyyyMMddHHmmss` или `yyyyMMddHHmm` с необязательным смещением:
 * `20261102120000 +0300`, `20261102120000`, `202611021200`. Явное смещение задаёт точный
 * момент. Время без смещения — местное время пояса устройства на момент импорта: так
 * провайдеры отдают сетку в часовом поясе зрителя, и ручной сдвиг для этого не нужен.
 * Дополнительно поддерживается ISO-8601 (в том числе со смещением).
 */
internal object XmltvTime {

    private val PATTERN = Regex("""(\d{4})(\d{2})(\d{2})(\d{2})(\d{2})(\d{2})?\s*([+-]\d{4})?""")

    /**
     * Разбирает время.
     *
     * @param raw значение атрибута `start`/`stop`;
     * @param zone пояс для времени без смещения; по умолчанию — пояс устройства на момент вызова.
     * @return момент времени либо `null`, если формат незнаком.
     */
    fun parse(raw: String?, zone: ZoneId = ZoneId.systemDefault()): Instant? {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return null
        return parseCompact(value, zone) ?: parseIso(value, zone)
    }

    /** Разбирает компактную запись XMLTV: дата, часы, минуты, необязательные секунды и смещение. */
    private fun parseCompact(value: String, zone: ZoneId): Instant? {
        val match = PATTERN.matchEntire(value) ?: return null
        val groups = match.groupValues
        return try {
            val local = LocalDateTime.of(
                groups[1].toInt(),
                groups[2].toInt(),
                groups[3].toInt(),
                groups[4].toInt(),
                groups[5].toInt(),
                groups[6].ifEmpty { "0" }.toInt(),
            )
            val offset = groups[7]
            if (offset.isEmpty()) {
                local.atZone(zone).toInstant()
            } else {
                local.toInstant(offsetOf(offset))
            }
        } catch (e: DateTimeException) {
            null
        }
    }

    /** Разбирает ISO-8601: со смещением — точный момент, без смещения — местное время пояса. */
    private fun parseIso(value: String, zone: ZoneId): Instant? {
        runCatching { OffsetDateTime.parse(value).toInstant() }.getOrNull()?.let { return it }
        runCatching { LocalDateTime.parse(value).atZone(zone).toInstant() }.getOrNull()?.let { return it }
        return null
    }

    private fun offsetOf(raw: String): ZoneOffset =
        ZoneOffset.of("${raw.substring(0, 3)}:${raw.substring(3, 5)}")
}
