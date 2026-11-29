package com.sleekydz86.idolglow.wish.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.wish.WishExceptionType
import com.sleekydz86.idolglow.wish.application.dto.WishToggleResponse
import org.slf4j.LoggerFactory
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.orm.ObjectOptimisticLockingFailureException
import org.springframework.stereotype.Service

@Service
class WishToggleService(
    private val commandService: WishCommandService,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    fun toggleProduct(
        userId: Long,
        productId: Long,
    ): WishToggleResponse =
        translateConflict("product", userId, productId) { commandService.toggle(userId, productId) }

    fun toggleSlot(
        userId: Long,
        slotId: Long,
    ): WishToggleResponse = translateConflict("slot", userId, slotId) { commandService.toggleSlot(userId, slotId) }

    private fun translateConflict(
        target: String,
        userId: Long,
        targetId: Long,
        action: () -> WishToggleResponse,
    ): WishToggleResponse =
        try {
            action()
        } catch (error: DataIntegrityViolationException) {
            if (!error.isDuplicateWish()) {
                throw error
            }
            log.warn("찜 동시 요청 충돌 target={} userId={} targetId={}", target, userId, targetId, error)
            throw CustomException(WishExceptionType.CONFLICT_REQUEST)
        } catch (error: ObjectOptimisticLockingFailureException) {
            log.warn("찜 동시 해제 충돌 target={} userId={} targetId={}", target, userId, targetId, error)
            throw CustomException(WishExceptionType.CONFLICT_REQUEST)
        }

    private fun DataIntegrityViolationException.isDuplicateWish(): Boolean {
        val detail = mostSpecificCause.message.orEmpty()
        return DUPLICATE_CONSTRAINTS.any { detail.contains(it, ignoreCase = true) }
    }

    private companion object {
        val DUPLICATE_CONSTRAINTS = listOf("uk_user_product_wish", "uk_slot_wishes_user_slot")
    }
}
