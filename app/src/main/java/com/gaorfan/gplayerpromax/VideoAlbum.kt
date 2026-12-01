package com.gaorfan.gplayerpromax

data class VideoAlbum(
    val bucketId: String,
    val name: String,
    val count: Int,
    val totalDurationMs: Long,
    val totalSizeBytes: Long,
    val latestModifiedSeconds: Long,
    val cover: VideoItem
)
