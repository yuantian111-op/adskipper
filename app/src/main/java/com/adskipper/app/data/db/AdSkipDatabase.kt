package com.adskipper.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * 瞬跳本地数据库。
 *
 * 使用应用进程级单例，避免重复创建数据库连接池。
 *
 * 显式启用 WAL，减少配置读取、规则更新和日志写入之间的阻塞。
 *
 * 数据库结构通过 Room Schema 导出。
 * 后续版本升级必须提供对应的数据库迁移方案，
 * 不启用破坏性迁移，避免丢失用户配置和历史统计。
 */
@Database(
    entities = [
        AppRuleEntity::class,
        SkipRuleEntity::class,
        SkipLogEntity::class
    ],
    version = 3,
    exportSchema = true
)
abstract class AdSkipDatabase : RoomDatabase() {

    /**
     * 应用策略访问接口。
     */
    abstract fun appRuleDao(): AppRuleDao

    /**
     * 跳过规则访问接口。
     */
    abstract fun skipRuleDao(): SkipRuleDao

    /**
     * 跳过事件日志访问接口。
     */
    abstract fun skipLogDao(): SkipLogDao

    companion object {

        private const val DATABASE_NAME = "ad_skipper.db"

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE app_rules ADD COLUMN lastSkipX INTEGER NOT NULL DEFAULT -1"
                )
                db.execSQL(
                    "ALTER TABLE app_rules ADD COLUMN lastSkipY INTEGER NOT NULL DEFAULT -1"
                )
                db.execSQL(
                    "ALTER TABLE app_rules ADD COLUMN lastSkipScreenW INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE app_rules ADD COLUMN lastSkipScreenH INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE app_rules ADD COLUMN lastSplashActivity TEXT DEFAULT NULL"
                )
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    "ALTER TABLE app_rules ADD COLUMN popupExterminateEnabled INTEGER NOT NULL DEFAULT 1"
                )
            }
        }

        @Volatile
        private var instance: AdSkipDatabase? = null

        /**
         * 获取应用进程内唯一的数据库实例。
         *
         * 使用双重校验锁，只在首次创建实例时进入同步代码块。
         * 始终使用 Application Context，避免持有 Activity 或 Service。
         */
        fun getInstance(
            context: Context
        ): AdSkipDatabase {
            return instance ?: synchronized(this) {
                instance ?: buildDatabase(
                    context.applicationContext
                ).also { database ->
                    instance = database
                }
            }
        }

        /**
         * 创建启用 WAL 的 Room 数据库。
         *
         * 不允许主线程数据库访问。
         */
        private fun buildDatabase(
            context: Context
        ): AdSkipDatabase {
            return Room.databaseBuilder(
                context,
                AdSkipDatabase::class.java,
                DATABASE_NAME
            )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .build()
        }
    }
}
