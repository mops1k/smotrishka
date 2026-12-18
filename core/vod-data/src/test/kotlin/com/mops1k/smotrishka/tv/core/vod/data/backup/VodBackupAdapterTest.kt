package com.mops1k.smotrishka.tv.core.vod.data.backup

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.mops1k.smotrishka.tv.core.data.backup.SettingsBackup
import com.mops1k.smotrishka.tv.core.data.backup.SettingsImportResult
import com.mops1k.smotrishka.tv.core.vod.data.storage.VodDatabase
import com.mops1k.smotrishka.tv.core.vod.data.storage.VodFavoritesStore
import com.mops1k.smotrishka.tv.core.vod.domain.VodFavorites
import com.mops1k.smotrishka.tv.core.vod.domain.VodPortalStatus
import com.mops1k.smotrishka.tv.core.vod.domain.VodResult
import com.mops1k.smotrishka.tv.core.vod.domain.error.VodFailure
import com.mops1k.smotrishka.tv.core.vod.domain.event.VodEvent
import com.mops1k.smotrishka.tv.core.vod.domain.model.VodCategory
import com.mops1k.smotrishka.tv.core.vod.domain.model.VodPortalConfig
import com.mops1k.smotrishka.tv.core.vod.domain.model.VodTitle
import com.mops1k.smotrishka.tv.core.vod.domain.model.VodTitleId
import com.mops1k.smotrishka.tv.core.vod.domain.port.VodClock
import com.mops1k.smotrishka.tv.core.vod.domain.port.VodConfigPort
import com.mops1k.smotrishka.tv.core.vod.domain.port.VodEventBus
import com.mops1k.smotrishka.tv.core.vod.domain.port.VodPlaybackProgressPort
import com.mops1k.smotrishka.tv.core.vod.domain.port.VodPortalPort
import com.mops1k.smotrishka.tv.core.vod.domain.usecase.ConnectVodPortal
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import com.mops1k.smotrishka.tv.core.vod.domain.VodPlaybackProgress

/**
 * TDD-спецификация восстановления секции медиатеки из файла настроек: портал сначала
 * проверяется, и только при успехе избранное заменяется из бэкапа. Ошибка проверки
 * возвращается причиной и не подменяет текущее избранное.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VodBackupAdapterTest {

    private lateinit var database: VodDatabase
    private lateinit var favorites: VodFavoritesStore
    private lateinit var configPort: BackupConfigPort
    private lateinit var portal: BackupPortalPort
    private lateinit var adapter: VodBackupAdapter

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            VodDatabase::class.java,
        ).allowMainThreadQueries().build()
        favorites = VodFavoritesStore(database.favoritesDao())
        configPort = BackupConfigPort()
        portal = BackupPortalPort()
        val connect = ConnectVodPortal(
            portalPort = portal,
            configPort = configPort,
            favoritesPort = favorites,
            progressPort = BackupProgressPort(),
            eventBus = BackupEventBus(),
            clock = VodClock { 1_000L },
        )
        adapter = VodBackupAdapter(configPort, favorites, connect)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `успешное восстановление заменяет избранное и подключает портал`() = runTest {
        favorites.replace(VodFavorites().add(domainTitle(10), atMillis = 1))

        val result: Any = adapter.restore(backup(favorite(55)))

        assertThat(result).isInstanceOf(SettingsImportResult.Success::class.java)
        assertThat(favorites.favorites.first().items.map { it.title.id.value }).containsExactly(55)
        val status = configPort.status.first() as VodPortalStatus.Connected
        assertThat(status.config.url.value).isEqualTo(configUrl())
    }

    @Test
    fun `ошибка портала возвращается причиной и не подменяет избранное`() = runTest {
        favorites.replace(VodFavorites().add(domainTitle(10), atMillis = 1))
        portal.failure = VodFailure.SubscriptionRequired

        val result: Any = adapter.restore(backup(favorite(55)))

        assertThat(result).isInstanceOf(SettingsImportResult.Failure::class.java)
        assertThat((result as SettingsImportResult.Failure).reason).isNotEmpty()
        assertThat(favorites.favorites.first().items.map { it.title.id.value }).containsExactly(10)
    }

    @Test
    fun `некорректная секция портала не подменяет избранное`() = runTest {
        favorites.replace(VodFavorites().add(domainTitle(10), atMillis = 1))

        val result: Any = adapter.restore(
            backup(favorite(55), url = "не-адрес", key = "key-A"),
        )

        assertThat(result).isInstanceOf(SettingsImportResult.Failure::class.java)
        assertThat((result as SettingsImportResult.Failure).reason).isNotEmpty()
        assertThat(favorites.favorites.first().items.map { it.title.id.value }).containsExactly(10)
    }

    private fun configUrl(): String = "http://portal.example/api/v1/"

    private fun backup(
        favorite: SettingsBackup.Favorite,
        url: String = configUrl(),
        key: String = "key-A",
    ): SettingsBackup.Vod = SettingsBackup.Vod(url = url, key = key, favorites = listOf(favorite))

    private fun favorite(id: Int): SettingsBackup.Favorite =
        SettingsBackup.Favorite(titleId = id, title = "Фильм $id", addedAtMillis = id.toLong())

    private fun domainTitle(id: Int): VodTitle =
        VodTitle(id = VodTitleId(id), title = "Старый фильм $id")
}

/** Подключение в памяти для теста восстановления секции медиатеки. */
private class BackupConfigPort : VodConfigPort {

    private val state = MutableStateFlow<VodPortalStatus>(VodPortalStatus.NotConfigured)

    override val status: Flow<VodPortalStatus> = state

    override suspend fun saveConnected(config: VodPortalConfig) {
        state.value = VodPortalStatus.Connected(config)
    }

    override suspend fun saveFailed(config: VodPortalConfig, failure: VodFailure) {
        state.value = VodPortalStatus.Failed(config, failure)
    }

    override suspend fun clear() {
        state.value = VodPortalStatus.NotConfigured
    }
}

/** Портал для теста восстановления: успешен, пока задана ошибка. */
private class BackupPortalPort(var failure: VodFailure? = null) : VodPortalPort {

    override suspend fun loadCategories(config: VodPortalConfig): VodResult<List<VodCategory>> =
        failure?.let { VodResult.Failure(it) } ?: VodResult.Success(emptyList())
}

/** История просмотра в памяти: восстановлению секции медиатеки она не нужна. */
private class BackupProgressPort : VodPlaybackProgressPort {

    override val progress: Flow<List<VodPlaybackProgress>> = MutableStateFlow(emptyList())

    override suspend fun save(progress: VodPlaybackProgress) = Unit

    override suspend fun clear() = Unit
}

/** Тихая шина событий для теста восстановления. */
private class BackupEventBus : VodEventBus {

    override val events: Flow<VodEvent> = emptyFlow()

    override suspend fun publish(event: VodEvent) = Unit
}
