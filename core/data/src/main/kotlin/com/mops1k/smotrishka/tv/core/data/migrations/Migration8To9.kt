package com.mops1k.smotrishka.tv.core.data.migrations

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import javax.inject.Inject

/**
 * Миграция схемы 8 → 9: удаление полнотекстового индекса поиска.
 *
 * Поиск теперь идёт напрямую по каталогу и текущим передачам, поэтому устаревший индекс
 * с каналами, категориями и передачами (с EPG-идентификаторами вместо каналов каталога)
 * больше не нужен.
 *
 * Регистрируется мультибиндингом в [MigrationsModule]: builder базы получает набор миграций
 * от Hilt и не перечисляет их вручную (решение Александра 10.11.2026).
 */
class Migration8To9 @Inject constructor() : Migration(8, 9) {

    override fun migrate(database: SupportSQLiteDatabase) {
        database.execSQL("DROP TABLE IF EXISTS `search_index`")
    }
}
