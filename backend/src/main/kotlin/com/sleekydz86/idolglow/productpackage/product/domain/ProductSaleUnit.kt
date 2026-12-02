package com.sleekydz86.idolglow.productpackage.product.domain

import com.sleekydz86.idolglow.productpackage.reservation.domain.SlotCapacity
import jakarta.persistence.Column
import jakarta.persistence.Embeddable
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import org.hibernate.annotations.ColumnDefault

@Embeddable
class ProductSaleUnit {
    @Enumerated(EnumType.STRING)
    @Column(name = "product_kind", nullable = false, length = 20)
    @ColumnDefault("'PLACE'")
    var kind: ProductKind = ProductKind.PLACE
        private set

    @Column(name = "slot_capacity", nullable = false)
    @ColumnDefault("1")
    var slotCapacity: Int = 1
        private set

    @Column(name = "per_member_limit", nullable = false)
    @ColumnDefault("1")
    var perMemberLimit: Int = 1
        private set

    fun change(
        kind: ProductKind,
        slotCapacity: Int,
        perMemberLimit: Int,
    ) {
        require(slotCapacity in 1..SlotCapacity.MAX_CAPACITY) {
            "허용 수는 1 이상 ${SlotCapacity.MAX_CAPACITY} 이하여야 합니다. slotCapacity=$slotCapacity"
        }
        require(perMemberLimit in 1..slotCapacity) {
            "1인 최대는 1 이상 허용 수 이하여야 합니다. perMemberLimit=$perMemberLimit slotCapacity=$slotCapacity"
        }
        this.kind = kind
        this.slotCapacity = slotCapacity
        this.perMemberLimit = perMemberLimit
    }

    companion object {
        const val DEFAULT_PER_MEMBER_LIMIT: Int = 4

        fun defaultLimitFor(slotCapacity: Int): Int = minOf(DEFAULT_PER_MEMBER_LIMIT, slotCapacity)
    }
}
