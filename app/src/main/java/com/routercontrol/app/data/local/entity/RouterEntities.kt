/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "router_profiles")
data class RouterProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val gatewayIp: String,
    val port: Int,
    val useHttps: Boolean,
    val driverType: String,
    val wifiSsid: String,
    val encryptedUsername: String,
    val encryptedPassword: String,
    val remoteMode: String,
    val remoteEndpoint: String,
    val encryptedRemoteToken: String,
    val isActive: Boolean,
    val tlsCertSha256: String = "",
    val ssdpUuid: String = "",
    val gatewayMac: String = "",
    val knownBssidsJson: String = "[]",
    val knownSsidsJson: String = "[]",
    val subnetPrefix: String = "",
    val lastSeenMillis: Long = 0L
)

@Entity(tableName = "ignored_networks")
data class IgnoredNetworkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String,
    val gatewayIp: String,
    val subnetPrefix: String,
    val ssid: String,
    val bssid: String,
    val tlsCertSha256: String,
    val ssdpUuid: String,
    val gatewayMac: String,
    val createdAtMillis: Long
)

@Entity(tableName = "access_points")
data class AccessPointEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val routerProfileId: Long,
    val name: String,
    val bssid: String,
    val ipAddress: String,
    val vendor: String,
    val driverType: String,
    val ssid: String,
    val band: String,
    val channel: Int,
    val rssiDbm: Int,
    val backhaulType: String,
    val connectedClientsCount: Int,
    val useMainRouterCredentials: Boolean,
    val encryptedUsername: String,
    val encryptedPassword: String,
    val isAuthenticated: Boolean,
    val isOnline: Boolean,
    val customName: String = "",
    val customIcon: String? = null
)

@Entity(
    tableName = "known_devices",
    primaryKeys = ["profileId", "mac"]
)
data class DeviceEntity(
    val profileId: Long = 1L,
    val mac: String,
    val ip: String,
    val hostname: String,
    val customName: String,
    val vendor: String,
    val category: String,
    val isTrusted: Boolean,
    val isBlocked: Boolean,
    val totalConsumedGb: Double,
    val parentalGroup: String?,
    val blockedUntilMillis: Long? = null,
    val customIcon: String? = null,
    val lastSeenMillis: Long
)

@Entity(tableName = "router_schedules")
data class ScheduleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long = 1L,
    val title: String,
    val type: String,
    val targetId: String?,
    val startHour: Int,
    val startMinute: Int,
    val endHour: Int?,
    val endMinute: Int?,
    val daysOfWeekMask: Int,
    val enabled: Boolean,
    val syncToRouterNative: Boolean
)

@Entity(tableName = "timeline_events")
data class TimelineEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long = 1L,
    val timestampMillis: Long,
    val category: String,
    val titleEn: String,
    val titleAr: String,
    val detailEn: String,
    val detailAr: String,
    val severity: String
)

@Entity(tableName = "quota_snapshots")
data class QuotaSnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long = 1L,
    val timestampMillis: Long,
    val dayKey: String,
    val consumedGb: Double,
    val totalGb: Double,
    val remainingGb: Double,
    val source: String
)
