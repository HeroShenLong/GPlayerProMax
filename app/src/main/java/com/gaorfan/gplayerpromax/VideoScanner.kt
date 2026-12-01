package com.gaorfan.gplayerpromax

import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.provider.MediaStore

object VideoScanner {
    fun scan(context: Context): List<VideoItem> {
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }

        val projection = mutableListOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DATE_MODIFIED,
            MediaStore.Video.Media.BUCKET_ID,
            MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            projection += MediaStore.Video.Media.RELATIVE_PATH
        }

        val sortOrder = "${MediaStore.Video.Media.DATE_MODIFIED} DESC"
        val items = mutableListOf<VideoItem>()

        context.contentResolver.query(collection, projection.toTypedArray(), null, null, sortOrder)?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
            val nameColumn = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
            val durationColumn = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
            val sizeColumn = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
            val dateColumn = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_MODIFIED)
            val bucketIdColumn = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_ID)
            val bucketNameColumn = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
            val widthColumn = cursor.getColumnIndex(MediaStore.Video.Media.WIDTH)
            val heightColumn = cursor.getColumnIndex(MediaStore.Video.Media.HEIGHT)
            val relativePathColumn = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                cursor.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH)
            } else {
                -1
            }

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idColumn)
                val name = cursor.getString(nameColumn) ?: "未命名视频"
                val duration = cursor.getLong(durationColumn)
                val size = cursor.getLong(sizeColumn)
                val date = cursor.getLong(dateColumn)
                val bucketId = cursor.getString(bucketIdColumn) ?: "unknown"
                val bucketName = cursor.getString(bucketNameColumn) ?: "其他视频"
                val width = if (widthColumn >= 0 && !cursor.isNull(widthColumn)) cursor.getInt(widthColumn) else 0
                val height = if (heightColumn >= 0 && !cursor.isNull(heightColumn)) cursor.getInt(heightColumn) else 0
                val relativePath = if (relativePathColumn >= 0) {
                    cursor.getString(relativePathColumn) ?: bucketName
                } else {
                    bucketName
                }
                val uri = ContentUris.withAppendedId(collection, id)
                items += VideoItem(id, uri, name, duration, size, date, bucketId, bucketName, relativePath, width, height)
            }
        }

        return items
    }

    fun buildAlbums(videos: List<VideoItem>): List<VideoAlbum> {
        return videos
            .groupBy { it.bucketId }
            .mapNotNull { (bucketId, list) ->
                val sorted = list.sortedByDescending { it.dateModifiedSeconds }
                val cover = sorted.firstOrNull() ?: return@mapNotNull null
                VideoAlbum(
                    bucketId = bucketId,
                    name = cover.bucketName.ifBlank { "其他视频" },
                    count = list.size,
                    totalDurationMs = list.sumOf { it.durationMs },
                    totalSizeBytes = list.sumOf { it.sizeBytes },
                    latestModifiedSeconds = sorted.first().dateModifiedSeconds,
                    cover = cover
                )
            }
            .sortedWith(compareByDescending<VideoAlbum> { it.latestModifiedSeconds }.thenBy { it.name })
    }
}
