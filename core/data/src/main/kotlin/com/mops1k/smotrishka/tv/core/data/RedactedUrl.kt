package com.mops1k.smotrishka.tv.core.data

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.net.URI

/**
 * Безопасное представление адресов и сообщений для логов.
 *
 * Полный адрес потока или гида часто содержит логин, пароль, путь с токеном или query-параметры.
 * В лог попадают только схема и хост: по ним ещё можно понять, к какому серверу было обращение,
 * а секреты не утекают в logcat и bugreport.
 */
object RedactedUrl {

    private val URL_PATTERN = Regex("""[A-Za-z][A-Za-z0-9+.-]*://[^\s"'<>]+""")

    /**
     * Скрывает всё, кроме схемы и хоста (и нестандартного порта).
     *
     * @param raw адрес в том виде, в котором он пришёл;
     * @return безопасная строка; пустая строка для `null`/пустого адреса, `<url>` для неразбираемого.
     */
    fun of(raw: String?): String {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return ""

        value.toHttpUrlOrNull()?.let { url ->
            val defaultPort = if (url.scheme == "https") 443 else 80
            val port = if (url.port == defaultPort) "" else ":${url.port}"
            val host = if (':' in url.host && !url.host.startsWith('[')) "[${url.host}]" else url.host
            return "${url.scheme}://$host$port/…"
        }

        val scheme = runCatching { URI(value).scheme }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: return "<url>"
        return "${scheme.lowercase()}://…"
    }

    /**
     * Заменяет все ссылки внутри произвольного текста на безопасные адреса.
     *
     * @param message текст сообщения об ошибке или результат операции;
     * @return текст без токенов и путей; пустая строка для `null`.
     */
    fun text(message: String?): String {
        if (message.isNullOrEmpty()) return ""
        return URL_PATTERN.replace(message) { match -> of(match.value) }
    }
}
