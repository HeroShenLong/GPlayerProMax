package com.gaorfan.gplayerpromax

import kotlin.math.abs

/**
 * V7.3 Cinema Subtitle Structure & Balanced Line-Wrapping Formatter.
 *
 * Brings Netflix / Apple TV+ / fansub-grade visual structure to BOTH PC-refined and
 * phone-offline subtitles:
 * - Removes ugly trailing sentence periods/commas (`。`, `，`, `.`, `,`) while preserving
 *   expressive punctuation (`？`, `！`, `…`).
 * - Collapses redundant pauses / repeated punctuation and cleans CJK comma spacing.
 * - Symmetrically balances long lines into two crisp visual rows so a single orphan
 *   character never dangles alone on line 2.
 */
internal object CinemaSubtitleFormatter {

    private val trailingSoftPunct = Regex("[。，、.,;；]+$")
    private val leadingSoftPunct = Regex("^[，、.,;；\\s]+")
    private val repeatedPunct = Regex("([，。！？,!?])\\1+")
    private val multiSpace = Regex("[ \\t\\u3000]+")
    private val innerCjkComma = Regex("(?<=[\\u4E00-\\u9FFF])[，,](?=[\\u4E00-\\u9FFF])")

    fun visualUnits(text: String): Float {
        var total = 0f
        for (ch in text) {
            total += if (ch.code > 127) 1f else 0.52f
        }
        return total
    }

    /** Cleans punctuation/spacing to modern cinema subtitle style. */
    fun cleanLine(raw: String, isChinese: Boolean): String {
        if (raw.isBlank()) return ""
        var s = raw.trim()
        s = repeatedPunct.replace(s, "$1")
        s = leadingSoftPunct.replace(s, "")
        s = trailingSoftPunct.replace(s, "")
        s = multiSpace.replace(s, " ").trim()
        if (isChinese && s.isNotEmpty()) {
            s = innerCjkComma.replace(s, " ")
            s = multiSpace.replace(s, " ").trim()
            s = trailingSoftPunct.replace(s, "").trim()
        }
        return s
    }

    /**
     * Formats and symmetrically wraps a subtitle line for crisp cinema readability.
     * - Single line if `visualUnits(clean) <= maxUnitsPerLine`.
     * - Symmetrical 2-line split near the natural pause/space midpoint otherwise (no 1-char widows!).
     */
    fun formatForDisplay(
        raw: String,
        isChinese: Boolean,
        isLandscape: Boolean,
        compactPreview: Boolean = false
    ): String {
        val clean = cleanLine(raw, isChinese)
        if (clean.isEmpty()) return ""
        if (clean.contains('\n')) return clean

        val maxUnits = when {
            compactPreview -> 24f
            isLandscape -> 21.5f
            else -> 14.5f
        }
        val total = visualUnits(clean)
        if (total <= maxUnits) return clean

        val splitIdx = findBalancedBreakIndex(clean, total)
        if (splitIdx <= 0 || splitIdx >= clean.length - 1) return clean

        val line1 = clean.substring(0, splitIdx).trimEnd().trimEnd('，', '、', ',', '；', ';')
        val line2 = clean.substring(splitIdx).trimStart().trimStart('，', '、', ',', '；', ';')
        if (visualUnits(line1) < 3.0f || visualUnits(line2) < 3.0f) return clean
        return "$line1\n$line2"
    }

    private fun findBalancedBreakIndex(text: String, totalUnits: Float): Int {
        val targetHalf = totalUnits * 0.5f
        val minUnits = (totalUnits * 0.28f).coerceAtLeast(3.0f)
        val maxUnits = totalUnits - minUnits

        var bestTier1Idx = -1
        var bestTier1Diff = Float.MAX_VALUE
        var bestTier2Idx = -1
        var bestTier2Diff = Float.MAX_VALUE
        var bestAnyIdx = -1
        var bestAnyDiff = Float.MAX_VALUE

        var acc = 0f
        for (i in 0 until text.length - 1) {
            val ch = text[i]
            acc += if (ch.code > 127) 1f else 0.52f
            if (acc < minUnits || acc > maxUnits) continue
            val diff = abs(acc - targetHalf)

            // Tier 1: strong punctuation or explicit cinema space
            if (ch == ' ' || ch == '。' || ch == '！' || ch == '？' || ch == '；' ||
                ch == '.' || ch == '!' || ch == '?' || ch == ';'
            ) {
                if (diff < bestTier1Diff) {
                    bestTier1Diff = diff
                    bestTier1Idx = i + 1
                }
            } else if (ch == '，' || ch == '、' || ch == ',' || ch == '：' || ch == ':') {
                if (diff < bestTier2Diff) {
                    bestTier2Diff = diff
                    bestTier2Idx = i + 1
                }
            } else if (ch.code > 127 && text[i + 1].code > 127) {
                // Safe CJK boundary fallback (never split inside an English word!)
                if (diff < bestAnyDiff) {
                    bestAnyDiff = diff
                    bestAnyIdx = i + 1
                }
            }
        }
        return when {
            bestTier1Idx > 0 -> bestTier1Idx
            bestTier2Idx > 0 -> bestTier2Idx
            bestAnyIdx > 0 -> bestAnyIdx
            else -> -1
        }
    }
}
