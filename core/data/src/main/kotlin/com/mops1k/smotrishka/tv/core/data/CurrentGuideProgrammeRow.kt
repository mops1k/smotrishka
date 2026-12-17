package com.mops1k.smotrishka.tv.core.data

/**
 * Строка лёгкой выборки «сейчас и далее» из таблицы передач.
 *
 * @param channelId идентификатор канала гида;
 * @param title название текущей передачи;
 * @param description описание текущей передачи;
 * @param startAt начало текущей передачи;
 * @param endAt конец текущей передачи;
 * @param nextTitle название следующей передачи, если она есть.
 */
data class CurrentGuideProgrammeRow(
    val channelId: String,
    val title: String,
    val description: String?,
    val startAt: Long,
    val endAt: Long,
    val nextTitle: String?,
)
