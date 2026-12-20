package com.sleekydz86.idolglow.productpackage.reservation.application

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.scheduling.annotation.Scheduled

@DisplayName("예약 만료 정기 작업 잠금 설정")
class ReservationExpirationSchedulerLockTest {
    @DisplayName("만료 처리와 만료 임박 알림은 서버 여러 대에서도 한 대만 돌도록 서로 다른 이름의 2분 잠금을 건다")
    @Test
    fun everyScheduledMethodHoldsItsOwnLock() {
        // given
        val methods =
            ReservationExpirationScheduler::class.java.declaredMethods
                .filter { it.isAnnotationPresent(Scheduled::class.java) }

        // when
        val locks =
            methods.associate { method ->
                method.name to method.getAnnotation(SchedulerLock::class.java)?.let { it.name to it.lockAtMostFor }
            }

        // then
        assertEquals(
            mapOf(
                "expirePendingReservations" to ("reservationExpiration" to "PT2M"),
                "notifyExpiringSoon" to ("reservationExpiringSoonNotice" to "PT2M"),
            ),
            locks,
        )
    }
}
