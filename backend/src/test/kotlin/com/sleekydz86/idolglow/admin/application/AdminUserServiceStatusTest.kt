package com.sleekydz86.idolglow.admin.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.UserExceptionType
import com.sleekydz86.idolglow.glowcommunity.domain.CommunityCommentCounter
import com.sleekydz86.idolglow.payment.domain.BlockedAccountBilling
import com.sleekydz86.idolglow.productpackage.admin.application.AdminAuditService
import com.sleekydz86.idolglow.productpackage.product.domain.ProductAggregateCounter
import com.sleekydz86.idolglow.user.auth.domain.UserOAuthRepository
import com.sleekydz86.idolglow.user.user.application.UserWithdrawalGuard
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.UserAccountStatus
import com.sleekydz86.idolglow.user.user.domain.UserRepository
import com.sleekydz86.idolglow.user.user.domain.vo.Nickname
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

@DisplayName("관리자 회원 상태 변경")
class AdminUserServiceStatusTest {
    private val userRepository = mockk<UserRepository>()
    private val userOAuthRepository = mockk<UserOAuthRepository>()
    private val adminAuditService = mockk<AdminAuditService>(relaxed = true)
    private val guard = mockk<UserWithdrawalGuard>(relaxed = true)
    private val aggregateCounter = mockk<ProductAggregateCounter>(relaxed = true)
    private val commentCounter = mockk<CommunityCommentCounter>(relaxed = true)
    private val blockedAccountBilling = mockk<BlockedAccountBilling>(relaxed = true)
    private val service =
        AdminUserService(
            userRepository,
            userOAuthRepository,
            adminAuditService,
            guard,
            AccountStatusChangeEffects(aggregateCounter, commentCounter, blockedAccountBilling),
        )

    private fun stored(status: UserAccountStatus): User {
        val user = User(id = 9L, email = "u@test.com", nickname = Nickname.of("target"), accountStatus = status)
        every { userRepository.findById(9L) } returns user
        every { userRepository.save(any()) } answers { firstArg() }
        every { userOAuthRepository.findAllByUserId(9L) } returns emptyList()
        return user
    }

    @DisplayName("M2·R1·B6 정지로 바꾸면 USER_STATUS_UPDATE 기록에 이전 상태와 새 상태, 구독 멈춤 여부를 남긴다")
    @Test
    fun recordsFromAndTo() {
        // given
        val user = stored(UserAccountStatus.APPROVED)

        // when
        val result = service.updateUserStatus(9L, UserAccountStatus.SUSPENDED)

        // then
        assertEquals(UserAccountStatus.SUSPENDED, user.accountStatus)
        assertEquals(UserAccountStatus.SUSPENDED, result.accountStatus)
        val detail = "from=APPROVED to=SUSPENDED subscriptionPaused=false"
        verify(exactly = 1) { adminAuditService.log("USER_STATUS_UPDATE", "USER", 9L, detail) }
        verify(exactly = 1) { blockedAccountBilling.pauseAutoRenewal(9L) }
    }

    @DisplayName("S3·R3 같은 상태로 바꾸면 저장도 기록도 하지 않는다")
    @Test
    fun sameStatusWritesNothing() {
        // given
        stored(UserAccountStatus.APPROVED)

        // when
        service.updateUserStatus(9L, UserAccountStatus.APPROVED)

        // then
        verify(exactly = 0) { userRepository.save(any()) }
        verify(exactly = 0) { adminAuditService.log(any(), any(), any(), any()) }
    }

    @DisplayName("M3 표에 없는 이동은 ACCOUNT_STATUS_TRANSITION_NOT_ALLOWED 이고 기록하지 않는다")
    @Test
    fun forbiddenMoveIsRejectedWithoutAudit() {
        // given
        val user = stored(UserAccountStatus.REJECTED)

        // when
        val thrown =
            assertThrows(CustomException::class.java) { service.updateUserStatus(9L, UserAccountStatus.WITHDRAWN) }

        // then
        assertEquals(UserExceptionType.ACCOUNT_STATUS_TRANSITION_NOT_ALLOWED, thrown.getExceptionType())
        assertEquals(UserAccountStatus.REJECTED, user.accountStatus)
        verify(exactly = 0) { adminAuditService.log(any(), any(), any(), any()) }
        verify(exactly = 0) { guard.assertCanWithdraw(any(), any()) }
    }

    @DisplayName("M1 탈퇴로 바꿀 때 탈퇴 조건에 걸리면 그 오류로 거절하고 상태는 그대로다")
    @Test
    fun withdrawGuardAppliesToAdminChange() {
        // given
        val user = stored(UserAccountStatus.APPROVED)
        every { guard.assertCanWithdraw(user, any()) } throws
            CustomException(UserExceptionType.WITHDRAW_BLOCKED_BY_RESERVATION)

        // when
        val thrown =
            assertThrows(CustomException::class.java) { service.updateUserStatus(9L, UserAccountStatus.WITHDRAWN) }

        // then
        assertEquals(UserExceptionType.WITHDRAW_BLOCKED_BY_RESERVATION, thrown.getExceptionType())
        assertEquals(UserAccountStatus.APPROVED, user.accountStatus)
        verify(exactly = 0) { adminAuditService.log(any(), any(), any(), any()) }
    }

    @DisplayName("M1 정지로 바꿀 때는 탈퇴 조건을 검사하지 않는다")
    @Test
    fun guardIsOnlyForWithdrawal() {
        // given
        stored(UserAccountStatus.APPROVED)

        // when
        service.updateUserStatus(9L, UserAccountStatus.SUSPENDED)

        // then
        verify(exactly = 0) { guard.assertCanWithdraw(any(), any()) }
    }

    @DisplayName("V7 탈퇴로 가거나 탈퇴에서 벗어나는 변경은 그 회원의 리뷰 집계를 다시 세고 그 밖의 변경은 세지 않는다")
    @ParameterizedTest(name = "{0} → {1} 다시 세기 {2}회")
    @CsvSource(
        "APPROVED,WITHDRAWN,1",
        "WITHDRAWN,APPROVED,1",
        "WITHDRAWN,SUSPENDED,1",
        "APPROVED,SUSPENDED,0",
        "SUSPENDED,APPROVED,0",
    )
    fun recountsOnlyAroundWithdrawn(
        from: UserAccountStatus,
        to: UserAccountStatus,
        times: Int,
    ) {
        // given
        stored(from)

        // when
        service.updateUserStatus(9L, to)

        // then
        verify(exactly = times) { aggregateCounter.recountReviewsOfAuthor(9L) }
        verify(exactly = times) { commentCounter.recountCommentsOfAuthor(9L) }
    }
}
