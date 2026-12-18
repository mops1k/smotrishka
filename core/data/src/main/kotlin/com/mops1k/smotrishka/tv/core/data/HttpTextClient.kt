package com.mops1k.smotrishka.tv.core.data

import com.mops1k.smotrishka.tv.core.playlist.M3uTextDecoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/**
 * Загружает текстовые ответы провайдеров (плейлисты, EPG) и сразу приводит их к строке.
 *
 * Тело декодируется [M3uTextDecoder]: провайдеры отдают и UTF-8, и cp1251.
 * Любая сетевая проблема возвращается значением [HttpTextResult], а не исключением.
 * Слишком большое тело не читается целиком и даёт [HttpTextResult.TooLarge].
 *
 * @param client HTTP-клиент OkHttp;
 * @param decoder определение кодировки тела;
 * @param maxResponseBytes максимальный размер тела ответа в байтах.
 */
class HttpTextClient(
    private val client: OkHttpClient,
    private val decoder: M3uTextDecoder = M3uTextDecoder(),
    private val maxResponseBytes: Long = DEFAULT_MAX_RESPONSE_BYTES,
) {

    /**
     * Загружает текст по адресу.
     *
     * @param url адрес источника;
     * @param headers дополнительные заголовки (Referer, Cookie и т.п.).
     */
    suspend fun fetch(url: String, headers: Map<String, String> = emptyMap()): HttpTextResult =
        withContext(Dispatchers.IO) {
            val request = try {
                Request.Builder()
                    .url(url)
                    .header(USER_AGENT, DEFAULT_USER_AGENT)
                    .apply {
                        headers.forEach { (name, value) -> header(name, value) }
                    }
                    .build()
            } catch (e: IllegalArgumentException) {
                return@withContext HttpTextResult.NetworkError("Некорректный адрес источника")
            }

            try {
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@use HttpTextResult.HttpError(response.code)
                    }

                    val body = response.body
                    if (body.contentLength() > maxResponseBytes) {
                        return@use HttpTextResult.TooLarge(maxResponseBytes)
                    }
                    val bytes = body.byteStream().use { stream ->
                        readLimitedBytes(stream, maxResponseBytes)
                    } ?: return@use HttpTextResult.TooLarge(maxResponseBytes)
                    if (bytes.isEmpty()) {
                        HttpTextResult.EmptyBody
                    } else {
                        HttpTextResult.Success(decoder.decode(bytes))
                    }
                }
            } catch (e: IOException) {
                HttpTextResult.NetworkError(e.message ?: "нет соединения")
            }
        }

    private companion object {
        const val USER_AGENT = "User-Agent"
        const val DEFAULT_USER_AGENT = "SmotrishkaTV/0.1 (Android)"

        /** Плейлист в несколько тысяч каналов обычно заметно меньше этого предела. */
        const val DEFAULT_MAX_RESPONSE_BYTES = 16L * 1024L * 1024L
    }
}
