package com.mops1k.smotrishka.tv.ui.player

import com.google.common.truth.Truth.assertThat
import com.mops1k.smotrishka.tv.core.model.StreamHeaders
import org.junit.Test

/**
 * TDD-спецификация общих HTTP-заголовков канала.
 */
class PlayerHttpTest {

    private val headers = StreamHeaders(
        userAgent = "SmotrishkaTest/1.0",
        referrer = "http://ref.example.com/",
        headers = mapOf(
            "Cookie" to "session=abc",
            "X-Token" to "xyz",
        ),
    )

    @Test
    fun `запрос получает User-Agent, Referer, Cookie и прочие заголовки`() {
        val request = PlayerHttp.request("http://example.com/live.m3u8", headers).build()

        assertThat(request.header("User-Agent")).isEqualTo("SmotrishkaTest/1.0")
        assertThat(request.header("Referer")).isEqualTo("http://ref.example.com/")
        assertThat(request.header("Cookie")).isEqualTo("session=abc")
        assertThat(request.header("X-Token")).isEqualTo("xyz")
    }

    @Test
    fun `карта заголовков для Media3 содержит те же поля`() {
        assertThat(PlayerHttp.requestHeaders(headers)).containsExactly(
            "Cookie", "session=abc",
            "X-Token", "xyz",
            "User-Agent", "SmotrishkaTest/1.0",
            "Referer", "http://ref.example.com/",
        )
    }

    @Test
    fun `без заголовков запрос и карта пустые`() {
        val request = PlayerHttp.request("http://example.com/live.m3u8", null).build()

        assertThat(request.header("User-Agent")).isNull()
        assertThat(PlayerHttp.requestHeaders(null)).isEmpty()
    }
}
