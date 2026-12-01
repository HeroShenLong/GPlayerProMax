package com.gaorfan.gplayerpromax

import android.content.Context
import android.content.res.Configuration

/**
 * Manages the V5.0 dual-atmosphere theme engine (Obsidian Cinema Dark, Warm Native Light,
 * or Follow System) cleanly via Activity override configuration across API 26-36.
 */
internal object AppThemeHelper {
    const val THEME_DARK = 0
    const val THEME_LIGHT = 1
    const val THEME_SYSTEM = 2

    fun overrideConfigurationFor(base: Context, themeMode: Int): Configuration? {
        val nightBits = when (themeMode) {
            THEME_DARK -> Configuration.UI_MODE_NIGHT_YES
            THEME_LIGHT -> Configuration.UI_MODE_NIGHT_NO
            else -> return null
        }
        val baseUiMode = base.resources.configuration.uiMode
        return Configuration().apply {
            uiMode = (baseUiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or nightBits
        }
    }

    fun isNightActive(context: Context): Boolean {
        val mode = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return mode == Configuration.UI_MODE_NIGHT_YES
    }

    fun themeLabel(themeMode: Int): String = when (themeMode) {
        THEME_LIGHT -> "暖白玻璃"
        THEME_SYSTEM -> "跟随系统"
        else -> "影院暗黑"
    }
}
