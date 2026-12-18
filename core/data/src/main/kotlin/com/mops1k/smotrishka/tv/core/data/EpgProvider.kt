package com.mops1k.smotrishka.tv.core.data

import com.mops1k.smotrishka.tv.core.model.Channel
import com.mops1k.smotrishka.tv.core.model.ChannelId
import com.mops1k.smotrishka.tv.core.model.EpgChannel
import com.mops1k.smotrishka.tv.core.model.Programme
import com.mops1k.smotrishka.tv.core.playlist.EpgIndex
import com.mops1k.smotrishka.tv.core.playlist.EpgMatcher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Провайдер программы передач: единственная точка, где канал каталога сопоставляется с гидом.
 *
 * Экраны не знают ни про гиды, ни про порядок поиска — они спрашивают провайдер. Правила
 * (порядок, приоритет связей, свежесть источника, сверка сеток) живут здесь, поэтому правка
 * сопоставления не задевает экраны.
 *
 * Порядок выбора — [EpgProvider]: сохранённая связь → `tvg-id` → точное имя, а если у гида
 * нет свежих передач — брендовое имя без языковых суффиксов. Подмена по бренду может указать
 * на другой канал с похожим названием, поэтому перед ней сетки двух кандидатов сверяются
 * по временам начала передач ([EpgStore.sameSchedule]) (решение Александра 09.11.2026).
 *
 * @param channelEpgStore сохранённые связи каналов с гидом;
 * @param epgStore хранилище программы передач;
 * @param settingsStore настройки плеера: общий и поканальный сдвиги гида;
 * @param matcher сопоставитель каналов по `tvg-id` и названию.
 */
