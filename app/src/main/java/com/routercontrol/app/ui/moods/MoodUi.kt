/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.moods

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import com.routercontrol.app.R
import com.routercontrol.app.domain.model.ClientDevice
import com.routercontrol.app.domain.model.SmartModeState
import com.routercontrol.app.domain.model.SmartModeType
import com.routercontrol.app.ui.theme.CalmPalette
import com.routercontrol.app.ui.theme.CalmTone
import com.routercontrol.app.ui.theme.LocalCalmPalette

enum class MoodColorKind { GREEN, ORANGE, BLUE, PURPLE, SAND }

data class MoodSpec(
    val type: SmartModeType,
    val icon: ImageVector,
    val colorKind: MoodColorKind,
    @StringRes val nameRes: Int,
    @StringRes val descRes: Int,
    val referencePingMs: Int
)

val moodSpecs: List<MoodSpec> = listOf(
    MoodSpec(
        type = SmartModeType.NORMAL,
        icon = Icons.Rounded.Home,
        colorKind = MoodColorKind.GREEN,
        nameRes = R.string.mood_normal,
        descRes = R.string.mood_normal_desc,
        referencePingMs = 24
    ),
    MoodSpec(
        type = SmartModeType.GAME,
        icon = Icons.Rounded.SportsEsports,
        colorKind = MoodColorKind.ORANGE,
        nameRes = R.string.mood_gaming,
        descRes = R.string.mood_gaming_desc,
        referencePingMs = 18
    ),
    MoodSpec(
        type = SmartModeType.STREAMING,
        icon = Icons.Rounded.LiveTv,
        colorKind = MoodColorKind.BLUE,
        nameRes = R.string.mood_streaming,
        descRes = R.string.mood_streaming_desc,
        referencePingMs = 22
    ),
    MoodSpec(
        type = SmartModeType.DOWNLOADING,
        icon = Icons.Rounded.Download,
        colorKind = MoodColorKind.PURPLE,
        nameRes = R.string.mood_downloading,
        descRes = R.string.mood_downloading_desc,
        referencePingMs = 26
    ),
    MoodSpec(
        type = SmartModeType.BROWSING,
        icon = Icons.Rounded.Smartphone,
        colorKind = MoodColorKind.SAND,
        nameRes = R.string.mood_browsing,
        descRes = R.string.mood_browsing_desc,
        referencePingMs = 20
    )
)

fun moodSpecFor(type: SmartModeType): MoodSpec =
    moodSpecs.firstOrNull { it.type == type } ?: moodSpecs.first()

@Composable
fun CalmPalette.toneFor(kind: MoodColorKind): CalmTone = when (kind) {
    MoodColorKind.GREEN -> green
    MoodColorKind.ORANGE -> orange
    MoodColorKind.BLUE -> blue
    MoodColorKind.PURPLE -> purple
    MoodColorKind.SAND -> sand
}

@Composable
fun moodToneFor(type: SmartModeType): CalmTone {
    val spec = moodSpecFor(type)
    return LocalCalmPalette.current.toneFor(spec.colorKind)
}

/** Best available console name for the active game mood. */
fun consoleNameFor(smartMode: SmartModeState, devices: List<ClientDevice>): String? {
    smartMode.targetDeviceName?.takeIf { it.isNotBlank() }?.let { return it }
    if (smartMode.activeMode == SmartModeType.GAME) {
        return devices.firstOrNull { it.isGamingConsole && !it.isBlocked }?.displayLabel
    }
    return null
}

/** Effective ping shown for the active mood. */
fun moodPingMs(smartMode: SmartModeState): Int {
    val spec = moodSpecFor(smartMode.activeMode)
    return if (smartMode.pingMs > 0) smartMode.pingMs else spec.referencePingMs
}
