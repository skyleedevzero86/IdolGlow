package com.sleekydz86.idolglow.user.user.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.UserExceptionType
import com.sleekydz86.idolglow.glowcommunity.domain.CommunityCommentCounter
import com.sleekydz86.idolglow.payment.application.MembershipQuery
import com.sleekydz86.idolglow.productpackage.product.domain.ProductAggregateCounter
import com.sleekydz86.idolglow.productpackage.reservation.domain.ReservationRepository
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.UserAccountStatus
import com.sleekydz86.idolglow.user.user.domain.UserHeadcountLock
import com.sleekydz86.idolglow.user.user.domain.UserRepository
import com.sleekydz86.idolglow.user.user.domain.vo.Nickname
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

@DisplayName("회원 탈퇴 조건과 본인 탈퇴")
class UserWithdrawalTest {
    private val userRepository = mockk<UserRepository>()
    private val reservationRepository = mockk<ReservationRepository>()
    private val membershipQuery = mockk<MembershipQuery>()
    private val headcountLock = mockk<UserHeadcountLock>()
    private val guard = UserWithdrawalGuard(reservationRepository, membershipQuery, headcountLock)
    private val aggregateCounter = mockk<ProductAggregateCounter>(relaxed = true)
    private val commentCounter = mockk<CommunityCommentCounter>(relaxed = true)
    private val service = UserWithdrawalService(userRepository, guard, aggregateCounter, commentCounter)

    private fun member(
        role: UserRole = UserRole.USER,
        status: UserAccountStatus = UserAccountStatus.APPROVED,
    ) = User(id = 7L, email = "m@test.com", nickname = Nickname.of("member"), role = role, accountStatus = status)

    private fun activeAdmins(count: Int) {
        every {
            headcountLock.lockIdsByRoleAndAccountStatus(UserRole.ADMIN, UserAccountStatus.APPROVED)
        } returns List(count) { 7L + it }
    }

    private fun nothingBlocks() {
        activeAdmins(2)
        every { reservationRepository.existsUpcomingByUserId(7L, any()) } returns false
        every { membershipQuery.isActive(7L, any()) } returns false
        every { userRepository.save(any()) } answers { firstArg() }
    }

    @DisplayName("W2 조건에 걸리지 않으면 상태가 WITHDRAWN 으로 바뀐다")
    @Test
    fun withdrawsWhenNothingBlocks() {
        // given
        val user = member()
        nothingBlocks()
        every { userRepository.findById(7L) } returns user

        // when
        service.withdraw(7L)

        // then
        assertEquals(UserAccountStatus.WITHDRAWN, user.accountStatus)
        verify(exactly = 1) { userRepository.save(user) }
        verify(exactly = 1) { aggregateCounter.recountReviewsOfAuthor(7L) }
        verify(exactly = 1) { commentCounter.recountCommentsOfAuthor(7L) }
    }

    @DisplayName("W7·G1 앞으로 이용할 예약이 있으면 WITHDRAW_BLOCKED_BY_RESERVATION 이고 상태는 그대로다")
    @Test
    fun upcomingReservationBlocks() {
        // given
        val user = member()
        nothingBlocks()
        every { reservationRepository.existsUpcomingByUserId(7L, any()) } returns true
        every { userRepository.findById(7L) } returns user

        // when
        val thrown = assertThrows(CustomException::class.java) { service.withdraw(7L) }

        // then
        assertEquals(UserExceptionType.WITHDRAW_BLOCKED_BY_RESERVATION, thrown.getExceptionType())
        assertEquals(UserAccountStatus.APPROVED, user.accountStatus)
        verify(exactly = 0) { userRepository.save(any()) }
    }

    @DisplayName("W8·G2 살아 있는 이용권이 있으면 WITHDRAW_BLOCKED_BY_SUBSCRIPTION 이고 상태는 그대로다")
    @Test
    fun liveSubscriptionBlocks() {
        // given
        val user = member()
        nothingBlocks()
        every { membershipQuery.isActive(7L, any()) } returns true
        every { userRepository.findById(7L) } returns user

        // when
        val thrown = assertThrows(CustomException::class.java) { service.withdraw(7L) }

        // then
        assertEquals(UserExceptionType.WITHDRAW_BLOCKED_BY_SUBSCRIPTION, thrown.getExceptionType())
        assertEquals(UserAccountStatus.APPROVED, user.accountStatus)
    }

    @DisplayName("W10·G3 사용 상태 관리자가 한 명뿐이면 그 관리자는 WITHDRAW_BLOCKED_LAST_ADMIN 이다")
    @Test
    fun lastAdminBlocks() {
        // given
        val admin = member(role = UserRole.ADMIN)
        nothingBlocks()
        activeAdmins(1)
        every { userRepository.findById(7L) } returns admin

        // when
        val thrown = assertThrows(CustomException::class.java) { service.withdraw(7L) }

        // then
        assertEquals(UserExceptionType.WITHDRAW_BLOCKED_LAST_ADMIN, thrown.getExceptionType())
        assertEquals(UserAccountStatus.APPROVED, admin.accountStatus)
    }

