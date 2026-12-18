package com.mops1k.smotrishka.tv.core.vod.domain.model

import java.security.MessageDigest

/**
 * Идентичность успешного подключения к порталу медиатеки.
 *
 * Нужна, чтобы отличить смену портала от повторной проверки той же конфигурации: только
 * при реальной смене адреса или ключа очищаются избранное и история просмотра. Ключ целиком
 * в идентичности не хранится — только его SHA-256 отпечаток.
 *
 * @property url нормализованный адрес портала;
 * @property keyFingerprint hex-отпечаток ключа.
 */
data class VodPortalIdentity(
    val url: VodPortalUrl,
    val keyFingerprint: String,
)

/** SHA-256 отпечаток ключа портала в hex; сам ключ не сохраняется. */
internal fun portalKeyFingerprint(key: String): String =
    MessageDigest.getInstance("SHA-256")
        .digest(key.toByteArray(Charsets.UTF_8))
        .joinToString("") { byte -> "%02x".format(byte.toInt() and 0xFF) }
