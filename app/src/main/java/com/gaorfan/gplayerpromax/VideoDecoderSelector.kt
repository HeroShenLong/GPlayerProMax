package com.gaorfan.gplayerpromax

import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector

/**
 * Puts the requested video decoder type first while leaving the other candidates available as a
 * safety fallback for devices that do not expose, or cannot initialize, the requested type.
 * Audio decoder selection is left unchanged.
 */
@UnstableApi
class VideoDecoderSelector(private val decoderMode: Int) : MediaCodecSelector {

    override fun getDecoderInfos(
        mimeType: String,
        requiresSecureDecoder: Boolean,
        requiresTunnelingDecoder: Boolean
    ): List<MediaCodecInfo> {
        val decoderInfos = MediaCodecSelector.DEFAULT.getDecoderInfos(
            mimeType,
            requiresSecureDecoder,
            requiresTunnelingDecoder
        )

        if (!MimeTypes.isVideo(mimeType)) return decoderInfos

        val preferred = decoderInfos.filter { info ->
            if (decoderMode == AppSettings.DECODER_SOFTWARE) {
                info.softwareOnly
            } else {
                !info.softwareOnly
            }
        }
        if (preferred.isEmpty()) return decoderInfos

        val preferredNames = preferred.mapTo(HashSet()) { it.name }
        return preferred + decoderInfos.filter { it.name !in preferredNames }
    }
}
