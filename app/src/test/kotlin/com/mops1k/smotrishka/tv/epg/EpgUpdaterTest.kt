package com.mops1k.smotrishka.tv.epg

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.mops1k.smotrishka.tv.core.data.CatalogStore
import com.mops1k.smotrishka.tv.core.data.CatalogUpdater
import com.mops1k.smotrishka.tv.core.data.EpgLoader
import com.mops1k.smotrishka.tv.core.data.EpgStore
import com.mops1k.smotrishka.tv.core.data.HttpBytesClient
import com.mops1k.smotrishka.tv.core.data.HttpTextClient
import com.mops1k.smotrishka.tv.core.data.IedemPlaylistLoader
import com.mops1k.smotrishka.tv.core.data.PlaylistFileReader
import com.mops1k.smotrishka.tv.core.data.PlaylistSourceLoader
import com.mops1k.smotrishka.tv.core.data.PlayerSettingsStore
import com.mops1k.smotrishka.tv.core.data.SmotrishkaDatabase
import com.mops1k.smotrishka.tv.core.playlist.M3uParseResult
import com.mops1k.smotrishka.tv.core.playlist.XmltvParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPOutputStream

/**
 * TDD-спецификация фоновой догрузки гида: новый запрос отменяет и перезапускает
 * уже идущую загрузку, а не игнорируется молча.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EpgUpdaterTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var server: MockWebServer
    private lateinit var database: SmotrishkaDatabase
    private lateinit var epgUpdater: EpgUpdater
    private lateinit var scope: CoroutineScope

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            SmotrishkaDatabase::class.java,
        ).build()
        scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val dataStore: DataStore<Preferences> = PreferenceDataStoreFactory.create(scope = scope) {
            File(tempFolder.root, "settings.preferences_pb")
        }
        val httpClient = OkHttpClient()
        val httpText = HttpTextClient(httpClient)
        val updater = CatalogUpdater(
            catalogStore = CatalogStore(database),
            epgStore = EpgStore(database),
            playlistLoader = PlaylistSourceLoader(
                httpText = httpText,
                iedem = IedemPlaylistLoader(httpText),
                fileReader = PlaylistFileReader { M3uParseResult.Failure("файл не читается в тесте") },
            ),
            epgLoader = EpgLoader(HttpBytesClient(httpClient), XmltvParser()),
            settings = PlayerSettingsStore(dataStore),
        )
        epgUpdater = EpgUpdater(updater)
    }

    @After
    fun tearDown() {
        scope.cancel()
        server.shutdown()
        database.close()
    }

    @Test
    fun `новый запуск отменяет и перезапускает идущую загрузку гида`(): Unit = runBlocking {
        val base = server.url("/").toString().trimEnd('/')
        val oldEntered = CountDownLatch(1)
        val releaseOld = CountDownLatch(1)
        val newRequested = CountDownLatch(1)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/old.xml" -> {
                    oldEntered.countDown()
                    releaseOld.await(5, TimeUnit.SECONDS)
                    MockResponse().setBody(gzip(xmltv(programmeCount = 2)))
                }

                "/new.xml" -> {
                    newRequested.countDown()
                    MockResponse().setBody(gzip(xmltv(programmeCount = 1)))
                }

                else -> MockResponse().setResponseCode(404)
            }
        }

        epgUpdater.update("$base/old.xml")
        assertThat(oldEntered.await(5, TimeUnit.SECONDS)).isTrue()
        epgUpdater.update("$base/new.xml")
        releaseOld.countDown()

        val state = withTimeout(10_000) {
            epgUpdater.state.first { it is EpgUpdateState.Done || it is EpgUpdateState.Failed }
        }
        assertThat(state).isEqualTo(EpgUpdateState.Done(1))
        assertThat(newRequested.await(5, TimeUnit.SECONDS)).isTrue()
    }

    private fun gzip(text: String): Buffer =
        Buffer().write(
            ByteArrayOutputStream().also { out ->
                GZIPOutputStream(out).use { it.write(text.toByteArray(Charsets.UTF_8)) }
            }.toByteArray(),
        )

    private fun xmltv(programmeCount: Int): String {
        val start = Instant.now().plus(1, ChronoUnit.HOURS).truncatedTo(ChronoUnit.SECONDS)
        val formatter = DateTimeFormatter.ofPattern("yyyyMMddHHmmss Z").withZone(ZoneOffset.UTC)
        val programmes = (0 until programmeCount).joinToString("\n") { index ->
            val from = start.plusSeconds(index * 1800L)
            val to = from.plusSeconds(1800)
            """
            <programme start="${formatter.format(from)}" stop="${formatter.format(to)}" channel="one">
              <title>Передача $index</title>
            </programme>
            """.trimIndent()
        }
        return """
            <tv>
              <channel id="one"><display-name>Первый</display-name></channel>
              $programmes
            </tv>
        """.trimIndent()
    }
}
