package com.mops1k.smotrishka.tv.ui.player

import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * TDD-спецификация очистки кэша сегментов эфира.
 */
class SegmentCacheTest {

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `удаляет только seg-файлы`() {
        val cacheDir = folder.newFolder("cache")
        val first = File(cacheDir, "seg-1.ts").apply { writeText("1") }
        val second = File(cacheDir, "seg-2.ts").apply { writeText("2") }
        val other = File(cacheDir, "other.txt").apply { writeText("3") }

        SegmentCache.clear(cacheDir)

        assertThat(first.exists()).isFalse()
        assertThat(second.exists()).isFalse()
        assertThat(other.exists()).isTrue()
    }
}
