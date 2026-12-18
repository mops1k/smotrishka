package com.mops1k.smotrishka.tv.ui.player

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Единственная отложенная попытка восстановления потока.
 *
 * Новая попытка заменяет прежнюю, а отмена не даёт ей выполниться после ухода в фон
 * или смены плеера. Экран не держит собственные `Job` для каждого сбоя.
 *
 * @param scope область, в которой живёт попытка.
 */
class PlayerRetryController(private val scope: CoroutineScope) {

    private var job: Job? = null

    /**
     * Планирует попытку через паузу.
     *
     * @param delayMillis пауза перед выполнением;
     * @param action действие попытки.
     */
    fun schedule(delayMillis: Long, action: () -> Unit) {
        job?.cancel()
        job = scope.launch {
            delay(delayMillis)
            action()
        }
    }

    /** Отменяет ожидающую попытку. */
    fun cancel() {
        job?.cancel()
        job = null
    }
}
