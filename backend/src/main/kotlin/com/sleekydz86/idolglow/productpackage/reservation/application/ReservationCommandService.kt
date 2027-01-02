package com.sleekydz86.idolglow.productpackage.reservation.application

import com.sleekydz86.idolglow.coupon.application.CouponUsageService
import com.sleekydz86.idolglow.global.config.TossPaymentProperties
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.billing.QuickBookExceptionType
import com.sleekydz86.idolglow.global.infrastructure.exception.reservation.CapacityExceptionType
import com.sleekydz86.idolglow.global.infrastructure.exception.reservation.ReservationExceptionType
import com.sleekydz86.idolglow.notification.application.NotificationCommandService
import com.sleekydz86.idolglow.notification.domain.NotificationRepository
import com.sleekydz86.idolglow.notification.domain.NotificationType
import com.sleekydz86.idolglow.payment.application.CouponPaymentHook
import com.sleekydz86.idolglow.payment.application.GlowPassBenefitPolicy
import com.sleekydz86.idolglow.payment.application.PaymentRefundService
import com.sleekydz86.idolglow.payment.application.PaymentViewPolicyService
import com.sleekydz86.idolglow.payment.application.ReservationPaymentLock
import com.sleekydz86.idolglow.payment.domain.Payment
import com.sleekydz86.idolglow.payment.domain.PaymentRefundStatus
import com.sleekydz86.idolglow.payment.domain.PaymentRepository
import com.sleekydz86.idolglow.payment.domain.PaymentStatus
import com.sleekydz86.idolglow.payment.domain.RefundRequestedBy
import com.sleekydz86.idolglow.payment.infrastructure.PaymentRefundJpaRepository
import com.sleekydz86.idolglow.productpackage.product.domain.Product
import com.sleekydz86.idolglow.productpackage.product.domain.assertOnSale
import com.sleekydz86.idolglow.productpackage.product.infrastructure.ProductCommandRepository
import com.sleekydz86.idolglow.productpackage.reservation.application.dto.CreateReservationCommand
import com.sleekydz86.idolglow.productpackage.reservation.application.dto.ReservationCreatedResponse
import com.sleekydz86.idolglow.productpackage.reservation.domain.Reservation
import com.sleekydz86.idolglow.productpackage.reservation.domain.ReservationCancelReason
import com.sleekydz86.idolglow.productpackage.reservation.domain.ReservationOccupancyRepository
import com.sleekydz86.idolglow.productpackage.reservation.domain.ReservationRepository
import com.sleekydz86.idolglow.productpackage.reservation.domain.ReservationSlot
import com.sleekydz86.idolglow.productpackage.reservation.domain.ReservationSlotRepository
import com.sleekydz86.idolglow.productpackage.reservation.domain.ReservationStatus
import com.sleekydz86.idolglow.schedule.domain.Schedule
import com.sleekydz86.idolglow.schedule.domain.ScheduleRepository
import com.sleekydz86.idolglow.user.user.application.ActiveAccountGuard
import org.springframework.beans.factory.annotation.Value
import org.springframework.dao.ConcurrencyFailureException
import org.springframework.resilience.annotation.Retryable
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Isolation
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

