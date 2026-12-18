package com.mops1k.smotrishka.tv.core.data

import androidx.room.withTransaction
import com.mops1k.smotrishka.tv.core.model.Epg
import com.mops1k.smotrishka.tv.core.model.EpgChannel
import com.mops1k.smotrishka.tv.core.model.Programme
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * Программа передач в Room.
 *
 * Окно хранения: назад — глубина архива из настроек (до семи суток), вперёд — 48 часов.
 * «Сейчас/далее» этого хватает, а база не растёт бесконечно. Обрезка вызывается после
 * загрузки нового EPG и обязана совпадать с окном хранения, иначе выбранная глубина
 * архива не работает: передачи старше жёсткого порога удалялись бы сразу.
 *
 * @param database база каталога и программы;
 * @param mapper перевод модели в строки и обратно.
 */
class EpgStore(
    private val database: SmotrishkaDatabase,
    private val mapper: EpgMapper = EpgMapper(),
) {

    private val dao: EpgDao get() = database.epgDao()

    private val revisionCounter = AtomicLong(0)

    /**
     * Версия содержимого гида в пределах процесса.
     *
     * Растёт после каждой записи в базу. Нужна кэшам провайдера: они сверяют ревизию
     * вместо перечитывания тысяч каналов и передач на каждый экран.
     */
    val revision: Long get() = revisionCounter.get()

    /** Число передач в базе: поток обновляется после каждой записи гида. */
    val programmeCount: kotlinx.coroutines.flow.Flow<Int> = dao.observeProgrammeCount()

    /**
     * Заменяет программу передач целиком.
     *
     * @param epg разобранный XMLTV.
     */
    suspend fun replace(epg: Epg) {
        database.withTransaction {
            dao.deleteProgrammes()
            dao.deleteChannels()
            dao.insertChannels(epg.channels.map(mapper::toEntity))
            dao.insertProgrammes(epg.programmes.map { mapper.toEntity(it) })
        }
        markChanged()
    }

    /**
     * Заменяет программу провайдерского гида, сохраняя пользовательские дополнения.
     *
     * Все прежние передачи провайдера удаляются; пользовательские строки остаются, а
     * новая передача с тем же ключом «канал + начало» заменяет пользовательскую как более
     * приоритетная. Нужно не-потоковому пути загрузки гида.
     *
     * @param epg разобранный XMLTV провайдера.
     */
    suspend fun replaceProvider(epg: Epg) {
        database.withTransaction {
            dao.deleteProgrammesByOwner(PROGRAMME_OWNER_PROVIDER)
            if (epg.channels.isNotEmpty()) dao.insertChannels(epg.channels.map(mapper::toEntity))
            if (epg.programmes.isNotEmpty()) {
                dao.insertProgrammes(epg.programmes.map { mapper.toEntity(it) })
            }
            dao.deleteOrphanChannels()
        }
        markChanged()
    }

    /**
     * Дополняет программу передач пользовательским гидом, не перетирая уже загруженную.
     *
     * Публичные гиды покрывают не все каналы, поэтому программа из общего гида добавляет
     * только те передачи, которых ещё нет. Владелец новых строк — пользовательский гид:
     * последующее обновление провайдера их не удалит.
     *
     * @param epg разобранный XMLTV дополнительного источника.
     * @return сколько передач фактически добавлено.
     */
    suspend fun merge(epg: Epg): Int {
        var added = 0
        database.withTransaction {
            dao.insertChannels(epg.channels.map(mapper::toEntity))
            val entities = epg.programmes.map {
                mapper.toEntity(it, owner = PROGRAMME_OWNER_USER)
            }
            val inserted = dao.insertProgrammesMissing(entities)
            fillDescriptions(entities)
            added = inserted.count { it != -1L }
        }
        markChanged()
        return added
    }

    /**
     * Дописывает пачку передач пользовательского гида, не перетирая уже загруженные.
     *
     * Используется потоковым импортом публичных гидов: пачки приходят по мере разбора.
     * Новые строки помечаются владельцем-пользователем, чтобы провайдерский импорт мог
     * заменять только свои передачи.
     *
     * @param channels каналы EPG из той же пачки;
     * @param programmes передачи пачки.
     * @return сколько передач фактически добавлено.
     */
    suspend fun mergeBatch(channels: List<EpgChannel>, programmes: List<Programme>): Int {
        var added = 0
        database.withTransaction {
            if (channels.isNotEmpty()) dao.insertChannels(channels.map(mapper::toEntity))
            if (programmes.isNotEmpty()) {
                val entities = programmes.map {
                    mapper.toEntity(it, owner = PROGRAMME_OWNER_USER)
                }
                val inserted = dao.insertProgrammesMissing(entities)
                fillDescriptions(entities)
                added = inserted.count { it != -1L }
            }
        }
        markChanged()
        return added
    }

    /**
     * Записывает пачку провайдерского гида, заменяя свои передачи по каналу и времени.
     *
     * Все строки получают [token] текущего прохода импорта. После успешного разбора
     * [finishProviderImport] удалит строки провайдера, которые в этом проходе не обновились,
     * поэтому старые названия и исчезнувшие передачи не остаются в окне.
     *
     * @param channels каналы EPG из пачки;
     * @param programmes передачи пачки;
     * @param token идентификатор текущего прохода импорта провайдера.
     * @return сколько передач фактически добавлено.
     */
    suspend fun mergeProviderBatch(
        channels: List<EpgChannel>,
        programmes: List<Programme>,
        token: String,
    ): Int {
        var added = 0
        database.withTransaction {
            if (channels.isNotEmpty()) dao.insertChannels(channels.map(mapper::toEntity))
            if (programmes.isNotEmpty()) {
                val before = dao.countProgrammes()
                val entities = programmes.map {
                    mapper.toEntity(it, owner = PROGRAMME_OWNER_PROVIDER, importToken = token)
                }
                dao.insertProgrammes(entities)
                added = (dao.countProgrammes() - before).toInt().coerceAtLeast(0)
            }
        }
        markChanged()
        return added
    }

    /**
     * Завершает успешный импорт провайдерского гида.
     *
     * Удаляет его устаревшие передачи в окне импорта и каналы, у которых не осталось передач.
     * Пользовательские строки не затрагиваются: они дополняют программу и после обновления.
     *
     * @param token идентификатор прохода, которым помечены новые передачи;
     * @param from начало окна импорта;
     * @param to конец окна импорта.
     */
    suspend fun finishProviderImport(token: String, from: Instant, to: Instant) {
        var removed = 0
        database.withTransaction {
            removed = dao.deleteStaleProviderProgrammes(
                owner = PROGRAMME_OWNER_PROVIDER,
                token = token,
                fromAt = from.toEpochMilli(),
                toAt = to.toEpochMilli(),
            )
            removed += dao.deleteOrphanChannels()
        }
        if (removed > 0) markChanged()
    }

    /**
     * Дописывает описания уже загруженным передачам пачкой.
     *
     * Провайдерский гид и публичный могут описывать одну и ту же передачу: название и время
     * остаются провайдерскими, а описание дозаполняется, если его не было (замечание
     * Александра 09.11.2026: описаний не было нигде). Описания пачки складываются в
     * черновик и применяются одним UPDATE, без запроса на каждую передачу.
     *
     * @param entities передачи из импортированной пачки.
     */
    private suspend fun fillDescriptions(entities: List<ProgrammeEntity>) {
        val drafts = entities.mapNotNull { entity ->
            val description = entity.description?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            ProgrammeDescriptionDraft(
                channelId = entity.channelId,
                startAt = entity.startAt,
                description = description,
            )
        }
        if (drafts.isEmpty()) return
        dao.clearDescriptionDrafts()
        dao.insertDescriptionDrafts(drafts)
        dao.fillDescriptionsFromDrafts()
        dao.clearDescriptionDrafts()
    }

    /**
     * Очищает программу передач целиком.
     *
     * Нужно при смене источника и перед ручным обновлением: иначе на экране остаются передачи
     * прежнего провайдера, привязанные к тем же идентификаторам каналов.
     */
    suspend fun clear() {
        database.withTransaction {
            dao.deleteProgrammes()
            dao.deleteChannels()
        }
        markChanged()
    }

    /**
     * Очищает программу передач и сжимает файл базы.
     *
     * Нужно после неудачных импортов гидов: удалённые строки не уменьшают файл сами,
     * и база остаётся в сотни мегабайт (`VACUUM` переписывает её заново).
     */
    suspend fun compact() {
        clear()
        // VACUUM нельзя выполнять внутри транзакции — вызываем отдельно.
        database.openHelper.writableDatabase.execSQL("VACUUM")
    }

    /**
     * Передачи канала в интервале.
     *
     * @param channelId идентификатор канала EPG;
     * @param from начало интервала;
     * @param to конец интервала.
     */
    suspend fun programmes(channelId: String, from: Instant, to: Instant): List<Programme> =
        dao.programmes(channelId, from.toEpochMilli(), to.toEpochMilli())
            .map(mapper::toModel)
            // Один канал каталога может получать сетку из нескольких гидов, и одна и та же
            // передача приходит несколько раз. Правило дедупликации одно для всех экранов —
            // см. [withoutGuideDuplicates].
            .withoutGuideDuplicates()

    /**
     * Передачи всего окна сразу, сгруппированные по каналу EPG.
     *
     * Экран каналов раньше спрашивал базу отдельно на каждый канал: на каталоге в 3752 канала это
     * давало больше десяти секунд до появления списка. Один запрос на всё окно решает проблему.
     *
     * @param from начало интервала;
     * @param to конец интервала.
     */
    suspend fun programmesByChannel(from: Instant, to: Instant): Map<String, List<Programme>> =
        // Нижняя граница сдвинута на максимальную длительность передачи: иначе передачи,
        // начавшиеся до окна и всё ещё идущие, в выборку не попадут.
        dao.programmesStartingBetween(
            fromAt = from.minus(PROGRAMME_MAX_HOURS, ChronoUnit.HOURS).toEpochMilli(),
            toAt = to.toEpochMilli(),
        )
            .map(mapper::toModel)
            // Пересечение с окном проверяем уже в памяти — по индексированному диапазону.
            .filter { it.end.isAfter(from) }
            // Сначала группируем по каналу, и только потом склеиваем дубли из разных гидов:
            // иначе склейка сравнивала бы передачи разных каналов и теряла почти всё.
            .groupBy { it.channelId }
            // То же правило, что у одиночной выборки: одинаковое название и перекрытие.
            .mapValues { (_, programmes) -> programmes.withoutGuideDuplicates() }

    /**
     * Текущая и следующая передача каждого канала — без чтения всего окна.
     *
     * Возвращает время ещё в сетке гида: сдвиг канала применяет [EpgProvider].
     *
     * @param at момент «сейчас» в времени гида;
     * @param backHours сколько часов назад искать текущую передачу;
     * @param nextUntil до какого момента искать следующую передачу.
     */
    suspend fun currentProgrammes(
        at: Instant,
        backHours: Long,
        nextUntil: Instant,
    ): Map<String, CurrentGuideProgramme> {
        val fromAt = at.minus(
            maxOf(backHours, 0L) + PROGRAMME_MAX_HOURS,
            ChronoUnit.HOURS,
        ).toEpochMilli()
        val rows = dao.currentProgrammes(
            at = at.toEpochMilli(),
            fromAt = fromAt,
            nextUntil = nextUntil.toEpochMilli(),
        )
        return rows.groupBy { it.channelId }.mapNotNull { (channelId, channelRows) ->
            val programmes = channelRows.map { row ->
                Programme(
                    channelId = row.channelId,
                    title = row.title,
                    description = row.description,
                    start = Instant.ofEpochMilli(row.startAt),
                    end = Instant.ofEpochMilli(row.endAt),
                )
            }.withoutGuideDuplicates()
            val current = programmes.firstOrNull {
                !it.start.isAfter(at) && it.end.isAfter(at)
            } ?: return@mapNotNull null
            channelId to CurrentGuideProgramme(
                channelId = channelId,
                title = current.title,
                description = current.description,
                start = current.start,
                end = current.end,
                nextTitle = channelRows.first().nextTitle,
            )
        }.toMap()
    }

    /**
     * До какого момента гид покрывает эфир.
     *
     * По этому времени планируется обновление: гид обновляется за час до конца покрытия,
     * а не по расписанию «каждые N часов». Глубина покрытия зависит от источника и настроек.
     */
    suspend fun coverageEnd(): Instant? = dao.maxEndAt()?.let { Instant.ofEpochMilli(it) }

    /** Сколько каналов гида имеют иконку: по этому признаку видно, нужен ли переимпорт. */
    suspend fun iconCount(): Int = dao.countIcons()

    /**
     * Иконки каналов гида.
     *
     * @param epgIds нужные идентификаторы каналов гида.
     * @return соответствие «канал гида → адрес иконки» (только непустые).
     */
    suspend fun icons(epgIds: Collection<String>): Map<String, String> {
        if (epgIds.isEmpty()) return emptyMap()
        return dao.iconsFor(epgIds.toList())
            .mapNotNull { row -> row.iconUrl?.takeIf { it.isNotBlank() }?.let { row.id to it } }
            .toMap()
    }

    /** Каналы EPG. */
    suspend fun epgChannels(): List<EpgChannel> = dao.channels().map(mapper::toModel)

    /**
     * Канал гида по идентификатору.
     *
     * @param id идентификатор канала гида;
     * @return канал или `null`, если такого канала нет.
     */
    suspend fun epgChannel(id: String): EpgChannel? = dao.channel(id)?.let(mapper::toModel)

    /**
     * Сколько разных каналов имеют передачи в интервале.
     *
     * @param from начало интервала;
     * @param to конец интервала.
     */
    suspend fun coveredChannels(from: Instant, to: Instant): Int =
        dao.countCoveredChannels(from.toEpochMilli(), to.toEpochMilli())

    /**
     * Каналы гида, у которых есть передачи в интервале.
     *
     * Нужны, чтобы выбрать свежий гид, когда привязанный по `tvg-id` источник перестал
     * обновлять канал: у одного канала в разных гидах разные идентификаторы.
     *
     * @param from начало интервала;
     * @param to конец интервала.
     */
    suspend fun coveredChannelIds(from: Instant, to: Instant): Set<String> =
        dao.coveredChannelIds(
            fromAt = from.toEpochMilli(),
            toAt = to.toEpochMilli(),
            startFrom = from.minus(PROGRAMME_MAX_HOURS, ChronoUnit.HOURS).toEpochMilli(),
        ).toSet()

    /**
     * Каналы гида со свежими передачами вокруг момента.
     *
     * @param now текущий момент;
     * @param hours половина окна в часах: проверяются передачи от `now - hours` до `now + hours`.
     */
    suspend fun freshChannelIds(now: Instant, hours: Long = FRESH_HOURS): Set<String> =
        coveredChannelIds(now.minus(hours, ChronoUnit.HOURS), now.plus(hours, ChronoUnit.HOURS))

    /**
     * Похожи ли сетки двух каналов гида в окне.
     *
     * Сверяются времена начала передач с допуском: один и тот же канал в разных гидах имеет
     * одинаковую сетку, а разные каналы с похожим названием — нет. Строки-заглушки
     * («Програма відсутня», «Нет программы») не участвуют: у epg.one они занимают по 12 часов
     * и никогда не совпадают с реальной сеткой другого гида (проверено 10.11.2026).
     * Проверка защищает фолбэк на свежий гид от подмены программы чужого канала.
     *
     * @param first канал гида из сохранённой связи;
     * @param second канал гида-кандидата;
     * @param from начало окна сверки;
     * @param to конец окна сверки;
     * @return `true`, если совпала хотя бы половина передач (и минимум две), либо сверить
     *   нечем — у одного из каналов в окне нет настоящих передач.
     */
    suspend fun sameSchedule(first: String, second: String, from: Instant, to: Instant): Boolean {
        val left = dao.startsWithTitles(first, from.toEpochMilli(), to.toEpochMilli())
            .filterNot { EpgPlaceholders.isPlaceholder(it.title) }
            .map { it.startAt }
        val right = dao.startsWithTitles(second, from.toEpochMilli(), to.toEpochMilli())
            .filterNot { EpgPlaceholders.isPlaceholder(it.title) }
            .map { it.startAt }
        if (left.isEmpty() || right.isEmpty()) return true
        val common = left.count { start -> right.any { kotlin.math.abs(it - start) <= MINUTE_MS } }
        return common >= MIN_COMMON_PROGRAMMES && common * 2 >= minOf(left.size, right.size)
    }

    /**
     * Название передачи канала, идущей в момент.
     *
     * @param channelId канал гида;
     * @param at момент;
     * @return название или `null`, если передачи нет.
     */
    suspend fun currentTitle(channelId: String, at: Instant): String? =
        dao.currentTitle(channelId, at.toEpochMilli())

    /**
     * Каналы гида, у которых в момент идёт настоящая передача (не заглушка).
     *
     * Один запрос на весь гид: выбор свежего источника больше не делает отдельный
     * запрос на каждый канал каталога.
     *
     * @param now текущий момент;
     * @return идентификаторы каналов гида с настоящей передачей.
     */
    suspend fun realCurrentChannelIds(now: Instant): Set<String> {
        val at = now.toEpochMilli()
        return dao.currentTitles(
            at = at,
            fromAt = now.minus(PROGRAMME_MAX_HOURS, ChronoUnit.HOURS).toEpochMilli(),
        )
            .asSequence()
            .filterNot { EpgPlaceholders.isPlaceholder(it.title) }
            .map { it.channelId }
            .toSet()
    }

    /**
     * Удаляет передачи за пределами окна хранения.
     *
     * @param now текущий момент;
     * @param backHours сколько часов назад хранить — глубина архива из настроек.
     */
    suspend fun prune(now: Instant, backHours: Long) {
        dao.deleteOutside(
            fromAt = now.minus(backHours, ChronoUnit.HOURS).toEpochMilli(),
            toAt = now.plus(WINDOW_FORWARD_HOURS, ChronoUnit.HOURS).toEpochMilli(),
        )
        markChanged()
    }

    /** Отмечает, что содержимое гида изменилось: кэш провайдера обязан перечитаться. */
    private fun markChanged() {
        revisionCounter.incrementAndGet()
    }

    private companion object {
        const val WINDOW_FORWARD_HOURS = 48L

        /**
         * Максимальная длительность передачи: запас для нижней границы выборки.
         *
         * У epg.one строки-заглушки занимают по 12 часов, поэтому восьми часов не хватало.
         */
        const val PROGRAMME_MAX_HOURS = 12L

        /** Половина окна свежести гида: столько часов назад и вперёд ищем передачи. */
        const val FRESH_HOURS = 12L

        /** Допуск при сверке сеток: время начала может отличаться на несколько минут. */
        const val MINUTE_MS = 10L * 60_000L

        /** Минимум общих передач, чтобы считать сетки одинаковыми: у «умирающего» гида
         * за сутки может остаться одна настоящая передача, и одного совпадения достаточно. */
        const val MIN_COMMON_PROGRAMMES = 1
    }
}
