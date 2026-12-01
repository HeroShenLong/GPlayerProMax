package com.gaorfan.gplayerpromax

/**
 * Pure bidirectional sort taxonomy for Videos (Local / Album / SAF / PC LAN) and Albums.
 * Every orderable dimension supports instant 1-tap Ascending <-> Descending inversion.
 */
internal object SortPolicy {

    enum class VideoField(val title: String, val subtitle: String, val reversible: Boolean = true) {
        TIME("修改时间", "按文件新增或修改日期排列"),
        NAME("名称自然序", "智能数字自然序（1、2、10）排列"),
        DURATION("视频时长", "按影片长度排列（电脑端无时长时按名称）"),
        SIZE("文件大小", "按单个视频占用存储容量排列"),
        PATH("文件夹路径", "按所在目录层级与文件名排列"),
        TYPE("文件格式", "按 MP4 / MKV / MOV 等扩展名分组"),
        GROUP_RANDOM("同系列分组随机", "随机打散不同作品组，同系列 01/02/03 保持连续", reversible = false)
    }

    enum class AlbumField(val title: String, val subtitle: String, val reversible: Boolean = true) {
        MANUAL("手动拖拽排序", "长按相册卡片自由拖拽并永久保留顺序", reversible = false),
        TIME("最近更新", "按相册内最新视频的修改时间排列"),
        NAME("相册名称", "按相册文件夹名称智能自然序排列"),
        COUNT("视频数量", "按相册包含的视频总数排列"),
        SIZE("存储空间占用", "按整个相册占用的总容量大小排列")
    }

    data class VideoSortState(val field: VideoField, val descending: Boolean)
    data class AlbumSortState(val field: AlbumField, val descending: Boolean)

    fun parseVideoSort(mode: Int): VideoSortState = when (mode) {
        AppSettings.VIDEO_SORT_LATEST -> VideoSortState(VideoField.TIME, descending = true)
        AppSettings.VIDEO_SORT_OLDEST -> VideoSortState(VideoField.TIME, descending = false)
        AppSettings.VIDEO_SORT_NAME -> VideoSortState(VideoField.NAME, descending = false)
        AppSettings.VIDEO_SORT_NAME_DESC -> VideoSortState(VideoField.NAME, descending = true)
        AppSettings.VIDEO_SORT_DURATION -> VideoSortState(VideoField.DURATION, descending = true)
        AppSettings.VIDEO_SORT_DURATION_ASC -> VideoSortState(VideoField.DURATION, descending = false)
        AppSettings.VIDEO_SORT_SIZE -> VideoSortState(VideoField.SIZE, descending = true)
        AppSettings.VIDEO_SORT_SIZE_ASC -> VideoSortState(VideoField.SIZE, descending = false)
        AppSettings.VIDEO_SORT_PATH -> VideoSortState(VideoField.PATH, descending = false)
        AppSettings.VIDEO_SORT_PATH_DESC -> VideoSortState(VideoField.PATH, descending = true)
        AppSettings.VIDEO_SORT_TYPE -> VideoSortState(VideoField.TYPE, descending = false)
        AppSettings.VIDEO_SORT_TYPE_DESC -> VideoSortState(VideoField.TYPE, descending = true)
        AppSettings.VIDEO_SORT_GROUP_RANDOM -> VideoSortState(VideoField.GROUP_RANDOM, descending = true)
        else -> VideoSortState(VideoField.TIME, descending = true)
    }

    fun toVideoSortMode(field: VideoField, descending: Boolean): Int = when (field) {
        VideoField.TIME -> if (descending) AppSettings.VIDEO_SORT_LATEST else AppSettings.VIDEO_SORT_OLDEST
        VideoField.NAME -> if (descending) AppSettings.VIDEO_SORT_NAME_DESC else AppSettings.VIDEO_SORT_NAME
        VideoField.DURATION -> if (descending) AppSettings.VIDEO_SORT_DURATION else AppSettings.VIDEO_SORT_DURATION_ASC
        VideoField.SIZE -> if (descending) AppSettings.VIDEO_SORT_SIZE else AppSettings.VIDEO_SORT_SIZE_ASC
        VideoField.PATH -> if (descending) AppSettings.VIDEO_SORT_PATH_DESC else AppSettings.VIDEO_SORT_PATH
        VideoField.TYPE -> if (descending) AppSettings.VIDEO_SORT_TYPE_DESC else AppSettings.VIDEO_SORT_TYPE
        VideoField.GROUP_RANDOM -> AppSettings.VIDEO_SORT_GROUP_RANDOM
    }

