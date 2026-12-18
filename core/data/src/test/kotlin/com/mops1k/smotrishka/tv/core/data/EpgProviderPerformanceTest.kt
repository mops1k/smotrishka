package com.mops1k.smotrishka.tv.core.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.mops1k.smotrishka.tv.core.model.Channel
import com.mops1k.smotrishka.tv.core.model.ChannelId
import com.mops1k.smotrishka.tv.core.model.Epg
import com.mops1k.smotrishka.tv.core.model.EpgChannel
import com.mops1k.smotrishka.tv.core.model.Programme
import com.mops1k.smotrishka.tv.core.playlist.EpgMatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.Instant
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executor

/**
 * Характеристики стоимости [EpgProvider]: сколько SQL он делает на вход в гид.
 *
 * Это регрессионные тесты против возврата запроса «текущей передачи» на каждый канал,
 * полного чтения таблицы передач и пересборки индекса гида на каждый вызов экрана.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EpgProviderPerformanceTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var database: SmotrishkaDatabase
    private lateinit var store: EpgStore
    private lateinit var channelStore: ChannelEpgStore
    private lateinit var settingsStore: PlayerSettingsStore
    private lateinit var settingsScope: CoroutineScope
    private lateinit var provider: EpgProvider

    // Журнал наполняется из Room QueryCallback и читается в проверках: CopyOnWriteArrayList
    // безопасен при итерации во время записи, иначе возможен ConcurrentModificationException.
    private val executed = CopyOnWriteArrayList<ExecutedQuery>()
    private val now: Instant = Instant.parse("2026-11-09T20:00:00Z")

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            SmotrishkaDatabase::class.java,
        ).setQueryCallback(
            RoomDatabase.QueryCallback { sql, bindArgs ->
                executed += ExecutedQuery(sql = sql, bindArgs = bindArgs.toList())
            },
            Executor { command -> command.run() },
        )
            // Запросы и транзакции идут в потоке теста: журнал запросов не дозаписывается
            // параллельно с проверками.
            .allowMainThreadQueries()
            .setQueryExecutor { command -> command.run() }
            .setTransactionExecutor { command -> command.run() }
            .build()
        store = EpgStore(database)
        settingsScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        settingsStore = PlayerSettingsStore(
            PreferenceDataStoreFactory.create(scope = settingsScope) {
                File(tempFolder.root, "epg.preferences_pb")
            },
        )
        channelStore = ChannelEpgStore(
            dao = database.channelEpgDao(),
            epgStore = store,
            epgMatcher = EpgMatcher(),
        )
        provider = EpgProvider(
            channelEpgStore = channelStore,
            epgStore = store,
            settingsStore = settingsStore,
        )
    }

    @After
    fun tearDown() {
        settingsScope.cancel()
        database.close()
    }

    @Test
    fun `links не читает текущую передачу по каждому каналу`() = runTest {
        seedGuides(count = 20)
        val channels = catalog(count = 20)

        executed.clear()
        val resolved = provider.links(channels = channels, now = now)

        assertThat(resolved).hasSize(20)
        assertThat(perChannelCurrentQueries()).isEqualTo(0)
    }

    @Test
    fun `schedule не читает текущую передачу канала по отдельному запросу`() = runTest {
        seedGuides(count = 1)
        val channel = catalog(count = 1).single()

        executed.clear()
        provider.schedule(
            channel = channel,
            from = now.minusSeconds(3600),
            to = now.plusSeconds(6 * 3600),
            now = now,
        )

        assertThat(perChannelCurrentQueries()).isEqualTo(0)
    }

    @Test
    fun `выборка свежих каналов ограничена по startAt`() = runTest {
        seedGuides(count = 2)

        executed.clear()
        provider.links(channels = catalog(count = 2), now = now)

        val covered = executed.filter { query ->
            query.sql.contains("SELECT DISTINCT channelId FROM programmes", ignoreCase = true)
        }
        assertThat(covered).isNotEmpty()
        covered.forEach { query ->
            assertThat(query.sql).contains("startAt >= ?")
        }
    }

    @Test
    fun `снимок гида перечитывается только после изменения гида`() = runTest {
        seedGuides(count = 2)
        val channels = catalog(count = 2)

        provider.links(channels = channels, now = now)
        val afterFirst = epgChannelQueries()
        provider.links(channels = channels, now = now)
        val afterSecond = epgChannelQueries()
        store.merge(
            Epg(
                channels = listOf(EpgChannel(id = "extra", displayName = "Лишний")),
                programmes = emptyList(),
            ),
        )
        provider.links(channels = channels, now = now)

        assertThat(afterFirst).isEqualTo(1)
        assertThat(afterSecond).isEqualTo(1)
        assertThat(epgChannelQueries()).isEqualTo(2)
    }

    @Test
    fun `пересборка связей сбрасывает закэшированный канал гида`() = runTest {
        seedGuides(count = 2)
        val base = Channel(
            id = ChannelId("catalog"),
            name = "Любое имя",
            streamUrl = "http://example.test/catalog.m3u8",
            epgId = "g1",
        )
        channelStore.rebuild(listOf(base))
        val first = provider.links(channels = listOf(base), now = now)

        val updated = base.copy(epgId = "g2")
        channelStore.rebuild(listOf(updated))
        val second = provider.links(channels = listOf(updated), now = now)

        assertThat(first[ChannelId("catalog")]).isEqualTo("g1")
        assertThat(second[ChannelId("catalog")]).isEqualTo("g2")
    }

    @Test
    fun `сдвиг одного канала не расширяет окно выборки для остальных`() = runTest {
        store.merge(
            Epg(
                channels = listOf(
                    EpgChannel(id = "g1", displayName = "Первый"),
                    EpgChannel(id = "g2", displayName = "Второй"),
                ),
                programmes = listOf(
                    Programme(
                        channelId = "g1",
                        title = "Сейчас",
                        start = now,
                        end = now.plusSeconds(3000),
                    ),
                    Programme(
                        channelId = "g2",
                        title = "Со сдвигом",
                        start = now.plusSeconds(12 * 3600),
                        end = now.plusSeconds(12 * 3600 + 3000),
                    ),
                ),
            ),
        )
        val first = Channel(
            id = ChannelId("c1"),
            name = "Первый",
            streamUrl = "http://example.test/c1.m3u8",
            epgId = "g1",
        )
        val second = Channel(
            id = ChannelId("c2"),
            name = "Второй",
            streamUrl = "http://example.test/c2.m3u8",
            epgId = "g2",
        )
        settingsStore.setEpgShift(channelId = "c2", hours = -12)

        executed.clear()
        val programmes = provider.current(
            channels = listOf(first, second),
            now = now,
            backHours = 6,
            forwardHours = 2,
        )

        // Два сдвига — два отдельных лёгких запроса «сейчас и далее»: у каждого своя
        // верхняя граница поиска следующей передачи, окно одного не расширяет другое.
        val currentQueries = executed.filter { query ->
            query.sql.contains("FROM programmes p WHERE p.startAt >= ?")
        }
        assertThat(currentQueries).hasSize(2)
        val windowEnds = currentQueries.flatMap { query ->
            query.bindArgs.filterIsInstance<Long>()
        }
        assertThat(windowEnds).contains(now.plusSeconds(2 * 3600).toEpochMilli())
        assertThat(windowEnds).contains(now.plusSeconds(14 * 3600).toEpochMilli())
        assertThat(programmes[ChannelId("c1")]?.title).isEqualTo("Сейчас")
        assertThat(programmes[ChannelId("c2")]?.title).isEqualTo("Со сдвигом")
    }

    @Test
    fun `current читает текущие строки и следующую передачу, а не всё окно`() = runTest {
        seedGuides(count = 2)

        executed.clear()
        provider.current(
            channels = catalog(count = 2),
            now = now,
            backHours = 6,
            forwardHours = 2,
        )

        val currentQueries = executed.filter { query ->
            query.sql.contains("FROM programmes p WHERE p.startAt >= ?")
        }
        assertThat(currentQueries).isNotEmpty()
        currentQueries.forEach { query ->
            assertThat(query.sql).contains("nextTitle")
            assertThat(query.sql).contains("p.endAt > ?")
        }
        assertThat(
            executed.any { query ->
                query.sql.contains("SELECT * FROM programmes WHERE startAt >= ? AND startAt <= ?")
            },
        ).isFalse()
    }

    @Test
    fun `название канала гида читается по идентификатору`() = runTest {
        seedGuides(count = 2)

        executed.clear()
        val name = provider.epgName("g1")

        val queries = executed.filter { query ->
            query.sql.contains("FROM epg_channels", ignoreCase = true)
        }
        assertThat(name).isEqualTo("Канал 1")
        assertThat(queries).hasSize(1)
        assertThat(queries.single().sql).contains("WHERE id = ?")
    }

    private fun perChannelCurrentQueries(): Int = executed.count { query ->
        query.sql.contains("SELECT title FROM programmes", ignoreCase = true) &&
            query.sql.contains("WHERE channelId = ?", ignoreCase = true)
    }

    private fun epgChannelQueries(): Int = executed.count { query ->
        query.sql.contains("SELECT * FROM epg_channels", ignoreCase = true)
    }

    /** Гиды с одним каналом на каждую единицу: канал каталога `cN` смотрит на гид `gN`. */
    private suspend fun seedGuides(count: Int) {
        val channels = (1..count).map { index ->
            EpgChannel(id = "g$index", displayName = "Канал $index")
        }
        val programmes = channels.map { channel ->
            Programme(
                channelId = channel.id,
                title = "Передача",
                start = now,
                end = now.plusSeconds(3000),
            )
        }
        store.merge(Epg(channels = channels, programmes = programmes))
    }

    private fun catalog(count: Int): List<Channel> = (1..count).map { index ->
        Channel(
            id = ChannelId("c$index"),
            name = "Канал $index",
            streamUrl = "http://example.test/c$index.m3u8",
            epgId = "g$index",
        )
    }

    /** Один выполненный запрос: текст SQL и аргументы — для проверки окон выборки. */
    private data class ExecutedQuery(val sql: String, val bindArgs: List<Any?>)
}
