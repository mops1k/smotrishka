package com.mops1k.smotrishka.tv.core.data

import java.time.Instant

/**
 * Текущая и следующая передача канала в времени гида.
 *
 * Отдельный тип, а не [NowProgramme]: здесь время ещё не сдвинуто на часовой пояс канала,
 * и сдвиг применяет [EpgProvider] в одном месте. Иначе сдвиг легко применить дважды.
 *
 * @param channelId идентификатор канала гида;
 * @param title название текущей передачи;
 * @param description описание текущей передачи;
 * @param start начало текущей передачи по сетке гида;
 * @param end конец текущей передачи по сетке гида;
 * @param nextTitle название следующей передачи, если гид её знает.
 */
data class CurrentGuideProgramme(
    val channelId: String,
    val title: String,
    val description: String?,
    val start: Instant,
    val end: Instant,
    val nextTitle: String?,
)
