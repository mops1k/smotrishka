package com.mops1k.smotrishka.tv.core.data

/**
 * Строка выборки передач, идущих сейчас: канал гида и название.
 *
 * Отдельный тип нужен, чтобы одним запросом получить названия для всех каналов гида
 * и отсеять заглушки, не поднимая из базы полные строки передач.
 */
data class CurrentProgrammeRow(
    val channelId: String,
    val title: String,
)
