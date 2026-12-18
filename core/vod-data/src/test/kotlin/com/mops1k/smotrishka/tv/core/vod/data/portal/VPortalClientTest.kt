package com.mops1k.smotrishka.tv.core.vod.data.portal

import com.google.common.truth.Truth.assertThat
import com.mops1k.smotrishka.tv.core.vod.domain.VodResult
import com.mops1k.smotrishka.tv.core.vod.domain.error.VodFailure
import com.mops1k.smotrishka.tv.core.vod.domain.model.VodPortalConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import okhttp3.Call
import okhttp3.EventListener
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * TDD-спецификация транспорта портала: ключ в теле, JSON-заголовок, отказы портала и сетевые
 * неприятности превращаются в доменные причины, а не в исключения.
 *
 * Ответы синтетические: реальные выгрузки портала в тестах не используются.
 */
class VPortalClientTest {

    private lateinit var server: MockWebServer
    private lateinit var client: VPortalClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = VPortalClient(OkHttpClient())
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `ключ подмешивается в тело каждого запроса`() = runTest {
        server.enqueue(MockResponse().setBody("""{"type":"videoportal","items":[]}"""))

        client.post(server.url("/api/v1/").toString(), "secret-key", mapOf("cmd" to "flicks"))

        val body = server.takeRequest().body.readUtf8()
        assertThat(body).contains("\"key\":\"secret-key\"")
        assertThat(body).contains("\"cmd\":\"flicks\"")
    }

    @Test
    fun `запрос уходит методом POST с JSON-заголовком`() = runTest {
        server.enqueue(MockResponse().setBody("""{"type":"videoportal","items":[]}"""))

        client.post(server.url("/api/v1/").toString(), "secret-key", emptyMap())

        val request = server.takeRequest()
        assertThat(request.method).isEqualTo("POST")
        assertThat(request.getHeader("Content-Type")).contains("application/json")
    }

    @Test
    fun `отказ по подписке становится доменной причиной`() = runTest {
        server.enqueue(
            MockResponse().setBody("""{"type":"error","description":"subscription required"}"""),
        )

        val result = client.post(server.url("/api/v1/").toString(), "bad", emptyMap())

        assertThat((result as VodResult.Failure).failure).isEqualTo(VodFailure.SubscriptionRequired)
    }

    @Test
    fun `неизвестная команда портала становится отказом с описанием`() = runTest {
        server.enqueue(MockResponse().setBody("""{"type":"error","description":"illegal command"}"""))

        val result = client.post(server.url("/api/v1/").toString(), "key", emptyMap())

        val failure = (result as VodResult.Failure).failure
        assertThat(failure).isInstanceOf(VodFailure.PortalRejected::class.java)
        assertThat((failure as VodFailure.PortalRejected).description).isEqualTo("illegal command")
    }

    @Test
    fun `код ответа сервера сохраняется в причине`() = runTest {
        server.enqueue(MockResponse().setResponseCode(500))

        val result = client.post(server.url("/api/v1/").toString(), "key", emptyMap())

        assertThat((result as VodResult.Failure).failure).isEqualTo(VodFailure.Http(500))
    }

    @Test
    fun `слишком большой ответ портала отклоняется с понятной причиной`() = runTest {
        server.enqueue(MockResponse().setBody("""{"type":"videoportal","items":"${"x".repeat(200)}"}"""))
        val limited = VPortalClient(OkHttpClient(), maxResponseBytes = 64)

        val result = limited.post(server.url("/api/v1/").toString(), "key", emptyMap())

        assertThat((result as VodResult.Failure).failure)
            .isEqualTo(VodFailure.ResponseTooLarge(64))
    }

    @Test
    fun `битый JSON не роняет запрос`() = runTest {
        server.enqueue(MockResponse().setBody("<html>502</html>"))

        val result = client.post(server.url("/api/v1/").toString(), "key", emptyMap())

        assertThat((result as VodResult.Failure).failure).isEqualTo(VodFailure.BadFormat)
    }

    @Test
    fun `некорректный адрес не доходит до сети`() = runTest {
        val result = client.post("не-адрес", "key", emptyMap())

        assertThat((result as VodResult.Failure).failure).isEqualTo(VodFailure.NotConfigured)
        assertThat(server.requestCount).isEqualTo(0)
    }

    @Test
    fun `недоступный сервер становится сетевой ошибкой`() = runTest {
        // Закрытый порт отвечает отказом сразу — без ожидания DNS и таймаутов.
        val unreachable = VodPortalConfig.from("http://127.0.0.1:1/api/v1/", "key")!!

        val result = client.post(unreachable.url.value, unreachable.key.value, emptyMap())

        assertThat((result as VodResult.Failure).failure).isInstanceOf(VodFailure.Network::class.java)
    }

