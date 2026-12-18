package com.mops1k.smotrishka.tv.core.data

import java.io.ByteArrayOutputStream
import java.io.InputStream

private const val BYTE_BUFFER_SIZE = 8192

/**
 * Читает поток, пока он не больше [maxBytes].
 *
 * Ограничение не даёт большому ответу или файлу занять всю память устройства. Поток не
 * закрывается — это делает вызывающий код через `use`.
 *
 * @param input поток байтов;
 * @param maxBytes допустимый размер в байтах;
 * @return содержимое потока либо `null`, если размер превысил лимит.
 */
fun readLimitedBytes(input: InputStream, maxBytes: Long): ByteArray? {
    require(maxBytes >= 0) { "Лимит размера не может быть отрицательным" }

    val output = ByteArrayOutputStream()
    val buffer = ByteArray(BYTE_BUFFER_SIZE)
    var total = 0L
    while (true) {
        val read = input.read(buffer)
        if (read == -1) break
        total += read
        if (total > maxBytes) return null
        output.write(buffer, 0, read)
    }
    return output.toByteArray()
}

/**
 * Размер лимита словами для сообщения пользователю: «16 МБ» или «64 Б».
 *
 * @param maxBytes лимит в байтах.
 */
fun limitLabel(maxBytes: Long): String {
    val megabytes = 1024L * 1024L
    return if (maxBytes >= megabytes) "${maxBytes / megabytes} МБ" else "$maxBytes Б"
}
