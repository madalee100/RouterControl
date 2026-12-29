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
import com.routercontrol.app.data.local.dao.IgnoredNetworkDao
import com.routercontrol.app.data.local.dao.QuotaSnapshotDao
import com.routercontrol.app.data.local.dao.RouterProfileDao
import com.routercontrol.app.data.local.dao.ScheduleDao
import com.routercontrol.app.data.local.dao.TimelineDao
import com.routercontrol.app.data.local.entity.AccessPointEntity
import com.routercontrol.app.data.local.entity.DeviceEntity
import com.routercontrol.app.data.local.entity.IgnoredNetworkEntity
import com.routercontrol.app.data.local.entity.QuotaSnapshotEntity
import com.routercontrol.app.data.local.entity.RouterProfileEntity
import com.routercontrol.app.data.local.entity.ScheduleEntity
import com.routercontrol.app.data.local.entity.TimelineEventEntity

@Database(
    entities = [
        RouterProfileEntity::class,
        IgnoredNetworkEntity::class,
        AccessPointEntity::class,
        DeviceEntity::class,
        ScheduleEntity::class,
        TimelineEventEntity::class,
        QuotaSnapshotEntity::class
    ],
    version = 6,
    exportSchema = false
)
abstract class RouterControlDatabase : RoomDatabase() {
    abstract fun routerProfileDao(): RouterProfileDao
    abstract fun ignoredNetworkDao(): IgnoredNetworkDao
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

        /**
         * v5 -> v6: Multi-Place isolation.
         * Preserves all existing devices, APs, schedules, timeline events, and quota snapshots by
         * attaching them to the user's current active router profile.
         */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                var activeProfileId = 1L
                db.query(
                    "SELECT id FROM router_profiles ORDER BY isActive DESC, id ASC LIMIT 1"
                ).use { cursor ->
                    if (cursor.moveToFirst()) {
                        activeProfileId = cursor.getLong(0).coerceAtLeast(1L)
                    }
                }

                // 1. Fingerprint columns on router_profiles
                db.execSQL("ALTER TABLE router_profiles ADD COLUMN tlsCertSha256 TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE router_profiles ADD COLUMN ssdpUuid TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE router_profiles ADD COLUMN gatewayMac TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE router_profiles ADD COLUMN knownBssidsJson TEXT NOT NULL DEFAULT '[]'")
                db.execSQL("ALTER TABLE router_profiles ADD COLUMN knownSsidsJson TEXT NOT NULL DEFAULT '[]'")
                db.execSQL("ALTER TABLE router_profiles ADD COLUMN subnetPrefix TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE router_profiles ADD COLUMN lastSeenMillis INTEGER NOT NULL DEFAULT 0")

                // 2. Ignored networks table
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `ignored_networks` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `label` TEXT NOT NULL,
                        `gatewayIp` TEXT NOT NULL,
                        `subnetPrefix` TEXT NOT NULL,
                        `ssid` TEXT NOT NULL,
                        `bssid` TEXT NOT NULL,
                        `tlsCertSha256` TEXT NOT NULL,
                        `ssdpUuid` TEXT NOT NULL,
                        `gatewayMac` TEXT NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )

                // 3. Rebuild known_devices with composite primary key (profileId, mac)
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `known_devices_v6` (
                        `profileId` INTEGER NOT NULL,
                        `mac` TEXT NOT NULL,
                        `ip` TEXT NOT NULL,
                        `hostname` TEXT NOT NULL,
                        `customName` TEXT NOT NULL,
                        `vendor` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `isTrusted` INTEGER NOT NULL,
                        `isBlocked` INTEGER NOT NULL,
                        `totalConsumedGb` REAL NOT NULL,
                        `parentalGroup` TEXT,
                        `blockedUntilMillis` INTEGER,
                        `customIcon` TEXT,
                        `lastSeenMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`profileId`, `mac`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT OR REPLACE INTO `known_devices_v6` (
                        `profileId`, `mac`, `ip`, `hostname`, `customName`, `vendor`, `category`,
                        `isTrusted`, `isBlocked`, `totalConsumedGb`, `parentalGroup`,
                        `blockedUntilMillis`, `customIcon`, `lastSeenMillis`
                    )
                    SELECT $activeProfileId, `mac`, `ip`, `hostname`, `customName`, `vendor`, `category`,
                           `isTrusted`, `isBlocked`, `totalConsumedGb`, `parentalGroup`,
                           `blockedUntilMillis`, `customIcon`, `lastSeenMillis`
                    FROM `known_devices`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `known_devices`")
                db.execSQL("ALTER TABLE `known_devices_v6` RENAME TO `known_devices`")

                // 4. Scope schedules, timeline_events, quota_snapshots, and access_points to activeProfileId
                db.execSQL("ALTER TABLE router_schedules ADD COLUMN profileId INTEGER NOT NULL DEFAULT $activeProfileId")
                db.execSQL("ALTER TABLE timeline_events ADD COLUMN profileId INTEGER NOT NULL DEFAULT $activeProfileId")
                db.execSQL("ALTER TABLE quota_snapshots ADD COLUMN profileId INTEGER NOT NULL DEFAULT $activeProfileId")
                db.execSQL("UPDATE access_points SET routerProfileId = $activeProfileId WHERE routerProfileId <= 0")
            }
        }

        fun getInstance(context: Context): RouterControlDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    RouterControlDatabase::class.java,
                    "router_control_local.db"
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6
                    )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
