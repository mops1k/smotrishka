package com.mops1k.smotrishka.tv.core.data.migrations

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import javax.inject.Inject

/**
 * Миграция схемы 7 → 8: владелец и токен импорта программы передач.
 *
 * Существующие передачи считаются провайдерскими: так их сможет заменить первый успешный
 * импорт провайдера, а пользовательские гиды добавят недостающие заново. Пересоздание
 * таблицы даёт точную схему без постоянных SQL-значений по умолчанию.
 *
 * Регистрируется мультибиндингом в [MigrationsModule]: builder базы получает набор миграций
 * от Hilt и не перечисляет их вручную (решение Александра 10.11.2026).
 */
class Migration7To8 @Inject constructor() : Migration(7, 8) {

    override fun migrate(database: SupportSQLiteDatabase) {
        database.execSQL(
            "CREATE TABLE IF NOT EXISTS `programmes_new` (" +
                "`channelId` TEXT NOT NULL, " +
                "`startAt` INTEGER NOT NULL, " +
                "`endAt` INTEGER NOT NULL, " +
                "`title` TEXT NOT NULL, " +
                "`subTitle` TEXT, " +
                "`description` TEXT, " +
                "`catchupId` TEXT, " +
                "`iconUrl` TEXT, " +
                "`owner` TEXT NOT NULL, " +
                "`importToken` TEXT NOT NULL, " +
                "PRIMARY KEY(`channelId`, `startAt`))",
        )
        database.execSQL(
            "INSERT INTO `programmes_new` (`channelId`, `startAt`, `endAt`, `title`, `subTitle`, " +
                "`description`, `catchupId`, `iconUrl`, `owner`, `importToken`) " +
                "SELECT `channelId`, `startAt`, `endAt`, `title`, `subTitle`, `description`, " +
                "`catchupId`, `iconUrl`, 'provider', '' FROM `programmes`",
        )
        database.execSQL("DROP TABLE `programmes`")
        database.execSQL("ALTER TABLE `programmes_new` RENAME TO `programmes`")
        database.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_programmes_startAt` ON `programmes` (`startAt`)",
        )
        database.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_programmes_endAt` ON `programmes` (`endAt`)",
        )
        database.execSQL(
            "CREATE TABLE IF NOT EXISTS `programme_description_drafts` (" +
                "`channelId` TEXT NOT NULL, " +
                "`startAt` INTEGER NOT NULL, " +
                "`description` TEXT NOT NULL, " +
                "PRIMARY KEY(`channelId`, `startAt`))",
        )
    }
}