@Singleton
class EpgProvider @Inject constructor(
    private val channelEpgStore: ChannelEpgStore,
    private val epgStore: EpgStore,
    private val settingsStore: PlayerSettingsStore,
    private val matcher: EpgMatcher = EpgMatcher(),
) {

    /** Кэш снимка гида: гидов тысячи каналов, пересобирать их на каждый экран нельзя. */
    private val snapshotMutex = Mutex()

    @Volatile
    private var cachedSnapshot: GuideSnapshot? = null

    /** Кэш сохранённых связей: пересборка меняет ревизию и сбрасывает его. */
    @Volatile
    private var cachedStoredLinks: StoredLinks? = null

    /** Кэш выбранного гида на канал: экран не пересчитывает одно и то же. */
    private val linkCache = ConcurrentHashMap<ChannelId, CachedLink>()

    /**
     * Связи каналов каталога с каналами гида.
     *
     * Сохранённые связи читает сам провайдер: экраны не должны знать, откуда берётся
     * соответствие, и не должны копировать обход `ChannelEpgStore` (правило 09.11.2026).
     * Готовый выбор кэшируется до изменения гида, связей или конца минуты.
     *
     * @param channels каналы каталога;
     * @param now текущий момент: по нему определяются свежие каналы гида.
     */
    suspend fun links(channels: List<Channel>, now: Instant): Map<ChannelId, String> {
        if (channels.isEmpty()) return emptyMap()
        val storedState = storedLinks()
        val stored = storedState?.links.orEmpty()
        val storedRevision = channelEpgStore.revision
        val snapshot = snapshot(now)
        return withContext(Dispatchers.Default) {
            val result = LinkedHashMap<ChannelId, String>(channels.size)
            for (channel in channels) {
                val cached = cachedLink(channel, snapshot, storedRevision)
                val epgId = if (cached != null) {
                    cached.epgId
                } else {
                    val chosen = choose(
                        channel = channel,
                        stored = stored,
                        index = snapshot.index,
                        covered = snapshot.covered,
                        realNow = snapshot.realNow,
                    )
                    val verified = chosen?.let { verified(channel, it, stored, snapshot.index, now) }
                    // Сбой чтения связей не кэшируем: иначе пустое соответствие
                    // залипло бы до следующей пересборки.
                    if (storedState != null) {
                        linkCache[channel.id] = CachedLink(
                            guideRevision = snapshot.guideRevision,
                            bucket = snapshot.bucket,
                            storedRevision = storedRevision,
                            channelFingerprint = fingerprint(channel),
                            epgId = verified,
                        )
                    }
                    verified
                }
                if (epgId != null) result[channel.id] = epgId
            }
            result
        }
    }

    /**
     * Канал гида для одного канала каталога.
     *
     * @param channel канал каталога;
     * @param now текущий момент.
     * @return канал гида или `null`, если гида нет.
     */
    suspend fun epgId(channel: Channel, now: Instant): String? =
        links(listOf(channel), now)[channel.id]

    /**
     * Связи каналов с гидом по готовой карте сохранённых связей.
     *
     * @param channels каналы каталога;
     * @param stored сохранённые связи;
     * @param now текущий момент.
     */
    suspend fun links(
        channels: List<Channel>,
        stored: Map<ChannelId, String>,
        now: Instant,
    ): Map<ChannelId, String> {
        if (channels.isEmpty()) return emptyMap()
        val snapshot = snapshot(now)
        return withContext(Dispatchers.Default) {
            channels.mapNotNull { channel ->
                val chosen = choose(
                    channel = channel,
                    stored = stored,
                    index = snapshot.index,
                    covered = snapshot.covered,
                    realNow = snapshot.realNow,
                ) ?: return@mapNotNull null
                val verified = verified(channel, chosen, stored, snapshot.index, now)
                if (verified != chosen) {
                    android.util.Log.d(
                        "SmotrishkaGuide",
                        "канал='${channel.name}' подмена $chosen отменена проверкой сеток",
                    )
                }
                channel.id to verified
            }.toMap()
        }
    }

    /**
     * Снимок гида на момент: каналы, индекс, свежие и «настоящие» каналы.
     *
     * Живёт до изменения гида ([EpgStore.revision]) или до перехода на следующую минуту:
     * свежесть зависит от времени. Пересобирается один раз, а не на каждый канал.
     *
     * @param now текущий момент.
     */
    private suspend fun snapshot(now: Instant): GuideSnapshot {
        val bucket = now.epochSecond / CACHE_BUCKET_SECONDS
        val guideRevision = epgStore.revision
        cachedSnapshot
            ?.takeIf { it.guideRevision == guideRevision && it.bucket == bucket }
            ?.let { return it }
        return snapshotMutex.withLock {
            cachedSnapshot
                ?.takeIf { it.guideRevision == guideRevision && it.bucket == bucket }
                ?.let { return@withLock it }
            val epgChannels = readOr<List<EpgChannel>?>(null) { epgStore.epgChannels() }
            val covered = readOr<Set<String>?>(null) { epgStore.freshChannelIds(now) }
            val realNow = readOr<Set<String>?>(null) { epgStore.realCurrentChannelIds(now) }
            val snapshot = GuideSnapshot(
                guideRevision = guideRevision,
                bucket = bucket,
                epgChannels = epgChannels.orEmpty(),
                index = buildIndex(epgChannels.orEmpty()),
                covered = covered.orEmpty(),
                realNow = realNow.orEmpty(),
            )
            // Неполный снимок (база занята) не кэшируем: следующий проход повторит чтение.
            if (epgChannels != null && covered != null && realNow != null) {
                cachedSnapshot = snapshot
            }
            snapshot
        }
    }

    /**
     * Сохранённые связи каналов с гидом по ревизии [ChannelEpgStore].
     *
     * @return связи или `null`, если прочитать не удалось: тогда результат не кэшируется.
     */
    private suspend fun storedLinks(): StoredLinks? {
        val revision = channelEpgStore.revision
        cachedStoredLinks?.takeIf { it.revision == revision }?.let { return it }
        val loaded = try {
            channelEpgStore.links()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            android.util.Log.w("SmotrishkaGuide", "сохранённые связи не прочитаны", error)
            return null
        }
        return StoredLinks(revision = revision, links = loaded).also { cachedStoredLinks = it }
    }

    /**
     * Готовый выбор гида для канала, если он сделан по тем же входным данным.
     */
    private fun cachedLink(
        channel: Channel,
        snapshot: GuideSnapshot,
        storedRevision: Long,
    ): CachedLink? = linkCache[channel.id]?.takeIf { cached ->
        cached.guideRevision == snapshot.guideRevision &&
            cached.bucket == snapshot.bucket &&
            cached.storedRevision == storedRevision &&
            cached.channelFingerprint == fingerprint(channel)
    }

    /** Отпечаток канала, от которого зависит выбор гида: имя и `tvg-id`. */
    private fun fingerprint(channel: Channel): String = "${channel.name}\u0000${channel.epgId.orEmpty()}"

    /**
     * Чтение с запасным значением; отмена корутины не глотается.
     */
    private suspend fun <T> readOr(default: T, block: suspend () -> T): T = try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        default
    }

    /**
     * Строит индекс: имена нормализуются параллельно на `Dispatchers.Default`.
     *
     * @param epgChannels каналы гида.
     */
    private suspend fun buildIndex(epgChannels: List<EpgChannel>): EpgIndex = coroutineScope {
        val names = epgChannels.chunked(INDEX_CHUNK)
            .map { chunk ->
                async(Dispatchers.Default) {
                    chunk.map { matcher.normalize(it.displayName) to matcher.brandName(it.displayName) }
                }
            }
            .awaitAll()
            .flatten()
        EpgIndex.fromNames(epgChannels, names, matcher)
    }

    /** Снимок гида: каналы, индекс и множества для выбора свежего источника. */
    private data class GuideSnapshot(
        val guideRevision: Long,
        val bucket: Long,
        val epgChannels: List<EpgChannel>,
        val index: EpgIndex,
        val covered: Set<String>,
        val realNow: Set<String>,
    )

    /** Сохранённые связи и версия, по которой они прочитаны. */
    private data class StoredLinks(
        val revision: Long,
        val links: Map<ChannelId, String>,
    )

    /** Готовый выбор гида и ключ, по которому он сделан. */
    private data class CachedLink(
        val guideRevision: Long,
        val bucket: Long,
        val storedRevision: Long,
        val channelFingerprint: String,
        val epgId: String?,
    )

    /**
     * Передачи канала каталога: канал гида определяется провайдером.
     *
     * @param channel канал каталога;
     * @param from начало окна;
     * @param to конец окна;
     * @param now текущий момент.
     */
    suspend fun programmes(
        channel: Channel,
        from: Instant,
        to: Instant,
        now: Instant,
    ): List<Programme> = withContext(Dispatchers.Default) {
        val epgId = epgId(channel, now) ?: return@withContext emptyList()
        epgStore.programmes(epgId, from, to)
    }

    /**
     * Передачи, которые идут сейчас, для списка каналов — единственная точка входа.
     *
     * Главный экран, оверлеи «Каналы» и «Недавние каналы» спрашивают передачу здесь: окно
     * выборки и сдвиг гида (общий и поканальный) считаются в одном месте, поэтому списки
     * не расходятся (указание Александра 11.11.2026).
     *
     * Окно выборки для каждого канала считается в его сдвиге: у канала со сдвигом −3 ч
     * «сейчас» для гида наступает через три часа, и без поправки передача не находилась
     * вовсе. Каналы группируются по сдвигу, поэтому один такой канал не расширяет
     * выборку остальным.
     *
     * Передачи запрашиваются лёгким запросом «сейчас и далее»: полное окно на несколько часов
     * вперёд читало бы тысячи лишних строк, а запрос на каждый канал — минутами.
     *
     * @param channels каналы каталога, по которым нужны передачи (только они, не весь каталог);
     * @param now текущий момент;
     * @param links готовые связи каналов с гидом, если экран их уже посчитал;
     * @param backHours сколько часов назад искать передачу;
     * @param forwardHours сколько часов вперёд искать передачу;
     * @return передача по идентификатору канала каталога; канала нет в ответе — передачи нет.
     */
    suspend fun current(
        channels: List<Channel>,
        now: Instant,
        links: Map<ChannelId, String>? = null,
        backHours: Long = NOW_BACK_HOURS,
        forwardHours: Long = NOW_FORWARD_HOURS,
    ): Map<ChannelId, NowProgramme> {
        if (channels.isEmpty()) return emptyMap()
        val matched = links
            ?: runCatchingCancellable { links(channels, now) }.getOrDefault(emptyMap())
        val shiftSettings = shiftSettings()
        val shiftSeconds = channels.associate { channel ->
            channel.id.value to
                (shiftSettings.own[channel.id.value] ?: shiftSettings.default).toLong() * 3600L
        }
        val windowTo = now.plus(forwardHours, ChronoUnit.HOURS)
        return withContext(Dispatchers.Default) {
            val result = LinkedHashMap<ChannelId, NowProgramme>()
            // Каналы группируются по сдвигу: каждому сдвигу — своё окно в его времени.
            // Раньше окно расширялось на максимальный сдвиг всего списка, и один
            // канал с большим сдвигом заставлял читать лишние часы для остальных.
            val byShift = channels.groupBy { channel ->
                shiftSeconds[channel.id.value] ?: 0L
            }
            for ((shift, group) in byShift) {
                val programmes = readOr<Map<String, CurrentGuideProgramme>>(emptyMap()) {
                    epgStore.currentProgrammes(
                        at = now.minusSeconds(shift),
                        backHours = backHours,
                        nextUntil = windowTo.minusSeconds(shift),
                    )
                }
                if (programmes.isEmpty()) continue
                for (channel in group) {
                    val epgId = matched[channel.id] ?: channel.epgId?.takeIf { it.isNotBlank() }
                        ?: continue
                    val nowGuide = programmes[epgId] ?: continue
                    result[channel.id] = NowProgramme(
                        title = nowGuide.title,
                        description = nowGuide.description,
                        start = nowGuide.start.plusSeconds(shift),
                        end = nowGuide.end.plusSeconds(shift),
                        nextTitle = nowGuide.nextTitle,
                    )
                }
            }
            result
        }
    }

    /**
     * Передача канала на заданный момент: и «сейчас», и архивный выбор.
     *
     * Момент приходит в показываемом (местном) времени, поэтому к сетке гида он приводится
     * через сдвиг канала: без этого в шапке плеера стояла чужая передача — та, что идёт
     * в это время по сетке сдвинутого гида (замечание Александра 11.11.2026).
     *
     * @param channel канал каталога;
     * @param moment момент в показываемом времени;
     * @return передача с границами уже в показываемом времени; `null` — гид её не знает.
     */
    suspend fun at(channel: Channel, moment: Instant): NowProgramme? {
        val shift = shiftSeconds(channel.id.value)
        val guideMoment = moment.minusSeconds(shift)
        val epgId = epgId(channel, guideMoment)
            ?: channel.epgId?.takeIf { it.isNotBlank() }
            ?: return null
        val schedule = runCatchingCancellable {
            epgStore.programmes(
                channelId = epgId,
                from = guideMoment.minus(MOMENT_WINDOW_HOURS, ChronoUnit.HOURS),
                to = guideMoment.plus(MOMENT_WINDOW_HOURS, ChronoUnit.HOURS),
            )
        }.getOrDefault(emptyList())
        val current = schedule.firstOrNull {
            !it.start.isAfter(guideMoment) && it.end.isAfter(guideMoment)
        } ?: return null
        return NowProgramme(
            title = current.title,
            description = current.description,
            start = current.start.plusSeconds(shift),
            end = current.end.plusSeconds(shift),
            nextTitle = schedule.firstOrNull { it.start.isAfter(guideMoment) }?.title,
        )
    }

    /**
     * Сдвиг гида канала в секундах: свой важнее общего (решение Александра 09.11.2026).
     *
     * @param channelId идентификатор канала каталога.
     */
    suspend fun shiftSeconds(channelId: String): Long {
        val shifts = shiftSettings()
        return (shifts.own[channelId] ?: shifts.default).toLong() * 3600L
    }

    /**
     * Момент, который сейчас играет у зрителя.
     *
     * Единственное место, где решается, «где мы»: в архиве это начало выбранной передачи,
     * в прямом эфире — текущее время. По нему плеер ставит фокус в «Телепрограмме» на ту
     * передачу, которую человек смотрит, а не на эфирную (указание Александра 11.11.2026).
     *
     * @param startEpochSeconds начало архивной передачи; `null` или [NO_START] — прямой эфир;
     * @param now текущий момент.
     */
    fun playbackMoment(startEpochSeconds: Long?, now: Instant): Instant =
        if (startEpochSeconds == null || startEpochSeconds == NO_START) {
            now
        } else {
            Instant.ofEpochSecond(startEpochSeconds)
        }

    /**
     * Полная телепрограмма канала: границы уже со сдвигом гида канала.
     *
     * Единственный вход для списков передач — экран телепрограммы, разворот карточки и панель
     * «Телепрограмма» в плеере: окно и сдвиг считаются здесь, поэтому сетки не расходятся.
     *
     * @param channel канал каталога;
     * @param from начало окна в показываемом времени;
     * @param to конец окна в показываемом времени;
     * @param now текущий момент.
     */
    suspend fun schedule(
        channel: Channel,
        from: Instant,
        to: Instant,
        now: Instant,
    ): List<Programme> {
        val shift = shiftSeconds(channel.id.value)
        val guideNow = now.minusSeconds(shift)
        val found = programmes(
            channel = channel,
            from = from.minusSeconds(shift),
            to = to.minusSeconds(shift),
            now = guideNow,
        )
        if (shift == 0L) return found
        return found.map {
            it.copy(start = it.start.plusSeconds(shift), end = it.end.plusSeconds(shift))
        }
    }

    /** Иконки каналов гида: у каталога провайдера своих адресов логотипов часто нет. */
    suspend fun epgIcons(epgIds: Set<String>): Map<String, String> =
        if (epgIds.isEmpty()) emptyMap() else runCatchingCancellable { epgStore.icons(epgIds) }.getOrDefault(emptyMap())

    /**
     * Логотипы каналов из гида для каналов без своего адреса.
     *
     * Сбор идёт в одном месте для главного экрана и панелей плеера (правило 09.11.2026).
     *
     * @param channels каналы каталога;
     * @param links соответствие каналов каталога каналам гида;
     * @return логотипы только для каналов, у которых своего адреса не было.
     */
    suspend fun logos(
        channels: List<Channel>,
        links: Map<ChannelId, String>,
    ): Map<ChannelId, String> {
        val withoutLogo = channels.filter { it.logoUrl.isNullOrBlank() }
        if (withoutLogo.isEmpty()) return emptyMap()
        val epgIds = withoutLogo.mapNotNull { links[it.id] }.toSet()
        if (epgIds.isEmpty()) return emptyMap()
        val icons = epgIcons(epgIds)
        if (icons.isEmpty()) return emptyMap()
        return withoutLogo.mapNotNull { channel ->
            links[channel.id]?.let { icons[it] }?.let { icon -> channel.id to icon }
        }.toMap()
    }

    /** Сколько передач в базе: экран перечитывает программу, когда это число меняется. */
    val programmeCount: Flow<Int> get() = epgStore.programmeCount

    /** Название канала гида — для диагностики сопоставления в журнале. */
    suspend fun epgName(epgId: String): String? =
        cachedSnapshot?.epgChannels?.firstOrNull { it.id == epgId }?.displayName
            ?: readOr<String?>(null) { epgStore.epgChannel(epgId)?.displayName }

    /** Сдвиги гида из настроек: поканальные и общий по умолчанию. */
    private suspend fun shiftSettings(): ShiftSettings = ShiftSettings(
        own = runCatchingCancellable { settingsStore.epgShifts.first() }.getOrDefault(emptyMap()),
        default = runCatchingCancellable { settingsStore.globalEpgShift.first() }.getOrDefault(0),
    )

    /** Сдвиги гида в часах: поканальные и общий по умолчанию. */
    private data class ShiftSettings(val own: Map<String, Int>, val default: Int)

    /**
     * Проверяет подмену гида по бренду.
     *
     * @return канал гида: выбранный, если подмены не было или сетки совпали, иначе привязанный.
     */
    private suspend fun verified(
        channel: Channel,
        chosen: String,
        stored: Map<ChannelId, String>,
        index: EpgIndex,
        now: Instant,
    ): String {
        val primary = index.primary(channel, stored) ?: return chosen
        if (primary == chosen) return chosen
        // Сверяем прошедшие сутки: у привязанного гида свежих передач нет по определению,
        // но за прошлый период сетка обычно есть.
        val same = runCatchingCancellable {
            epgStore.sameSchedule(
                first = primary,
                second = chosen,
                from = now.minus(VERIFY_HOURS, ChronoUnit.HOURS),
                to = now,
            )
        }.getOrDefault(true)
        if (!same) {
            android.util.Log.d(
                "SmotrishkaGuide",
                "подмена отменена: канал='${channel.name}' привязан=$primary кандидат=$chosen " +
                    "сетки за сутки не совпали",
            )
        }
        return if (same) chosen else primary
    }

    /**
     * Выбирает канал гида для канала каталога.
     *
     * Порядок (решения Александра 09–10.11.2026): привязанный гид, если он обновляется;
     * иначе канал того же бренда из свежего источника, причём предпочитается тот, где сейчас
     * идёт настоящая передача (а не заглушка «программа отсутствует»). Если свежих
     * одноимённых несколько и настоящей передачи нет ни у кого — не угадываем и оставляем
     * привязанный гид.
     *
     * @param channel канал каталога;
     * @param stored сохранённые связи;
     * @param index индекс каналов гида;
     * @param covered каналы гида с передачами в окне; пусто — свежесть неизвестна;
     * @param realNow каналы гида с настоящей передачей сейчас (без заглушек).
     */
    private fun choose(
        channel: Channel,
        stored: Map<ChannelId, String>,
        index: EpgIndex,
        covered: Set<String>,
        realNow: Set<String>,
    ): String? {
        val primary = index.primary(channel, stored)
        if (covered.isEmpty()) return primary
        val brandFresh = index.brandIds(channel).filter { it in covered && it != primary }
        val fresh = buildList {
            primary?.takeIf { it in covered }?.let(::add)
            addAll(brandFresh)
        }
        fresh.firstOrNull { it in realNow }?.let { return it }
        return primary?.takeIf { it in covered } ?: brandFresh.singleOrNull() ?: primary
    }

    companion object {
        /** Глубина программы передач назад от текущего момента. */
        const val SCHEDULE_BACK_HOURS = 12L

        /** Глубина программы передач вперёд от текущего момента. */
        const val SCHEDULE_FORWARD_HOURS = 24L

        /** Сколько секунд живёт снимок гида: свежесть зависит от времени. */
        private const val CACHE_BUCKET_SECONDS = 60L

        /** Глубина сверки сеток: сутки назад. */
        private const val VERIFY_HOURS = 24L

        /** Значение «архивной передачи нет»: прямой эфир. */
        private const val NO_START = -1L

        /** Размер пачки при параллельной нормализации имён гида. */
        private const val INDEX_CHUNK = 256

        /** Окно поиска текущей передачи для списка каналов: шесть часов назад. */
        private const val NOW_BACK_HOURS = 6L

        /** Окно поиска текущей передачи для списка каналов: два часа вперёд. */
        private const val NOW_FORWARD_HOURS = 2L

        /** Окно поиска передачи на момент: сутки, столько же у экрана телепрограммы. */
        private const val MOMENT_WINDOW_HOURS = 24L
    }
}
