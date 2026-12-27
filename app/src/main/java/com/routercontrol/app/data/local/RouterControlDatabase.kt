/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.routercontrol.app.data.local.dao.AccessPointDao
import com.routercontrol.app.data.local.dao.DeviceDao
import com.routercontrol.app.data.local.dao.RouterProfileDao
import com.routercontrol.app.data.local.dao.ScheduleDao
import com.routercontrol.app.data.local.dao.TimelineDao
import com.routercontrol.app.data.local.entity.AccessPointEntity
import com.routercontrol.app.data.local.entity.DeviceEntity
import com.routercontrol.app.data.local.entity.RouterProfileEntity
import com.routercontrol.app.data.local.entity.ScheduleEntity
import com.routercontrol.app.data.local.entity.TimelineEventEntity

@Database(
    entities = [
        RouterProfileEntity::class,
        AccessPointEntity::class,
        DeviceEntity::class,
        ScheduleEntity::class,
        TimelineEventEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class RouterControlDatabase : RoomDatabase() {
    abstract fun routerProfileDao(): RouterProfileDao
    abstract fun accessPointDao(): AccessPointDao
    abstract fun deviceDao(): DeviceDao
    abstract fun scheduleDao(): ScheduleDao
    abstract fun timelineDao(): TimelineDao

    companion object {
        @Volatile
        private var INSTANCE: RouterControlDatabase? = null

        fun getInstance(context: Context): RouterControlDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    RouterControlDatabase::class.java,
                    "router_control_local.db"
                ).fallbackToDestructiveMigration().build().also { INSTANCE = it }
            }
        }
    }
}
