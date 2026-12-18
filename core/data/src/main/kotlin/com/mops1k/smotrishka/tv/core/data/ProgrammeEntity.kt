package com.mops1k.smotrishka.tv.core.data

import androidx.room.Entity
import androidx.room.Index

/** Владелец передачи: её обновил провайдерский гид (свои записи он заменяет). */
internal const val PROGRAMME_OWNER_PROVIDER = "provider"

/** Владелец передачи: она добавлена пользовательским гидом (только дополняет базу). */
internal const val PROGRAMME_OWNER_USER = "user"

/**
 * Передача в базе программы передач.
 *
 * Ключ — канал плюс время начала: одна и та же передача не может начинаться дважды,
 * а повторная загрузка EPG должна заменять запись, а не дублировать её.
 *
 * @param channelId идентификатор канала EPG;
 * @param startAt начало в epoch-миллисекундах;
 * @param endAt конец в epoch-миллисекундах;
 * @param title название;
 * @param subTitle подзаголовок;
 * @param description описание;
 * @param catchupId идентификатор для архивного запроса;
 * @param iconUrl кадр передачи;
 * @param owner кто владеет записью: провайдер или пользовательский гид;
 * @param importToken идентификатор прохода импорта провайдера для удаления устаревших записей.
 */
@Entity(
    tableName = "programmes",
    primaryKeys = ["channelId", "startAt"],
    // Выборка окна «что идёт сейчас» идёт по времени; без индексов SQLite сканировал всю
    // таблицу передач, и экран каналов открывался секундами (проверено 05.11.2026).
    indices = [Index("startAt"), Index("endAt")],
)
data class ProgrammeEntity(
    val channelId: String,
    val startAt: Long,
    val endAt: Long,
    val title: String,
    val subTitle: String?,
    val description: String?,
    val catchupId: String?,
    val iconUrl: String?,
    val owner: String,
    val importToken: String,
)
