package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.domain.ArchivePlaceViewRepository
import org.springframework.stereotype.Component
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import java.time.LocalDate

@Component
class ArchivePlaceViewTxService(
    private val archivePlaceViewRepository: ArchivePlaceViewRepository,
    transactionManager: PlatformTransactionManager,
) {
    private val transactionTemplate = TransactionTemplate(transactionManager)

    fun recordOnce(
        date: LocalDate,
        visitorHash: String,
        placeId: Long,
        locale: String,
    ): Boolean {
        archivePlaceViewRepository.ensureDailyRow(date, placeId, locale)
        return transactionTemplate.execute { status ->
            if (!archivePlaceViewRepository.markFirstView(date, visitorHash, placeId, locale)) {
                status.setRollbackOnly()
                return@execute false
            }
            check(archivePlaceViewRepository.addOneView(date, placeId, locale)) {
                "장소 열람 수 행이 없어 열람을 세지 못했습니다 placeId=$placeId locale=$locale date=$date"
            }
            true
        } ?: false
    }
}