    @DisplayName("G3 관리자가 한 명뿐이어도 일반 회원의 탈퇴는 막지 않는다")
    @Test
    fun lastAdminRuleDoesNotApplyToMembers() {
        // given
        val user = member()
        nothingBlocks()
        activeAdmins(1)
        every { userRepository.findById(7L) } returns user

        // when
        service.withdraw(7L)

        // then
        assertEquals(UserAccountStatus.WITHDRAWN, user.accountStatus)
    }

    @DisplayName("G4 마지막 관리자·예약·이용권에 모두 걸리면 마지막 관리자 오류가 먼저다")
    @Test
    fun lastAdminIsCheckedFirst() {
        // given
        val admin = member(role = UserRole.ADMIN)
        activeAdmins(1)
        every { reservationRepository.existsUpcomingByUserId(7L, any()) } returns true
        every { membershipQuery.isActive(7L, any()) } returns true

        // when
        val thrown = assertThrows(CustomException::class.java) { guard.assertCanWithdraw(admin) }

        // then
        assertEquals(UserExceptionType.WITHDRAW_BLOCKED_LAST_ADMIN, thrown.getExceptionType())
    }

    @DisplayName("G4 예약과 이용권에 함께 걸리면 예약 오류가 먼저다")
    @Test
    fun reservationIsCheckedBeforeSubscription() {
        // given
        val user = member()
        nothingBlocks()
        every { reservationRepository.existsUpcomingByUserId(7L, any()) } returns true
        every { membershipQuery.isActive(7L, any()) } returns true

        // when
        val thrown = assertThrows(CustomException::class.java) { guard.assertCanWithdraw(user) }

        // then
        assertEquals(UserExceptionType.WITHDRAW_BLOCKED_BY_RESERVATION, thrown.getExceptionType())
    }

    @DisplayName("W9 이미 탈퇴한 회원이 다시 요청하면 검사도 저장도 하지 않고 끝난다")
    @Test
    fun repeatedWithdrawIsNoOp() {
        // given
        val user = member(status = UserAccountStatus.WITHDRAWN)
        every { userRepository.findById(7L) } returns user

        // when
        service.withdraw(7L)

        // then
        assertEquals(UserAccountStatus.WITHDRAWN, user.accountStatus)
        verify(exactly = 0) { userRepository.save(any()) }
        verify(exactly = 0) { reservationRepository.existsUpcomingByUserId(any(), any()) }
    }

    @DisplayName("S5 정지 상태 회원의 본인 탈퇴는 ACCOUNT_STATUS_TRANSITION_NOT_ALLOWED 다")
    @Test
    fun suspendedMemberCannotWithdraw() {
        // given
        val user = member(status = UserAccountStatus.SUSPENDED)
        nothingBlocks()
        every { userRepository.findById(7L) } returns user

        // when
        val thrown = assertThrows(CustomException::class.java) { service.withdraw(7L) }

        // then
        assertEquals(UserExceptionType.ACCOUNT_STATUS_TRANSITION_NOT_ALLOWED, thrown.getExceptionType())
        assertEquals(UserAccountStatus.SUSPENDED, user.accountStatus)
    }

    @DisplayName("S5 정지 상태 회원은 남은 예약이 있어도 예약 오류가 아니라 ACCOUNT_STATUS_TRANSITION_NOT_ALLOWED 다")
    @Test
    fun transitionIsCheckedBeforeWithdrawConditions() {
        // given
        val user = member(status = UserAccountStatus.SUSPENDED)
        nothingBlocks()
        every { reservationRepository.existsUpcomingByUserId(7L, any()) } returns true
        every { userRepository.findById(7L) } returns user

        // when
        val thrown = assertThrows(CustomException::class.java) { service.withdraw(7L) }

        // then
        assertEquals(UserExceptionType.ACCOUNT_STATUS_TRANSITION_NOT_ALLOWED, thrown.getExceptionType())
        assertEquals(UserAccountStatus.SUSPENDED, user.accountStatus)
    }

    @DisplayName("V7 G6 조건에 걸려 탈퇴가 거절되면 리뷰 집계를 다시 세지 않는다")
    @Test
    fun blockedWithdrawalDoesNotRecount() {
        // given
        nothingBlocks()
        every { reservationRepository.existsUpcomingByUserId(7L, any()) } returns true
        every { userRepository.findById(7L) } returns member()

        // when
        assertThrows(CustomException::class.java) { service.withdraw(7L) }

        // then
        verify(exactly = 0) { aggregateCounter.recountReviewsOfAuthor(any()) }
        verify(exactly = 0) { commentCounter.recountCommentsOfAuthor(any()) }
    }
}