    fun defaultDescending(field: VideoField): Boolean = when (field) {
        VideoField.NAME, VideoField.PATH, VideoField.TYPE -> false // A -> Z default
        else -> true // Latest / Longest / Largest default
    }

    fun flipVideoSort(mode: Int): Int {
        val state = parseVideoSort(mode)
        if (!state.field.reversible) return mode
        return toVideoSortMode(state.field, !state.descending)
    }

    fun videoDirectionBadge(field: VideoField, descending: Boolean): String = when (field) {
        VideoField.TIME -> if (descending) "新 → 旧 ↓" else "旧 → 新 ↑"
        VideoField.NAME -> if (descending) "Z → A ↓" else "A → Z ↑"
        VideoField.DURATION -> if (descending) "长 → 短 ↓" else "短 → 长 ↑"
        VideoField.SIZE -> if (descending) "大 → 小 ↓" else "小 → 大 ↑"
        VideoField.PATH -> if (descending) "Z → A ↓" else "A → Z ↑"
        VideoField.TYPE -> if (descending) "Z → A ↓" else "A → Z ↑"
        VideoField.GROUP_RANDOM -> "同系列连播"
    }

    fun videoShortLabel(mode: Int): String = when (mode) {
        AppSettings.VIDEO_SORT_LATEST -> "最新 ↓"
        AppSettings.VIDEO_SORT_OLDEST -> "最早 ↑"
        AppSettings.VIDEO_SORT_NAME -> "A→Z"
        AppSettings.VIDEO_SORT_NAME_DESC -> "Z→A"
        AppSettings.VIDEO_SORT_DURATION -> "时长 ↓"
        AppSettings.VIDEO_SORT_DURATION_ASC -> "时长 ↑"
        AppSettings.VIDEO_SORT_SIZE -> "大小 ↓"
        AppSettings.VIDEO_SORT_SIZE_ASC -> "大小 ↑"
        AppSettings.VIDEO_SORT_PATH -> "路径 ↑"
        AppSettings.VIDEO_SORT_PATH_DESC -> "路径 ↓"
        AppSettings.VIDEO_SORT_TYPE -> "格式 ↑"
        AppSettings.VIDEO_SORT_TYPE_DESC -> "格式 ↓"
        AppSettings.VIDEO_SORT_GROUP_RANDOM -> "分组随机"
        else -> "最新 ↓"
    }

    fun videoLongHint(mode: Int): String = when (mode) {
        AppSettings.VIDEO_SORT_LATEST -> "按最近修改（新 → 旧）"
        AppSettings.VIDEO_SORT_OLDEST -> "按最早修改（旧 → 新）"
        AppSettings.VIDEO_SORT_NAME -> "按名称自然序（1-Z / A → Z）"
        AppSettings.VIDEO_SORT_NAME_DESC -> "按名称倒序（Z → A）"
        AppSettings.VIDEO_SORT_DURATION -> "按时长从长到短"
        AppSettings.VIDEO_SORT_DURATION_ASC -> "按时长从短到长"
        AppSettings.VIDEO_SORT_SIZE -> "按大小从大到小"
        AppSettings.VIDEO_SORT_SIZE_ASC -> "按大小从小到大"
        AppSettings.VIDEO_SORT_PATH -> "按路径正序（A → Z）"
        AppSettings.VIDEO_SORT_PATH_DESC -> "按路径倒序（Z → A）"
        AppSettings.VIDEO_SORT_TYPE -> "按文件格式正序（A → Z）"
        AppSettings.VIDEO_SORT_TYPE_DESC -> "按文件格式倒序（Z → A）"
        AppSettings.VIDEO_SORT_GROUP_RANDOM -> "分组随机（同系列连续）"
        else -> "按最近修改（新 → 旧）"
    }

