package com.gaorfan.gplayerpromax

internal fun buildSettingsCatalog(
    existing: (Int, String, String, String, Boolean, Boolean) -> SettingItem,
    option: (PlayerOption) -> SettingItem,
    storageItems: List<SettingItem>,
    journalItems: List<SettingItem>,
    appearanceItems: List<SettingItem> = emptyList(),
    aiSubtitleItems: List<SettingItem> = emptyList()
): Pair<List<SettingSection>, List<SettingItem>> {
    fun item(
        id: Int, title: String, description: String = "", keywords: String = "",
        toggle: Boolean = false, destructive: Boolean = false
    ) = existing(id, title, description, keywords, toggle, destructive)

    fun group(title: String, vararg entries: SettingItem) = SettingGroup(title, entries.toList())
    fun section(title: String, subtitle: String, icon: Int, tint: Int, area: String, vararg groups: SettingGroup) =
        SettingSection(title, subtitle, icon, area, groups.toList(), tint)

    val playback = "播放器"
    val library = "视频库与共享"
    val playOrder = item(R.id.playbackModeButton, "播完后", "选择连续播放、随机、单集循环或停止。", "播放顺序 自动下一集")
        .copy(icon = R.drawable.ic_settings_playback, tintColor = GlassBottomSheet.TINT_AMBER)
    val decoder = item(R.id.decoderModeButton, "解码方式", "切换硬件解码或软件解码。", "硬解 软解 兼容 卡顿")
    val sort = item(R.id.videoSortButton, "视频排序", "按名称、时间、时长或同系列分组排列。", "数字 自然序 随机排序")
        .copy(icon = R.drawable.ic_settings_library, tintColor = GlassBottomSheet.TINT_CORAL)
    val pcConnect = item(R.id.networkUrlButton, "连接电脑", "自动发现或填写备用地址。", "局域网 IP WIFI 电脑地址 共享")
        .copy(icon = R.drawable.ic_settings_network, tintColor = GlassBottomSheet.TINT_CYAN)
    val pcTitle = option(PlayerOption.PC_VIDEO_LINES)
        .copy(icon = R.drawable.ic_settings_display, tintColor = GlassBottomSheet.TINT_VIOLET)

    val sections = listOf(
        section("播放", "播放顺序、解码、续播与倍速", R.drawable.ic_settings_playback, GlassBottomSheet.TINT_AMBER, playback,
            group("播放规则", playOrder,
                item(R.id.autoPlayButton, "打开自动播放", "点进视频后开始播放。", toggle = true),
                item(R.id.rememberButton, "记住播放进度", "下次从上回离开的位置继续。", "续播 断点", toggle = true),
                item(R.id.pauseBackgroundButton, "退到后台时暂停", "", "切后台", toggle = true)),
            group("解码与速度", decoder, option(PlayerOption.DEFAULT_SPEED), option(PlayerOption.CARRY_SPEED)),
            SettingGroup("继续观看与记录", journalItems)),
        section("画面与控制栏", "AI 实时字幕、滤镜、流光溢彩与控制栏", R.drawable.ic_settings_display, GlassBottomSheet.TINT_INDIGO, playback,
            SettingGroup("AI 实时双语字幕（中 / 英 / 日离线）", aiSubtitleItems),
            group("影院沉浸体验",
                option(PlayerOption.AMBIENT_GLOW),
                option(PlayerOption.AUTO_PIP),
                option(PlayerOption.SWIPE_DISMISS_PLAYER),
                option(PlayerOption.COLOR_FILTER),
                option(PlayerOption.SUBTITLE_SIZE),
                option(PlayerOption.SUBTITLE_STYLE)),
            group("屏幕与比例",
                item(R.id.orientationButton, "播放方向", "可锁定横屏或竖屏。", "旋转 横竖屏"),
                item(R.id.resizeModeButton, "画面比例", "完整适应、填满、拉伸或宽屏。", "裁切 黑边"),
                item(R.id.keepScreenButton, "播放时保持屏幕常亮", "", "不息屏", toggle = true)),
            group("控制栏",
                item(R.id.controlStyleButton, "控制栏样式", "选择轻量影院、经典、紧凑或极简。", "播放UI 面板"),
                item(R.id.autoHideButton, "控制栏自动隐藏", "", "进度栏 消失"),
                item(R.id.safeMarginButton, "播放页安全边距", "为挖孔和圆角留出空间。", "贴边"),
                item(R.id.titleOverlayButton, "显示视频标题", "控制播放页左上角标题栏。", toggle = true),
                item(R.id.playerHintButton, "显示操作提示", "显示快进、倍速等状态。", toggle = true))),
        section("手势与进度", "单手拖动、双击、长按和进度预览", R.drawable.ic_settings_gesture, GlassBottomSheet.TINT_EMERALD, playback,
            group("左右拖动",
                item(R.id.smartSeekButton, "智能拖动", "根据视频长度调整横滑灵敏度。", "快进 快退 百分比", toggle = true),
                item(R.id.swipeSeekModeButton, "横滑速度", "切换快、中、慢或自定义。", "拖动灵敏度"),
                item(R.id.swipeSeekPercentButton, "自定义拖动幅度", "一屏横滑对应的视频时长百分比。", "300% 快进")),
            group("长按与上下滑动", option(PlayerOption.HOLD_SPEED),
                item(R.id.longPressSpeedButton, "长按使用的倍速", "松手后恢复正常播放倍速。", "加速"),
                option(PlayerOption.VERTICAL_BRIGHTNESS), option(PlayerOption.VERTICAL_VOLUME)),
            group("双击",
                item(R.id.doubleTapSeekEnabledButton, "双击屏幕边缘快进快退", "", "暂停", toggle = true),
                item(R.id.doubleTapSeekButton, "双击快进的秒数"),
                item(R.id.doubleTapSeekZoneButton, "双击快进的触发范围")),
            group("拖动预览",
                item(R.id.seekPreviewEnabledButton, "显示进度缩略图", "", "预览图", toggle = true),
                item(R.id.seekPreviewModeButton, "预览图刷新速度"),
                item(R.id.previewHideButton, "松手后的预览图", "选择立即消失或快速淡出。"))),
        section("本机视频库", "启动页、文件夹结构、排序与首页布局", R.drawable.ic_settings_library, GlassBottomSheet.TINT_CORAL, library,
            group("启动与目录",
                item(R.id.startPageButton, "启动时打开", "打开 App 时优先进入的页面。", "首页 电脑视频 收藏"),
                item(R.id.viewModeButton, "本机视频排列", "选择列表或宫格。", "网格 列数"),
                item(R.id.folderModeButton, "本机文件夹层级", "逐级浏览或合并子目录视频。", "展开")),
            group("排序与卡片", sort,
                item(R.id.albumSortButton, "相册排序"),
                item(R.id.gridRatioButton, "本机缩略图比例"),
                item(R.id.gridNameButton, "本机宫格显示名称", toggle = true),
                item(R.id.showFileInfoButton, "显示文件信息", "例如文件大小与修改日期。", toggle = true),
                item(R.id.landscapeDensityButton, "横屏列表密度")),
            group("首页",
                *appearanceItems.toTypedArray(),
                option(PlayerOption.CONTINUE_CARD),
                option(PlayerOption.HOME_EDGE),
                item(R.id.homeSafeMarginButton, "首页上下留白", "调整状态栏及列表底部的距离。", "安全边距"),
                option(PlayerOption.FAST_SCROLL),
                item(R.id.searchBarButton, "显示首页搜索框", "", "隐藏搜索", toggle = true),
                item(R.id.uiAnimationButton, "页面过渡动画", "", "动效", toggle = true))),
        section("电脑连接", "同一 Wi-Fi 发现、地址、刷新与重试", R.drawable.ic_settings_network, GlassBottomSheet.TINT_CYAN, library,
            group("局域网", pcConnect,
                item(R.id.networkAutoRefreshButton, "返回共享时刷新", "", "电脑视频自动刷新", toggle = true),
                item(R.id.networkRetryButton, "连接重试次数", "", "电脑网络失败"))),
        section("电脑视频卡片", "标题行数、列数、封面与文件详情", R.drawable.ic_settings_display, GlassBottomSheet.TINT_VIOLET, library,
            group("标题", pcTitle, option(PlayerOption.PC_FOLDER_LINES), option(PlayerOption.PC_EXTENSION)),
            group("布局与信息", option(PlayerOption.PC_COLUMNS), option(PlayerOption.PC_THUMBNAILS), option(PlayerOption.PC_DETAILS))),
        section("收藏与随机", "收藏清单、随机范围和排除项", R.drawable.ic_settings_collection, GlassBottomSheet.TINT_ROSE, library,
            group("收藏",
                item(R.id.favoritesOpenButton, "查看收藏"),
                item(R.id.favoritesExportButton, "导出收藏清单"),
                item(R.id.favoritesClearButton, "清空收藏", "", destructive = true)),
            group("随机播放",
                item(R.id.randomNoRepeatButton, "一轮内不重复", "", "不放回", toggle = true),
                item(R.id.randomLimitButton, "随机播放范围"),
                item(R.id.randomBiasButton, "随机倾向")),
            group("排除库",
                item(R.id.randomHistoryEnabledButton, "启用随机排除库", "", "黑名单", toggle = true),
                item(R.id.randomHistoryOpenButton, "查看排除库"),
                item(R.id.randomHistoryClearButton, "清空排除库", "", destructive = true))),
        section("存储与维护", "查看手机上的电脑缩略图占用", R.drawable.ic_settings_storage, GlassBottomSheet.TINT_SLATE, "维护",
            SettingGroup("电脑缩略图缓存", storageItems))
    )
    return sections to listOf(playOrder, sort, pcConnect, pcTitle)
}
