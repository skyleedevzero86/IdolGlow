package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.eventinfo.application.EventOutboxRelay
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

@DisplayName("아카이브 중계 잠금 설정")
class ArchiveOutboxRelayLockTest {
    @DisplayName("아카이브 중계와 정리의 잠금 이름은 공연 정보와 겹치지 않고 중계 잠금 시간은 2분으로 공연 정보와 다르다")
    @Test
    fun locksDifferFromEventInfo() {
        // given
        val archiveRelay = ArchiveOutboxRelay::class.java
        val eventRelay = EventOutboxRelay::class.java

        // when
        val archiveLocks = locksOf(archiveRelay)
        val eventLocks = locksOf(eventRelay)

        // then
        assertEquals(mapOf("archiveOutboxRelay" to "PT2M", "archiveOutboxCleanup" to "PT10M"), archiveLocks)
        assertEquals(emptySet<String>(), archiveLocks.keys intersect eventLocks.keys)
        assertNotEquals(eventLocks.getValue("eventOutboxRelay"), archiveLocks.getValue("archiveOutboxRelay"))
    }

    private fun locksOf(type: Class<*>): Map<String, String> =
        type.declaredMethods
            .mapNotNull { it.getAnnotation(SchedulerLock::class.java) }
            .associate { it.name to it.lockAtMostFor }
}
