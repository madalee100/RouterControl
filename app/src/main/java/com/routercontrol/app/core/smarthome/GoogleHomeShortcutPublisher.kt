/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.core.smarthome

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.routercontrol.app.MainActivity
import com.routercontrol.app.R
import com.routercontrol.app.domain.model.AccessPointNode

/**
 * Publishes dynamic Android App Shortcuts for Google Assistant & Google Home Routines,
 * including dynamic voice shortcuts for every discovered Access Point, Smart Mode,
 * Family Shield, Timed Guest Wi-Fi, and Router Reboot.
 */
object GoogleHomeShortcutPublisher {

    fun publishDynamicShortcuts(context: Context, accessPoints: List<AccessPointNode>): Int {
        val shortcuts = mutableListOf<ShortcutInfoCompat>()

        shortcuts += buildShortcut(
            context,
            id = "rc_game_mode",
            shortLabel = "Game Mode",
            longLabel = "Turn on Game Mode in Router Control",
            uri = "routercontrol://action/mode?type=game"
        )
        shortcuts += buildShortcut(
            context,
            id = "rc_streaming_mode",
            shortLabel = "Streaming Mode",
            longLabel = "Turn on Streaming Mode in Router Control",
            uri = "routercontrol://action/mode?type=streaming"
        )
        shortcuts += buildShortcut(
            context,
            id = "rc_family_shield",
            shortLabel = "Family Shield",
            longLabel = "Toggle Adult Content Blocker in Router Control",
            uri = "routercontrol://action/voice?feature=family_shield"
        )
        shortcuts += buildShortcut(
            context,
            id = "rc_reboot_router",
            shortLabel = "Reboot Router",
            longLabel = "Restart Main Router in Router Control",
            uri = "routercontrol://action/reboot"
        )

        // Add dynamic shortcuts for discovered Access Points (up to OS limit)
        accessPoints.take(4).forEachIndexed { idx, ap ->
            shortcuts += buildShortcut(
                context,
                id = "rc_reboot_ap_$idx",
                shortLabel = "Reboot ${ap.displayLabel}".take(24),
                longLabel = "Restart ${ap.displayLabel} Access Point",
                uri = "routercontrol://action/reboot_ap?ap=${Uri.encode(ap.displayLabel)}"
            )
        }

        val maxAllowed = ShortcutManagerCompat.getMaxShortcutCountPerActivity(context).coerceAtLeast(4)
        val trimmed = shortcuts.take(maxAllowed)
        ShortcutManagerCompat.setDynamicShortcuts(context, trimmed)
        return trimmed.size
    }

    fun openGoogleHomeApp(context: Context): Boolean {
        val launch = context.packageManager.getLaunchIntentForPackage("com.google.android.apps.chromecast.app")
        return if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launch)
            true
        } else {
            val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=com.google.android.apps.chromecast.app"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(web) }.isSuccess
        }
    }

    fun openAlexaApp(context: Context): Boolean {
        val launch = context.packageManager.getLaunchIntentForPackage("com.amazon.dee.app")
        return if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launch)
            true
        } else {
            val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=com.amazon.dee.app"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(web) }.isSuccess
        }
    }

    private fun buildShortcut(
        context: Context,
        id: String,
        shortLabel: String,
        longLabel: String,
        uri: String
    ): ShortcutInfoCompat {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uri), context, MainActivity::class.java)
        return ShortcutInfoCompat.Builder(context, id)
            .setShortLabel(shortLabel)
            .setLongLabel(longLabel)
            .setIcon(IconCompat.createWithResource(context, R.mipmap.ic_launcher))
            .setIntent(intent)
            .build()
    }
}
