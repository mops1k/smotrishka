package com.mops1k.smotrishka.tv.core.vod.data.portal

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.mops1k.smotrishka.tv.core.data.readLimitedBytes
import com.mops1k.smotrishka.tv.core.vod.domain.VodResult
import com.mops1k.smotrishka.tv.core.vod.domain.error.VodFailure
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import kotlin.coroutines.resume

/**
 * Транспорт портала медиатеки: единственный `POST` с JSON-телом, в которое подмешивается ключ.
 *
 * Портал отвечает `200` даже на отказы, поэтому различать успех и ошибку приходится по полю
 * `type`: `"error"` даёт доменную причину, всё остальное — успешный объект. Сеть, коды и битый
 * JSON сводятся к [VodFailure], исключения через эту границу не выходят. Вызов асинхронный:
 * отмена корутины отменяет HTTP-запрос и освобождает соединение.
 *
 * @param client HTTP-клиент приложения (таймауты и повторы общие с остальными запросами);
 * @param gson сериализация запросов;
 * @param maxResponseBytes максимальный допустимый размер ответа в байтах.
 */
class VPortalClient(
    private val client: OkHttpClient,
    private val gson: Gson = Gson(),
    private val maxResponseBytes: Long = DEFAULT_MAX_RESPONSE_BYTES,
) {

    /**
     * Отправляет запрос на портал.
     *
     * @param url адрес портала (уже нормализованный);
     * @param key ключ портала — подмешивается в тело;
     * @param payload поля запроса портала (`cmd`, `fid`, `offset`, `query` и т.п.).
     */
    suspend fun post(
        url: String,
        key: String,
        payload: Map<String, Any?>,
    ): VodResult<JsonObject> = postObject(
        url = url,
        key = key,
        payload = JsonObject().apply {
            payload.forEach { (name, value) -> add(name, gson.toJsonTree(value)) }
        },
    )

    /**
     * Отправляет запрос на портал готовым телом — так передаются шаблоны категорий,
     * в которых есть обязательные поля портала (например `vc`).
     *
     * @param url адрес портала (уже нормализованный);
     * @param key ключ портала — подмешивается в тело;
     * @param payload готовое тело запроса.
     */
    suspend fun post(
        url: String,
        key: String,
        payload: JsonObject,
    ): VodResult<JsonObject> = postObject(url = url, key = key, payload = payload)

    private suspend fun postObject(
        url: String,
        key: String,
        payload: JsonObject,
    ): VodResult<JsonObject> {
        val body = payload.deepCopy().apply { addProperty(KEY_FIELD, key) }

        val request = try {
            Request.Builder()
                .url(url)
                .header(CONTENT_TYPE_HEADER, CONTENT_TYPE_JSON)
                .post(body.toString().toRequestBody(CONTENT_TYPE_JSON.toMediaType()))
                .build()
        } catch (e: IllegalArgumentException) {
            // Некорректный адрес — это не сеть: пользователю нужно править настройку.
            return VodResult.Failure(VodFailure.NotConfigured)
        }

        val call = client.newCall(request)
        return suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isActive) {
                        continuation.resume(VodResult.Failure(VodFailure.Network(e.message)))
                    }
                }

                override fun onResponse(call: Call, response: Response) {
                    val result = try {
                        response.use { parseResponse(it) }
                    } catch (e: IOException) {
                        VodResult.Failure(VodFailure.Network(e.message))
                    } catch (e: VodMappingException) {
                        VodResult.Failure(VodFailure.BadFormat)
                    }
                    if (continuation.isActive) {
                        continuation.resume(result)
                    }
                }
            })
        }
    }

    /** Разбирает HTTP-ответ портала в доменный результат. */
    private fun parseResponse(response: Response): VodResult<JsonObject> {
        if (!response.isSuccessful) {
            return VodResult.Failure(VodFailure.Http(response.code))
        }
        val body = response.body
        if (body.contentLength() > maxResponseBytes) {
            return VodResult.Failure(VodFailure.ResponseTooLarge(maxResponseBytes))
        }
        val bytes = body.byteStream().use { stream ->
            readLimitedBytes(stream, maxResponseBytes)
        } ?: return VodResult.Failure(VodFailure.ResponseTooLarge(maxResponseBytes))
        val text = bytes.toString(Charsets.UTF_8)
        val json = parse(text) ?: return VodResult.Failure(VodFailure.BadFormat)
        return if (json.stringField(FIELD_TYPE) == TYPE_ERROR) {
            val description = json.stringField(FIELD_DESCRIPTION)
            VodResult.Failure(mapError(description))
        } else {
            VodResult.Success(json)
        }
    }

    /** Разбирает текст ответа, возвращая `null` вместо исключения. */
    private fun parse(text: String): JsonObject? = runCatching {
        JsonParser.parseString(text) as? JsonObject
    }.getOrNull()

    /** Переводит описание ошибки портала в доменную причину. */
    private fun mapError(description: String?): VodFailure = when {
        description == ERROR_SUBSCRIPTION -> VodFailure.SubscriptionRequired
        else -> VodFailure.PortalRejected(description)
    }

    private companion object {
        const val KEY_FIELD = "key"
        const val FIELD_TYPE = "type"
        const val FIELD_DESCRIPTION = "description"
        const val TYPE_ERROR = "error"
        const val ERROR_SUBSCRIPTION = "subscription required"
        const val CONTENT_TYPE_HEADER = "Content-Type"
        const val CONTENT_TYPE_JSON = "application/json"

        /** Страница каталога и карточка медиатеки заведомо меньше этого предела. */
        const val DEFAULT_MAX_RESPONSE_BYTES = 4L * 1024L * 1024L
    }
}
