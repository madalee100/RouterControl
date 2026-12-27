/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.service

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.routercontrol.app.RouterControlApp
import com.routercontrol.app.domain.model.SmartModeType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class GameModeTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartListening() {
        val repo = (application as RouterControlApp).container.repository
        qsTile?.apply {
            state = if (repo.smartMode.value.activeMode == SmartModeType.GAME) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            updateTile()
        }
    }

    override fun onClick() {
        val repo = (application as RouterControlApp).container.repository
        val next = if (repo.smartMode.value.activeMode == SmartModeType.GAME) SmartModeType.NORMAL else SmartModeType.GAME
        scope.launch { repo.activateSmartMode(next) }
        qsTile?.apply {
            state = if (next == SmartModeType.GAME) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            updateTile()
        }
    }
}

class GuestWifiTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartListening() {
        val repo = (application as RouterControlApp).container.repository
        qsTile?.apply {
            state = if (repo.guestWifi.value.isEnabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            updateTile()
        }
    }

    override fun onClick() {
        val repo = (application as RouterControlApp).container.repository
        val enable = !repo.guestWifi.value.isEnabled
        scope.launch {
            if (enable) {
                val cur = repo.guestWifi.value
                repo.startGuestWifi(cur.ssid, cur.password, 120, cur.clientIsolation, cur.maxSpeedMbps)
            } else {
                repo.disableGuestWifi()
            }
        }
        qsTile?.apply {
            state = if (enable) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            updateTile()
        }
    }
}

class RebootRouterTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onClick() {
        val repo = (application as RouterControlApp).container.repository
        scope.launch { repo.rebootMainRouter() }
    }
}
