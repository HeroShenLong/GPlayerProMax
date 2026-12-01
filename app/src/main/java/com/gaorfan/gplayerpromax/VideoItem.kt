package com.gaorfan.gplayerpromax

import android.net.Uri

data class VideoItem(
    val id: Long,
    val uri: Uri,
    val name: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val dateModifiedSeconds: Long,
    val bucketId: String,
    val bucketName: String,
    val relativePath: String,
    val width: Int = 0,
    val height: Int = 0
)
