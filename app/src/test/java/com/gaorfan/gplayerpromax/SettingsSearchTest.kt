package com.gaorfan.gplayerpromax

import org.junit.Assert.*
import org.junit.Test

class SettingsSearchTest {
    @Test fun exactTitleRanksFirst() {
        val exact = settingSearchScore("连接电脑", "连接电脑", "局域网")!!
        val partial = settingSearchScore("连接电脑", "连接电脑失败后重试", "局域网")!!
        val related = settingSearchScore("连接电脑", "刷新", "连接电脑后显示")!!
        assertTrue(exact > partial)
        assertTrue(partial > related)
    }

    @Test fun supportsMultipleTermsAndCaseInsensitiveAliases() {
        assertNotNull(settingSearchScore("电脑 行数", "电脑视频名称行数", "卡片"))
        assertNotNull(settingSearchScore("WI-FI IP", "连接电脑", "Wi-Fi IP 局域网"))
        assertNull(settingSearchScore("连接电脑 倍速", "连接电脑", "Wi-Fi IP"))
        assertNull(settingSearchScore("  · ", "连接电脑", "Wi-Fi IP"))
    }
}
