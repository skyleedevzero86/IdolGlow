package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.domain.ArchivePlaceViewRepository
import com.sleekydz86.idolglow.global.support.IdolGlowDateTimes
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.LocalDate

@Component
class ArchivePlaceViewMarkCleanup(
    private val archivePlaceViewRepository: ArchivePlaceViewRepository,
) {
    internal var clock: Clock = Clock.system(IdolGlowDateTimes.ZONE)

    @Scheduled(cron = "0 20 4 * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "archivePlaceViewMarkCleanup", lockAtMostFor = "PT10M")
    fun cleanup() {
        purge()
    }

    fun purge(): Int {
        val before = LocalDate.now(clock).minusDays(KEEP_DAYS)
        val deleted = archivePlaceViewRepository.deleteMarksBefore(before)
        log.info("지난 장소 열람 표시 정리 deleted={} before={}", deleted, before)
        return deleted
    }

    private companion object {
        const val KEEP_DAYS = 1L
        val log = LoggerFactory.getLogger(ArchivePlaceViewMarkCleanup::class.java)
    }
}
