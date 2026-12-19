package io.admesh.sdk.internal

internal class FrequencyCapper(
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    private val shows = mutableMapOf<String, MutableList<Long>>()

    @Synchronized
    fun canShow(placementId: String, maxShowsPerHour: Int): Boolean {
        if (maxShowsPerHour <= 0) return true
        prune(placementId)
        return (shows[placementId]?.size ?: 0) < maxShowsPerHour
    }

    @Synchronized
    fun recordShow(placementId: String) {
        val list = shows.getOrPut(placementId) { mutableListOf() }
        list.add(clock())
        prune(placementId)
    }

    @Synchronized
    private fun prune(placementId: String) {
        val cutoff = clock() - 60 * 60 * 1000L
        shows[placementId]?.removeAll { it < cutoff }
    }
}
