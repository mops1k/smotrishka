package com.mops1k.smotrishka.tv.ui.common

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import com.mops1k.smotrishka.tv.di.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import com.mops1k.smotrishka.tv.core.data.runCatchingCancellable

/**
 * Файловый ввод-вывод документов через `ContentResolver` вне главного потока.
 *
 * Общий адаптер для экранов настроек, «О приложении» и онбординга: чтение M3U и бэкапа,
 * запись бэкапа, запрос имени файла и persistable-разрешения идут на переданном IO-диспетчере,
 * поэтому большой файл не подвешивает интерфейс. Ошибки возвращаются результатом, а не
 * исключением, кроме отмены корутины.
 *
 * @param context контекст приложения для доступа к `ContentResolver`;
 * @param ioDispatcher диспетчер файловых операций.
 */
@Singleton
class DocumentFileIo @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {

    /** Читает текст документа; при ошибке возвращает её в результате. */
    suspend fun readText(uri: Uri): Result<String> = withContext(ioDispatcher) {
        runCatchingCancellable {
            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: error("Не удалось открыть файл")
        }
    }

    /** Записывает текст в документ; при ошибке возвращает её в результате. */
    suspend fun writeText(uri: Uri, text: String): Result<Unit> = withContext(ioDispatcher) {
        runCatchingCancellable {
            val output = context.contentResolver.openOutputStream(uri)
                ?: error("Не удалось открыть файл")
            output.use { stream -> stream.write(text.toByteArray()) }
        }
    }

    /** Имя документа для показа пользователю либо `null`, если его не удалось узнать. */
    suspend fun displayName(uri: Uri): String? = withContext(ioDispatcher) {
        runCatchingCancellable {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
            }
        }.getOrNull()
    }

    /** Запрашивает persistable-доступ на чтение документа; отказ не критичен для импорта. */
    suspend fun persistReadPermission(uri: Uri) {
        withContext(ioDispatcher) {
            runCatchingCancellable {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
        }
    }
}
