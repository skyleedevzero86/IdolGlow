package com.sleekydz86.idolglow.productpackage.product.domain

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.product.ProductSaleExceptionType
import jakarta.persistence.Column
import jakarta.persistence.Embeddable
import java.time.Duration
import java.time.LocalDateTime

@Embeddable
class ProductSalePeriod(
    @Column(name = "sale_starts_at")
    val startsAt: LocalDateTime,
    @Column(name = "sale_ends_at")
    val endsAt: LocalDateTime,
) {
    fun status(now: LocalDateTime): ProductSaleStatus =
        when {
            now.isBefore(startsAt) -> ProductSaleStatus.BEFORE_SALE
            now.isBefore(endsAt.plus(ACCEPT_AFTER_END)) -> ProductSaleStatus.ON_SALE
            else -> ProductSaleStatus.SALE_ENDED
        }

    companion object {
        val ACCEPT_AFTER_END: Duration = Duration.ofMinutes(2)

        fun of(
            startsAt: LocalDateTime?,
            endsAt: LocalDateTime?,
        ): ProductSalePeriod? {
            if (startsAt == null && endsAt == null) {
                return null
            }
            require(startsAt != null && endsAt != null) { "판매 기간은 시작 일시와 종료 일시를 함께 입력해야 합니다." }
            require(isWholeMinute(startsAt) && isWholeMinute(endsAt)) { "판매 기간은 분 단위까지만 입력할 수 있습니다." }
            require(endsAt.isAfter(startsAt)) { "판매 종료 일시는 판매 시작 일시보다 늦어야 합니다." }
            return ProductSalePeriod(startsAt, endsAt)
        }

        private fun isWholeMinute(value: LocalDateTime): Boolean = value.second == 0 && value.nano == 0
    }
}

fun Product.saleStatus(now: LocalDateTime): ProductSaleStatus = salePeriod?.status(now) ?: ProductSaleStatus.ON_SALE

fun Product.assertOnSale(now: LocalDateTime) {
    if (saleStatus(now) != ProductSaleStatus.ON_SALE) {
        throw CustomException(ProductSaleExceptionType.NOT_ON_SALE)
    }
}

fun Product.changeSalePeriod(
    startsAt: LocalDateTime?,
    endsAt: LocalDateTime?,
) {
    salePeriod = ProductSalePeriod.of(startsAt, endsAt)
}
