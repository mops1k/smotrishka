package com.mops1k.smotrishka.tv.core.data.backup

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.mops1k.smotrishka.tv.core.data.AesGcmSecretCipher
import com.mops1k.smotrishka.tv.core.data.CatalogStore
import com.mops1k.smotrishka.tv.core.data.EpgGuideRepository
import com.mops1k.smotrishka.tv.core.data.FavoritesStore
import com.mops1k.smotrishka.tv.core.data.PlayerSettingsStore
import com.mops1k.smotrishka.tv.core.data.SecretStore
import com.mops1k.smotrishka.tv.core.data.SmotrishkaDatabase
import com.mops1k.smotrishka.tv.core.data.SourceRepository
import com.mops1k.smotrishka.tv.core.data.update.UpdateSettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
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
import javax.crypto.KeyGenerator

/**
 * TDD-спецификация импорта настроек: сбой восстановления портала медиатеки возвращается
 * в результате импорта, а не проглатывается как успешное применение.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsBackupServiceTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var database: SmotrishkaDatabase
    private lateinit var scope: CoroutineScope
    private lateinit var preferences: DataStore<Preferences>
    private lateinit var playerSettingsStore: PlayerSettingsStore
    private lateinit var updateSettingsStore: UpdateSettingsStore
    private lateinit var vodBackup: RecordingVodBackupPort
    private lateinit var service: SettingsBackupService

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            SmotrishkaDatabase::class.java,
        ).allowMainThreadQueries().build()
        scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        preferences = PreferenceDataStoreFactory.create(scope = scope) {
            File(tempFolder.root, "preferences.preferences_pb")
        }
        val secrets = PreferenceDataStoreFactory.create(scope = scope) {
            File(tempFolder.root, "secrets.preferences_pb")
        }
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val secretStore = SecretStore(secrets, AesGcmSecretCipher(key))
        playerSettingsStore = PlayerSettingsStore(preferences)
        updateSettingsStore = UpdateSettingsStore(preferences)
        vodBackup = RecordingVodBackupPort()
        service = SettingsBackupService(
            sourceRepository = SourceRepository(CatalogStore(database), secretStore),
            playerSettingsStore = playerSettingsStore,
            epgGuideRepository = EpgGuideRepository(database),
            favoritesStore = FavoritesStore(preferences),
            updateSettingsStore = updateSettingsStore,
            vodBackup = vodBackup,
            clock = { 1_000L },
        )
    }

    @After
    fun tearDown() {
        scope.cancel()
        database.close()
    }

    @Test
    fun `сбой восстановления портала возвращается в результате импорта`() = runTest {
        vodBackup.result = SettingsImportResult.Failure("Портал не принял ключ")
        val backup = backupJson(bufferSeconds = 15)

        val result = service.importJson(backup)

        assertThat(result).isInstanceOf(SettingsImportResult.Failure::class.java)
        assertThat((result as SettingsImportResult.Failure).reason).isEqualTo("Портал не принял ключ")
        assertThat(playerSettingsStore.bufferSeconds.first())
            .isEqualTo(PlayerSettingsStore.DEFAULT_BUFFER_SECONDS)
        assertThat(vodBackup.restored).hasSize(1)
    }

    @Test
    fun `успешное восстановление портала применяет остальные настройки`() = runTest {
        vodBackup.result = SettingsImportResult.Success
        val backup = backupJson(bufferSeconds = 15)

        val result = service.importJson(backup)

        assertThat(result).isEqualTo(SettingsImportResult.Success)
        assertThat(playerSettingsStore.bufferSeconds.first()).isEqualTo(15)
        assertThat(vodBackup.restored).hasSize(1)
    }

    private fun backupJson(bufferSeconds: Int): String = SettingsBackupCodec().encode(
        SettingsBackup(
            player = SettingsBackup.Player(bufferSeconds = bufferSeconds),
            vod = SettingsBackup.Vod(
                url = "http://portal.example/api/v1/",
                key = "key-A",
                favorites = listOf(SettingsBackup.Favorite(titleId = 1, title = "Фильм 1")),
            ),
        ),
    )
}

/** Заглушка секции медиатеки, запоминающая вызов и возвращающая заданный результат. */
private class RecordingVodBackupPort : VodBackupPort {

    var result: SettingsImportResult = SettingsImportResult.Success

    val restored: MutableList<SettingsBackup.Vod> = mutableListOf()

    override suspend fun read(): SettingsBackup.Vod? = null

    override suspend fun restore(vod: SettingsBackup.Vod): SettingsImportResult {
        restored += vod
        return result
    }
}
