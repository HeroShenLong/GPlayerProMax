package com.gaorfan.gplayerpromax

import java.util.LinkedHashMap
import java.util.Locale
import kotlin.random.Random

/** Shared natural-name and series-aware ordering for local and PC-hosted video lists. */
internal object VideoOrdering {
    private val mediaExtension = Regex(
        "(?i)\\.(mp4|mkv|mov|avi|webm|m4v|ts|m2ts|mts|flv|wmv|asf|rm|rmvb|vob|mpg|mpeg|mpe|ogv|mxf|divx|3gp|3g2|hevc|264|265)$"
    )
    private val trailingPartNumber = Regex("^(.*?)[\\s._-]*(\\d+)$")
    private val separators = Regex("[\\s._-]+")

    private val previousOrders = object : LinkedHashMap<String, List<String>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<String>>?): Boolean = size > 100
    }

    /** Compares text naturally, so 1, 2, 10 sorts in that order (not 1, 10, 2). */
    fun compareNaturally(left: String, right: String): Int {
        var leftIndex = 0
        var rightIndex = 0

        while (leftIndex < left.length && rightIndex < right.length) {
            val leftChar = left[leftIndex]
            val rightChar = right[rightIndex]
            val leftIsDigit = leftChar in '0'..'9'
            val rightIsDigit = rightChar in '0'..'9'

            if (leftIsDigit && rightIsDigit) {
                val leftEnd = digitRunEnd(left, leftIndex)
                val rightEnd = digitRunEnd(right, rightIndex)
                var leftSignificant = leftIndex
                var rightSignificant = rightIndex
                while (leftSignificant < leftEnd - 1 && left[leftSignificant] == '0') leftSignificant++
                while (rightSignificant < rightEnd - 1 && right[rightSignificant] == '0') rightSignificant++

                val leftDigits = leftEnd - leftSignificant
                val rightDigits = rightEnd - rightSignificant
                if (leftDigits != rightDigits) return leftDigits.compareTo(rightDigits)
                val numericComparison = left.regionMatches(leftSignificant, right, rightSignificant, leftDigits)
                    .let { equal ->
                        if (equal) 0 else left.substring(leftSignificant, leftEnd)
                            .compareTo(right.substring(rightSignificant, rightEnd))
                    }
                if (numericComparison != 0) return numericComparison

                // Numerically equal runs use fewer leading zeroes first (part2 before part02).
                val runLengthComparison = (leftEnd - leftIndex).compareTo(rightEnd - rightIndex)
                if (runLengthComparison != 0) return runLengthComparison
                leftIndex = leftEnd
                rightIndex = rightEnd
                continue
            }

            val foldedComparison = leftChar.lowercaseChar().compareTo(rightChar.lowercaseChar())
            if (foldedComparison != 0) return foldedComparison
            leftIndex++
            rightIndex++
        }

        val lengthComparison = (left.length - leftIndex).compareTo(right.length - rightIndex)
        if (lengthComparison != 0) return lengthComparison
        // Keep a deterministic order for names differing only by case.
        return left.compareTo(right)
    }

    /**
     * Randomizes series as units. A trailing part number is bundled only when the same
     * parent/prefix contains at least two distinct numbers; each bundle stays naturally
     * ordered. The next visit to the same list is guaranteed a different unit order when
     * there is more than one unit.
     */
    fun <T> groupedRandom(
        items: List<T>,
        listScope: String,
        name: (T) -> String,
        identity: (T) -> String,
        parentScope: (T) -> String
    ): List<T> {
        if (items.size < 2) return items

        data class Part(val index: Int, val groupKey: String, val number: String)
        data class Indexed<T>(val index: Int, val item: T)

        val parts = items.mapIndexedNotNull { index, item ->
            val stem = mediaExtension.replace(name(item), "")
            val match = trailingPartNumber.matchEntire(stem) ?: return@mapIndexedNotNull null
            val prefix = match.groupValues[1].trim().replace(separators, "").lowercase(Locale.ROOT)
            if (prefix.isBlank()) return@mapIndexedNotNull null
            val scope = parentScope(item).replace('\\', '/').trimEnd('/').lowercase(Locale.ROOT)
            Part(index, "$scope\u001f$prefix", match.groupValues[2].trimStart('0').ifEmpty { "0" })
        }
        val partsByIndex = parts.associateBy { it.index }
        val bundledKeys = parts.groupBy { it.groupKey }
            .filterValues { candidates -> candidates.map { it.number }.distinct().size >= 2 }
            .keys

        val groups = LinkedHashMap<String, MutableList<Indexed<T>>>()
        items.forEachIndexed { index, item ->
            val part = partsByIndex[index]
            val unitKey = if (part != null && part.groupKey in bundledKeys) {
                "series:${part.groupKey}"
            } else {
                "single:${identity(item)}"
            }
            groups.getOrPut(unitKey) { mutableListOf() }.add(Indexed(index, item))
        }

        val comparator = Comparator<Indexed<T>> { first, second ->
            val byName = compareNaturally(name(first.item), name(second.item))
            if (byName != 0) byName else {
                val byIdentity = compareNaturally(identity(first.item), identity(second.item))
                if (byIdentity != 0) byIdentity else first.index.compareTo(second.index)
            }
        }
        var shuffled = groups.entries.toList().shuffled(Random.Default)
        val order = shuffled.map { it.key }
        synchronized(previousOrders) {
            val previous = previousOrders[listScope]
            if (shuffled.size > 1 && order == previous) {
                val shift = Random.nextInt(1, shuffled.size)
                shuffled = shuffled.drop(shift) + shuffled.take(shift)
            }
            previousOrders[listScope] = shuffled.map { it.key }
        }

        return shuffled.flatMap { (_, members) -> members.sortedWith(comparator).map { it.item } }
    }

    private fun digitRunEnd(value: String, start: Int): Int {
        var end = start
        while (end < value.length && value[end] in '0'..'9') end++
        return end
    }
}
