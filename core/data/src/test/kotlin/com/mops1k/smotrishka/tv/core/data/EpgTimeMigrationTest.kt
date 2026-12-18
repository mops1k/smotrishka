package com.mops1k.smotrishka.tv.core.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.mops1k.smotrishka.tv.core.model.Epg
import com.mops1k.smotrishka.tv.core.model.EpgChannel
import com.mops1k.smotrishka.tv.core.model.Programme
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
import java.time.Instant

/**
 * TDD-спецификация одноразовой миграции времени EPG.
 *
 * Старый авто-сдвиг обнуляется, поканальные ручные сдвиги сохраняются; старый гид и
 * отметки загрузки сбрасываются, чтобы гид перечитался в новой семантике времени.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EpgTimeMigrationTest {

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var scope: CoroutineScope
    private lateinit var database: SmotrishkaDatabase
    private lateinit var epgStore: EpgStore
    private lateinit var preferences: DataStore<Preferences>
    private lateinit var settings: PlayerSettingsStore
    private lateinit var guideState: EpgGuideStateStore
    private lateinit var migration: EpgTimeMigration

    private val now: Instant = Instant.parse("2026-11-02T12:30:00Z")

    @Before
    fun setUp() {
        scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            SmotrishkaDatabase::class.java,
        ).build()
        epgStore = EpgStore(database)
        preferences = PreferenceDataStoreFactory.create(scope = scope) {
            File(folder.root, "migration.preferences_pb")
        }
        settings = PlayerSettingsStore(preferences)
        guideState = EpgGuideStateStore(preferences)
        migration = EpgTimeMigration(
            settings = settings,
            epgStore = epgStore,
            guideState = guideState,
        )
    }

    @After
    fun tearDown() {
        scope.cancel()
        database.close()
    }

    private suspend fun seedOldGuide() {
        epgStore.replace(
            Epg(
                channels = listOf(EpgChannel(id = "one", displayName = "Первый")),
                programmes = listOf(
                    Programme(
                        channelId = "one",
                        title = "Старая передача",
                        start = now.minusSeconds(3600),
                        end = now.plusSeconds(3600),
                    ),
                ),
            ),
        )
        guideState.markFetched("epg.one", now)
    }

    @Test
    fun `миграция обнуляет общий авто-сдвиг, сохраняет поканальный и сбрасывает гид`() = runTest {
        seedOldGuide()
        settings.setGlobalEpgShift(-3)
        settings.setEpgShift("one", 2)
        preferences.edit { it[booleanPreferencesKey("epg_shift_auto_applied")] = true }

        migration.migrateIfNeeded()

        assertThat(settings.globalEpgShift.first()).isEqualTo(0)
        assertThat(settings.epgShifts.first()).containsExactly("one", 2)
        assertThat(epgStore.epgChannels()).isEmpty()
        assertThat(guideState.lastFetched("epg.one")).isNull()
    }

    @Test
    fun `без старого авто-сдвига общий ручной сдвиг сохраняется`() = runTest {
        seedOldGuide()
        settings.setGlobalEpgShift(2)

        migration.migrateIfNeeded()

        assertThat(settings.globalEpgShift.first()).isEqualTo(2)
        assertThat(epgStore.epgChannels()).isEmpty()
        assertThat(guideState.lastFetched("epg.one")).isNull()
    }

    @Test
    fun `повторная миграция не сбрасывает новый гид и ручной сдвиг`() = runTest {
        migration.migrateIfNeeded()
        settings.setGlobalEpgShift(2)
        epgStore.replace(
            Epg(
                channels = listOf(EpgChannel(id = "one", displayName = "Первый")),
                programmes = listOf(
                    Programme(
                        channelId = "one",
                        title = "Новая",
                        start = now.minusSeconds(3600),
                        end = now.plusSeconds(3600),
                    ),
                ),
            ),
        )

        migration.migrateIfNeeded()

        assertThat(settings.globalEpgShift.first()).isEqualTo(2)
        assertThat(epgStore.epgChannels()).hasSize(1)
    }
}
