package com.sleekydz86.idolglow.productpackage.admin.application

import com.sleekydz86.idolglow.review.domain.ProductReviewRepository
import com.sleekydz86.idolglow.coupon.infrastructure.CouponJpaRepository
import com.sleekydz86.idolglow.image.application.ImageEventPublisher
import com.sleekydz86.idolglow.image.domain.vo.ImageAggregateType
import com.sleekydz86.idolglow.productpackage.admin.application.dto.AdminReservationSlotResponse
import com.sleekydz86.idolglow.productpackage.admin.application.dto.CreateReservationSlotsCommand
import com.sleekydz86.idolglow.productpackage.admin.infrastructure.ProductOptionAdminRepository
import com.sleekydz86.idolglow.productpackage.option.application.OptionCommandService
import com.sleekydz86.idolglow.productpackage.option.application.dto.CreateOptionCommand
import com.sleekydz86.idolglow.productpackage.option.domain.OptionRepository
import com.sleekydz86.idolglow.productpackage.product.application.ProductCommandService
import com.sleekydz86.idolglow.productpackage.product.application.dto.CreateProductCommand
import com.sleekydz86.idolglow.productpackage.product.infrastructure.ProductCommandRepository
import com.sleekydz86.idolglow.productpackage.reservation.domain.ReservationRepository
import com.sleekydz86.idolglow.productpackage.reservation.domain.ReservationSlot
import com.sleekydz86.idolglow.productpackage.reservation.domain.ReservationSlotRepository
import com.sleekydz86.idolglow.survey.infrastructure.autopick.SurveyAutoPickCandidateJpaRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Isolation
import org.springframework.transaction.annotation.Transactional
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

