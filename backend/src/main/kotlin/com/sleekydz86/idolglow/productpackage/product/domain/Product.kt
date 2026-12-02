package com.sleekydz86.idolglow.productpackage.product.domain

import com.sleekydz86.idolglow.global.infrastructure.persistence.BaseEntity
import com.sleekydz86.idolglow.productpackage.option.domain.Option
import com.sleekydz86.idolglow.productpackage.reservation.domain.ReservationSlot
import jakarta.persistence.CascadeType
import jakarta.persistence.CheckConstraint
import jakarta.persistence.Column
import jakarta.persistence.Embedded
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.OneToMany
import jakarta.persistence.OneToOne
import jakarta.persistence.Table
import jakarta.persistence.Transient
import org.hibernate.annotations.ColumnDefault
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime
import kotlin.collections.asSequence

@Entity
@Table(
    name = "products",
    check = [
        CheckConstraint(
            name = "chk_products_aggregate_non_negative",
            constraint = "wish_count >= 0 AND review_count >= 0 AND rating_sum >= 0",
        ),
        CheckConstraint(
            name = "chk_products_event_sale_shape",
            constraint =
                "(event_starts_on IS NULL AND event_ends_on IS NULL AND event_price_type IS NULL " +
                    "AND event_discount_rate IS NULL AND event_base_price IS NULL) " +
                    "OR (event_starts_on IS NOT NULL AND event_ends_on IS NOT NULL " +
                    "AND event_ends_on >= event_starts_on " +
                    "AND ((event_price_type = 'DISCOUNT_RATE' AND event_discount_rate BETWEEN 1 AND 99 " +
                    "AND event_base_price IS NULL) " +
                    "OR (event_price_type = 'FIXED_BASE_PRICE' AND event_base_price >= 0 " +
                    "AND event_discount_rate IS NULL)))",
        ),
        CheckConstraint(
            name = "chk_products_sale_period",
            constraint =
                "(sale_starts_at IS NULL AND sale_ends_at IS NULL) " +
                    "OR (sale_starts_at IS NOT NULL AND sale_ends_at IS NOT NULL AND sale_ends_at > sale_starts_at)",
        ),
    ],
)
class Product(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0L,
    @Column(nullable = false, length = 120)
    var name: String,
    @Column(nullable = false, columnDefinition = "TEXT")
    var description: String,
    @Column(name = "base_price", nullable = false, precision = 19, scale = 2)
    var basePrice: BigDecimal = BigDecimal.ZERO,
    @OneToMany(mappedBy = "product", cascade = [CascadeType.ALL], orphanRemoval = true, fetch = FetchType.LAZY)
    val productOptions: MutableList<ProductOption> = mutableListOf(),
    @OneToMany(mappedBy = "product", cascade = [CascadeType.ALL], orphanRemoval = true, fetch = FetchType.LAZY)
    val productTags: MutableList<ProductTag> = mutableListOf(),
    @OneToMany(mappedBy = "product", cascade = [CascadeType.ALL], orphanRemoval = true, fetch = FetchType.LAZY)
    val reservationSlots: MutableList<ReservationSlot> = mutableListOf(),
    @OneToOne(mappedBy = "product", cascade = [CascadeType.ALL], orphanRemoval = true, fetch = FetchType.LAZY)
    var productLocation: ProductLocation? = null,
    @Column(name = "tour_attraction_picks_json", columnDefinition = "TEXT")
    var tourAttractionPicksJson: String? = null,
    @Column(name = "is_recommended", nullable = false)
    var isRecommended: Boolean = false,
    @Column(name = "recommendation_score", nullable = false)
    var recommendationScore: Int = 0,
) : BaseEntity() {
    @Column(name = "wish_count", nullable = false, insertable = false, updatable = false)
    @ColumnDefault("0")
    var wishCount: Long = 0L
        protected set

    @Column(name = "review_count", nullable = false, insertable = false, updatable = false)
    @ColumnDefault("0")
    var reviewCount: Long = 0L
        protected set

    @Column(name = "rating_sum", nullable = false, insertable = false, updatable = false)
    @ColumnDefault("0")
    var ratingSum: Long = 0L
        protected set

    @Embedded
    var eventSale: ProductEventSale? = null
        protected set

    @Embedded
    var salePeriod: ProductSalePeriod? = null
        internal set

    @Enumerated(EnumType.STRING)
    @Column(name = "product_kind", nullable = false, length = 20)
    @ColumnDefault("'PLACE'")
    var kind: ProductKind = ProductKind.PLACE
        protected set

    @Column(name = "per_member_limit", nullable = false)
    @ColumnDefault("1")
    var perMemberLimit: Int = 1
        protected set

    @get:Transient
    val optionsMinPrice: BigDecimal
        get() =
            productOptions
                .asSequence()
                .map { it.option.price }
                .minOrNull()
                ?: BigDecimal.ZERO

    @get:Transient
    val optionsTotalPrice: BigDecimal
        get() = productOptions.fold(BigDecimal.ZERO) { sum, productOption -> sum + productOption.option.price }

    @get:Transient
    val minPrice: BigDecimal
        get() = basePrice + optionsMinPrice

    @get:Transient
    val totalPrice: BigDecimal
        get() = basePrice + optionsTotalPrice

    fun changeEventSale(
        startsOn: LocalDate?,
        endsOn: LocalDate?,
        priceType: ProductEventPriceType?,
        discountRate: Int?,
        eventBasePrice: BigDecimal?,
    ) {
        eventSale = ProductEventSale.of(startsOn, endsOn, priceType, discountRate, eventBasePrice, basePrice)
    }

    fun clearEventSale() {
        eventSale = null
    }

    fun validateTotalPrice(requestedTotalPrice: BigDecimal) {
        if (totalPrice.compareTo(requestedTotalPrice) != 0) {
            throw IllegalArgumentException("상품 ${id}의 총금액이 일치하지 않습니다.")
        }
    }

    fun addOptions(options: Collection<Option>) {
        options
            .distinctBy { it.id }
            .forEach { option ->
                productOptions.add(ProductOption(product = this, option = option))
            }
    }

    fun replaceOptions(options: Collection<Option>) {
        val requestedById =
            options
                .asSequence()
                .distinctBy { it.id }
                .associateBy { it.id }

        if (requestedById.isEmpty()) {
            productOptions.clear()
            return
        }

        val existingOptionIds =
            productOptions
                .map { it.option.id }
                .toSet()

        productOptions.removeIf { productOption ->
            productOption.option.id !in requestedById
        }

        requestedById.forEach { (optionId, option) ->
            if (optionId !in existingOptionIds) {
                productOptions.add(ProductOption(product = this, option = option))
            }
        }
    }

    fun addTags(tagNames: Collection<String>) {
        tagNames
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .forEach { name ->
                productTags.add(ProductTag(product = this, tagName = name))
            }
    }

    fun replaceTags(tagNames: Collection<String>) {
        val normalizedRequested =
            tagNames
                .asSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toSet()

        if (normalizedRequested.isEmpty()) {
            productTags.clear()
            return
        }

        val existing = productTags.map { it.tagName }.toSet()
        productTags.removeIf { it.tagName !in normalizedRequested }
        normalizedRequested
            .asSequence()
            .filter { it !in existing }
            .forEach { name -> productTags.add(ProductTag(product = this, tagName = name)) }
    }

    fun updateBasics(
        name: String,
        description: String,
        basePrice: BigDecimal = BigDecimal.ZERO,
    ) {
        require(name.isNotBlank()) { "상품명은 비어 있을 수 없습니다." }
        require(description.isNotBlank()) { "상품 설명은 비어 있을 수 없습니다." }
        require(basePrice >= BigDecimal.ZERO) { "상품 가격(기본)은 0 이상이어야 합니다." }
        this.name = name.trim()
        this.description = description.trim()
        this.basePrice = basePrice
    }

    fun addReservationSlots(
        startDate: LocalDate,
        endDate: LocalDate,
        startTime: LocalTime = DEFAULT_RESERVATION_START_TIME,
        endTime: LocalTime = DEFAULT_RESERVATION_END_TIME,
    ) {
        require(!endDate.isBefore(startDate)) { "종료일은 시작일보다 빠를 수 없습니다." }
        require(startTime < endTime) { "예약 시작 시간은 종료 시간보다 빨라야 합니다." }

        var currentDate = startDate
        while (!currentDate.isAfter(endDate)) {
            var currentStartTime = startTime
            while (currentStartTime < endTime) {
                val currentEndTime = minOf(currentStartTime.plusHours(1), endTime)
                reservationSlots.add(
                    ReservationSlot(
                        product = this,
                        reservationDate = currentDate,
                        startTime = currentStartTime,
                        endTime = currentEndTime,
                    ),
                )
                currentStartTime = currentStartTime.plusHours(1)
            }
            currentDate = currentDate.plusDays(1)
        }
    }

    fun setLocation(productLocation: ProductLocation) {
        require(productLocation.product === this)
        this.productLocation = productLocation
    }

    fun hasLocation(): Boolean = productLocation != null

    companion object {
        const val DEFAULT_RESERVATION_START_HOUR = 9
        const val DEFAULT_RESERVATION_END_HOUR = 16
        val DEFAULT_RESERVATION_START_TIME: LocalTime = LocalTime.of(DEFAULT_RESERVATION_START_HOUR, 0)
        val DEFAULT_RESERVATION_END_TIME: LocalTime = LocalTime.of(DEFAULT_RESERVATION_END_HOUR, 0)

        fun createWithTimeSlots(
            name: String,
            description: String,
            basePrice: BigDecimal = BigDecimal.ZERO,
            options: Collection<Option>,
            tagNames: Collection<String>,
            slotStartDate: LocalDate,
            slotEndDate: LocalDate,
            slotStartTime: LocalTime = DEFAULT_RESERVATION_START_TIME,
            slotEndTime: LocalTime = DEFAULT_RESERVATION_END_TIME,
        ): Product {
            require(basePrice >= BigDecimal.ZERO) { "상품 가격(기본)은 0 이상이어야 합니다." }
            val product =
                Product(
                    name = name,
                    description = description,
                    basePrice = basePrice,
                )
            product.addOptions(options)
            product.addTags(tagNames)
            product.addReservationSlots(
                startDate = slotStartDate,
                endDate = slotEndDate,
                startTime = slotStartTime,
                endTime = slotEndTime,
            )
            return product
        }
    }
}
