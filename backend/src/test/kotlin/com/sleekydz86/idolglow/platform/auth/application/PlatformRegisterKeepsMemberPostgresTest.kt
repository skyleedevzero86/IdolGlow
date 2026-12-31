package com.sleekydz86.idolglow.platform.auth.application

import com.sleekydz86.idolglow.platform.auth.application.dto.UserRegistrationRequest
import com.sleekydz86.idolglow.platform.user.domain.PlatformUser
import com.sleekydz86.idolglow.platform.user.domain.PlatformUserStatus
import com.sleekydz86.idolglow.platform.user.domain.exception.UserAlreadyExistsException
import com.sleekydz86.idolglow.platform.user.port.PlatformUserAccountPort
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.UserAccountStatus
import com.sleekydz86.idolglow.user.user.domain.UserRepository
import com.sleekydz86.idolglow.user.user.domain.vo.Nickname
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.test.context.TestPropertySource
import tools.jackson.databind.ObjectMapper
import java.util.UUID

@DisplayName("플랫폼 회원가입은 기존 회원을 바꾸지 않는다 PostgreSQL")
@TestPropertySource(properties = ["platform.auth.enabled=true"])
class PlatformRegisterKeepsMemberPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var authenticationService: AuthenticationService

    @Autowired private lateinit var userAccountPort: PlatformUserAccountPort

    @Autowired private lateinit var userRepository: UserRepository

    @Autowired private lateinit var passwordEncoder: PasswordEncoder

    @DisplayName("대소문자만 다른 이메일로 가입하면 거부하고 정지 회원의 비밀번호와 상태와 닉네임이 그대로다")
    @Test
    fun differentCaseEmailIsRejected() {
        // given
        val suffix = suffix()
        val member = persist("kp$suffix", UserAccountStatus.SUSPENDED)

        // when
        assertThrows(UserAlreadyExistsException::class.java) {
            authenticationService.register(request(" ${member.email.uppercase()} ", "at$suffix"))
        }

        // then
        val after = userRepository.findById(member.id)!!
        assertEquals(member.passwordHash, after.passwordHash)
        assertEquals(UserAccountStatus.SUSPENDED, after.accountStatus)
        assertEquals("kp$suffix", after.nickname.value)
    }

    @DisplayName("번호 없는 새 회원을 기존 이메일로 저장하면 거부하고 기존 회원의 비밀번호와 상태가 그대로다")
    @Test
    fun savingNewMemberDoesNotOverwrite() {
        // given
        val suffix = suffix()
        val member = persist("sv$suffix", UserAccountStatus.SUSPENDED)
        val newcomer =
            PlatformUser(
                username = "ov$suffix",
                password = "overwritten-hash",
                nickname = "ov$suffix",
                email = member.email,
                status = PlatformUserStatus.APPROVED,
            )

        // when
        assertThrows(UserAlreadyExistsException::class.java) { userAccountPort.save(newcomer) }

        // then
        val after = userRepository.findById(member.id)!!
        assertEquals(member.passwordHash, after.passwordHash)
        assertEquals(UserAccountStatus.SUSPENDED, after.accountStatus)
        assertEquals("sv$suffix", after.nickname.value)
    }

    @DisplayName("새 이메일로 가입하면 소문자로 저장하고 응답에 비밀번호 해시가 없다")
    @Test
    fun responseHasNoPasswordHash() {
        // given
        val suffix = suffix()

        // when
        val registered = authenticationService.register(request("NEW$suffix@Test.com", "nw$suffix"))

        // then
        val saved = userRepository.findByEmail("new$suffix@test.com")!!
        val json = ObjectMapper().writeValueAsString(registered)
        assertEquals(true, passwordEncoder.matches(PASSWORD, saved.passwordHash))
        assertEquals("{\"email\":\"new$suffix@test.com\",\"role\":\"USER\"}", json)
    }

    private fun request(
        email: String,
        username: String,
    ) = UserRegistrationRequest(email = email, password = PASSWORD, username = username)

    private fun persist(
        name: String,
        status: UserAccountStatus,
    ): User =
        userRepository.save(
            User(
                email = "$name@test.com",
                nickname = Nickname.of(name),
                passwordHash = passwordEncoder.encode("Original!1357"),
                accountStatus = status,
            ),
        )

    private fun suffix(): String =
        UUID
            .randomUUID()
            .toString()
            .take(SUFFIX_LENGTH)

    companion object {
        private const val SUFFIX_LENGTH = 7
        private const val PASSWORD = "ValidPass!2468"
    }
}
