package com.gaorfan.gplayerpromax

import android.app.Activity
import android.content.pm.ActivityInfo
import android.os.Build
import android.view.Display

/**
 * Hardware display optimization tailored for modern 120Hz LTPO OLED flagships
 * (such as Xiaomi 17 Pro Max 6.9" 1200x2608 19.5:9 Real-RGB M10 OLED).
 */
internal object DisplayOptimizer {

    /**
     * Enables wide color gamut for vibrant OLED rendering and prefers the highest
     * native refresh rate mode (e.g. 120Hz) so spring transitions stay silky smooth.
     */
    fun applyFlagshipDisplayProfile(activity: Activity, preferHighRefresh: Boolean = true) {
        val window = activity.window ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                window.colorMode = ActivityInfo.COLOR_MODE_WIDE_COLOR_GAMUT
            }
        }
        if (!preferHighRefresh) return
        runCatching {
            val display: Display? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                activity.display
            } else {
                @Suppress("DEPRECATION")
                activity.windowManager.defaultDisplay
            }
            val current = display?.mode ?: return
            val modes = display.supportedModes ?: return
            val best = modes
                .filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight }
                .maxByOrNull { it.refreshRate }
            if (best != null && best.modeId != current.modeId && best.refreshRate > current.refreshRate) {
                window.attributes = window.attributes.apply {
                    preferredDisplayModeId = best.modeId
                }
            }
        }
    }
}