@Transactional
@Service
class AdminCatalogService(
    private val productCommandRepository: ProductCommandRepository,
    private val productCommandService: ProductCommandService,
    private val optionCommandService: OptionCommandService,
    private val optionRepository: OptionRepository,
    private val productOptionAdminRepository: ProductOptionAdminRepository,
    private val reservationRepository: ReservationRepository,
    private val reservationSlotRepository: ReservationSlotRepository,
    private val imageEventPublisher: ImageEventPublisher,
    private val adminAuditService: AdminAuditService,
    private val productSlotRangeService: ProductSlotRangeService,
    private val productCapacityService: ProductCapacityService,
    private val surveyAutoPickCandidateJpaRepository: SurveyAutoPickCandidateJpaRepository,
    private val productReviewRepository: ProductReviewRepository,
    private val couponJpaRepository: CouponJpaRepository,
) {
    fun findSlots(productId: Long): List<AdminReservationSlotResponse> =
        reservationSlotRepository
            .findAllByProductId(productId)
            .map(AdminReservationSlotResponse::from)

    fun createSlots(
        productId: Long,
        command: CreateReservationSlotsCommand,
    ): List<AdminReservationSlotResponse> {
        require(!command.endDate.isBefore(command.startDate)) { "종료일은 시작일보다 빠를 수 없습니다." }
        require(command.startHour < command.endHour) { "시작 시간은 종료 시간보다 빨라야 합니다." }

        val product =
            productCommandRepository.findById(productId)
                ?: throw IllegalArgumentException("상품을 찾을 수 없습니다. productId=$productId")

        val existingKeys =
            product.reservationSlots
                .map { slotKey(it.reservationDate, it.startTime) }
                .toMutableSet()

        var currentDate = command.startDate
        val adminNote = command.adminNote?.trim()?.takeIf { it.isNotEmpty() }
        while (!currentDate.isAfter(command.endDate)) {
            if (command.excludeWeekends &&
                (currentDate.dayOfWeek == DayOfWeek.SATURDAY || currentDate.dayOfWeek == DayOfWeek.SUNDAY)
            ) {
                currentDate = currentDate.plusDays(1)
                continue
            }
            for (hour in command.startHour until command.endHour) {
                val startTime = LocalTime.of(hour, 0)
                val key = slotKey(currentDate, startTime)
                if (key !in existingKeys) {
                    product.reservationSlots.add(
                        ReservationSlot(
                            product = product,
                            reservationDate = currentDate,
                            startTime = startTime,
                            endTime = startTime.plusHours(1),
                            adminNote = adminNote,
                            initialCapacity = product.saleUnit.slotCapacity,
                        ),
                    )
                    existingKeys += key
                }
            }
            currentDate = currentDate.plusDays(1)
        }

        productCommandRepository.save(product)
        return findSlots(productId)
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun updateProduct(
        productId: Long,
        command: CreateProductCommand,
    ) {
        productCommandService.updateProduct(productId, command)
        productSlotRangeService.realign(productId, command)
        productCapacityService.apply(productId, command)
        adminAuditService.log(
            actionCode = "PRODUCT_UPDATE",
            targetType = "PRODUCT",
            targetId = productId,
            detail = null,
        )
    }

    fun updateOption(
        optionId: Long,
        command: CreateOptionCommand,
    ) {
        optionCommandService.updateOption(optionId, command)
        adminAuditService.log(
            actionCode = "OPTION_UPDATE",
            targetType = "OPTION",
            targetId = optionId,
            detail = null,
        )
    }

    fun updateSlotNote(
        slotId: Long,
        markdown: String?,
    ): AdminReservationSlotResponse {
        val slot =
            reservationSlotRepository.findByIdForUpdate(slotId)
                ?: throw IllegalArgumentException("예약 슬롯을 찾을 수 없습니다. slotId=$slotId")
        slot.updateAdminNote(markdown)
        adminAuditService.log(
            actionCode = "SLOT_NOTE_UPDATE",
            targetType = "RESERVATION_SLOT",
            targetId = slotId,
            detail = null,
        )
        return AdminReservationSlotResponse.from(slot)
    }

    fun deleteSlot(slotId: Long) {
        val slot =
            reservationSlotRepository.findByIdForUpdate(slotId)
                ?: throw IllegalArgumentException("예약 슬롯을 찾을 수 없습니다. slotId=$slotId")
        val now = LocalDateTime.now()
        slot.validateAvailability(slot.product.id, now)
        require(!reservationRepository.existsByReservationSlotId(slotId)) {
            "예약 이력이 있는 예약 슬롯은 삭제할 수 없습니다."
        }
        require(!surveyAutoPickCandidateJpaRepository.existsByReservationSlotId(slotId)) {
            "자동 추천 후보가 있는 예약 슬롯은 삭제할 수 없습니다."
        }
        reservationSlotRepository.delete(slot)
        adminAuditService.log(
            actionCode = "SLOT_DELETE",
            targetType = "RESERVATION_SLOT",
            targetId = slotId,
            detail = null,
        )
    }

    fun deleteProduct(productId: Long) {
        require(!reservationRepository.existsByProductId(productId)) {
            "예약 이력이 있는 상품은 삭제할 수 없습니다."
        }
        require(!productReviewRepository.existsByProductId(productId)) {
            "후기가 있는 상품은 삭제할 수 없습니다. 판매를 끝내거나 숨겨 주세요."
        }
        require(!couponJpaRepository.existsTargetProduct(productId)) {
            "쿠폰 적용 상품으로 지정된 상품은 삭제할 수 없습니다. 쿠폰에서 먼저 빼 주세요."
        }
        productCommandService.deleteProduct(productId)
    }

    fun deleteOption(optionId: Long) {
        require(!productOptionAdminRepository.existsByOptionId(optionId)) {
            "상품에 연결된 옵션은 삭제할 수 없습니다."
        }
        val option =
            optionRepository.findById(optionId)
                ?: throw IllegalArgumentException("옵션을 찾을 수 없습니다. optionId=$optionId")
        imageEventPublisher.publishDelete(ImageAggregateType.OPTION, optionId)
        optionRepository.delete(option)
        adminAuditService.log(
            actionCode = "OPTION_DELETE",
            targetType = "OPTION",
            targetId = optionId,
            detail = null,
        )
    }

    private fun slotKey(
        date: LocalDate,
        startTime: LocalTime,
    ): String = "$date|$startTime"
}
