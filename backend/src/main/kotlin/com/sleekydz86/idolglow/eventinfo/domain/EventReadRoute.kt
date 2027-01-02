package com.sleekydz86.idolglow.eventinfo.domain

import com.sleekydz86.idolglow.global.infrastructure.persistence.BaseEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Id
import jakarta.persistence.Table

enum class EventReadSource {
    ORIGINAL,
    PROJECTION,
    ;

    companion object {
        fun ofCode(raw: String?): EventReadSource? = entries.firstOrNull { it.name == raw?.trim() }
    }
}

@Entity
@Table(name = "event_read_route")
class EventReadRoute(
    @Id
    @Column(nullable = false, length = 20)
    val scope: String = PARTNER_FEED,
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    var source: EventReadSource = EventReadSource.ORIGINAL,
    @Column(nullable = false)
    var version: Long = 0,
) : BaseEntity() {
    fun changeTo(next: EventReadSource): Boolean {
        if (source == next) return false
        source = next
        version += 1
        return true
    }

    companion object {
        const val PARTNER_FEED: String = "PARTNER_FEED"
    }
}
