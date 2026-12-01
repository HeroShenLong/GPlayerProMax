package com.gaorfan.gplayerpromax

import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Live end-to-end verification of our Pure-Kotlin SentencePiece Unigram Tokenizer +
 * ONNX Runtime MarianMT/FuguMT KV-cache Translator against the ACTUAL bundled INT8 ONNX models
 * in `app/src/main/assets/ai_models/nmt/` across all 6 ZH <-> EN <-> JA directions!
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V70OfflineTranslationLiveTest {

    private fun nmtRoot(): File? {
        val candidates = listOf(
            File("src/main/assets/ai_models/nmt"),
            File("app/src/main/assets/ai_models/nmt")
        )
        return candidates.firstOrNull { dir ->
            dir.isDirectory && File(dir, "en-zh/encoder.onnx").isFile
        }
    }

    @Test
    fun translatesRealSentencesAcrossAllSixZhEnJaDirections() {
        val root = nmtRoot()
        org.junit.Assume.assumeTrue("Skipping live ONNX NMT test: local model weights not downloaded", root != null)
        val tsv = File(root!!.parentFile, "zh_t2s.tsv")
        if (tsv.isFile) ZhSimplifiedConverter.loadFromFile(tsv)
        val translator = OfflineNmtTranslator(modelDirProvider = { pairId -> File(root, pairId) })
        try {
            val t0 = System.currentTimeMillis()
            val enToZh = translator.translate("Hello, how are you doing today?", "en", "zh")
            val zhToEn = translator.translate("今天的天气非常好，我们一起去看电影吧。", "zh", "en")
            val jaToEn = translator.translate("おはようございます。今日はいい天気ですね。", "ja", "en")
            val enToJa = translator.translate("Thank you very much for your help.", "en", "ja")
            val jaToZh = translator.translate("本当にありがとうございます。とても嬉しいです。", "ja", "zh")
            val zhToJa = translator.translate("很高兴认识你，请多关照。", "zh", "ja")
            val elapsed = System.currentTimeMillis() - t0

            println("LIVE_NMT LAST_ERR: ${translator.lastError}")
            println("LIVE_NMT ELAPSED_MS: $elapsed")
            println("LIVE_NMT EN->ZH: $enToZh")
            println("LIVE_NMT ZH->EN: $zhToEn")
            println("LIVE_NMT JA->EN: $jaToEn")
            println("LIVE_NMT EN->JA: $enToJa")
            println("LIVE_NMT JA->ZH: $jaToZh")
            println("LIVE_NMT ZH->JA: $zhToJa")

            assertTrue("EN->ZH must contain Chinese characters, got: '$enToZh' (err=${translator.lastError})", enToZh.any { it in '\u4E00'..'\u9FFF' })
            assertTrue("ZH->EN must contain English letters, got: '$zhToEn' (err=${translator.lastError})", zhToEn.count { it in 'A'..'Z' || it in 'a'..'z' } >= 8)
            assertTrue("JA->EN must contain English letters, got: '$jaToEn' (err=${translator.lastError})", jaToEn.count { it in 'A'..'Z' || it in 'a'..'z' } >= 6)
            assertTrue("EN->JA must contain Japanese kana/kanji, got: '$enToJa' (err=${translator.lastError})", enToJa.any { it in '\u3040'..'\u30FF' || it in '\u4E00'..'\u9FFF' })
            assertTrue("JA->ZH must contain Chinese characters, got: '$jaToZh' (err=${translator.lastError})", jaToZh.any { it in '\u4E00'..'\u9FFF' })
            assertTrue("ZH->JA must contain Japanese kana/kanji, got: '$zhToJa' (err=${translator.lastError})", zhToJa.any { it in '\u3040'..'\u30FF' || it in '\u4E00'..'\u9FFF' })
        } finally {
            translator.closeAll()
        }
    }
}
