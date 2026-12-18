package com.mops1k.smotrishka.tv.ui.player

import android.net.Uri
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.mops1k.smotrishka.tv.core.data.CatalogStore
import com.mops1k.smotrishka.tv.core.data.ChannelEpgStore
import com.mops1k.smotrishka.tv.core.data.EpgProvider
import com.mops1k.smotrishka.tv.core.data.EpgStore
import com.mops1k.smotrishka.tv.core.data.PlayerSettingsStore
import com.mops1k.smotrishka.tv.core.data.SmotrishkaDatabase
import com.mops1k.smotrishka.tv.core.model.ArchiveInfo
import com.mops1k.smotrishka.tv.core.model.CatchupMode
import com.mops1k.smotrishka.tv.core.model.Category
import com.mops1k.smotrishka.tv.core.model.Channel
import com.mops1k.smotrishka.tv.core.model.ChannelId
import com.mops1k.smotrishka.tv.core.model.Epg
import com.mops1k.smotrishka.tv.ui.player.RecentChannelRef
import com.mops1k.smotrishka.tv.core.model.EpgChannel
import com.mops1k.smotrishka.tv.core.model.Playlist
import com.mops1k.smotrishka.tv.core.model.Programme
import com.mops1k.smotrishka.tv.core.model.StreamHeaders
import com.mops1k.smotrishka.tv.core.playlist.EpgMatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

