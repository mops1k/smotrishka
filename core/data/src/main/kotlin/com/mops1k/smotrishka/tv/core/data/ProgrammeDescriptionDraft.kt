package com.mops1k.smotrishka.tv.core.data

import androidx.room.Entity

/**
 * Черновик описания для пакетного дозаполнения передач.
 *
 * Таблица пуста вне транзакции слияния пользовательского гида: в неё одним списком
 * складываются описания пачки, после чего одним запросом дозаполняются пустые описания
 * в [ProgrammeEntity]. В отличие от построчного UPDATE не даёт N+1 на большой пачке.
 */
@Entity(
    tableName = "programme_description_drafts",
    primaryKeys = ["channelId", "startAt"],
)
data class ProgrammeDescriptionDraft(
    val channelId: String,
    val startAt: Long,
    val description: String,
)
