/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.components

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.View
import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.core.view.HapticFeedbackConstantsCompat

/**
 * Semantic tactile feedback controller for Calm Home UI.
 *
 * Uses native Android [HapticFeedbackConstantsCompat] (TOGGLE_ON / TOGGLE_OFF / CONFIRM / REJECT /
 * CLOCK_TICK / CONTEXT_CLICK) first, with a crisp subtle [VibrationEffect] fallback on devices
 * where OEM touch feedback suppresses View haptics. Respects the in-app Haptics preference and
 * TalkBack touch exploration.
 */
@Stable
interface CalmHaptics {
    val enabled: Boolean
    fun toggle(isOn: Boolean)
    fun select()
    fun confirm()
    fun reject()
    fun tap()
}

private object NoOpCalmHaptics : CalmHaptics {
    override val enabled: Boolean = false
    override fun toggle(isOn: Boolean) = Unit
    override fun select() = Unit
    override fun confirm() = Unit
    override fun reject() = Unit
    override fun tap() = Unit
}

val LocalCalmHaptics = staticCompositionLocalOf<CalmHaptics> { NoOpCalmHaptics }

private class AndroidCalmHaptics(
    private val view: View,
    override val enabled: Boolean
) : CalmHaptics {

    override fun toggle(isOn: Boolean) {
        if (!enabled) return
        val constant = if (isOn) {
            HapticFeedbackConstantsCompat.TOGGLE_ON
        } else {
            HapticFeedbackConstantsCompat.TOGGLE_OFF
        }
        val fallbackPredefined = if (isOn) {
            VibrationEffect.EFFECT_CLICK
        } else {
            VibrationEffect.EFFECT_TICK
        }
        val fallbackMs = if (isOn) 16L else 10L
        val fallbackAmp = if (isOn) 145 else 95
        dispatch(constant, fallbackPredefined, fallbackMs, fallbackAmp)
    }

    override fun select() {
        if (!enabled) return
        dispatch(
            constant = HapticFeedbackConstantsCompat.CLOCK_TICK,
            predefined = VibrationEffect.EFFECT_TICK,
            durationMs = 11L,
            amplitude = 105
        )
    }

    override fun confirm() {
        if (!enabled) return
        dispatch(
            constant = HapticFeedbackConstantsCompat.CONFIRM,
            predefined = VibrationEffect.EFFECT_CLICK,
            durationMs = 18L,
            amplitude = 155
        )
    }

    override fun reject() {
        if (!enabled) return
        val handled = runCatching {
            view.performHapticFeedback(HapticFeedbackConstantsCompat.REJECT)
        }.getOrDefault(false)
        if (!handled) {
            vibrateDoubleTickFallback()
        }
    }

    override fun tap() {
        if (!enabled) return
        dispatch(
            constant = HapticFeedbackConstantsCompat.CONTEXT_CLICK,
            predefined = VibrationEffect.EFFECT_TICK,
            durationMs = 10L,
            amplitude = 95
        )
    }

    private fun dispatch(
        constant: Int,
        predefined: Int,
        durationMs: Long,
        amplitude: Int
    ) {
        val ctx = view.context
        if (isTouchExplorationEnabled(ctx)) return
        val handled = runCatching { view.performHapticFeedback(constant) }.getOrDefault(false)
        if (!handled) {
            vibrateFallback(ctx, predefined, durationMs, amplitude)
        }
    }

    private fun vibrateFallback(
        context: Context,
        predefined: Int,
        durationMs: Long,
        amplitude: Int
    ) {
        runCatching {
            val vibrator = resolveVibrator(context) ?: return
            if (!vibrator.hasVibrator()) return
            val effect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                VibrationEffect.createPredefined(predefined)
            } else {
                VibrationEffect.createOneShot(durationMs, amplitude.coerceIn(1, 255))
            }
            vibrator.vibrate(effect)
        }
    }

    private fun vibrateDoubleTickFallback() {
        val ctx = view.context
        if (isTouchExplorationEnabled(ctx)) return
        runCatching {
            val vibrator = resolveVibrator(ctx) ?: return
            if (!vibrator.hasVibrator()) return
            val effect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                VibrationEffect.createPredefined(VibrationEffect.EFFECT_DOUBLE_CLICK)
            } else {
                VibrationEffect.createWaveform(longArrayOf(0L, 14L, 45L, 14L), intArrayOf(0, 120, 0, 100), -1)
            }
            vibrator.vibrate(effect)
        }
    }

    private fun resolveVibrator(context: Context): Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }

    private fun isTouchExplorationEnabled(context: Context): Boolean =
        (context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager)
            ?.isTouchExplorationEnabled == true
}

@Composable
fun rememberCalmHaptics(enabled: Boolean): CalmHaptics {
    val view = LocalView.current
    return remember(view, enabled) {
        if (enabled) AndroidCalmHaptics(view, true) else NoOpCalmHaptics
    }
}

/**
 * Unified Calm Home [Switch] with built-in semantic TOGGLE_ON / TOGGLE_OFF haptic feedback.
 */
@Composable
fun CalmSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    thumbContent: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    colors: SwitchColors = calmSwitchColors(),
    interactionSource: MutableInteractionSource? = null
) {
    val haptics = LocalCalmHaptics.current
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange?.let { callback ->
            { next ->
                haptics.toggle(next)
                callback(next)
            }
        },
        modifier = modifier,
        thumbContent = thumbContent,
        enabled = enabled,
        colors = colors,
        interactionSource = interactionSource
    )
}
