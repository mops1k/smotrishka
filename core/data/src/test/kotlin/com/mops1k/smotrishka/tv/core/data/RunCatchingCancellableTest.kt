package com.mops1k.smotrishka.tv.core.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * TDD-спецификация обёртки [runCatchingCancellable]: ошибки возвращаются результатом,
 * а отмена корутины всегда пробрасывается дальше и не позволяет скрытой работе продолжиться.
 */
class RunCatchingCancellableTest {

    @Test
    fun `успешный блок возвращает значение`() {
        assertEquals(42, runCatchingCancellable { 42 }.getOrThrow())
    }

    @Test
    fun `обычное исключение становится failure`() {
        val result = runCatchingCancellable { error("сломано") }

        assertTrue(result.isFailure)
        assertEquals("сломано", result.exceptionOrNull()?.message)
    }

    @Test
    fun `CancellationException не проглатывается`() {
        try {
            runCatchingCancellable { throw CancellationException("остановлено") }
            fail("ожидалось пробрасывание CancellationException")
        } catch (expected: CancellationException) {
            assertEquals("остановлено", expected.message)
        }
    }

    @Test
    fun `после отмены корутины работа за обёрткой не продолжается`() = runTest {
        var continued = false
        val job = launch {
            runCatchingCancellable { awaitCancellation() }
            continued = true
        }
        yield()
        job.cancelAndJoin()

        assertFalse(continued)
    }
}
