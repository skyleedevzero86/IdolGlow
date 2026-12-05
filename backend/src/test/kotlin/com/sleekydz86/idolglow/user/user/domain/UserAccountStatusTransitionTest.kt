package com.sleekydz86.idolglow.user.user.domain

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.UserExceptionType
import com.sleekydz86.idolglow.user.user.domain.vo.Nickname
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.EnumSource

@DisplayName("회원 상태 이동 규칙")
class UserAccountStatusTransitionTest {
    private fun userIn(status: UserAccountStatus) =
        User(email = "t@test.com", nickname = Nickname.of("tester"), accountStatus = status)

    @DisplayName("S2 표에 있는 이동은 상태를 바꾼다")
    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource(
        "PENDING,APPROVED",
        "PENDING,REJECTED",
        "APPROVED,REJECTED",
        "APPROVED,SUSPENDED",
        "APPROVED,WITHDRAWN",
        "REJECTED,APPROVED",
        "SUSPENDED,APPROVED",
        "WITHDRAWN,APPROVED",
        "WITHDRAWN,SUSPENDED",
    )
    fun allowedMoveChangesStatus(
        from: UserAccountStatus,
        to: UserAccountStatus,
    ) {
        // given
        val user = userIn(from)

        // when
        user.moveAccountStatus(to)

        // then
        assertEquals(to, user.accountStatus)
    }

    @DisplayName("S2 표에 없는 이동은 ACCOUNT_STATUS_TRANSITION_NOT_ALLOWED 로 거절하고 상태를 그대로 둔다")
    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource(
        "PENDING,SUSPENDED",
        "PENDING,WITHDRAWN",
        "APPROVED,PENDING",
        "REJECTED,PENDING",
        "REJECTED,SUSPENDED",
        "REJECTED,WITHDRAWN",
        "SUSPENDED,PENDING",
        "SUSPENDED,REJECTED",
        "SUSPENDED,WITHDRAWN",
        "WITHDRAWN,PENDING",
        "WITHDRAWN,REJECTED",
    )
    fun forbiddenMoveIsRejected(
        from: UserAccountStatus,
        to: UserAccountStatus,
    ) {
        // given
        val user = userIn(from)

        // when
        val thrown = assertThrows(CustomException::class.java) { user.moveAccountStatus(to) }

        // then
        assertEquals(UserExceptionType.ACCOUNT_STATUS_TRANSITION_NOT_ALLOWED, thrown.getExceptionType())
        assertEquals(from, user.accountStatus)
    }

    @DisplayName("S3 같은 상태로 바꾸는 요청은 거절하지 않고 상태를 그대로 둔다")
    @ParameterizedTest
    @EnumSource(UserAccountStatus::class)
    fun sameStatusIsNoOp(status: UserAccountStatus) {
        // given
        val user = userIn(status)

        // when
        user.moveAccountStatus(status)

        // then
        assertEquals(status, user.accountStatus)
    }

    @DisplayName("N1 거절·정지·탈퇴만 로그인을 막는다")
    @Test
    fun onlyBlockedStatusesBlockLogin() {
        // given
        val statuses = UserAccountStatus.entries

        // when
        val blocked = statuses.filter { it.blocksLogin() }

        // then
        assertEquals(
            listOf(UserAccountStatus.REJECTED, UserAccountStatus.SUSPENDED, UserAccountStatus.WITHDRAWN),
            blocked,
        )
    }
}
