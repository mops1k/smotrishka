package com.mops1k.smotrishka.tv.core.data

import javax.inject.Inject
import javax.inject.Singleton

/**
 * Одноразовая миграция времени EPG при переходе на новую семантику XMLTV.
 *
 * Старый разбор считал время без смещения UTC и компенсировал это общим авто-сдвигом.
 * Теперь такое время читается в поясе устройства, поэтому старый авто-сдвиг обнуляется
 * (поканальные ручные сдвиги сохраняются). Накопленный гид хранит моменты в старой
 * семантике, поэтому его и отметки загрузки гидов нужно сбросить и перечитать заново.
 *
 * Миграция идемпотентна: версия семантики записывается последней, поэтому сбой на любом
 * шаге приводит к повтору при следующей синхронизации.
 *
 * @param settings настройки сдвигов и версии семантики;
 * @param epgStore хранилище программы передач;
 * @param guideState память об успешных загрузках гидов.
 */
@Singleton
class EpgTimeMigration @Inject constructor(
    private val settings: PlayerSettingsStore,
    private val epgStore: EpgStore,
    private val guideState: EpgGuideStateStore,
) {

    /** Выполняет миграцию, если она ещё не применена. */
    suspend fun migrateIfNeeded() {
        if (!settings.epgTimeMigrationPending()) return
        android.util.Log.d("SmotrishkaSync", "EPG time migration: очистка гида и старого авто-сдвига")
        epgStore.clear()
        guideState.clear()
        settings.prepareEpgTimeMigration()
        settings.completeEpgTimeMigration()
    }
}
