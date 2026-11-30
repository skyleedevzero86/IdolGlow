package com.sleekydz86.idolglow.wish.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.wish.WishExceptionType
import com.sleekydz86.idolglow.wish.application.dto.EventInfoWishCommand
import com.sleekydz86.idolglow.wish.application.dto.WishToggleResponse
import org.slf4j.LoggerFactory
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.orm.ObjectOptimisticLockingFailureException
import org.springframework.stereotype.Service

@Service
class WishToggleService(
    private val commandService: WishCommandService,
    private val targetCommandService: WishTargetCommandService,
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

    fun toggleEventInfo(
        userId: Long,
        command: EventInfoWishCommand,
    ): WishToggleResponse =
        translateConflict("event-info", userId, "${command.source}:${command.contentId}") {
            targetCommandService.toggleEventInfo(userId, command)
        }

    fun toggleLuckyDraw(
        userId: Long,
        luckyDrawId: Long,
    ): WishToggleResponse =
        translateConflict("lucky-draw", userId, luckyDrawId) {
            targetCommandService.toggleLuckyDraw(userId, luckyDrawId)
        }

    private fun translateConflict(
        target: String,
        userId: Long,
        targetId: Any,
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
        val DUPLICATE_CONSTRAINTS =
            listOf(
                "uk_user_product_wish",
                "uk_slot_wishes_user_slot",
                "uk_event_info_wishes_user_event",
                "uk_lucky_draw_wishes_user_draw",
            )
    }
}
