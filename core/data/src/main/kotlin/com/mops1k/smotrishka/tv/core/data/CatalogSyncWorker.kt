package com.mops1k.smotrishka.tv.core.data

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * Фоновая синхронизация: источник → каталог → программа передач.
 *
 * Обычный запуск обновляет всё. Задача гида приходит с режимом [MODE_GUIDE] и обновляет
 * только программу передач, не заменяя каталог: иначе плановое обновление гида за час до
 * конца покрытия лишний раз перечитывало бы плейлист и перестраивало список каналов.
 *
 * Успешный и частичный результат считаются успехом (данные обновились или каталог
 * остался рабочим), а полный сбой повторяется несколько раз с экспоненциальной паузой
 * силами WorkManager, чтобы не бить по серверу провайдера.
 *
 * @param sourceRepository активный источник;
 * @param updater обновление данных;
 * @param statusStore последний результат для экрана настроек.
 */
@HiltWorker
class CatalogSyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val sourceRepository: SourceRepository,
    private val updater: CatalogUpdater,
    private val statusStore: SyncStatusStore,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val source = sourceRepository.active() ?: return Result.success()
        val guideOnly = inputData.getString(KEY_MODE) == MODE_GUIDE
        val result = if (guideOnly) updater.updateGuide(source) else updater.update(source)

        return when (result) {
            is UpdateResult.Success -> {
                statusStore.save(result, System.currentTimeMillis())
                Result.success()
            }

            is UpdateResult.Partial -> {
                statusStore.save(result, System.currentTimeMillis())
                Result.success()
            }

            is UpdateResult.Failure -> {
                statusStore.save(result, System.currentTimeMillis())
                if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.failure()
            }
        }
    }

    companion object {
        /** Ключ режима в входных данных задачи. */
        const val KEY_MODE = "mode"

        /** Полный проход: каталог и программа передач. */
        const val MODE_FULL = "full"

        /** Только программа передач: каталог не трогаем. */
        const val MODE_GUIDE = "guide"

        private const val MAX_ATTEMPTS = 3
    }
}
