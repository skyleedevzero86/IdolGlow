package com.sleekydz86.idolglow.wish.infrastructure

import com.sleekydz86.idolglow.productpackage.product.domain.Product
import com.sleekydz86.idolglow.productpackage.reservation.domain.ReservationSlot
import jakarta.persistence.EntityManager
import org.springframework.stereotype.Repository
import java.time.LocalDateTime

@Repository
class WishAvailabilityQueryRepository(
    private val entityManager: EntityManager,
) {
    fun findProducts(productIds: Collection<Long>): List<Product> =
        entityManager
            .createQuery("select p from Product p where p.id in :ids", Product::class.java)
            .setParameter("ids", productIds)
            .resultList

    fun findSlots(slotIds: Collection<Long>): List<ReservationSlot> =
        if (slotIds.isEmpty()) {
            emptyList()
        } else {
            entityManager
                .createQuery("select rs from ReservationSlot rs where rs.id in :ids", ReservationSlot::class.java)
                .setParameter("ids", slotIds)
                .resultList
        }

    fun findProductIdsWithOpenSlot(
        productIds: Collection<Long>,
        now: LocalDateTime,
    ): Set<Long> =
        entityManager
            .createQuery(
                """
                select distinct rs.product.id from ReservationSlot rs
                where rs.product.id in :ids
                  and rs.isStatusBooked = false
                  and (
                    rs.reservationDate > :today
                    or (rs.reservationDate = :today and rs.startTime > :time)
                  )
                """.trimIndent(),
                java.lang.Long::class.java,
            ).setParameter("ids", productIds)
            .setParameter("today", now.toLocalDate())
            .setParameter("time", now.toLocalTime())
            .resultList
            .map { it.toLong() }
            .toSet()
}
