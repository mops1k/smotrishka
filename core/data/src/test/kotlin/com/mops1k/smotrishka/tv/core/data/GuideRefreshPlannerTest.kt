package com.mops1k.smotrishka.tv.core.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

/**
 * TDD-спецификация планировщика гида: при старте без файлового источника немедленный
 * импорт уже входит в разовую синхронизацию, поэтому второй воркер гида не ставится.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GuideRefreshPlannerTest {

    private lateinit var database: SmotrishkaDatabase
    private lateinit var workManager: WorkManager
    private lateinit var planner: GuideRefreshPlanner

    private val now = Instant.parse("2026-11-02T12:30:00Z")

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        WorkManagerTestInitHelper.initializeTestWorkManager(
            context,
            Configuration.Builder().setExecutor(SynchronousExecutor()).build(),
        )
        workManager = WorkManager.getInstance(context)
        database = Room.inMemoryDatabaseBuilder(
            context,
            SmotrishkaDatabase::class.java,
        ).build()
        planner = GuideRefreshPlanner(
            epgStore = EpgStore(database),
            importTracker = EpgImportTracker(database.epgImportDao()),
            scheduler = UpdateScheduler(workManager),
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `немедленный гид не ставится, если его выполнит стартовый синк`() = runTest {
        val delay = planner.plan(now = now, scheduleImmediate = false)

        assertThat(delay).isEqualTo(0L)
        assertThat(workManager.getWorkInfosForUniqueWork(UpdateScheduler.GUIDE_REFRESH_NAME).get())
            .isEmpty()
    }

    @Test
    fun `обычный запуск ставит немедленный гид`() = runTest {
        planner.plan(now = now)

        val info = workManager
            .getWorkInfosForUniqueWork(UpdateScheduler.GUIDE_REFRESH_NAME)
            .get()
            .single()
        assertThat(info.state).isEqualTo(WorkInfo.State.ENQUEUED)
    }

    @Test
    fun `незавершённый импорт тоже не ставит второй гид`() = runTest {
        EpgImportTracker(database.epgImportDao()).start("http://epg.one/epg.xml.gz", 1_000)

        val delay = planner.plan(now = now, scheduleImmediate = false)

        assertThat(delay).isEqualTo(0L)
        assertThat(workManager.getWorkInfosForUniqueWork(UpdateScheduler.GUIDE_REFRESH_NAME).get())
            .isEmpty()
    }
}
