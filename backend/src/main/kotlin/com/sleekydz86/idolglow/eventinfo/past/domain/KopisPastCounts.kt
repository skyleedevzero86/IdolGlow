package com.sleekydz86.idolglow.eventinfo.past.domain

data class KopisPastCounts(
    val received: Int = 0,
    val created: Int = 0,
    val existing: Int = 0,
    val changed: Int = 0,
    val rejected: Int = 0,
) {
    val isBalanced: Boolean
        get() = received == created + existing + rejected && changed <= existing

    operator fun plus(other: KopisPastCounts): KopisPastCounts =
        KopisPastCounts(
            received = received + other.received,
            created = created + other.created,
            existing = existing + other.existing,
            changed = changed + other.changed,
            rejected = rejected + other.rejected,
        )
}