/**
 * TDD-спецификация плеера: по id канала экран получает название и адрес потока из каталога,
 * а для неизвестного канала показывает понятную ошибку, а не пустой экран.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlayerViewModelTest {

    /** Сколько раз пробуем дождаться описания передачи в «Недавних». */
    private val recentsAttempts = 3

    /** Таймаут одной попытки: реальное время, медленный раннер. */
    private val recentsAttemptMs = 5_000L


    private lateinit var database: SmotrishkaDatabase
    private lateinit var catalogStore: CatalogStore
    private lateinit var epgStore: EpgStore
    private lateinit var settingsStore: PlayerSettingsStore
    private lateinit var dataStore: androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences>
    private lateinit var settingsScope: CoroutineScope

    @get:Rule
    val tempFolder = TemporaryFolder()

    /** Даёт продолжениям прошлого теста завершиться перед подменой главного диспетчера. */
    private fun settleMain() {
        runBlocking { withContext(Dispatchers.Default) { delay(settleMs) } }
    }

    /** Пауза, чтобы продолжения корутин завершились перед подменой Main. */
    private val settleMs = 50L

    private val now: Instant = Instant.parse("2026-11-02T20:00:00Z")

    /** Созданные ViewModel: их скоупы гасим до resetMain, иначе корутины переживут тест. */
    private val viewModels = mutableListOf<ViewModel>()

    @Before
    fun setUp() {
        settleMain()
        Dispatchers.setMain(UnconfinedTestDispatcher())
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            SmotrishkaDatabase::class.java,
        ).build()
        catalogStore = CatalogStore(database)
        epgStore = EpgStore(database)
        settingsScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        dataStore = PreferenceDataStoreFactory.create(scope = settingsScope) {
            File(tempFolder.root, "player.preferences_pb")
        }
        settingsStore = PlayerSettingsStore(dataStore)
    }

    @After
    fun tearDown() {
        viewModels.forEach { it.viewModelScope.cancel() }
        settleMain()
        Dispatchers.resetMain()
        settingsScope.cancel()
        database.close()
    }


    /**
     * Дожидается строки «Недавних» с описанием передачи.
     *
     * На медленном раннере первое чтение возвращается раньше, чем гид прочитан из базы,
     * а новых излучений у потока нет — поэтому попытки повторяются на новом экземпляре
     * модели с реальным таймаутом (флейк CI 10.11.2026).
     */
    private suspend fun TestScope.awaitRecentsWithDescription(): List<RecentChannelRef> {
        repeat(recentsAttempts) {
            val rows = withContext(Dispatchers.Default) {
                withTimeoutOrNull(recentsAttemptMs) {
                    viewModel("one").recents.first { list ->
                        list.any { row -> row.programmeDescription != null }
                    }
                }
            }
            if (rows != null) return rows
        }
        error("описание передачи в «Недавних» не появилось")
    }

    private fun viewModel(channelId: String, startEpoch: Long = PlayerViewModel.NO_START) = PlayerViewModel(
        catalogStore = catalogStore,
        settingsStore = settingsStore,
        recentChannels = com.mops1k.smotrishka.tv.core.data.RecentChannelsStore(dataStore),
        favoritesStore = com.mops1k.smotrishka.tv.core.data.FavoritesStore(dataStore),
        clock = Clock.fixed(now, ZoneOffset.UTC),
        epgProvider = EpgProvider(
            channelEpgStore = ChannelEpgStore(
                dao = database.channelEpgDao(),
                epgStore = epgStore,
                epgMatcher = EpgMatcher(),
            ),
            epgStore = epgStore,
            settingsStore = settingsStore,
        ),
        savedStateHandle = SavedStateHandle(
            mapOf(
                PlayerViewModel.ARG_CHANNEL_ID to channelId,
                PlayerViewModel.ARG_START to startEpoch,
            ),
        ),
    ).also { viewModels += it }

    private suspend fun playlist() {
        catalogStore.replaceCatalog(
            Playlist(
                categories = listOf(Category(id = "новости", name = "Новости")),
                channels = listOf(
                    Channel(
                        id = ChannelId("one"),
                        name = "Первый",
                        streamUrl = "http://example.com/one/index.m3u8",
                        logoUrl = "http://example.com/one.png",
                        categoryId = "новости",
                    ),
                ),
            ),
        )
    }

    @Test
    fun `канал из каталога открывается по своему адресу`() = runTest {
        playlist()

        val state = viewModel("one").state.first { it !is PlayerUiState.Loading } as PlayerUiState.Content

        assertThat(state.title).isEqualTo("Первый")
        assertThat(state.streamUrl).isEqualTo("http://example.com/one/index.m3u8")
        assertThat(state.logoUrl).isEqualTo("http://example.com/one.png")
    }

    @Test
    fun `канал с url вместо идентификатора открывается после декодирования`() = runTest {
        val urlId = "url:http://localhost/iptv/00000000000000/16070/index.m3u8"
        catalogStore.replaceCatalog(
            Playlist(
                categories = listOf(Category(id = "кино", name = "Кино")),
                channels = listOf(
                    Channel(
                        id = ChannelId(urlId),
                        name = "Горящий камин",
                        streamUrl = "http://example.com/16070/index.m3u8",
                        logoUrl = null,
                        categoryId = "кино",
                    ),
                ),
            ),
        )

        val state = viewModel(Uri.encode(urlId))
            .state
            .first { it !is PlayerUiState.Loading } as PlayerUiState.Content

        assertThat(state.title).isEqualTo("Горящий камин")
    }

    @Test
    fun `архивная передача отдаёт параметры архива и не переписывает базовый адрес`() = runTest {
        val start = now.minusSeconds(7200)
        val archive = ArchiveInfo(mode = CatchupMode.DEFAULT, days = 7)
        val source = "http://example.com/arch/index.m3u8?token=abc"
        catalogStore.replaceCatalog(
            Playlist(
                categories = listOf(Category(id = "кино", name = "Кино")),
                channels = listOf(
                    Channel(
                        id = ChannelId("arch"),
                        name = "Архивный",
                        streamUrl = source,
                        logoUrl = null,
                        categoryId = "кино",
                        archive = archive,
                    ),
                ),
            ),
        )

        val state = viewModel("arch", startEpoch = start.epochSecond)
            .state
            .first { it !is PlayerUiState.Loading } as PlayerUiState.Content

        // URL архива строит общий ArchiveUrlBuilder в плеере: ViewModel отдаёт только
        // параметры канала и базовый адрес, не теряя токен из query.
        assertThat(state.streamUrl).isEqualTo(source)
        assertThat(state.archive).isEqualTo(archive)
        assertThat(state.isArchive).isTrue()
    }

    @Test
    fun `заголовки канала попадают в состояние плеера`() = runTest {
        val headers = StreamHeaders(
            userAgent = "TestPlayer/1.0",
            referrer = "http://ref.example.com/",
            headers = mapOf("Cookie" to "session=abc"),
        )
        catalogStore.replaceCatalog(
            Playlist(
                categories = listOf(Category(id = "кино", name = "Кино")),
                channels = listOf(
                    Channel(
                        id = ChannelId("one"),
                        name = "Канал",
                        streamUrl = "http://example.com/one/index.m3u8",
                        logoUrl = null,
                        categoryId = "кино",
                        headers = headers,
                    ),
                ),
            ),
        )

        val state = viewModel("one")
            .state
            .first { it !is PlayerUiState.Loading } as PlayerUiState.Content

        assertThat(state.headers).isEqualTo(headers)
    }

    @Test
    fun `в архиве играющий момент — начало выбранной передачи`() = runTest {
        val start = now.minusSeconds(7200)

        assertThat(
            viewModel("one", startEpoch = start.epochSecond).playingMoment(),
        ).isEqualTo(start)
        // Прямой эфир: играющий момент — текущее время (часы в тесте зафиксированы).
        assertThat(viewModel("one").playingMoment()).isEqualTo(now)
    }

    @Test
    fun `архив без поддержки канала даёт понятную ошибку`() = runTest {
        playlist()

        val state = viewModel("one", startEpoch = now.minusSeconds(7200).epochSecond)
            .state
            .first { it !is PlayerUiState.Loading }

        assertThat(state).isInstanceOf(PlayerUiState.Error::class.java)
        assertThat((state as PlayerUiState.Error).reason).contains("архива")
    }

    @Test
    fun `неизвестный канал даёт понятную ошибку`() = runTest {
        playlist()

        val state = viewModel("missing").state.first { it !is PlayerUiState.Loading }

        assertThat(state).isInstanceOf(PlayerUiState.Error::class.java)
        assertThat((state as PlayerUiState.Error).reason).contains("Канал")
    }

    @Test
    fun `пустой каталог даёт понятную ошибку`() = runTest {
        val state = viewModel("one").state.first { it !is PlayerUiState.Loading }

        assertThat(state).isInstanceOf(PlayerUiState.Error::class.java)
    }

    @Test
    fun `в osd показывается текущая передача`() = runTest {
        playlist()
        epgStore.replace(
            Epg(
                channels = listOf(EpgChannel(id = "one", displayName = "Первый")),
                programmes = listOf(
                    Programme(
                        channelId = "one",
                        title = "Идёт сейчас",
                        start = now.minusSeconds(1800),
                        end = now.plusSeconds(1800),
                    ),
                ),
            ),
        )

        val state = viewModel("one").state.first { it !is PlayerUiState.Loading } as PlayerUiState.Content

        assertThat(state.programmeTitle).isEqualTo("Идёт сейчас")
        assertThat(state.archiveAvailable).isFalse()
    }

    @Test
    fun `без программы в epg название передачи пустое`() = runTest {
        playlist()

        val state = viewModel("one").state.first { it !is PlayerUiState.Loading } as PlayerUiState.Content

        assertThat(state.programmeTitle).isNull()
    }

    @Test
    fun `список для оверлея идёт в том же порядке, что и переключение`() = runTest {
        catalogStore.replaceCatalog(
            Playlist(
                categories = listOf(
                    Category(id = "новости", name = "Новости"),
                    Category(id = "кино", name = "Кино"),
                ),
                channels = listOf(
                    Channel(
                        id = ChannelId("b"),
                        name = "Бета",
                        streamUrl = "http://example.test/b/index.m3u8",
                        logoUrl = null,
                        categoryId = "новости",
                    ),
                    Channel(
                        id = ChannelId("a"),
                        name = "Альфа",
                        streamUrl = "http://example.test/a/index.m3u8",
                        logoUrl = null,
                        categoryId = "новости",
                    ),
                    Channel(
                        id = ChannelId("c"),
                        name = "Гамма",
                        streamUrl = "http://example.test/c/index.m3u8",
                        logoUrl = null,
                        categoryId = "новости",
                    ),
                    Channel(
                        id = ChannelId("z"),
                        name = "Чужой",
                        streamUrl = "http://example.test/z/index.m3u8",
                        logoUrl = null,
                        categoryId = "кино",
                    ),
                ),
            ),
        )
        settingsStore.setLastCategory("новости")
        val model = viewModel("b")

        val scope = model.channelsInScope.first()
        val pair = model.neighbours.first()

        // В оверлее только каналы своей категории и в том же порядке, что у переключения.
        assertThat(scope.map { it.id }).containsExactly("a", "b", "c").inOrder()
        assertThat(pair).isEqualTo("a" to "c")
    }

    @Test
    fun `в оверлее каналов у строки есть архив, описание и время передачи`() = runTest {
        catalogStore.replaceCatalog(
            Playlist(
                categories = listOf(Category(id = "кино", name = "Кино")),
                channels = listOf(
                    Channel(
                        id = ChannelId("arch"),
                        name = "Архивный",
                        streamUrl = "http://example.test/arch/index.m3u8",
                        logoUrl = null,
                        categoryId = "кино",
                        archive = ArchiveInfo(mode = CatchupMode.DEFAULT, days = 7),
                    ),
                ),
            ),
        )
        epgStore.replace(
            Epg(
                channels = listOf(EpgChannel(id = "arch", displayName = "Архивный")),
                programmes = listOf(
                    Programme(
                        channelId = "arch",
                        title = "Идёт сейчас",
                        description = "Рассказ о канале",
                        start = now.minusSeconds(1800),
                        end = now.plusSeconds(1800),
                    ),
                ),
            ),
        )

        val scope = viewModel("arch")
            .channelsInScope
            .first { list -> list.any { it.programmeDescription != null } }
        val row = scope.first { it.id == "arch" }

        assertThat(row.hasArchive).isTrue()
        assertThat(row.programmeTitle).isEqualTo("Идёт сейчас")
        assertThat(row.programmeDescription).isEqualTo("Рассказ о канале")
        assertThat(row.programmeStart).isEqualTo(now.minusSeconds(1800))
        assertThat(row.programmeEnd).isEqualTo(now.plusSeconds(1800))
    }

    @Test
    fun `в недавних каналах у строки есть описание текущей передачи`() = runTest {
        playlist()
        epgStore.replace(
            Epg(
                channels = listOf(EpgChannel(id = "one", displayName = "Первый")),
                programmes = listOf(
                    Programme(
                        channelId = "one",
                        title = "Идёт сейчас",
                        description = "Рассказ о канале",
                        start = now.minusSeconds(1800),
                        end = now.plusSeconds(1800),
                    ),
                ),
            ),
        )

        val recents = awaitRecentsWithDescription()
        val row = recents.first { it.id == "one" }

        assertThat(row.hasArchive).isFalse()
        assertThat(row.programmeTitle).isEqualTo("Идёт сейчас")
        assertThat(row.programmeDescription).isEqualTo("Рассказ о канале")
        assertThat(row.programmeStart).isEqualTo(now.minusSeconds(1800))
    }
}
