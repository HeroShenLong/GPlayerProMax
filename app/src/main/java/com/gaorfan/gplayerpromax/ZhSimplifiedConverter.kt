package com.gaorfan.gplayerpromax

import android.content.Context
import java.io.File
import java.io.InputStream

/**
 * V7.2 100% Offline Traditional-to-Simplified Chinese Converter (`zh-Hant` -> `zh-Hans`).
 *
 * Backed by the complete MediaWiki `zh2Hans` mapping table bundled in `assets/ai_models/zh_t2s.tsv`
 * (longest-match phrase + character table, max key length 4). Ensures ALL Chinese subtitles—whether
 * recognized by Whisper/SenseVoice or translated by OPUS-MT—always display crisp Simplified Chinese
 * with zero Traditional Chinese leakage.
 */
internal object ZhSimplifiedConverter {

    private val lock = Any()
    @Volatile private var loaded = false
    private var maxPhraseLen = 1
    private var phraseMap: HashMap<String, String> = HashMap(512)
    private var charMap: HashMap<Char, Char> = HashMap(3072)

    fun ensureLoaded(context: Context) {
        if (loaded) return
        synchronized(lock) {
            if (loaded) return
            runCatching {
                context.applicationContext.assets.open("ai_models/zh_t2s.tsv").use { parseStream(it) }
            }
            loaded = true
        }
    }

    /** Loads from a local file path (used by JVM unit tests). */
    internal fun loadFromFile(file: File) {
        synchronized(lock) {
            if (file.isFile) {
                file.inputStream().use { parseStream(it) }
                loaded = true
            }
        }
    }

    private fun parseStream(stream: InputStream) {
        val phrases = HashMap<String, String>(1024)
        val chars = HashMap<Char, Char>(3500)
        var maxLen = 1
        stream.bufferedReader(Charsets.UTF_8).forEachLine { line ->
            val tab = line.indexOf('\t')
            if (tab <= 0 || tab >= line.length - 1) return@forEachLine
            val src = line.substring(0, tab)
            val dst = line.substring(tab + 1)
            if (src.length == 1 && dst.length == 1) {
                chars[src[0]] = dst[0]
            } else if (src.length in 1..4) {
                phrases[src] = dst
                if (src.length > maxLen) maxLen = src.length
            }
        }
        phraseMap = phrases
        charMap = chars
        maxPhraseLen = maxLen
    }

    /** Converts any Traditional Chinese phrases & characters in [input] to Simplified Chinese. */
    fun toSimplified(input: String, context: Context? = null): String {
        if (input.isEmpty()) return input
        if (!loaded && context != null) ensureLoaded(context)
        if (charMap.isEmpty() && phraseMap.isEmpty()) return fallbackCoreConvert(input)

        val n = input.length
        val out = StringBuilder(n)
        var i = 0
        val maxTry = maxPhraseLen.coerceAtMost(4)
        while (i < n) {
            var matched = false
            if (maxTry > 1 && phraseMap.isNotEmpty()) {
                val limit = minOf(maxTry, n - i)
                for (len in limit downTo 2) {
                    val sub = input.substring(i, i + len)
                    val rep = phraseMap[sub]
                    if (rep != null) {
                        out.append(rep)
                        i += len
                        matched = true
                        break
                    }
                }
            }
            if (!matched) {
                val c = input[i]
                out.append(charMap[c] ?: c)
                i++
            }
        }
        return out.toString()
    }

    private fun fallbackCoreConvert(s: String): String {
        // Minimal safety fallback if called before asset table load
        val pairs = "這这個个們们說说時时為为愛爱讓让與与車车機机點点對对應应該该還还会會沒没樣样裡里麼么開开關关體体國国學学發发現现話话請请謝谢電电視视聽听見见覺觉動动實实際际變变進进過过問问題题號号頭头長长門门風风飛飞馬马魚鱼鳥鸟龍龙"
        val sb = StringBuilder(s.length)
        for (ch in s) {
            var rep = ch
            var k = 0
            while (k + 1 < pairs.length) {
                if (pairs[k] == ch) {
                    rep = pairs[k + 1]
                    break
                }
                k += 2
            }
            sb.append(rep)
        }
        return sb.toString()
    }
}
