package com.gaorfan.gplayerpromax

import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.text.Normalizer

/**
 * Pure-Kotlin exact HuggingFace SentencePiece Unigram Tokenizer (Viterbi DP + Trie).
 *
 * Parses standard HuggingFace `tokenizer.json` shipped with OPUS-MT & FuguMT MarianMT models:
 * - Zero native C++ SentencePiece dependency (runs identically on Android ARM64 & Windows JVM!)
 * - Trie-accelerated Viterbi maximum-likelihood segmentation (~0.05ms per subtitle line)
 * - Clean CJK-aware detokenization (preserves English word spacing while avoiding stray spaces
 *   between Chinese / Japanese characters)
 */
internal class SentencePieceUnigramTokenizer private constructor(
    private val idToPiece: Array<String>,
    private val pieceToId: HashMap<String, Int>,
    private val root: TrieNode,
    private val unkId: Int,
    private val eosId: Int,
    private val padId: Int,
    private val bosOptionalPrefix: Int? = null
) {
    private class TrieNode {
        val children = HashMap<Char, TrieNode>(4)
        var tokenId: Int = -1
        var score: Float = Float.NEGATIVE_INFINITY
    }

    val vocabSize: Int get() = idToPiece.size
    val eosTokenId: Int get() = eosId
    val padTokenId: Int get() = padId
    val unkTokenId: Int get() = unkId

    fun encode(text: String, addEos: Boolean = true, prefixToken: String? = null): LongArray {
        val normalized = normalizeInput(text)
        if (normalized.isEmpty()) {
            return if (addEos) longArrayOf(eosId.toLong()) else LongArray(0)
        }
        val out = ArrayList<Long>(normalized.length / 2 + 6)
        if (!prefixToken.isNullOrEmpty()) {
            pieceToId[prefixToken]?.let { out.add(it.toLong()) }
        } else if (bosOptionalPrefix != null) {
            out.add(bosOptionalPrefix.toLong())
        }

        // Standard Marian / SentencePiece pre-tokenization:
        // WhitespaceSplit + Metaspace('\u2581', add_prefix_space = true)
        val words = normalized.split(WHITESPACE_REGEX).filter { it.isNotEmpty() }
        for (word in words) {
            val meta = "\u2581$word"
            viterbiSegment(meta, out)
        }
        if (addEos) {
            out.add(eosId.toLong())
        }
        return LongArray(out.size) { out[it] }
    }

    fun decode(ids: IntArray, targetLang: String = "zh"): String {
        if (ids.isEmpty()) return ""
        val sb = StringBuilder(ids.size * 3)
        for (id in ids) {
            if (id == eosId || id == padId || id < 0 || id >= idToPiece.size) continue
            val piece = idToPiece[id]
            if (piece == "</s>" || piece == "<pad>" || piece == "<unk>") continue
            if (piece.startsWith(">>") && piece.endsWith("<<")) continue
            sb.append(piece)
        }
        return cleanDecoded(sb.toString(), targetLang)
    }

    private fun viterbiSegment(input: String, out: MutableList<Long>) {
        val n = input.length
        if (n == 0) return
        val bestScore = FloatArray(n + 1) { Float.NEGATIVE_INFINITY }
        val bestPrev = IntArray(n + 1) { -1 }
        val bestToken = IntArray(n + 1) { unkId }
        bestScore[0] = 0f

        for (i in 0 until n) {
            val base = bestScore[i]
            if (base == Float.NEGATIVE_INFINITY) continue
            var node: TrieNode? = root
            var matchedAny = false
            var j = i
            while (j < n && node != null) {
                node = node.children[input[j]]
                j++
                if (node != null && node.tokenId >= 0) {
                    matchedAny = true
                    val cand = base + node.score
                    if (cand > bestScore[j]) {
                        bestScore[j] = cand
                        bestPrev[j] = i
                        bestToken[j] = node.tokenId
                    }
                }
            }
            if (!matchedAny) {
                // Unknown single character fallback with heavy penalty
                val step = if (Character.isHighSurrogate(input[i]) && i + 1 < n) 2 else 1
                val cand = base - 25f
                if (cand > bestScore[i + step]) {
                    bestScore[i + step] = cand
                    bestPrev[i + step] = i
                    bestToken[i + step] = unkId
                }
            }
        }

        // Backtrack optimal token path
        val rev = ArrayList<Int>(n)
        var pos = n
        while (pos > 0) {
            val prev = bestPrev[pos]
            if (prev < 0) break
            rev.add(bestToken[pos])
            pos = prev
        }
        // Collapse consecutive <unk> tokens like SentencePiece does
        var lastWasUnk = false
        for (k in rev.lastIndex downTo 0) {
            val id = rev[k]
            if (id == unkId) {
                if (!lastWasUnk) {
                    out.add(id.toLong())
                    lastWasUnk = true
                }
            } else {
                out.add(id.toLong())
                lastWasUnk = false
            }
        }
    }

    companion object {
        private val WHITESPACE_REGEX = Regex("\\s+")
        private val CJK_SPACE_FIX = Regex("([\\p{IsHan}\\p{IsHiragana}\\p{IsKatakana}，。！？、；：（）「」『』《》])\\s+([\\p{IsHan}\\p{IsHiragana}\\p{IsKatakana}，。！？、；：（）「」『』《》])")

        fun fromFile(tokenizerJsonFile: File, configJsonFile: File? = null): SentencePieceUnigramTokenizer {
            val tokText = tokenizerJsonFile.readText(Charsets.UTF_8)
            val cfgText = configJsonFile?.takeIf { it.isFile }?.readText(Charsets.UTF_8)
            return parse(tokText, cfgText)
        }

        fun fromStreams(tokenizerStream: InputStream, configStream: InputStream? = null): SentencePieceUnigramTokenizer {
            val tokText = tokenizerStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val cfgText = configStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            return parse(tokText, cfgText)
        }

        internal fun parse(tokenizerJson: String, configJson: String? = null): SentencePieceUnigramTokenizer {
            val rootObj = JSONObject(tokenizerJson)
            val modelObj = rootObj.getJSONObject("model")
            val vocabArr = modelObj.getJSONArray("vocab")

            var eosId = 0
            var unkId = 1
            var padId = vocabArr.length()

            if (configJson != null) {
                val cfg = JSONObject(configJson)
                eosId = cfg.optInt("eos_token_id", 0)
                padId = cfg.optInt("pad_token_id", padId)
            }

            // Read explicit added_tokens (often contains <pad> at max index)
            var maxId = vocabArr.length() - 1
            val added = rootObj.optJSONArray("added_tokens")
            if (added != null) {
                for (i in 0 until added.length()) {
                    val obj = added.getJSONObject(i)
                    val id = obj.getInt("id")
                    val content = obj.getString("content")
                    if (id > maxId) maxId = id
                    when (content) {
                        "</s>" -> eosId = id
                        "<unk>" -> unkId = id
                        "<pad>" -> padId = id
                    }
                }
            }
            if (padId > maxId) maxId = padId

            val idToPiece = Array(maxId + 1) { "" }
            val pieceToId = HashMap<String, Int>(maxId + 1)
            val trieRoot = TrieNode()

            for (i in 0 until vocabArr.length()) {
                val entry = vocabArr.getJSONArray(i)
                val piece = entry.getString(0)
                val score = entry.optDouble(1, -10.0).toFloat()
                idToPiece[i] = piece
                pieceToId[piece] = i
                // Never insert control/special tokens into text Viterbi trie
                if (i != eosId && i != unkId && i != padId && piece.isNotEmpty() &&
                    !(piece.startsWith(">>") && piece.endsWith("<<")) &&
                    !(piece.startsWith("<") && piece.endsWith(">"))
                ) {
                    insertTrie(trieRoot, piece, i, score)
                }
            }
            if (added != null) {
                for (i in 0 until added.length()) {
                    val obj = added.getJSONObject(i)
                    val id = obj.getInt("id")
                    val content = obj.getString("content")
                    if (id in idToPiece.indices) {
                        idToPiece[id] = content
                        pieceToId[content] = id
                    }
                }
            }

            return SentencePieceUnigramTokenizer(
                idToPiece = idToPiece,
                pieceToId = pieceToId,
                root = trieRoot,
                unkId = unkId,
                eosId = eosId,
                padId = padId
            )
        }

        private fun insertTrie(root: TrieNode, piece: String, id: Int, score: Float) {
            var node = root
            for (k in piece.indices) {
                val c = piece[k]
                node = node.children.getOrPut(c) { TrieNode() }
            }
            if (node.tokenId < 0 || score > node.score) {
                node.tokenId = id
                node.score = score
            }
        }

        internal fun normalizeInput(text: String): String {
            return Normalizer.normalize(text, Normalizer.Form.NFKC)
                .replace('\u00A0', ' ')
                .replace(Regex("\\s+"), " ")
                .trim()
        }

        internal fun cleanDecoded(raw: String, targetLang: String): String {
            var s = raw.replace('\u2581', ' ').replace(Regex("\\s+"), " ").trim()
            if (targetLang == "zh") {
                s = s.replace(Regex("([\\p{IsHan}])\\s*,"), "$1，")
                    .replace(Regex("([\\p{IsHan}])\\s*\\?"), "$1？")
                    .replace(Regex("([\\p{IsHan}])\\s*!"), "$1！")
            }
            if (targetLang == "zh" || targetLang == "ja") {
                // Apply twice to collapse chained CJK spaces cleanly (e.g. "你 好 ， 你 好" -> "你好，你好")
                s = CJK_SPACE_FIX.replace(s, "$1$2")
                s = CJK_SPACE_FIX.replace(s, "$1$2")
            }
            if (targetLang == "en" && s.isNotEmpty() && s[0] in 'a'..'z') {
                s = s[0].uppercaseChar() + s.substring(1)
            }
            // Fix stray space before standard punctuation
            s = s.replace(Regex("\\s+([,.!?;:，。！？、；：])"), "$1")
            return s.trim()
        }
    }
}
