package com.mops1k.smotrishka.tv.core.data

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Учёт незавершённых импортов гида.
 *
 * Запись создаётся в начале импорта и удаляется только после полного разбора: если процесс
 * убили или сеть оборвалась, запись остаётся, и следующий запуск заново загружает этот гид.
 *
 * @param dao доступ к таблице состояний.
 */
@Singleton
class EpgImportTracker @Inject constructor(
    private val dao: EpgImportDao,
) {

    /**
     * Отмечает начало импорта.
     *
     * @param source адрес гида;
     * @param now текущий момент.
     */
    suspend fun start(source: String, now: Long) {
        android.util.Log.d("SmotrishkaSync", "epg import: начат ${RedactedUrl.of(source)}")
        dao.upsert(
            EpgImportEntity(
                source = source,
                running = true,
                startedAt = now,
                updatedAt = now,
                parsedChannels = 0,
                addedProgrammes = 0,
            ),
        )
    }

    /**
     * Записывает прогресс разбора.
     *
     * @param source адрес гида;
     * @param parsedChannels сколько каналов гида уже сохранено;
     * @param addedProgrammes сколько передач добавлено;
     * @param now текущий момент.
     */
    suspend fun progress(source: String, parsedChannels: Int, addedProgrammes: Int, now: Long) {
        val current = dao.bySource(source) ?: return
        dao.upsert(
            current.copy(
                updatedAt = now,
                parsedChannels = parsedChannels,
                addedProgrammes = addedProgrammes,
            ),
        )
    }

    /**
     * Отмечает импорт завершённым: запись удаляется.
     *
     * @param source адрес гида.
     */
    suspend fun finish(source: String) {
        android.util.Log.d("SmotrishkaSync", "epg import: завершён ${RedactedUrl.of(source)}")
        dao.delete(source)
    }

    /**
     * Отмечает импорт прерванным: запись остаётся для повтора.
     *
     * @param source адрес гида;
     * @param now текущий момент.
     */
    suspend fun interrupted(source: String, now: Long) {
        val current = dao.bySource(source) ?: return
        android.util.Log.d("SmotrishkaSync", "epg import: прерван ${RedactedUrl.of(source)}")
        dao.upsert(current.copy(running = false, updatedAt = now))
    }

    /**
     * Оставались ли незавершённые импорты этого источника.
     *
     * @param source адрес гида.
     */
    suspend fun isUnfinished(source: String): Boolean = dao.bySource(source) != null

    /** Все незавершённые импорты. */
    suspend fun unfinished(): List<EpgImportEntity> = dao.all()

    /**
     * Убирает запись об импорте, который больше не нужен.
     *
     * Например, гид пользователя пропущен, потому что на том же хосте уже загружен
     * провайдерский гид: его оборванная запись не должна навсегда оставаться «незавершённой».
     *
     * @param source адрес гида.
     */
    suspend fun discard(source: String) {
        if (dao.bySource(source) != null) {
            dao.delete(source)
            android.util.Log.d("SmotrishkaSync", "epg import: убрана ненужная запись ${RedactedUrl.of(source)}")
        }
    }

    /**
     * Удаляет записи импортов, которых больше нет среди активных источников.
     *
     * Запись от удалённого гида иначе навсегда оставалась бы «незавершённой» и заставляла
     * планировщик каждый старт считать, что гид нужно качать немедленно.
     *
     * @param activeSources адреса гидов, которые сейчас участвуют в обновлении;
     * @return сколько устаревших записей удалено.
     */
    suspend fun discardExcept(activeSources: Set<String>): Int {
        val stale = dao.all().filter { it.source !in activeSources }
        stale.forEach { dao.delete(it.source) }
        if (stale.isNotEmpty()) {
            android.util.Log.d(
                "SmotrishkaSync",
                "epg import: убраны устаревшие записи ${stale.size}",
            )
        }
        return stale.size
    }

    /**
     * Идёт ли сейчас хотя бы один импорт гида.
     *
     * Нужно экрану: пока гид пишется, у канала без текущей передачи показывается многоточие,
     * а не утверждение «Программы нет» — данные ещё могут появиться.
     */
    val running: Flow<Boolean> = dao.observeRunningCount().map { it > 0 }
}
