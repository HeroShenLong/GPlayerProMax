package com.gaorfan.gplayerpromax

import java.util.Locale

/**
 * Formats video resolution quality badges and detailed technical playback metadata
 * for both the library cards and the Cinema Media Inspector sheet.
 */
internal object MediaInfoInspector {

    fun qualityBadge(width: Int, height: Int): String? {
        val longEdge = maxOf(width, height)
        val shortEdge = minOf(width, height)
        if (longEdge <= 0 || shortEdge <= 0) return null
        return when {
            longEdge >= 3800 || shortEdge >= 2100 -> "4K"
            longEdge >= 2500 || shortEdge >= 1400 -> "2K"
            longEdge >= 1880 || shortEdge >= 1040 -> "1080P"
            longEdge >= 1240 || shortEdge >= 700 -> "720P"
            else -> null
        }
    }

    fun isUltraHd(badge: String?): Boolean = badge == "4K" || badge == "2K"

    fun friendlyCodec(mimeType: String?): String {
        val mime = mimeType?.lowercase(Locale.ROOT).orEmpty()
        return when {
            "hevc" in mime || "h265" in mime -> "HEVC (H.265)"
            "avc" in mime || "h264" in mime -> "AVC (H.264)"
            "av01" in mime || "av1" in mime -> "AV1"
            "vp9" in mime -> "VP9"
            "vp8" in mime -> "VP8"
            "mp4a" in mime || "aac" in mime -> "AAC"
            "ac3" in mime -> "Dolby AC-3"
            "eac3" in mime -> "Dolby Digital+"
            "opus" in mime -> "Opus"
            "flac" in mime -> "FLAC 无损"
            "mpeg" in mime && "audio" in mime -> "MP3"
            mime.isBlank() -> "未知"
            else -> mime.substringAfter('/').uppercase(Locale.ROOT)
        }
    }

    fun formatBitrate(bps: Int): String {
        if (bps <= 0) return "未知"
        return when {
            bps >= 1_000_000 -> String.format(Locale.US, "%.1f Mbps", bps / 1_000_000.0)
            bps >= 1_000 -> "${bps / 1_000} Kbps"
            else -> "$bps bps"
        }
    }

    fun formatFps(fps: Float): String {
        if (fps <= 0f || fps.isNaN()) return ""
        val rounded = (fps * 10f).toInt() / 10f
        return if (rounded % 1f == 0f) "${rounded.toInt()} fps" else String.format(Locale.US, "%.1f fps", rounded)
    }
}
