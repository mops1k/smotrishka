package com.mops1k.smotrishka.tv.ui.player

import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * TDD-спецификация ограничений локального HLS-кэша.
 */
class LocalHlsServerTest {

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `лимит байтов удаляет самые старые сегменты`() {
        val server = LocalHlsServer(maxCacheBytes = 20)
        val first = file("seg-1.ts")
        val second = file("seg-2.ts")
        val third = file("seg-3.ts")

        server.add(first, false)
        server.add(second, false)
        server.add(third, false)

        assertThat(first.exists()).isFalse()
        assertThat(second.exists()).isTrue()
        assertThat(third.exists()).isTrue()
        assertThat(server.entryCount).isEqualTo(2)
    }

    @Test
    fun `устаревшие сегменты удаляются`() {
        var now = 0L
        val server = LocalHlsServer(
            maxEntryAgeMs = 1_000,
            nowMillis = { now },
        )
        val old = file("seg-1.ts")
        val fresh = file("seg-2.ts")

        server.add(old, false)
        now = 1_001
        server.add(fresh, false)

        assertThat(old.exists()).isFalse()
        assertThat(fresh.exists()).isTrue()
        assertThat(server.entryCount).isEqualTo(1)
    }

    @Test
    fun `stop удаляет файлы кэша`() {
        val server = LocalHlsServer()
        val file = file("seg-1.ts")
        server.add(file, false)

        server.stop()

        assertThat(file.exists()).isFalse()
        assertThat(server.entryCount).isEqualTo(0)
    }

    private fun file(name: String): File =
        File(folder.root, name).apply { writeBytes(ByteArray(10)) }
}
