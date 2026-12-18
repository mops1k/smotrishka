package com.mops1k.smotrishka.tv.core.data

import kotlinx.coroutines.CancellationException

/**
 * Аналог [runCatching], который не перехватывает отмену корутины.
 *
 * Обычные ошибки превращаются в [Result.failure], а [CancellationException] пробрасывается
 * дальше: иначе отменённая загрузка продолжала бы скрыто работать и публиковать устаревший
 * результат. Блок может вызывать `suspend`-функции, потому что функция встраиваемая.
 *
 * @param block действие, результат или ошибку которого нужно поймать.
 */
inline fun <T> runCatchingCancellable(block: () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Throwable) {
        Result.failure(error)
    }
