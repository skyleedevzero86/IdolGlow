package com.sleekydz86.idolglow.user.user.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.auth.AuthExceptionType
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.UserAccountStatus
import com.sleekydz86.idolglow.user.user.domain.UserRepository
import com.sleekydz86.idolglow.user.user.domain.vo.Nickname
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.EnumSource

@DisplayName("계정 상태 다시 확인")
class ActiveAccountGuardTest {
    private val userRepository = mockk<UserRepository>()
    private val guard = ActiveAccountGuard(userRepository)

    @DisplayName("승인 대기와 사용 상태 계정은 통과한다")
    @ParameterizedTest(name = "{0}")
    @EnumSource(value = UserAccountStatus::class, names = ["PENDING", "APPROVED"])
    fun allowedStatusesPass(accountStatus: UserAccountStatus) {
        // given
        every { userRepository.findById(USER_ID) } returns member(accountStatus)

        // when
        val call = { guard.assertActive(USER_ID) }

        // then
        assertDoesNotThrow(call)
    }

    @DisplayName("탈퇴·정지·거절 계정은 그 상태의 오류로 거절한다")
    @ParameterizedTest(name = "{0}")
    @CsvSource("WITHDRAWN,ACCOUNT_WITHDRAWN", "SUSPENDED,ACCOUNT_SUSPENDED", "REJECTED,ACCOUNT_REJECTED")
    fun blockedStatusesAreRejected(
        accountStatus: UserAccountStatus,
        errorCode: String,
    ) {
        // given
        every { userRepository.findById(USER_ID) } returns member(accountStatus)

        // when
        val thrown = assertThrows(CustomException::class.java) { guard.assertActive(USER_ID) }

        // then
        assertEquals(errorCode, thrown.getExceptionType().errorCode)
    }

    @DisplayName("없는 회원 번호는 USER_NOT_FOUND 로 거절한다")
    @Test
    fun missingMemberIsRejected() {
        // given
        every { userRepository.findById(USER_ID) } returns null

        // when
        val thrown = assertThrows(CustomException::class.java) { guard.assertActive(USER_ID) }

        // then
        assertEquals(AuthExceptionType.USER_NOT_FOUND, thrown.getExceptionType())
    }

    private fun member(accountStatus: UserAccountStatus) =
        User(email = "guard@test.com", nickname = Nickname.of("guard1"), accountStatus = accountStatus)

    companion object {
        private const val USER_ID = 7L
    }
}