    @Test
    fun `каталог запрашивается командой flicks со смещением`() = runTest {
        server.enqueue(MockResponse().setBody("""{"type":"category","items":[],"count":0}"""))
        val config = VodPortalConfig.from(server.url("/api/v1/").toString(), "key")!!
        val adapter = VPortalCatalogAdapter(client, VPortalRequestTemplates())

        adapter.loadPage(config, com.mops1k.smotrishka.tv.core.vod.domain.model.VodCategoryId(1), 31, 31)

        val body = server.takeRequest().body.readUtf8()
        assertThat(body).contains("\"cmd\":\"flicks\"")
        assertThat(body).contains("\"fid\":1")
        assertThat(body).contains("\"offset\":31")
    }

    @Test
    fun `поиск запрашивается командой search со строкой`() = runTest {
        server.enqueue(MockResponse().setBody("""{"type":"category","items":[]}"""))
        val config = VodPortalConfig.from(server.url("/api/v1/").toString(), "key")!!
        val adapter = VPortalSearchAdapter(client)

        adapter.search(config, "матрица", 0)

        val body = server.takeRequest().body.readUtf8()
        assertThat(body).contains("\"cmd\":\"search\"")
        assertThat(body).contains("матрица")
    }

    @Test
    fun `кривой тип в каталоге превращается в BadFormat и не роняет адаптер`() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """{"type":"category","items":[{"type":"stream","title":"Кино","fid":{"битый":1}}]}""",
            ),
        )
        val config = VodPortalConfig.from(server.url("/api/v1/").toString(), "key")!!
        val adapter = VPortalCatalogAdapter(client, VPortalRequestTemplates())

        val result = adapter.loadPage(config, com.mops1k.smotrishka.tv.core.vod.domain.model.VodCategoryId(1), 0, 31)

        assertThat((result as VodResult.Failure).failure).isEqualTo(VodFailure.BadFormat)
    }

    @Test
    fun `кривой type в ответе портала даёт BadFormat`() = runTest {
        server.enqueue(MockResponse().setBody("""{"type":123,"description":"ошибка"}"""))

        val result = client.post(server.url("/api/v1/").toString(), "key", emptyMap())

        assertThat((result as VodResult.Failure).failure).isEqualTo(VodFailure.BadFormat)
    }

    @Test
    fun `кривой адрес в вариантах качества даёт BadFormat карточки`() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """{"type":"stream","title":"Серия 1","fid":147674,"url":"http://host/ep1.m3u8","variants":{"480":{"битый":"url"}}}""",
            ),
        )
        val config = VodPortalConfig.from(server.url("/api/v1/").toString(), "key")!!
        val adapter = VPortalTitleAdapter(client)

        val result = adapter.loadDetails(config, com.mops1k.smotrishka.tv.core.vod.domain.model.VodTitleId(147674))

        assertThat((result as VodResult.Failure).failure).isEqualTo(VodFailure.BadFormat)
    }

    @Test
    fun `таймаут ответа портала становится сетевой ошибкой`() = runTest {
        server.enqueue(
            MockResponse()
                .setBodyDelay(2, TimeUnit.SECONDS)
                .setBody("""{"type":"videoportal","items":[]}"""),
        )
        val quickClient = VPortalClient(
            OkHttpClient.Builder()
                .readTimeout(100, TimeUnit.MILLISECONDS)
                .callTimeout(300, TimeUnit.MILLISECONDS)
                .retryOnConnectionFailure(false)
                .build(),
        )

        val result = quickClient.post(server.url("/api/v1/").toString(), "key", emptyMap())

        assertThat((result as VodResult.Failure).failure).isInstanceOf(VodFailure.Network::class.java)
    }

    @Test
    fun `отмена запроса отменяет вызов и освобождает соединение`() = runTest {
        val canceled = CountDownLatch(1)
        val listener = object : EventListener() {
            override fun canceled(call: Call) {
                canceled.countDown()
            }
        }
        val slowClient = VPortalClient(OkHttpClient.Builder().eventListener(listener).build())
        server.enqueue(MockResponse().setHeadersDelay(1, TimeUnit.SECONDS))

        val job = launch(Dispatchers.Default) {
            slowClient.post(server.url("/api/v1/").toString(), "key", emptyMap())
        }
        assertThat(server.takeRequest(1, TimeUnit.SECONDS)).isNotNull()

        job.cancelAndJoin()

        assertThat(canceled.await(1, TimeUnit.SECONDS)).isTrue()
    }

    @Test
    fun `параллельные запросы получают свои ответы`() = runTest {
        repeat(2) {
            server.enqueue(MockResponse().setBody("""{"type":"category","items":[],"count":0}"""))
        }
        val url = server.url("/api/v1/").toString()

        val results = listOf(
            async { client.post(url, "key", mapOf("cmd" to "first")) },
            async { client.post(url, "key", mapOf("cmd" to "second")) },
        ).awaitAll()

        results.forEach { assertThat(it).isInstanceOf(VodResult.Success::class.java) }
        assertThat(server.requestCount).isEqualTo(2)
    }
}
