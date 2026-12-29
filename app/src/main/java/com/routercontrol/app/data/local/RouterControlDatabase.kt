/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.routercontrol.app.data.local.dao.AccessPointDao
import com.routercontrol.app.data.local.dao.DeviceDao
import com.routercontrol.app.data.local.dao.QuotaSnapshotDao
import com.routercontrol.app.data.local.dao.RouterProfileDao
import com.routercontrol.app.data.local.dao.ScheduleDao
import com.routercontrol.app.data.local.dao.TimelineDao
import com.routercontrol.app.data.local.entity.AccessPointEntity
import com.routercontrol.app.data.local.entity.DeviceEntity
import com.routercontrol.app.data.local.entity.QuotaSnapshotEntity
import com.routercontrol.app.data.local.entity.RouterProfileEntity
import com.routercontrol.app.data.local.entity.ScheduleEntity
import com.routercontrol.app.data.local.entity.TimelineEventEntity

@Database(
    entities = [
        RouterProfileEntity::class,
        AccessPointEntity::class,
        DeviceEntity::class,
        ScheduleEntity::class,
        TimelineEventEntity::class,
        QuotaSnapshotEntity::class
    ],
    version = 5,
    exportSchema = false
)
abstract class RouterControlDatabase : RoomDatabase() {
    abstract fun routerProfileDao(): RouterProfileDao
    abstract fun accessPointDao(): AccessPointDao
    abstract fun deviceDao(): DeviceDao
    abstract fun scheduleDao(): ScheduleDao
    abstract fun timelineDao(): TimelineDao
    abstract fun quotaSnapshotDao(): QuotaSnapshotDao

    companion object {
        @Volatile
        private var INSTANCE: RouterControlDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE known_devices ADD COLUMN blockedUntilMillis INTEGER")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE known_devices ADD COLUMN customIcon TEXT")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE access_points ADD COLUMN customName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE access_points ADD COLUMN customIcon TEXT")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `quota_snapshots` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `timestampMillis` INTEGER NOT NULL,
                        `dayKey` TEXT NOT NULL,
                        `consumedGb` REAL NOT NULL,
                        `totalGb` REAL NOT NULL,
                        `remainingGb` REAL NOT NULL,
                        `source` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): RouterControlDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    RouterControlDatabase::class.java,
                    "router_control_local.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
