package com.gaorfan.gplayerpromax

internal val playbackSpeeds = listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f, 2.5f, 3f, 4f)

internal enum class PlayerOption(
    val key: String,
    val label: String,
    val description: String,
    val values: List<String>,
    val defaultIndex: Int = 0
) {
    PC_VIDEO_LINES("pc_video_lines", "电脑视频名称行数", "支持对单个视频设置例外。", listOf("一行", "两行", "三行")),
    PC_FOLDER_LINES("pc_folder_lines", "电脑文件夹名称行数", "单独调整电脑共享目录的标题。", listOf("一行", "两行", "三行")),
    PC_EXTENSION("pc_extension", "电脑视频扩展名", "只影响卡片上的显示名称。", listOf("显示", "隐藏")),
    PC_COLUMNS("pc_columns", "电脑视频列数", "用于电脑共享的子目录和搜索结果。", listOf("自动", "两列", "三列", "四列", "五列")),
    PC_THUMBNAILS("pc_thumbnails", "电脑缩略图填充", "在填满卡片和保留原图之间切换。", listOf("填满", "完整显示")),
    PC_DETAILS("pc_details", "电脑卡片信息", "选择视频名称下方显示哪些内容。", listOf("跟随文件信息设置", "只显示大小", "大小和日期", "所在文件夹", "隐藏")),
    HOME_EDGE("home_edge", "首页左右边距", "内容靠近屏幕边缘，顶部会遵守状态栏和挖孔安全区。", listOf("贴边", "微留白", "标准")),
    FAST_SCROLL("fast_scroll", "右侧滚动条", "可拖动时只响应列表内滑块上的拖动。", listOf("可拖动", "仅指示", "隐藏")),
    WATCH_HISTORY("watch_history_enabled", "保存播放记录", "只保存在这台手机；关闭后不再记录新的观看位置。", listOf("关闭", "开启"), 1),
    CONTINUE_CARD("continue_card_v61", "首页显示「继续观看」", "在首页顶部显示最近未播放完的视频卡片（默认关闭）。", listOf("关闭", "开启"), 0),
    HOLD_SPEED("hold_speed", "长按画面临时加速", "", listOf("关闭", "开启"), 1),
    VERTICAL_BRIGHTNESS("vertical_brightness", "左侧上下滑调亮度", "", listOf("关闭", "开启"), 1),
    VERTICAL_VOLUME("vertical_volume", "右侧上下滑调音量", "", listOf("关闭", "开启"), 1),
    DEFAULT_SPEED("default_speed", "默认播放倍速", "每次打开播放器时使用的速度。", playbackSpeeds.map { "${it}×" }, 3),
    CARRY_SPEED("carry_speed", "换片时的倍速", "适用于连续播放、随机播放和手动换片。", listOf("沿用当前倍速", "恢复默认倍速")),
    AMBIENT_GLOW("ambient_glow_v5", "影院流光溢彩背景", "在非满屏视频黑边处柔和投射实时画面光晕。", listOf("关闭", "开启"), 1),
    AUTO_PIP("auto_pip_v5", "切出应用自动画中画", "播放中返回桌面时自动缩为悬浮小窗继续观看。", listOf("关闭", "开启"), 1),
    SUBTITLE_SIZE("subtitle_size_v5", "字幕字号", "调整内嵌与外挂字幕显示大小。", listOf("小号", "标准", "大号", "超大"), 1),
    SUBTITLE_STYLE("subtitle_style_v5", "字幕视觉样式", "选择影院描边、磨砂底框或琥珀金字幕。", listOf("影院描边", "磨砂底框", "琥珀金字"), 0),
    COLOR_FILTER("color_filter_v5", "GPU 影院画质滤镜", "通过硬件色彩矩阵增强 OLED 对比度、饱和度或护眼暖光。", listOf("原色直出", "OLED 鲜艳增强", "深夜暖光护眼", "暗部通透影院", "复古电影胶片", "黑白艺术电影"), 0),
    SWIPE_DISMISS_PLAYER("swipe_dismiss_v6", "居中下拉缩放关闭播放器", "在视频中央区域向下滑动即可跟手缩小并返回片库。", listOf("关闭", "开启"), 1)
}

internal fun pcDisplayName(name: String, hideExtension: Boolean): String {
    if (!hideExtension) return name
    val separator = name.lastIndexOf('.')
    return if (separator > 0 && separator < name.lastIndex) name.substring(0, separator) else name
}
