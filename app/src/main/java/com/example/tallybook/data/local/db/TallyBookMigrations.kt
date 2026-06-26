package com.example.tallybook.data.local.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

object TallyBookMigrations {

    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `category_budget` (
                    `categoryId` INTEGER NOT NULL,
                    `periodType` INTEGER NOT NULL,
                    `amountFen` INTEGER NOT NULL,
                    PRIMARY KEY(`categoryId`, `periodType`)
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `expense_records` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `categoryId` INTEGER NOT NULL,
                    `amountFen` INTEGER NOT NULL,
                    `timeMillis` INTEGER NOT NULL
                )
                """.trimIndent()
            )
        }
    }

    val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                ALTER TABLE `expense_records` ADD COLUMN `note` TEXT NOT NULL DEFAULT ''
                """.trimIndent()
            )
        }
    }

    val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `auto_book_rules` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `type` INTEGER NOT NULL,
                    `periodType` INTEGER NOT NULL,
                    `categoryId` INTEGER NOT NULL,
                    `amountFen` INTEGER NOT NULL,
                    `note` TEXT NOT NULL,
                    `enabled` INTEGER NOT NULL,
                    `createdAtMillis` INTEGER NOT NULL
                )
                """.trimIndent()
            )
        }
    }

    val MIGRATION_4_5 = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                ALTER TABLE `expense_records` ADD COLUMN `ownerUsername` TEXT NOT NULL DEFAULT ''
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE INDEX IF NOT EXISTS `index_expense_records_owner_time`
                ON `expense_records`(`ownerUsername`, `timeMillis`)
                """.trimIndent()
            )
        }
    }

    val MIGRATION_5_6 = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // 为了兼容旧库（默认值/索引差异），这里重建表结构到最新 schema
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `expense_records_new` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `ownerUsername` TEXT NOT NULL DEFAULT '',
                    `cloudId` TEXT,
                    `cloudUpdatedAtMillis` INTEGER NOT NULL DEFAULT 0,
                    `categoryId` INTEGER NOT NULL,
                    `amountFen` INTEGER NOT NULL,
                    `timeMillis` INTEGER NOT NULL,
                    `note` TEXT NOT NULL DEFAULT ''
                )
                """.trimIndent()
            )

            val cols = mutableSetOf<String>()
            db.query("PRAGMA table_info(`expense_records`)").use { c ->
                val nameIdx = c.getColumnIndex("name")
                while (c.moveToNext()) {
                    if (nameIdx >= 0) cols.add(c.getString(nameIdx))
                }
            }
            val ownerExpr = if (cols.contains("ownerUsername")) "COALESCE(`ownerUsername`, '')" else "''"
            val noteExpr = if (cols.contains("note")) "COALESCE(`note`, '')" else "''"
            val cloudIdExpr = if (cols.contains("cloudId")) "`cloudId`" else "NULL"
            val cloudUpdatedExpr = if (cols.contains("cloudUpdatedAtMillis")) "COALESCE(`cloudUpdatedAtMillis`, 0)" else "0"

            db.execSQL(
                """
                INSERT INTO `expense_records_new` (`id`,`ownerUsername`,`cloudId`,`cloudUpdatedAtMillis`,`categoryId`,`amountFen`,`timeMillis`,`note`)
                SELECT
                    `id`,
                    $ownerExpr,
                    $cloudIdExpr,
                    $cloudUpdatedExpr,
                    `categoryId`,
                    `amountFen`,
                    `timeMillis`,
                    $noteExpr
                FROM `expense_records`
                """.trimIndent()
            )
            db.execSQL("DROP TABLE `expense_records`")
            db.execSQL("ALTER TABLE `expense_records_new` RENAME TO `expense_records`")

            db.execSQL(
                """
                CREATE INDEX IF NOT EXISTS `index_expense_records_owner_time`
                ON `expense_records`(`ownerUsername`, `timeMillis`)
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE INDEX IF NOT EXISTS `index_expense_records_cloudId`
                ON `expense_records`(`cloudId`)
                """.trimIndent()
            )
        }
    }

    val MIGRATION_6_7 = object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `category_budget_new` (
                    `ownerUsername` TEXT NOT NULL DEFAULT '',
                    `categoryId` INTEGER NOT NULL,
                    `periodType` INTEGER NOT NULL,
                    `amountFen` INTEGER NOT NULL,
                    PRIMARY KEY(`ownerUsername`, `categoryId`, `periodType`)
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO `category_budget_new` (`ownerUsername`, `categoryId`, `periodType`, `amountFen`)
                SELECT '', `categoryId`, `periodType`, `amountFen` FROM `category_budget`
                """.trimIndent()
            )
            db.execSQL("DROP TABLE `category_budget`")
            db.execSQL("ALTER TABLE `category_budget_new` RENAME TO `category_budget`")
            db.execSQL(
                """
                CREATE INDEX IF NOT EXISTS `index_category_budget_owner_period`
                ON `category_budget`(`ownerUsername`, `periodType`)
                """.trimIndent()
            )
        }
    }

    val MIGRATION_7_8 = object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                ALTER TABLE `auto_book_rules` ADD COLUMN `triggerHour` INTEGER NOT NULL DEFAULT 8
                """.trimIndent()
            )
            db.execSQL(
                """
                ALTER TABLE `auto_book_rules` ADD COLUMN `triggerMinute` INTEGER NOT NULL DEFAULT 0
                """.trimIndent()
            )
            db.execSQL(
                """
                ALTER TABLE `auto_book_rules` ADD COLUMN `dayOfWeek` INTEGER NOT NULL DEFAULT 1
                """.trimIndent()
            )
            db.execSQL(
                """
                ALTER TABLE `auto_book_rules` ADD COLUMN `dayOfMonth` INTEGER NOT NULL DEFAULT 1
                """.trimIndent()
            )
        }
    }
}
