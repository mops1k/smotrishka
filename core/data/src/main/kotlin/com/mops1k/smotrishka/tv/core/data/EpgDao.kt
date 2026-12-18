package com.mops1k.smotrishka.tv.core.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

/**
 * Доступ к программе передач.
 */
@Dao
interface EpgDao {

    /** Каналы EPG. */
    @Query("SELECT * FROM epg_channels")
    suspend fun channels(): List<EpgChannelEntity>

    /**
     * Передачи канала, попадающие в интервал, по возрастанию времени начала.
     *
     * Дубли из разных гидов здесь не отсеиваются: правило одно для всех экранов и живёт
     * в [withoutGuideDuplicates], иначе одиночная выборка и выборка окна (список каналов)
     * давали бы разные списки передач.
     */
    @Query(
        "SELECT * FROM programmes " +
            "WHERE channelId = :channelId AND endAt > :fromAt AND startAt < :toAt " +
            "ORDER BY startAt",
    )
    suspend fun programmes(channelId: String, fromAt: Long, toAt: Long): List<ProgrammeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChannels(channels: List<EpgChannelEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProgrammes(programmes: List<ProgrammeEntity>)

    /**
     * Вставляет только те передачи, которых ещё нет (ключ — канал и время начала).
     *
     * @return идентификаторы вставленных строк; для пропущенных конфликтом — `-1`.
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertProgrammesMissing(programmes: List<ProgrammeEntity>): List<Long>

    /** Наблюдение за числом передач: меняется, когда гид дописывается в базу. */
    @Query("SELECT COUNT(*) FROM programmes")
    fun observeProgrammeCount(): kotlinx.coroutines.flow.Flow<Int>

    /** Сколько передач сейчас в базе. */
    @Query("SELECT COUNT(*) FROM programmes")
    suspend fun countProgrammes(): Long

    /**
     * Сколько разных каналов имеют передачи в интервале — мера покрытия каталога.
     *
     * Нужна, чтобы не качать остальные публичные гиды, когда каталог уже накрыт.
     */
    @Query("SELECT COUNT(DISTINCT channelId) FROM programmes WHERE endAt > :fromAt AND startAt < :toAt")
    suspend fun countCoveredChannels(fromAt: Long, toAt: Long): Int

    /**
     * Каналы гида, у которых есть передача в окне: по ним выбирается самый свежий гид.
     *
     * Нижняя граница `startAt` задана с запасом на максимальную длительность передачи,
     * иначе запрос не использует индекс и читает всю таблицу (как в [programmesInRange]).
     */
    @Query(
        "SELECT DISTINCT channelId FROM programmes " +
            "WHERE startAt >= :startFrom AND startAt < :toAt AND endAt > :fromAt",
    )
    suspend fun coveredChannelIds(fromAt: Long, toAt: Long, startFrom: Long): List<String>

    /** Времена начала передач канала в окне: по ним сверяются сетки двух гидов. */
    @Query("SELECT startAt FROM programmes WHERE channelId = :channelId AND startAt >= :fromAt AND startAt <= :toAt")
    suspend fun startTimes(channelId: String, fromAt: Long, toAt: Long): List<Long>

    /** Названия и начала передач канала в окне: сверка сеток без строк-заглушек. */
    @Query(
        "SELECT startAt AS startAt, title AS title FROM programmes " +
            "WHERE channelId = :channelId AND startAt >= :fromAt AND startAt <= :toAt",
    )
    suspend fun startsWithTitles(
        channelId: String,
        fromAt: Long,
        toAt: Long,
    ): List<ProgrammeStartRow>

    /** Название передачи, идущей в момент: по ней выбирается гид с настоящей программой. */
    @Query(
        "SELECT title FROM programmes WHERE channelId = :channelId " +
            "AND startAt <= :at AND endAt > :at LIMIT 1",
    )
    suspend fun currentTitle(channelId: String, at: Long): String?

    /**
     * Названия всех передач, идущих в момент, одним запросом на весь гид.
     *
     * Нужно, чтобы выбор свежего гида не делал отдельный запрос на каждый канал каталога.
     * Нижняя граница `startAt` нужна индексу и учитывает 12-часовые строки-заглушки.
     */
    @Query(
        "SELECT channelId, title FROM programmes " +
            "WHERE startAt >= :fromAt AND startAt <= :at AND endAt > :at",
    )
    suspend fun currentTitles(at: Long, fromAt: Long): List<CurrentProgrammeRow>

    /**
     * Текущая передача каждого канала и её следующая — одним запросом на гид.
     *
     * Раньше список каналов читал все передачи окна на несколько часов вперёд, чтобы найти
     * одну текущую и одну следующую; на 3000 каналов это тысячи лишних строк и секунды
     * ожидания. Следующая передача ищется коррелированным подзапросом по первичному ключу
     * `(channelId, startAt)`, поэтому за пределы нужных строк запрос не выходит.
     *
     * @param at момент «сейчас» в времени гида;
     * @param fromAt нижняя граница начала текущей передачи;
     * @param nextUntil верхняя граница начала следующей передачи.
     */
    @Query(
        "SELECT p.channelId AS channelId, p.title AS title, p.description AS description, " +
            "p.startAt AS startAt, p.endAt AS endAt, " +
            "(SELECT n.title FROM programmes n " +
            "WHERE n.channelId = p.channelId AND n.startAt > :at AND n.startAt <= :nextUntil " +
            "ORDER BY n.startAt LIMIT 1) AS nextTitle " +
            "FROM programmes p " +
            "WHERE p.startAt >= :fromAt AND p.startAt <= :at AND p.endAt > :at " +
            "ORDER BY p.channelId, p.startAt",
    )
    suspend fun currentProgrammes(
        at: Long,
        fromAt: Long,
        nextUntil: Long,
    ): List<CurrentGuideProgrammeRow>

    /** Канал гида по идентификатору: для диагностики и точечных запросов. */
    @Query("SELECT * FROM epg_channels WHERE id = :id LIMIT 1")
    suspend fun channel(id: String): EpgChannelEntity?

    /** Передачи, пересекающиеся с интервалом: нужно для индекса поиска. */
    @Query("SELECT * FROM programmes WHERE endAt > :fromAt AND startAt < :toAt")
    suspend fun programmesInRange(fromAt: Long, toAt: Long): List<ProgrammeEntity>

    /**
     * Передачи, начавшиеся в интервале.
     *
     * В отличие от [programmesInRange] это условие опирается на индекс `startAt`: границы
     * заданы с двух сторон. Запрос «endAt > :fromAt AND startAt < :toAt» индекс не использует
     * и читает всю таблицу — на приставке это не укладывалось в 8 секунд (05.11.2026).
     */
    @Query("SELECT * FROM programmes WHERE startAt >= :fromAt AND startAt <= :toAt")
    suspend fun programmesStartingBetween(fromAt: Long, toAt: Long): List<ProgrammeEntity>

    /** Сколько каналов гида имеют иконку. */
    @Query("SELECT COUNT(*) FROM epg_channels WHERE iconUrl IS NOT NULL AND iconUrl != ''")
    suspend fun countIcons(): Int

    /** Иконки каналов гида для указанных идентификаторов. */
    @Query("SELECT id, iconUrl FROM epg_channels WHERE id IN (:ids)")
    suspend fun iconsFor(ids: List<String>): List<EpgIconRow>

    /** Последнее время окончания передачи: до какого момента гид покрывает эфир. */
    @Query("SELECT MAX(endAt) FROM programmes")
    suspend fun maxEndAt(): Long?

    @Query("DELETE FROM programmes")
    suspend fun deleteProgrammes()

    @Query("DELETE FROM epg_channels")
    suspend fun deleteChannels()

    /**
     * Удаляет передачи указанного владельца.
     *
     * Нужно для полной замены провайдерского гида в не-потоковом пути: пользовательские
     * дополнения при этом остаются в базе.
     */
    @Query("DELETE FROM programmes WHERE owner = :owner")
    suspend fun deleteProgrammesByOwner(owner: String): Int

    /**
     * Удаляет устаревшие передачи провайдера в окне импорта.
     *
     * Записи новой загрузки помечены токеном [token]; всё, что осталось от прошлых
     * проходов и не обновилось, удаляется. Пользовательские строки не трогаются.
     */
    @Query(
        "DELETE FROM programmes WHERE owner = :owner AND importToken != :token " +
            "AND startAt >= :fromAt AND startAt <= :toAt",
    )
    suspend fun deleteStaleProviderProgrammes(
        owner: String,
        token: String,
        fromAt: Long,
        toAt: Long,
    ): Int

    /** Удаляет каналы гида, у которых не осталось ни одной передачи. */
    @Query("DELETE FROM epg_channels WHERE id NOT IN (SELECT DISTINCT channelId FROM programmes)")
    suspend fun deleteOrphanChannels(): Int

    /** Складывает описания пачки во временную таблицу для пакетного дозаполнения. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDescriptionDrafts(drafts: List<ProgrammeDescriptionDraft>)

    /**
     * Дозаполняет пустые описания из черновиков одним запросом.
     *
     * Название, время и непустое описание существующей передачи не меняются.
     */
    @Query(
        "UPDATE programmes SET description = (" +
            "SELECT drafts.description FROM programme_description_drafts drafts " +
            "WHERE drafts.channelId = programmes.channelId AND drafts.startAt = programmes.startAt" +
            ") WHERE (description IS NULL OR description = '') AND EXISTS (" +
            "SELECT 1 FROM programme_description_drafts drafts " +
            "WHERE drafts.channelId = programmes.channelId AND drafts.startAt = programmes.startAt" +
            ")",
    )
    suspend fun fillDescriptionsFromDrafts(): Int

    /** Очищает таблицу черновиков после пакетного дозаполнения. */
    @Query("DELETE FROM programme_description_drafts")
    suspend fun clearDescriptionDrafts()

    /** Удаляет передачи, вышедшие за окно хранения. */
    @Query("DELETE FROM programmes WHERE startAt < :fromAt OR startAt > :toAt")
    suspend fun deleteOutside(fromAt: Long, toAt: Long)
}
