package com.sleekydz86.idolglow.user.user.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.UserExceptionType
import com.sleekydz86.idolglow.payment.application.MembershipQuery
import com.sleekydz86.idolglow.productpackage.reservation.domain.ReservationRepository
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.UserAccountStatus
import com.sleekydz86.idolglow.user.user.domain.UserHeadcountLock
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import org.springframework.stereotype.Component
import java.time.LocalDate

@Component
class UserWithdrawalGuard(
    private val reservationRepository: ReservationRepository,
    private val membershipQuery: MembershipQuery,
    private val userHeadcountLock: UserHeadcountLock,
) {
    fun assertCanWithdraw(
        user: User,
        today: LocalDate = LocalDate.now(),
    ) {
        val blocker = findBlocker(user, today) ?: return
        throw CustomException(blocker)
    }

    private fun findBlocker(
        user: User,
        today: LocalDate,
    ): UserExceptionType? =
        when {
            isLastActiveAdmin(user) -> UserExceptionType.WITHDRAW_BLOCKED_LAST_ADMIN
            reservationRepository.existsUpcomingByUserId(user.id, today) ->
                UserExceptionType.WITHDRAW_BLOCKED_BY_RESERVATION
            membershipQuery.isActive(user.id) -> UserExceptionType.WITHDRAW_BLOCKED_BY_SUBSCRIPTION
            else -> null
        }

    private fun isLastActiveAdmin(user: User): Boolean {
        if (user.role != UserRole.ADMIN || user.accountStatus != UserAccountStatus.APPROVED) {
            return false
        }
        val activeAdminIds =
            userHeadcountLock.lockIdsByRoleAndAccountStatus(UserRole.ADMIN, UserAccountStatus.APPROVED)
        return user.id in activeAdminIds && activeAdminIds.size <= 1
    }
}
