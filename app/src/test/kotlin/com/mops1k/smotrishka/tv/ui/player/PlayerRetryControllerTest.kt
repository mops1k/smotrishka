package com.mops1k.smotrishka.tv.ui.player

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test

/**
 * TDD-спецификация отменяемой отложенной попытки.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PlayerRetryControllerTest {

    @Test
    fun `отложенная попытка выполняется после паузы`() = runTest {
        val controller = PlayerRetryController(this)
        var fired = false

        controller.schedule(1_000) { fired = true }
        advanceTimeBy(999)
        assertThat(fired).isFalse()

        advanceTimeBy(1)
        runCurrent()
        assertThat(fired).isTrue()
    }

    @Test
    fun `новая попытка отменяет предыдущую`() = runTest {
        val controller = PlayerRetryController(this)
        val events = mutableListOf<String>()

        controller.schedule(1_000) { events += "первая" }
        advanceTimeBy(500)
        controller.schedule(1_000) { events += "вторая" }
        advanceTimeBy(1_500)

        assertThat(events).containsExactly("вторая")
    }

    @Test
    fun `отмена не даёт попытке выполниться`() = runTest {
        val controller = PlayerRetryController(this)
        var fired = false

        controller.schedule(1_000) { fired = true }
        controller.cancel()
        advanceTimeBy(2_000)

        assertThat(fired).isFalse()
    }

    @Test
    fun `после выполнения можно запланировать новую попытку`() = runTest {
        val controller = PlayerRetryController(this)
        val events = mutableListOf<String>()

        controller.schedule(1_000) { events += "первая" }
        advanceTimeBy(1_000)
        runCurrent()
        controller.schedule(1_000) { events += "вторая" }
        advanceTimeBy(1_000)
        runCurrent()

        assertThat(events).containsExactly("первая", "вторая").inOrder()
    }
}
