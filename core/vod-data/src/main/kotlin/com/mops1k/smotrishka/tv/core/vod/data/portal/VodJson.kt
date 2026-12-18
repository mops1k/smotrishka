package com.mops1k.smotrishka.tv.core.vod.data.portal

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive
import com.mops1k.smotrishka.tv.core.vod.domain.VodResult
import com.mops1k.smotrishka.tv.core.vod.domain.error.VodFailure

/**
 * Ошибка структуры ответа портала: поле присутствует, но имеет неожиданный тип.
 *
 * Наружу не выходит: адаптеры портала превращают её в [VodFailure.BadFormat], чтобы кривой
 * ответ не ронял экран исключением.
 */
internal class VodMappingException(message: String) : RuntimeException(message)

/**
 * Разбирает успешный ответ портала, переводя ошибку структуры в [VodFailure.BadFormat].
 *
 * @param block разбор JSON в доменную модель.
 */
internal inline fun <T> mapVodResponse(block: () -> T): VodResult<T> =
    try {
        VodResult.Success(block())
    } catch (e: VodMappingException) {
        VodResult.Failure(VodFailure.BadFormat)
    }

internal fun JsonObject.stringField(name: String): String? = get(name).stringOrNull(name)

internal fun JsonObject.intField(name: String): Int? = get(name).intOrNull(name)

internal fun JsonObject.longField(name: String): Long? = get(name).longOrNull(name)

internal fun JsonObject.booleanField(name: String): Boolean? = get(name).booleanOrNull(name)

internal fun JsonObject.objectField(name: String): JsonObject? {
    val value = get(name) ?: return null
    if (value.isJsonNull) return null
    return value as? JsonObject ?: invalidType(name, "объект")
}

internal fun JsonObject.arrayField(name: String): JsonArray? {
    val value = get(name) ?: return null
    if (value.isJsonNull) return null
    return value as? JsonArray ?: invalidType(name, "массив")
}

/** Объекты массива `items`; отсутствие массива — пустой список, не-объекты пропускаются. */
internal fun JsonObject.itemsObjects(): List<JsonObject> =
    arrayField(FIELD_ITEMS)?.mapNotNull { it as? JsonObject }.orEmpty()

internal fun JsonElement?.stringOrNull(name: String = "значение"): String? {
    if (this == null || isJsonNull) return null
    val primitive = this as? JsonPrimitive ?: invalidType(name, "строка")
    if (!primitive.isString) invalidType(name, "строка")
    return primitive.asString
}

private fun JsonElement?.intOrNull(name: String): Int? {
    if (this == null || isJsonNull) return null
    val primitive = this as? JsonPrimitive ?: invalidType(name, "целое число")
    if (!primitive.isNumber) invalidType(name, "целое число")
    return primitive.asString.toIntOrNull() ?: invalidType(name, "целое число")
}

private fun JsonElement?.longOrNull(name: String): Long? {
    if (this == null || isJsonNull) return null
    val primitive = this as? JsonPrimitive ?: invalidType(name, "целое число")
    if (!primitive.isNumber) invalidType(name, "целое число")
    return primitive.asString.toLongOrNull() ?: invalidType(name, "целое число")
}

private fun JsonElement?.booleanOrNull(name: String): Boolean? {
    if (this == null || isJsonNull) return null
    val primitive = this as? JsonPrimitive ?: invalidType(name, "логическое значение")
    if (!primitive.isBoolean) invalidType(name, "логическое значение")
    return primitive.asBoolean
}

private fun invalidType(name: String, expected: String): Nothing =
    throw VodMappingException("$name: ожидалось $expected")

private const val FIELD_ITEMS = "items"
