package com.mops1k.smotrishka.tv.ui.common

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * TDD-спецификация файлового ввода-вывода документов: чтение и запись идут на переданном
 * IO-диспетчере, а не на вызывающем потоке, поэтому большой файл не блокирует UI.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DocumentFileIoTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `чтение файла выполняется на переданном диспетчере`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = File(tempFolder.root, "list.m3u").apply {
            writeText("#EXTM3U\n#EXTINF:-1,Первый\nhttp://example.com/one.m3u8\n")
        }
        val io = DocumentFileIo(context, StandardTestDispatcher(testScheduler))
        var result: Result<String>? = null

        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            result = io.readText(Uri.fromFile(file))
        }

        assertThat(result).isNull()
        advanceUntilIdle()
        job.join()

        assertThat(result?.getOrNull()).contains("#EXTM3U")
        assertThat(result?.getOrNull()).contains("http://example.com/one.m3u8")
    }

    @Test
    fun `запись файла выполняется на переданном диспетчере`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = File(tempFolder.root, "backup.json")
        val io = DocumentFileIo(context, StandardTestDispatcher(testScheduler))
        var result: Result<Unit>? = null

        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            result = io.writeText(Uri.fromFile(file), """{"schema":1}""")
        }

        assertThat(result).isNull()
        advanceUntilIdle()
        job.join()

        assertThat(result?.isSuccess).isTrue()
        assertThat(file.readText()).isEqualTo("""{"schema":1}""")
    }
}
