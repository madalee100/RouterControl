/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.routercontrol.app.data.local.entity.AccessPointEntity
import com.routercontrol.app.data.local.entity.DeviceEntity
import com.routercontrol.app.data.local.entity.QuotaSnapshotEntity
import com.routercontrol.app.data.local.entity.RouterProfileEntity
import com.routercontrol.app.data.local.entity.ScheduleEntity
import com.routercontrol.app.data.local.entity.TimelineEventEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface RouterProfileDao {
    @Query("SELECT * FROM router_profiles ORDER BY isActive DESC, id ASC")
    fun observeAll(): Flow<List<RouterProfileEntity>>

    @Query("SELECT * FROM router_profiles WHERE isActive = 1 LIMIT 1")
    suspend fun getActive(): RouterProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: RouterProfileEntity): Long

    @Query("UPDATE router_profiles SET isActive = 0")
    suspend fun clearActiveFlags()
}

@Dao
interface AccessPointDao {
    @Query("SELECT * FROM access_points ORDER BY rssiDbm DESC")
    fun observeAll(): Flow<List<AccessPointEntity>>

    @Query("SELECT * FROM access_points")
    suspend fun getAll(): List<AccessPointEntity>

    @Query("SELECT * FROM access_points WHERE bssid = :bssid LIMIT 1")
    suspend fun findByBssid(bssid: String): AccessPointEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(ap: AccessPointEntity): Long

    @Query("UPDATE access_points SET customName = :customName WHERE id = :id")
    suspend fun setCustomName(id: Long, customName: String)

    @Query("UPDATE access_points SET customIcon = :customIcon WHERE id = :id")
    suspend fun setCustomIcon(id: Long, customIcon: String?)

    @Query("UPDATE access_points SET customName = :customName, customIcon = :customIcon WHERE id = :id")
    suspend fun updateAppearance(id: Long, customName: String, customIcon: String?)

    @Query("DELETE FROM access_points WHERE id NOT IN (:keepIds)")
    suspend fun deleteNotInIds(keepIds: List<Long>)

    @Query("DELETE FROM access_points")
    suspend fun deleteAll()

    @Delete
    suspend fun delete(ap: AccessPointEntity)
}

@Dao
interface DeviceDao {
    @Query("SELECT * FROM known_devices ORDER BY lastSeenMillis DESC")
    fun observeAll(): Flow<List<DeviceEntity>>

    @Query("SELECT * FROM known_devices")
    suspend fun getAll(): List<DeviceEntity>

    @Query("SELECT * FROM known_devices WHERE mac = :mac LIMIT 1")
    suspend fun findByMac(mac: String): DeviceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(device: DeviceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(devices: List<DeviceEntity>)

    @Query("UPDATE known_devices SET isBlocked = :blocked WHERE mac = :mac")
    suspend fun setBlocked(mac: String, blocked: Boolean)

    @Query("UPDATE known_devices SET isBlocked = :blocked, blockedUntilMillis = :blockedUntilMillis WHERE mac = :mac")
    suspend fun setBlockedWithTimer(mac: String, blocked: Boolean, blockedUntilMillis: Long?)

    @Query("SELECT * FROM known_devices WHERE isBlocked = 1 AND blockedUntilMillis IS NOT NULL AND blockedUntilMillis > 0")
    suspend fun getPausedDevices(): List<DeviceEntity>

    @Query("SELECT * FROM known_devices WHERE isBlocked = 1 AND blockedUntilMillis IS NOT NULL AND blockedUntilMillis > 0 AND blockedUntilMillis <= :nowMillis")
    suspend fun getExpiredPausedDevices(nowMillis: Long): List<DeviceEntity>

    @Query("UPDATE known_devices SET isTrusted = :trusted WHERE mac = :mac")
    suspend fun setTrusted(mac: String, trusted: Boolean)

    @Query("UPDATE known_devices SET isTrusted = 1 WHERE isBlocked = 0 AND isTrusted = 0")
    suspend fun trustAllUnblocked(): Int

    @Query("UPDATE known_devices SET customName = :name WHERE mac = :mac")
    suspend fun setCustomName(mac: String, name: String)

    @Query("UPDATE known_devices SET category = :category WHERE mac = :mac")
    suspend fun setCategory(mac: String, category: String)

    @Query("UPDATE known_devices SET parentalGroup = :group WHERE mac = :mac")
    suspend fun setParentalGroup(mac: String, group: String?)

    @Query("UPDATE known_devices SET customIcon = :customIcon WHERE mac = :mac")
    suspend fun setCustomIcon(mac: String, customIcon: String?)

    @Query("UPDATE known_devices SET ip = '' WHERE ip = :ip AND UPPER(mac) != UPPER(:activeMac)")
    suspend fun clearIpForOtherMacs(ip: String, activeMac: String)

    @Query("DELETE FROM known_devices WHERE mac IN (:macs)")
    suspend fun deleteByMacs(macs: List<String>)
}

@Dao
interface ScheduleDao {
    @Query("SELECT * FROM router_schedules ORDER BY startHour ASC, startMinute ASC")
    fun observeAll(): Flow<List<ScheduleEntity>>

    @Query("SELECT * FROM router_schedules WHERE enabled = 1")
    suspend fun getEnabled(): List<ScheduleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(schedule: ScheduleEntity): Long

    @Update
    suspend fun update(schedule: ScheduleEntity)

    @Delete
    suspend fun delete(schedule: ScheduleEntity)
}

@Dao
interface TimelineDao {
    @Query("SELECT * FROM timeline_events ORDER BY timestampMillis DESC LIMIT 200")
    fun observeRecent(): Flow<List<TimelineEventEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(event: TimelineEventEntity)

    @Query("DELETE FROM timeline_events")
    suspend fun clearAll()
}

@Dao
interface QuotaSnapshotDao {
    @Query("SELECT * FROM quota_snapshots ORDER BY timestampMillis ASC")
    fun observeAll(): Flow<List<QuotaSnapshotEntity>>

    @Query("SELECT * FROM quota_snapshots WHERE timestampMillis >= :sinceMillis ORDER BY timestampMillis ASC")
    suspend fun getSince(sinceMillis: Long): List<QuotaSnapshotEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(snapshot: QuotaSnapshotEntity)

    @Query("DELETE FROM quota_snapshots WHERE timestampMillis < :cutoffMillis")
    suspend fun pruneOlderThan(cutoffMillis: Long)

    @Query("DELETE FROM quota_snapshots")
    suspend fun clearAll()
}
