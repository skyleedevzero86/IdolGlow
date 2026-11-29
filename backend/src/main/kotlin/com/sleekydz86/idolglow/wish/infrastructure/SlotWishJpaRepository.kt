package com.sleekydz86.idolglow.wish.infrastructure

import com.sleekydz86.idolglow.wish.domain.SlotWish
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param

interface SlotWishJpaRepository : JpaRepository<SlotWish, Long> {
    fun findByUserIdAndReservationSlotId(
        userId: Long,
        reservationSlotId: Long,
    ): SlotWish?

    @Query(
        "select sw.reservationSlot.id from SlotWish sw " +
            "where sw.userId = :userId and sw.reservationSlot.product.id = :productId " +
            "order by sw.reservationSlot.id",
    )
    fun findSlotIdsByUserIdAndProductId(
        @Param("userId") userId: Long,
        @Param("productId") productId: Long,
    ): List<Long>
}
