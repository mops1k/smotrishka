package com.mops1k.smotrishka.tv.core.data.di

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * TDD-спецификация отдельного клиента медиатеки: интерактивные запросы портала не должны
 * наследовать длинные таймауты загрузки программы передач.
 */
class VodHttpClientConfigTest {

    @Test
    fun `у клиента медиатеки собственные короткие таймауты`() {
        val client = DataModule.vodHttpClient()

        assertThat(client.connectTimeoutMillis).isEqualTo(10_000)
        assertThat(client.readTimeoutMillis).isEqualTo(20_000)
        assertThat(client.writeTimeoutMillis).isEqualTo(20_000)
        assertThat(client.callTimeoutMillis).isEqualTo(30_000)
    }
}
