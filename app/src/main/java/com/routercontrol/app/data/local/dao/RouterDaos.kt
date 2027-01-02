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
import com.routercontrol.app.data.local.entity.IgnoredNetworkEntity
import com.routercontrol.app.data.local.entity.QuotaSnapshotEntity
import com.routercontrol.app.data.local.entity.RouterProfileEntity
import com.routercontrol.app.data.local.entity.ScheduleEntity
import com.routercontrol.app.data.local.entity.TimelineEventEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface RouterProfileDao {
    @Query("SELECT * FROM router_profiles ORDER BY isActive DESC, id ASC")
    fun observeAll(): Flow<List<RouterProfileEntity>>

    @Query("SELECT * FROM router_profiles ORDER BY isActive DESC, id ASC")
    suspend fun getAll(): List<RouterProfileEntity>

    @Query("SELECT * FROM router_profiles WHERE isActive = 1 LIMIT 1")
    suspend fun getActive(): RouterProfileEntity?

    @Query("SELECT * FROM router_profiles WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): RouterProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: RouterProfileEntity): Long

    @Query("UPDATE router_profiles SET isActive = 0")
    suspend fun clearActiveFlags()

    @Query("UPDATE router_profiles SET isActive = CASE WHEN id = :id THEN 1 ELSE 0 END")
    suspend fun setActive(id: Long)

    @Query("UPDATE router_profiles SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    @Query("DELETE FROM router_profiles WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface IgnoredNetworkDao {
    @Query("SELECT * FROM ignored_networks ORDER BY createdAtMillis DESC")
    fun observeAll(): Flow<List<IgnoredNetworkEntity>>

    @Query("SELECT * FROM ignored_networks ORDER BY createdAtMillis DESC")
    suspend fun getAll(): List<IgnoredNetworkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: IgnoredNetworkEntity): Long

    @Query("DELETE FROM ignored_networks WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface AccessPointDao {
    @Query("SELECT * FROM access_points ORDER BY rssiDbm DESC")
    fun observeAll(): Flow<List<AccessPointEntity>>

    @Query("SELECT * FROM access_points WHERE routerProfileId = :profileId ORDER BY rssiDbm DESC")
    fun observeByProfile(profileId: Long): Flow<List<AccessPointEntity>>

    @Query("SELECT * FROM access_points")
    suspend fun getAll(): List<AccessPointEntity>

    @Query("SELECT * FROM access_points WHERE routerProfileId = :profileId")
    suspend fun getByProfile(profileId: Long): List<AccessPointEntity>

    @Query("SELECT * FROM access_points WHERE routerProfileId = :profileId AND bssid = :bssid LIMIT 1")
    suspend fun findByBssid(profileId: Long, bssid: String): AccessPointEntity?

    @Query("SELECT * FROM access_points WHERE routerProfileId = :profileId AND ipAddress = :ipAddress LIMIT 1")
    suspend fun findByIp(profileId: Long, ipAddress: String): AccessPointEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(ap: AccessPointEntity): Long

    @Query("UPDATE access_points SET customName = :customName WHERE id = :id")
    suspend fun setCustomName(id: Long, customName: String)

    @Query("UPDATE access_points SET customIcon = :customIcon WHERE id = :id")
    suspend fun setCustomIcon(id: Long, customIcon: String?)

    @Query("UPDATE access_points SET customName = :customName, customIcon = :customIcon WHERE id = :id")
    suspend fun updateAppearance(id: Long, customName: String, customIcon: String?): Int

    @Query("DELETE FROM access_points WHERE routerProfileId = :profileId AND id NOT IN (:keepIds)")
    suspend fun deleteNotInIds(profileId: Long, keepIds: List<Long>)

    @Query("DELETE FROM access_points WHERE routerProfileId = :profileId")
    suspend fun deleteByProfile(profileId: Long)

    @Delete
    suspend fun delete(ap: AccessPointEntity)
}

@Dao
interface DeviceDao {
    @Query("SELECT * FROM known_devices WHERE profileId = :profileId ORDER BY lastSeenMillis DESC")
    fun observeByProfile(profileId: Long): Flow<List<DeviceEntity>>

    @Query("SELECT * FROM known_devices WHERE profileId = :profileId")
    suspend fun getByProfile(profileId: Long): List<DeviceEntity>

    @Query("SELECT * FROM known_devices WHERE profileId = :profileId AND mac = :mac LIMIT 1")
    suspend fun findByMac(profileId: Long, mac: String): DeviceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(device: DeviceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(devices: List<DeviceEntity>)

    @Query("UPDATE known_devices SET isBlocked = :blocked WHERE profileId = :profileId AND mac = :mac")
    suspend fun setBlocked(profileId: Long, mac: String, blocked: Boolean)

    @Query("UPDATE known_devices SET isBlocked = :blocked, blockedUntilMillis = :blockedUntilMillis WHERE profileId = :profileId AND mac = :mac")
    suspend fun setBlockedWithTimer(profileId: Long, mac: String, blocked: Boolean, blockedUntilMillis: Long?)

    @Query("SELECT * FROM known_devices WHERE profileId = :profileId AND isBlocked = 1 AND blockedUntilMillis IS NOT NULL AND blockedUntilMillis > 0")
    suspend fun getPausedDevices(profileId: Long): List<DeviceEntity>

    @Query("SELECT * FROM known_devices WHERE profileId = :profileId AND isBlocked = 1 AND blockedUntilMillis IS NOT NULL AND blockedUntilMillis > 0 AND blockedUntilMillis <= :nowMillis")
    suspend fun getExpiredPausedDevices(profileId: Long, nowMillis: Long): List<DeviceEntity>

    @Query("UPDATE known_devices SET isTrusted = :trusted WHERE profileId = :profileId AND mac = :mac")
    suspend fun setTrusted(profileId: Long, mac: String, trusted: Boolean)

    @Query("UPDATE known_devices SET isTrusted = 1 WHERE profileId = :profileId AND isBlocked = 0 AND isTrusted = 0")
    suspend fun trustAllUnblocked(profileId: Long): Int

    @Query("UPDATE known_devices SET customName = :name WHERE profileId = :profileId AND mac = :mac")
    suspend fun setCustomName(profileId: Long, mac: String, name: String)

    @Query("UPDATE known_devices SET category = :category WHERE profileId = :profileId AND mac = :mac")
    suspend fun setCategory(profileId: Long, mac: String, category: String)

    @Query("UPDATE known_devices SET parentalGroup = :group WHERE profileId = :profileId AND mac = :mac")
    suspend fun setParentalGroup(profileId: Long, mac: String, group: String?)

    @Query("UPDATE known_devices SET customIcon = :customIcon WHERE profileId = :profileId AND mac = :mac")
    suspend fun setCustomIcon(profileId: Long, mac: String, customIcon: String?)

    @Query("UPDATE known_devices SET ip = '' WHERE profileId = :profileId AND ip = :ip AND UPPER(mac) != UPPER(:activeMac)")
    suspend fun clearIpForOtherMacs(profileId: Long, ip: String, activeMac: String)

    @Query("DELETE FROM known_devices WHERE profileId = :profileId AND mac IN (:macs)")
    suspend fun deleteByMacs(profileId: Long, macs: List<String>)

    @Query("DELETE FROM known_devices WHERE profileId = :profileId")
    suspend fun deleteByProfile(profileId: Long)
}

@Dao
interface ScheduleDao {
    @Query("SELECT * FROM router_schedules WHERE profileId = :profileId ORDER BY startHour ASC, startMinute ASC")
    fun observeByProfile(profileId: Long): Flow<List<ScheduleEntity>>

    @Query("SELECT * FROM router_schedules WHERE profileId = :profileId AND enabled = 1")
    suspend fun getEnabledByProfile(profileId: Long): List<ScheduleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(schedule: ScheduleEntity): Long

    @Update
    suspend fun update(schedule: ScheduleEntity)

    @Delete
    suspend fun delete(schedule: ScheduleEntity)

    @Query("DELETE FROM router_schedules WHERE profileId = :profileId")
    suspend fun deleteByProfile(profileId: Long)
}

@Dao
interface TimelineDao {
    @Query("SELECT * FROM timeline_events WHERE profileId = :profileId ORDER BY timestampMillis DESC LIMIT 200")
    fun observeRecentByProfile(profileId: Long): Flow<List<TimelineEventEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(event: TimelineEventEntity)

    @Query("DELETE FROM timeline_events WHERE profileId = :profileId")
    suspend fun clearByProfile(profileId: Long)
}

@Dao
interface QuotaSnapshotDao {
    @Query("SELECT * FROM quota_snapshots WHERE profileId = :profileId ORDER BY timestampMillis ASC")
    fun observeByProfile(profileId: Long): Flow<List<QuotaSnapshotEntity>>

    @Query("SELECT * FROM quota_snapshots WHERE profileId = :profileId AND timestampMillis >= :sinceMillis ORDER BY timestampMillis ASC")
    suspend fun getSinceByProfile(profileId: Long, sinceMillis: Long): List<QuotaSnapshotEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(snapshot: QuotaSnapshotEntity)

    @Query("DELETE FROM quota_snapshots WHERE profileId = :profileId AND timestampMillis < :cutoffMillis")
    suspend fun pruneOlderThan(profileId: Long, cutoffMillis: Long)

    @Query("DELETE FROM quota_snapshots WHERE profileId = :profileId")
    suspend fun clearByProfile(profileId: Long)
}
