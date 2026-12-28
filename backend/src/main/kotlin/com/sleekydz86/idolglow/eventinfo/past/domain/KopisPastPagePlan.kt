package com.sleekydz86.idolglow.eventinfo.past.domain

data class KopisPastPagePlan(
    val inserts: List<KopisPastPerformance>,
    val updates: List<KopisPastPerformance>,
    val counts: KopisPastCounts,
) {
    companion object {
        fun of(
            rows: List<KopisPastRow>,
            savedHashes: Map<String, String>,
        ): KopisPastPagePlan {
            val latest = linkedMapOf<String, KopisPastPerformance>()
            val counts =
                rows.fold(KopisPastCounts()) { total, row ->
                    val item = row.toPerformance()
                    val previousHash = item?.let { latest[it.kopisId]?.contentHash ?: savedHashes[it.kopisId] }
                    item?.let { latest[it.kopisId] = it }
                    total + countOf(item, previousHash)
                }
            val (saved, fresh) = latest.values.partition { it.kopisId in savedHashes }
            return KopisPastPagePlan(
                inserts = fresh,
                updates = saved.filter { it.contentHash != savedHashes[it.kopisId] },
                counts = counts,
            )
        }

        private fun countOf(
            item: KopisPastPerformance?,
            previousHash: String?,
        ): KopisPastCounts =
            when {
                item == null -> KopisPastCounts(received = 1, rejected = 1)
                previousHash == null -> KopisPastCounts(received = 1, created = 1)
                previousHash == item.contentHash -> KopisPastCounts(received = 1, existing = 1)
                else -> KopisPastCounts(received = 1, existing = 1, changed = 1)
            }
    }
}
