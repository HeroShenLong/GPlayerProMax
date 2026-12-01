package com.gaorfan.gplayerpromax

/**
 * Keeps random-play memory scoped to one playback list.
 *
 * The tracker deliberately stores no Android state: leaving the player simply drops the
 * instance and therefore clears the cycle. A new cycle starts only after every eligible item
 * has been visited, while the currently ending item is kept out of the immediate next pick.
 */
class RandomCycleTracker {
    private var scopeKey: String? = null
    private val playedUris = linkedSetOf<String>()

    fun begin(scope: String) {
        if (scopeKey != scope) {
            scopeKey = scope
            playedUris.clear()
        }
    }

    fun markPlayed(uri: String?) {
        if (!uri.isNullOrBlank()) playedUris += uri
    }

    /**
     * Returns indices that are eligible for the next random pick.
     * When all eligible items have been played, the cycle is reset before returning candidates.
     */
    fun nextCandidates(
        allUris: List<String>,
        currentUri: String?,
        excludedUris: Set<String> = emptySet(),
        maxCount: Int = 0
    ): List<Int> {
        val count = if (maxCount <= 0) allUris.size else minOf(maxCount, allUris.size)
        val allCandidates = allUris.indices
            .filter { it < count }
            .filter { index -> allUris[index] != currentUri }
        // A legacy persistent exclusion list must never make NEXT/RANDOM stall forever. Keep
        // manual exclusions preferred, but if they cover the whole remaining folder, use the
        // folder candidates as a safe fallback instead of replaying the current item.
        val preferred = allCandidates.filter { allUris[it] !in excludedUris }
        val base = preferred.ifEmpty { allCandidates }
        if (base.isEmpty()) return emptyList()

        val unplayed = base.filter { allUris[it] !in playedUris }
        if (unplayed.isNotEmpty()) return unplayed

        // A complete cycle has finished. Start the next one without immediately repeating the
        // video that just ended; it can appear again after another eligible item is played.
        playedUris.clear()
        markPlayed(currentUri)
        return base
    }

    fun clear() {
        scopeKey = null
        playedUris.clear()
    }

    fun playedCount(): Int = playedUris.size
}
