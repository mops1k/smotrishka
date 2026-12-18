package com.mops1k.smotrishka.tv.core.data

import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.mops1k.smotrishka.tv.core.model.Epg
import com.mops1k.smotrishka.tv.core.model.EpgChannel
import com.mops1k.smotrishka.tv.core.model.Programme
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executor

/**
 * TDD-спецификация пакетной записи пользовательского гида.
 *
 * Раньше описание каждой существующей передачи дозаполнялось отдельным UPDATE, а число
 * добавленных передач считалось двумя `count(*)`. На большой пачке это N+1 запросов.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EpgStoreBatchQueryTest {

    private lateinit var database: SmotrishkaDatabase
    private lateinit var store: EpgStore
    // Журнал наполняется из Room QueryCallback и читается в проверках: CopyOnWriteArrayList
    // безопасен при итерации во время записи, иначе возможен ConcurrentModificationException.
    private val executed = CopyOnWriteArrayList<ExecutedQuery>()
    private val now: Instant = Instant.parse("2026-11-02T20:00:00Z")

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
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `пачка пользовательского гида обновляет описания без запроса на каждую передачу`() = runTest {
        val existingCount = 30
        val newCount = 20
        val existingStarts = (0 until existingCount).map { now.plusSeconds(it * 3600L) }
        store.replace(
            Epg(
                channels = listOf(EpgChannel(id = "one", displayName = "Первый")),
                programmes = existingStarts.map { start ->
                    Programme(
                        channelId = "one",
                        title = "Провайдер",
                        start = start,
                        end = start.plusSeconds(1800),
                    )
                },
            ),
        )
        val incoming = (0 until existingCount + newCount).map { index ->
            val start = now.plusSeconds(index * 3600L)
            Programme(
                channelId = "one",
                title = if (index < existingCount) "Чужое название" else "Пользовательская",
                start = start,
                end = start.plusSeconds(1800),
                description = "Описание $index",
            )
        }
        executed.clear()

        val added = store.mergeBatch(
            channels = listOf(EpgChannel(id = "one", displayName = "Первый")),
            programmes = incoming,
        )

        assertThat(added).isEqualTo(newCount)
        val fillQueries = executed.count {
            it.sql.contains("UPDATE programmes SET description", ignoreCase = true)
        }
        assertThat(fillQueries).isAtMost(1)
        val countQueries = executed.count {
            it.sql.contains("SELECT COUNT(*) FROM programmes", ignoreCase = true)
        }
        assertThat(countQueries).isEqualTo(0)

        val programmes = store.programmes(
            channelId = "one",
            from = now.minusSeconds(3600),
            to = now.plusSeconds((existingCount + newCount + 2) * 3600L),
        )
        assertThat(programmes).hasSize(existingCount + newCount)
        assertThat(programmes.filter { it.title == "Провайдер" }.map { it.description })
            .containsExactlyElementsIn((0 until existingCount).map { "Описание $it" }).inOrder()
        assertThat(programmes.filter { it.title == "Пользовательская" }.map { it.description })
            .containsExactlyElementsIn(
                (existingCount until existingCount + newCount).map { "Описание $it" },
            ).inOrder()
    }

    private data class ExecutedQuery(val sql: String, val bindArgs: List<Any?>)
}
