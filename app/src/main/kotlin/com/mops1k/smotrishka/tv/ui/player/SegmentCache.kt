package com.mops1k.smotrishka.tv.ui.player

import java.io.File

/**
 * Кэш сегментов локального HLS.
 *
 * Файлы `seg-*.ts` принадлежат только текущей сессии плеера: после падения или выхода
 * старые сегменты не нужны. При старте загрузчика кэш очищается, а ограничения времени
 * и размера держит [LocalHlsServer].
 */
object SegmentCache {

    /**
     * Удаляет сегменты прошлых сессий.
     *
     * @param directory каталог кэша.
     */
    fun clear(directory: File) {
        directory.listFiles()
            ?.filter { it.isFile && it.name.startsWith(PREFIX) && it.name.endsWith(SUFFIX) }
            ?.forEach { it.delete() }
    }

    private const val PREFIX = "seg-"
    private const val SUFFIX = ".ts"
}
