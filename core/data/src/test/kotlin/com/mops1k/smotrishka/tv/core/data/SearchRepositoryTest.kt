package com.mops1k.smotrishka.tv.core.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.mops1k.smotrishka.tv.core.model.Category
import com.mops1k.smotrishka.tv.core.model.Channel
import com.mops1k.smotrishka.tv.core.model.ChannelId
import com.mops1k.smotrishka.tv.core.model.Epg
import com.mops1k.smotrishka.tv.core.model.EpgChannel
import com.mops1k.smotrishka.tv.core.model.Playlist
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

/**
 * TDD-спецификация поиска по каналам и программе передач.
 *
 * Поиск должен находить каналы по названию и только те передачи, которые идут сейчас, а
 * результат-передача — открывать канал каталога, а не канал гида. Прошедшие, архивные и
 * будущие передачи в выдачу не попадают.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SearchRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var database: SmotrishkaDatabase
    private lateinit var catalogStore: CatalogStore
    private lateinit var epgStore: EpgStore
    private lateinit var settingsStore: PlayerSettingsStore
    private lateinit var settingsScope: CoroutineScope
    private lateinit var channelEpgStore: ChannelEpgStore
    private lateinit var epgProvider: EpgProvider
    private lateinit var repository: SearchRepository

    private val now: Instant = Instant.parse("2026-12-18T12:00:00Z")

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            SmotrishkaDatabase::class.java,
        ).build()
        catalogStore = CatalogStore(database)
        epgStore = EpgStore(database)
        settingsScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        settingsStore = PlayerSettingsStore(
            PreferenceDataStoreFactory.create(scope = settingsScope) {
                File(tempFolder.root, "search.preferences_pb")
            },
        )
        channelEpgStore = ChannelEpgStore(
            dao = database.channelEpgDao(),
            epgStore = epgStore,
            epgMatcher = EpgMatcher(),
        )
        epgProvider = EpgProvider(
            channelEpgStore = channelEpgStore,
            epgStore = epgStore,
            settingsStore = settingsStore,
        )
        repository = SearchRepository(
            catalogStore = catalogStore,
            epgProvider = epgProvider,
        )
    }

    @After
    fun tearDown() {
        settingsScope.cancel()
        database.close()
    }

    @Test
    fun `текущая передача открывает канал каталога`() = runTest {
        playlist()
        guide()
        channelEpgStore.rebuild(catalogStore.playlist().channels)

        val results = search("утренн")

        val hit = results.single { it.kind == SearchHitKind.PROGRAMME }
        assertThat(hit.refId).isEqualTo("catalog-one")
        assertThat(hit.title).isEqualTo("утренние новости")
        assertThat(hit.subtitle).isEqualTo("Первый")
    }

    @Test
    fun `прошедшие архивные и будущие передачи не находятся`() = runTest {
        playlist()
        guide()
        channelEpgStore.rebuild(catalogStore.playlist().channels)

        assertThat(search("прошлый")).isEmpty()
        assertThat(search("архивный")).isEmpty()
        assertThat(search("будущая")).isEmpty()
    }

    @Test
    fun `канал находится по названию без учёта регистра`() = runTest {
        playlist()
        guide()
        channelEpgStore.rebuild(catalogStore.playlist().channels)

        val hit = search("перв").single { it.kind == SearchHitKind.CHANNEL }

        assertThat(hit.refId).isEqualTo("catalog-one")
        assertThat(hit.title).isEqualTo("Первый")
    }

    @Test
    fun `текущая передача меняется со временем без пересборки`() = runTest {
        playlist()
        guide()
        channelEpgStore.rebuild(catalogStore.playlist().channels)

        assertThat(search("следующий")).isEmpty()
        val later = search("следующий", now.plusSeconds(3600))
        val hit = later.single { it.kind == SearchHitKind.PROGRAMME }
        assertThat(hit.refId).isEqualTo("catalog-two")
        assertThat(hit.subtitle).isEqualTo("Второй")
    }

    @Test
    fun `после замены каталога поиск не держит старые каналы`() = runTest {
        playlist()
        guide()
        channelEpgStore.rebuild(catalogStore.playlist().channels)
        assertThat(search("перв").map { it.title }).contains("Первый")

        catalogStore.replaceCatalog(
            Playlist(
                categories = listOf(Category(id = "новые", name = "Новые")),
                channels = listOf(channel(id = "catalog-new", name = "Новый", epgId = "epg-new")),
            ),
        )

        assertThat(search("новы").map { it.refId }).contains("catalog-new")
        assertThat(search("перв")).isEmpty()
    }

    private suspend fun playlist() {
        catalogStore.replaceCatalog(
            Playlist(
                categories = listOf(Category(id = "основные", name = "Основные")),
                channels = listOf(
                    channel(id = "catalog-one", name = "Первый", epgId = "epg-one"),
                    channel(id = "catalog-two", name = "Второй", epgId = "epg-two"),
                ),
            ),
        )
    }

    private suspend fun guide() {
        epgStore.merge(
            Epg(
                channels = listOf(
                    EpgChannel(id = "epg-one", displayName = "Первый"),
                    EpgChannel(id = "epg-two", displayName = "Второй"),
                ),
                programmes = listOf(
                    programme("epg-one", "утренние новости", -1800, 1800),
                    programme("epg-one", "прошлый фильтр", -3600, -1800),
                    programme("epg-one", "архивный фильтр", -5400, -3600),
                    programme("epg-one", "будущая премьера", 3600, 7200),
                    programme("epg-two", "вечерний спорт", -600, 600),
                    programme("epg-two", "следующий выпуск", 3600, 5400),
                ),
            ),
        )
    }

    private fun channel(id: String, name: String, epgId: String) = Channel(
        id = ChannelId(id),
        name = name,
        streamUrl = "http://example.test/$id.m3u8",
        categoryId = "основные",
        epgId = epgId,
    )

    private suspend fun search(query: String, at: Instant = now): List<SearchHit> =
        repository.search(query, at.toEpochMilli())

    private fun programme(
        channelId: String,
        title: String,
        startOffsetSeconds: Long,
        endOffsetSeconds: Long,
    ) = Programme(
        channelId = channelId,
        title = title,
        start = now.plusSeconds(startOffsetSeconds),
        end = now.plusSeconds(endOffsetSeconds),
    )
}