@Transactional
@Service
class ReservationCommandService(
    private val reservationRepository: ReservationRepository,
    private val reservationSlotRepository: ReservationSlotRepository,
    private val productCommandRepository: ProductCommandRepository,
    private val paymentRepository: PaymentRepository,
    private val reservationPaymentLock: ReservationPaymentLock,
    private val paymentRefundJpaRepository: PaymentRefundJpaRepository,
    private val scheduleRepository: ScheduleRepository,
    private val notificationCommandService: NotificationCommandService,
    private val notificationRepository: NotificationRepository,
    private val reservationSlotWaitlistService: ReservationSlotWaitlistService,
    private val paymentRefundService: PaymentRefundService,
    private val tossPaymentProperties: TossPaymentProperties,
    private val glowPassBenefitPolicy: GlowPassBenefitPolicy,
    private val paymentViewPolicyService: PaymentViewPolicyService,
    private val occupancyRepository: ReservationOccupancyRepository,
    private val activeAccountGuard: ActiveAccountGuard,
    private val couponUsageService: CouponUsageService,
    private val reservationPricingService: ReservationPricingService,
    private val couponPaymentHook: CouponPaymentHook,
    @Value("\${reservation.pending-timeout-seconds:900}")
    private val pendingTimeoutSeconds: Long,
) {
    @Retryable(
        includes = [ConcurrencyFailureException::class],
        maxRetries = LOCK_RETRIES,
        delay = LOCK_RETRY_DELAY_MS,
        jitter = LOCK_RETRY_DELAY_MS,
        multiplier = 2.0,
    )
    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun createReservation(command: CreateReservationCommand): ReservationCreatedResponse {
        activeAccountGuard.assertActive(command.userId)
        val now = LocalDateTime.now()
        rejectIfSlotTakenByOthers(command, now)
        val lockedHoldId = lockOwnLiveHoldBeforeSlot(command, now)
        val reservationSlot =
            findReservationTimeSlotByReservationSlotIdWithPessimisticLock(command.reservationSlotId)
        findResumableHold(reservationSlot, command.userId, lockedHoldId, now)?.let { (held, payment) ->
            return resumeHeld(held, payment, reservationSlot, command, now)
        }
        rejectIfSlotAlreadyTaken(command.reservationSlotId, command.productId, now)
        reservationSlot.validateAvailability(command.productId, now)
        glowPassBenefitPolicy.assertEarlyBookingAllowed(command.userId, reservationSlot, now)

        val product = findProductByProductId(command.productId)
        product.assertOnSale(now)
        requireQuantityAllowed(product, command)
        val basePricing = reservationPricingService.membershipPricing(product, command, now)
        releaseOtherOwnHolds(command.userId, product.id, reservationSlot.id, now)
        requireWithinMemberLimit(product, reservationSlot, command, now)
        val pricing = reservationPricingService.applyCoupon(product, command, basePricing, now)
        return newReservation(reservationSlot, command, pricing, now.plusSeconds(pendingTimeoutSeconds), now)
    }

    private fun newReservation(
        reservationSlot: ReservationSlot,
        command: CreateReservationCommand,
        pricing: ReservationPricing,
        expiresAt: LocalDateTime,
        now: LocalDateTime,
    ): ReservationCreatedResponse {
        val reservation =
            Reservation(
                reservationSlot = reservationSlot,
                userId = command.userId,
                visitDate = reservationSlot.reservationDate,
                visitStartTime = reservationSlot.startTime,
                visitEndTime = reservationSlot.endTime,
                totalPrice = pricing.payAmount,
                membershipDiscount = pricing.membershipDiscount,
                bookingChannel = command.bookingChannel,
                quantity = command.quantity,
                listPrice = pricing.listPrice,
                eventDiscount = pricing.eventDiscount,
                orderAmount = pricing.orderAmount,
                couponDiscount = pricing.couponDiscount,
                userCouponId = pricing.quote?.userCouponId,
                couponSnapshotJson = pricing.quote?.snapshotJson,
            ).request(expiresAt)

        val occupied = occupiedOf(reservationSlot, now)
        val savedReservation = reservationRepository.save(reservation)
        reservationSlot.hold(savedReservation.id, expiresAt, now, command.quantity, occupied)
        val paymentRef =
            paymentReferenceOf(
                useTossProvider = tossPaymentProperties.useTossProvider,
                reservationId = savedReservation.id,
                now = now,
            )
        val payment =
            paymentRepository.save(
                if (tossPaymentProperties.useTossProvider) {
                    Payment.createPendingForToss(savedReservation, paymentRef)
                } else {
                    Payment.createMock(savedReservation, paymentRef)
                },
            )
        pricing.quote?.let { couponUsageService.bind(it, savedReservation.id, payment.id, command.userId, now) }
        return ReservationCreatedResponse.from(savedReservation, payment)
    }

    private fun findResumableHold(
        reservationSlot: ReservationSlot,
        userId: Long,
        lockedHoldId: Long?,
        now: LocalDateTime,
    ): Pair<Reservation, Payment>? {
        val heldId = heldReservationIdOf(reservationSlot, userId, now)
        if (heldId != null && heldId != lockedHoldId) rejectIfOwnHoldAppeared(reservationSlot, userId, heldId, now)
        val held =
            heldId
                ?.takeIf { it == lockedHoldId }
                ?.let(::findReservationByReservationIdForUpdate)
                ?.takeIf { it.userId == userId && it.isPending() && !it.isExpired(now) }
                ?: return null
        val payment = paymentRepository.findByReservationIdForUpdate(held.id)
        rejectIfPaymentConfirming(payment)
        return payment?.takeIf { it.status == PaymentStatus.PENDING }?.let { held to it }
    }

    private fun rejectIfOwnHoldAppeared(
        reservationSlot: ReservationSlot,
        userId: Long,
        heldId: Long,
        now: LocalDateTime,
    ) {
        if (occupancyRepository.findLivePendingIdOfUser(reservationSlot.id, userId, now) != heldId) return
        throw ConcurrencyFailureException(
            "시간대를 기다리는 동안 같은 회원의 예약이 생겼습니다. slotId=${reservationSlot.id} reservationId=$heldId",
        )
    }

    private fun resumeHeld(
        held: Reservation,
        payment: Payment,
        reservationSlot: ReservationSlot,
        command: CreateReservationCommand,
        now: LocalDateTime,
    ): ReservationCreatedResponse {
        require(reservationSlot.product.id == command.productId) {
            "해당 슬롯은 상품 ID ${command.productId} 에 속하지 않습니다."
        }
        if (!LocalDateTime.of(reservationSlot.reservationDate, reservationSlot.startTime).isAfter(now)) {
            throw CustomException(ReservationExceptionType.SLOT_ALREADY_STARTED)
        }
        glowPassBenefitPolicy.assertEarlyBookingAllowed(command.userId, reservationSlot, now)
        val product = findProductByProductId(command.productId)
        product.assertOnSale(now)
        requireQuantityAllowed(product, command)
        val basePricing = reservationPricingService.membershipPricing(product, command, now)
        if (sameHold(held, command, basePricing)) {
            return ReservationCreatedResponse.from(held, payment).copy(resumed = true)
        }
        val expiresAt = held.expiresAt ?: now.plusSeconds(pendingTimeoutSeconds)
        expireReplacedHold(held, payment, now)
        requireWithinMemberLimit(product, reservationSlot, command, now)
        val pricing = reservationPricingService.applyCoupon(product, command, basePricing, now)
        return newReservation(reservationSlot, command, pricing, expiresAt, now)
            .copy(resumed = true, previousTotalPrice = held.totalPrice)
    }

    private fun releaseOtherOwnHolds(
        userId: Long,
        productId: Long,
        keepSlotId: Long,
        now: LocalDateTime,
    ) {
        reservationRepository
            .findPendingIdsByUserIdAndProductId(userId, productId)
            .map(::findReservationByReservationIdForUpdate)
            .filter { it.reservationSlot.id != keepSlotId && it.isPending() && !it.isExpired(now) }
            .forEach { other ->
                val payment = paymentRepository.findByReservationIdForUpdate(other.id)
                if (payment == null || payment.status == PaymentStatus.PENDING) {
                    expireReplacedHold(other, payment, now)
                    reservationSlotWaitlistService.notifyWaitersForReleasedSlot(other.reservationSlot.id)
                }
            }
    }

    private fun expireReplacedHold(
        reservation: Reservation,
        payment: Payment?,
        now: LocalDateTime,
    ) {
        if (payment?.status == PaymentStatus.PENDING) {
            payment.markExpired(now)
        }
        payment?.let(couponPaymentHook::sync)
        reservation.cancel(ReservationCancelReason.PAYMENT_EXPIRED, now)
        removeScheduleIfExists(reservation)
    }

    fun cancelMyPagePayment(
        userId: Long,
        paymentId: Long,
        cancelReasonText: String? = null,
    ): ReservationCancelOutcome {
        val payment = reservationPaymentLock.lockByPaymentId(paymentId)
        require(payment.reservation.userId == userId) { "본인 결제만 취소할 수 있습니다." }
        rejectIfPaymentConfirming(payment)
        if (payment.status == PaymentStatus.SUCCEEDED && payment.reservation.status == ReservationStatus.BOOKED) {
            glowPassBenefitPolicy.assertFreeCancelAllowed(userId, payment.reservation, payment.approvedAt)
        }
        require(paymentViewPolicyService.canUserCancel(payment)) { "취소할 수 없는 상태의 결제입니다." }
        return cancelReservationByUser(payment.reservation.id, userId, cancelReasonText)
    }

    fun cancelReservationByUser(
        reservationId: Long,
        userId: Long,
        cancelReasonText: String? = null,
    ): ReservationCancelOutcome {
        val reservation = findReservationByReservationIdForUpdate(reservationId)
        reservation.validateOwner(userId)
        val payment = paymentRepository.findByReservationIdForUpdate(reservationId)
        rejectIfPaymentConfirming(payment)
        val cancelReason = cancelReasonText?.trim()?.takeIf { it.isNotEmpty() } ?: "사용자가 예약을 취소했습니다."
        return finishCancel(
            reservation = reservation,
            payment = payment,
            cancelReason = cancelReason,
            requestedBy = RefundRequestedBy.USER,
            userId = userId,
            reservationCancelReason = ReservationCancelReason.USER_REQUESTED,
            notificationTitle = "예약 취소",
            notificationMessage = "예약 #${reservation.id} 이(가) 취소되었습니다.",
        )
    }

    fun quickCancelByUser(
        reservationId: Long,
        userId: Long,
        now: LocalDateTime = LocalDateTime.now(),
    ): ReservationCancelOutcome {
        val reservation = findReservationByReservationIdForUpdate(reservationId)
        reservation.validateOwner(userId)
        val payment = paymentRepository.findByReservationIdForUpdate(reservationId)
        rejectIfPaymentConfirming(payment)
        if (!isQuickCancelOpen(reservation, payment, now)) {
            throw CustomException(QuickBookExceptionType.QUICK_CANCEL_EXPIRED)
        }
        return finishCancel(
            reservation = reservation,
            payment = payment,
            cancelReason = "결제 직후 바로 취소했습니다.",
            requestedBy = RefundRequestedBy.USER,
            userId = userId,
            reservationCancelReason = ReservationCancelReason.USER_REQUESTED,
            notificationTitle = "예약 취소",
            notificationMessage = "예약 #${reservation.id} 이(가) 취소되었습니다.",
            checkFreeCancel = false,
        )
    }

    private fun isQuickCancelOpen(
        reservation: Reservation,
        payment: Payment?,
        now: LocalDateTime,
    ): Boolean {
        val window = reservation.bookingChannel.quickCancelWindow
        val approvedAt = payment?.approvedAt
        return window != null &&
            approvedAt != null &&
            payment.status == PaymentStatus.SUCCEEDED &&
            !now.isAfter(approvedAt.plus(window))
    }

    fun cancelAdminPayment(
        paymentId: Long,
        cancelReasonText: String? = null,
    ): ReservationCancelOutcome {
        val payment = reservationPaymentLock.lockByPaymentId(paymentId)
        rejectIfPaymentConfirming(payment)
        require(paymentViewPolicyService.canAdminCancel(payment)) {
            "카드 결제는 결제일로부터 14일이 지나면 관리자도 취소할 수 없습니다. 또는 취소할 수 없는 결제 상태입니다."
        }
        return cancelReservationByAdmin(payment.reservation.id, cancelReasonText)
    }

    fun cancelReservationByAdmin(
        reservationId: Long,
        cancelReasonText: String? = null,
    ): ReservationCancelOutcome {
        val reservation = findReservationByReservationIdForUpdate(reservationId)
        val payment = paymentRepository.findByReservationIdForUpdate(reservationId)
        rejectIfPaymentConfirming(payment)
        val cancelReason = cancelReasonText?.trim()?.takeIf { it.isNotEmpty() } ?: "운영자가 예약을 취소했습니다."
        return finishCancel(
            reservation = reservation,
            payment = payment,
            cancelReason = cancelReason,
            requestedBy = RefundRequestedBy.ADMIN,
            userId = null,
            reservationCancelReason = ReservationCancelReason.ADMIN_CANCELED,
            notificationTitle = "운영자 예약 취소",
            notificationMessage = "예약 #${reservation.id} 이(가) 운영자에 의해 취소되었습니다.",
        )
    }

    private fun finishCancel(
        reservation: Reservation,
        payment: Payment?,
        cancelReason: String,
        requestedBy: RefundRequestedBy,
        userId: Long?,
        reservationCancelReason: ReservationCancelReason,
        notificationTitle: String,
        notificationMessage: String,
        checkFreeCancel: Boolean = true,
    ): ReservationCancelOutcome {
        val refund =
            if (reservation.status == ReservationStatus.BOOKED && payment?.status == PaymentStatus.SUCCEEDED) {
                if (requestedBy == RefundRequestedBy.USER && checkFreeCancel) {
                    glowPassBenefitPolicy.assertFreeCancelAllowed(userId!!, reservation, payment.approvedAt)
                }
                paymentRefundService.refundBeforeReservationCancel(payment, reservation, cancelReason, requestedBy)
            } else {
                null
            }
        if (payment?.status == PaymentStatus.PENDING) {
            payment.markCanceled(cancelReason)
        }
        payment?.let(couponPaymentHook::sync)
        cancelReservationInternal(
            reservation = reservation,
            reason = reservationCancelReason,
            notificationType = NotificationType.RESERVATION_CANCELED,
            notificationTitle = notificationTitle,
            notificationMessage = notificationMessage,
        )
        return ReservationCancelOutcome(reservation.id, refund)
    }

    fun confirmReservation(reservationId: Long): Reservation {
        val reservation = findReservationByReservationIdForUpdate(reservationId)
        val now = LocalDateTime.now()
        if (reservation.status == ReservationStatus.BOOKED) {
            ensureScheduleExists(reservation)
            return reservation
        }
        require(reservation.status == ReservationStatus.PENDING) { "대기 중인 예약만 확정할 수 있습니다." }
        require(!reservation.isExpired(now)) { "이미 만료된 예약입니다." }
        reservation.confirm(now)
        ensureScheduleExists(reservation)
        notificationCommandService.create(
            userId = reservation.userId,
            type = NotificationType.RESERVATION_CONFIRMED,
            title = "예약 확정",
            message = "예약 #${reservation.id} 이(가) 확정되었습니다.",
            link = "/reservations/${reservation.id}",
        )
        return reservation
    }

    fun notifyExpiringSoonReservations(warningSeconds: Long = 300) {
        val now = LocalDateTime.now()
        val warningThreshold = now.plusSeconds(warningSeconds)
        val soonExpiredIds = reservationRepository.findExpiringSoonPendingIds(warningThreshold, now)
        soonExpiredIds.forEach { reservationId ->
            val reservation = reservationRepository.findByIdForUpdate(reservationId) ?: return@forEach
            if (reservation.status != ReservationStatus.PENDING) return@forEach
            val link = "/reservations/${reservation.id}"
            if (notificationRepository.existsByUserIdAndTypeAndLink(
                    reservation.userId,
                    NotificationType.RESERVATION_EXPIRING_SOON,
                    link,
                )
            ) {
                return@forEach
            }
            notificationCommandService.create(
                userId = reservation.userId,
                type = NotificationType.RESERVATION_EXPIRING_SOON,
                title = "예약 만료 임박",
                message = "예약 #${reservation.id} 결제 시간이 곧 만료됩니다. 지금 결제를 완료해 주세요.",
                link = link,
            )
        }
    }

    fun expirePendingReservation(
        reservationId: Long,
        now: LocalDateTime = LocalDateTime.now(),
    ): Reservation? {
        val reservation = findReservationByReservationIdForUpdate(reservationId)
        if (!reservation.isExpired(now)) {
            return reservation
        }
        expireClosedReservation(reservation, now)
        return reservation
    }

    private fun expireClosedReservation(
        reservation: Reservation,
        now: LocalDateTime,
    ) {
        val payment = paymentRepository.findByReservationIdForUpdate(reservation.id)
        if (payment?.status == PaymentStatus.CONFIRMING) {
            return
        }
        if (payment?.status == PaymentStatus.PENDING) {
            payment.markExpired(now)
        }
        payment?.let(couponPaymentHook::sync)
        cancelReservationInternal(
            reservation = reservation,
            reason = ReservationCancelReason.PAYMENT_EXPIRED,
            notificationType = NotificationType.PAYMENT_EXPIRED,
            notificationTitle = "예약 만료",
            notificationMessage = "예약 #${reservation.id} 결제가 완료되기 전에 예약이 만료되었습니다.",
        )
    }

    private fun rejectIfPaymentConfirming(payment: Payment?) {
        require(payment?.status != PaymentStatus.CONFIRMING) {
            "결제 처리 중입니다. 잠시 후 다시 시도해 주세요."
        }
        if (payment?.status != PaymentStatus.REFUNDING) {
            return
        }
        val rejected =
            paymentRefundJpaRepository
                .findAllByPaymentIdOrderByCreatedAtDesc(payment.id)
                .firstOrNull()
                ?.status == PaymentRefundStatus.FAILED
        val message =
            if (rejected) {
                "환불이 거절되어 관리자 확인이 필요합니다."
            } else {
                "환불 처리 중입니다. 잠시 후 다시 확인해 주세요."
            }
        throw IllegalArgumentException(message)
    }

    private fun lockOwnLiveHoldBeforeSlot(
        command: CreateReservationCommand,
        now: LocalDateTime,
    ): Long? =
        occupancyRepository
            .findLivePendingIdOfUser(command.reservationSlotId, command.userId, now)
            ?.let(reservationRepository::findByIdForUpdate)
            ?.id

    private fun rejectIfSlotTakenByOthers(
        command: CreateReservationCommand,
        now: LocalDateTime,
    ) {
        val state = reservationSlotRepository.findStateById(command.reservationSlotId) ?: return
        if (state.capacity > 1) {
            state.validateBookable(command.productId, now)
            rejectIfFullForOthers(command, state.capacity, now)
            return
        }
        val holderId = state.holdReservationId?.let(reservationRepository::findUserIdById)
        if (holderId != command.userId) state.validateBookable(command.productId, now)
    }

    private fun rejectIfFullForOthers(
        command: CreateReservationCommand,
        capacity: Int,
        now: LocalDateTime,
    ) {
        val occupied = occupancyRepository.sumOccupiedQuantity(command.reservationSlotId, now)
        val mine = occupancyRepository.findLivePendingIdOfUser(command.reservationSlotId, command.userId, now)
        if (occupied >= capacity && mine == null) throw CustomException(CapacityExceptionType.EXCEEDED)
    }

    private fun heldReservationIdOf(
        reservationSlot: ReservationSlot,
        userId: Long,
        now: LocalDateTime,
    ): Long? =
        if (reservationSlot.counts.isSingle()) {
            reservationSlot.holdReservationId?.takeIf { reservationSlot.holdExpiresAt?.isAfter(now) == true }
        } else {
            occupancyRepository.findLivePendingIdOfUser(reservationSlot.id, userId, now)
        }

    private fun occupiedOf(
        reservationSlot: ReservationSlot,
        now: LocalDateTime,
    ): Int =
        if (reservationSlot.counts.isSingle()) {
            0
        } else {
            occupancyRepository.sumOccupiedQuantity(reservationSlot.id, now)
        }

    private fun requireQuantityAllowed(
        product: Product,
        command: CreateReservationCommand,
    ) {
        if (command.quantity !in 1..product.saleUnit.perMemberLimit) {
            throw CustomException(CapacityExceptionType.QUANTITY_INVALID)
        }
    }

    private fun requireWithinMemberLimit(
        product: Product,
        reservationSlot: ReservationSlot,
        command: CreateReservationCommand,
        now: LocalDateTime,
    ) {
        if (reservationSlot.counts.isSingle()) return
        val mine = occupancyRepository.sumOccupiedQuantityOfUser(reservationSlot.id, command.userId, now)
        if (mine + command.quantity > product.saleUnit.perMemberLimit) {
            throw CustomException(CapacityExceptionType.MEMBER_LIMIT)
        }
    }

    private fun rejectIfSlotAlreadyTaken(
        reservationSlotId: Long,
        productId: Long,
        now: LocalDateTime,
    ) {
        reservationSlotRepository.findStateById(reservationSlotId)?.validateBookable(productId, now)
    }

    private fun findReservationTimeSlotByReservationSlotIdWithPessimisticLock(
        reservationSlotId: Long,
    ): ReservationSlot =
        reservationSlotRepository.findByIdForUpdate(reservationSlotId)
            ?: throw IllegalArgumentException("예약 슬롯을 찾을 수 없습니다: $reservationSlotId")

    private fun findProductByProductId(productId: Long): Product =
        productCommandRepository.findById(productId)
            ?: throw IllegalArgumentException("상품을 찾을 수 없습니다: $productId")

    private fun findReservationByReservationIdForUpdate(reservationId: Long): Reservation =
        reservationRepository.findByIdForUpdate(reservationId)
            ?: throw IllegalArgumentException("예약을 찾을 수 없습니다: $reservationId")

    private fun cancelReservationInternal(
        reservation: Reservation,
        reason: ReservationCancelReason,
        notificationType: NotificationType,
        notificationTitle: String,
        notificationMessage: String,
    ) {
        if (reservation.status == ReservationStatus.CANCELED) {
            return
        }
        reservation.cancel(reason)
        removeScheduleIfExists(reservation)
        notificationCommandService.create(
            userId = reservation.userId,
            type = notificationType,
            title = notificationTitle,
            message = notificationMessage,
            link = "/reservations/${reservation.id}",
        )
        reservationSlotWaitlistService.notifyWaitersForReleasedSlot(reservation.reservationSlot.id)
    }

    private fun ensureScheduleExists(reservation: Reservation) {
        val startAt = LocalDateTime.of(reservation.visitDate, reservation.visitStartTime)
        val endAt = LocalDateTime.of(reservation.visitDate, reservation.visitEndTime)
        val existing =
            scheduleRepository.findByReservationContext(
                userId = reservation.userId,
                productId = reservation.reservationSlot.product.id,
                startAt = startAt,
                endAt = endAt,
            )
        if (existing != null) {
            return
        }
        scheduleRepository.save(
            Schedule.of(
                userId = reservation.userId,
                productId = reservation.reservationSlot.product.id,
                title = reservation.reservationSlot.product.name,
                startAt = startAt,
                endAt = endAt,
            ),
        )
    }

    private fun removeScheduleIfExists(reservation: Reservation) {
        val schedule =
            scheduleRepository.findByReservationContext(
                userId = reservation.userId,
                productId = reservation.reservationSlot.product.id,
                startAt = LocalDateTime.of(reservation.visitDate, reservation.visitStartTime),
                endAt = LocalDateTime.of(reservation.visitDate, reservation.visitEndTime),
            )
        if (schedule != null) {
            scheduleRepository.delete(schedule)
        }
    }

    private fun sameHold(
        held: Reservation,
        command: CreateReservationCommand,
        pricing: ReservationPricing,
    ): Boolean =
        held.quantity == command.quantity &&
            held.userCouponId == command.userCouponId &&
            held.orderAmountOrTotal().compareTo(pricing.orderAmount) == 0 &&
            held.totalPrice.compareTo(command.totalPrice) == 0

    fun expectedTotalPrice(
        productId: Long,
        userId: Long,
        at: LocalDateTime = LocalDateTime.now(),
    ): BigDecimal = expectedSlotPrice(productId, userId, at).totalPrice

    fun expectedSlotPrice(
        productId: Long,
        userId: Long,
        at: LocalDateTime = LocalDateTime.now(),
    ): ExpectedSlotPrice = reservationPricingService.expectedSlotPrice(findProductByProductId(productId), userId, at)


    companion object {
        private const val LOCK_RETRIES: Long = 3
        private const val LOCK_RETRY_DELAY_MS: Long = 20
        private val PAYMENT_REFERENCE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMddHHmmss")

        internal fun paymentReferenceOf(
            useTossProvider: Boolean,
            reservationId: Long,
            now: LocalDateTime,
        ): String {
            val prefix = if (useTossProvider) "pay_toss_" else "pay_mock_"
            return "$prefix${now.format(PAYMENT_REFERENCE_TIME_FORMATTER)}_$reservationId"
        }
    }
}
