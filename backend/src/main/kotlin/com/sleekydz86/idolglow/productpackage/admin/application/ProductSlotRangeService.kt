package com.sleekydz86.idolglow.productpackage.admin.application

import com.sleekydz86.idolglow.productpackage.product.application.dto.CreateProductCommand
import com.sleekydz86.idolglow.productpackage.product.domain.Product
import com.sleekydz86.idolglow.productpackage.product.domain.ReservationSlotRange
import com.sleekydz86.idolglow.productpackage.product.infrastructure.ProductCommandRepository
import com.sleekydz86.idolglow.productpackage.reservation.domain.ReservationRepository
import com.sleekydz86.idolglow.productpackage.reservation.domain.ReservationSlot
import com.sleekydz86.idolglow.productpackage.reservation.domain.ReservationSlotRepository
import com.sleekydz86.idolglow.survey.infrastructure.autopick.SurveyAutoPickCandidateJpaRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime

@Transactional
@Service
class ProductSlotRangeService(
    private val productCommandRepository: ProductCommandRepository,
    private val reservationSlotRepository: ReservationSlotRepository,
    private val reservationRepository: ReservationRepository,
    private val surveyAutoPickCandidateJpaRepository: SurveyAutoPickCandidateJpaRepository,
    private val adminAuditService: AdminAuditService,
) {
    fun realign(
        productId: Long,
        command: CreateProductCommand,
        now: LocalDateTime = LocalDateTime.now(),
    ) {
        val requested = requestedRange(command) ?: return
        val product =
            productCommandRepository.findById(productId)
                ?: throw IllegalArgumentException("상품을 찾을 수 없습니다. productId=$productId")
        if (ReservationSlotRange.covering(product.reservationSlots) == requested) return
        val outside = product.reservationSlots.filterNot(requested::contains).sortedBy { it.id }
        val removable = outside.filter { isFreeAfterLock(it.id, now) }.toSet()
        product.reservationSlots.removeAll(removable)
        val created = addMissingSlots(product, requested, now)
        productCommandRepository.save(product)
        adminAuditService.log(
            actionCode = "PRODUCT_SLOT_REALIGN",
            targetType = "PRODUCT",
            targetId = productId,
            detail = "created=$created removed=${removable.size} kept=${outside.size - removable.size}",
        )
    }

    private fun requestedRange(command: CreateProductCommand): ReservationSlotRange? {
        val startDate = command.slotStartDate
        val endDate = command.slotEndDate
        return if (startDate == null || endDate == null) {
            null
        } else {
            ReservationSlotRange(startDate, endDate, command.slotStartTime, command.slotEndTime)
        }
    }

    private fun isFreeAfterLock(
        slotId: Long,
        now: LocalDateTime,
    ): Boolean {
        reservationSlotRepository.findByIdForUpdate(slotId)
        val state = reservationSlotRepository.findStateById(slotId)
        return state != null &&
            !state.isOccupied(now) &&
            !reservationRepository.existsByReservationSlotId(slotId) &&
            !surveyAutoPickCandidateJpaRepository.existsByReservationSlotId(slotId)
    }

    private fun addMissingSlots(
        product: Product,
        range: ReservationSlotRange,
        now: LocalDateTime,
    ): Int {
        val existing = product.reservationSlots.map { it.reservationDate to it.startTime }.toSet()
        val missing =
            range.slotStarts().filter { (date, start) ->
                (date to start) !in existing && LocalDateTime.of(date, start).isAfter(now)
            }
        missing.forEach { (date, start) ->
            product.reservationSlots.add(
                ReservationSlot(
                    product = product,
                    reservationDate = date,
                    startTime = start,
                    endTime = range.slotEndOf(start),
                    initialCapacity = product.saleUnit.slotCapacity,
                ),
            )
        }
        return missing.size
    }
}