    fun parseAlbumSort(mode: Int): AlbumSortState = when (mode) {
        AppSettings.ALBUM_SORT_MANUAL -> AlbumSortState(AlbumField.MANUAL, descending = true)
        AppSettings.ALBUM_SORT_LATEST -> AlbumSortState(AlbumField.TIME, descending = true)
        AppSettings.ALBUM_SORT_OLDEST -> AlbumSortState(AlbumField.TIME, descending = false)
        AppSettings.ALBUM_SORT_NAME -> AlbumSortState(AlbumField.NAME, descending = false)
        AppSettings.ALBUM_SORT_NAME_DESC -> AlbumSortState(AlbumField.NAME, descending = true)
        AppSettings.ALBUM_SORT_COUNT -> AlbumSortState(AlbumField.COUNT, descending = true)
        AppSettings.ALBUM_SORT_COUNT_ASC -> AlbumSortState(AlbumField.COUNT, descending = false)
        AppSettings.ALBUM_SORT_SIZE -> AlbumSortState(AlbumField.SIZE, descending = true)
        AppSettings.ALBUM_SORT_SIZE_ASC -> AlbumSortState(AlbumField.SIZE, descending = false)
        else -> AlbumSortState(AlbumField.MANUAL, descending = true)
    }

    fun toAlbumSortMode(field: AlbumField, descending: Boolean): Int = when (field) {
        AlbumField.MANUAL -> AppSettings.ALBUM_SORT_MANUAL
        AlbumField.TIME -> if (descending) AppSettings.ALBUM_SORT_LATEST else AppSettings.ALBUM_SORT_OLDEST
        AlbumField.NAME -> if (descending) AppSettings.ALBUM_SORT_NAME_DESC else AppSettings.ALBUM_SORT_NAME
        AlbumField.COUNT -> if (descending) AppSettings.ALBUM_SORT_COUNT else AppSettings.ALBUM_SORT_COUNT_ASC
        AlbumField.SIZE -> if (descending) AppSettings.ALBUM_SORT_SIZE else AppSettings.ALBUM_SORT_SIZE_ASC
    }

    fun defaultDescending(field: AlbumField): Boolean = when (field) {
        AlbumField.NAME -> false
        else -> true
    }

    fun flipAlbumSort(mode: Int): Int {
        val state = parseAlbumSort(mode)
        if (!state.field.reversible) return mode
        return toAlbumSortMode(state.field, !state.descending)
    }

    fun albumDirectionBadge(field: AlbumField, descending: Boolean): String = when (field) {
        AlbumField.MANUAL -> "长按拖拽"
        AlbumField.TIME -> if (descending) "新 → 旧 ↓" else "旧 → 新 ↑"
        AlbumField.NAME -> if (descending) "Z → A ↓" else "A → Z ↑"
        AlbumField.COUNT -> if (descending) "多 → 少 ↓" else "少 → 多 ↑"
        AlbumField.SIZE -> if (descending) "大 → 小 ↓" else "小 → 大 ↑"
    }

    fun albumShortLabel(mode: Int): String = when (mode) {
        AppSettings.ALBUM_SORT_MANUAL -> "手动"
        AppSettings.ALBUM_SORT_LATEST -> "最新 ↓"
        AppSettings.ALBUM_SORT_OLDEST -> "最早 ↑"
        AppSettings.ALBUM_SORT_NAME -> "A→Z"
        AppSettings.ALBUM_SORT_NAME_DESC -> "Z→A"
        AppSettings.ALBUM_SORT_COUNT -> "数量 ↓"
        AppSettings.ALBUM_SORT_COUNT_ASC -> "数量 ↑"
        AppSettings.ALBUM_SORT_SIZE -> "容量 ↓"
        AppSettings.ALBUM_SORT_SIZE_ASC -> "容量 ↑"
        else -> "手动"
    }
}
