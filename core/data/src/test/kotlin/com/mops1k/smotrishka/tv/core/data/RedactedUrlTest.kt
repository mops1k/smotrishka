package com.mops1k.smotrishka.tv.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RedactedUrlTest {

    @Test
    fun `скрывает логин пароль путь и query, оставляя схему и хост`() {
        val redacted = RedactedUrl.of(
            "https://user:secret@tv.example.com:8443/live/token-value/playlist.m3u8?token=abc123",
        )

        assertEquals("https://tv.example.com:8443/…", redacted)
        assertFalse(redacted.contains("secret"))
        assertFalse(redacted.contains("token"))
        assertFalse(redacted.contains("abc123"))
        assertFalse(redacted.contains("user"))
    }

    @Test
    fun `сокращает стандартный порт и не показывает путь файла`() {
        assertEquals("http://example.com/…", RedactedUrl.of("http://example.com/secret.m3u"))
        assertEquals("file://…", RedactedUrl.of("file:///storage/emulated/0/secret.m3u"))
    }

    @Test
    fun `некорректный адрес полностью скрывается`() {
        assertEquals("<url>", RedactedUrl.of("not a url"))
        assertEquals("", RedactedUrl.of(null))
    }

    @Test
    fun `text заменяет все ссылки внутри сообщения`() {
        val message = RedactedUrl.text(
            "не удалось https://example.com/live/secret?token=abc и http://host:8080/path/file.m3u8",
        )

        assertEquals("не удалось https://example.com/… и http://host:8080/…", message)
    }

    @Test
    fun `text оставляет обычный текст без изменений`() {
        assertTrue(RedactedUrl.text("гид недоступен").contains("гид недоступен"))
        assertEquals("", RedactedUrl.text(null))
    }
}
