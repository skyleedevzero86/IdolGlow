package com.sleekydz86.idolglow.productpackage.admin.application

import com.sleekydz86.idolglow.productpackage.product.application.dto.CreateProductCommand
import com.sleekydz86.idolglow.productpackage.product.infrastructure.ProductCommandRepository
import com.sleekydz86.idolglow.productpackage.reservation.domain.ReservationOccupancyRepository
import com.sleekydz86.idolglow.productpackage.reservation.domain.ReservationSlotRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime

@Service
@Transactional
class ProductCapacityService(
    private val productCommandRepository: ProductCommandRepository,
    private val reservationSlotRepository: ReservationSlotRepository,
    private val occupancyRepository: ReservationOccupancyRepository,
) {
    fun apply(
        productId: Long,
        command: CreateProductCommand,
    ): Boolean {
        if (command.slotCapacity == null && command.perMemberLimit == null) return false
        val product =
            productCommandRepository.findById(productId)
                ?: throw IllegalArgumentException("상품을 찾을 수 없습니다. productId=$productId")
        val unit = product.saleUnit
        val capacity = command.slotCapacity ?: unit.slotCapacity
        unit.change(unit.kind, capacity, command.perMemberLimit ?: unit.perMemberLimit.coerceAtMost(capacity))
        val now = LocalDateTime.now()
        product.reservationSlots
            .filter { it.counts.capacity != capacity }
            .map { it.id }
            .sorted()
            .forEach { slotId -> changeSlot(slotId, capacity, now) }
        return true
    }

    private fun changeSlot(
        slotId: Long,
        capacity: Int,
        now: LocalDateTime,
    ) {
        val slot =
            reservationSlotRepository.findByIdForUpdate(slotId)
                ?: throw IllegalArgumentException("예약 슬롯을 찾을 수 없습니다. slotId=$slotId")
        slot.changeCapacity(capacity, occupancyRepository.sumOccupiedQuantity(slotId, now))
    }
}
