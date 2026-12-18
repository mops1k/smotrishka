package com.mops1k.smotrishka.tv.ui.player

import com.mops1k.smotrishka.tv.core.model.StreamHeaders
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Общий HTTP-клиент для потоков и единый способ применить заголовки канала.
 *
 * Один клиент и один пул соединений на всё приложение: при каждом открытии канала не создаются
 * новые пулы и не копятся «висящие» соединения — на приставках с малым ОЗУ это заметно.
 */
object PlayerHttp {

    /** Клиент для загрузки HLS-сегментов. */
    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .connectionPool(
                ConnectionPool(
                    maxIdleConnections = MAX_IDLE_CONNECTIONS,
                    keepAliveDuration = KEEP_ALIVE_SECONDS,
                    timeUnit = TimeUnit.SECONDS,
                ),
            )
            .build()
    }

    /**
     * Создаёт запрос к потоку с заголовками канала.
     *
     * @param url адрес плейлиста или сегмента;
     * @param headers требования провайдера, `null` — обычный запрос.
     */
    fun request(url: String, headers: StreamHeaders?): Request.Builder {
        val builder = Request.Builder().url(url)
        requestHeaders(headers).forEach { (name, value) -> builder.header(name, value) }
        return builder
    }

    /**
     * Заголовки в виде, который принимает `OkHttpDataSource.Factory` Media3.
     *
     * @param headers требования провайдера, `null` — заголовков нет.
     */
    fun requestHeaders(headers: StreamHeaders?): Map<String, String> {
        if (headers == null) return emptyMap()
        val result = LinkedHashMap<String, String>()
        result.putAll(headers.headers)
        headers.userAgent?.let { result[USER_AGENT] = it }
        headers.referrer?.let { result[REFERRER] = it }
        return result
    }

    private const val MAX_IDLE_CONNECTIONS = 4
    private const val KEEP_ALIVE_SECONDS = 30L
    private const val USER_AGENT = "User-Agent"
    private const val REFERRER = "Referer"
}
