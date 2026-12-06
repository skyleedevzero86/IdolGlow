package com.sleekydz86.idolglow.user.user.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.vo.Nickname
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import com.sleekydz86.idolglow.user.user.infrastructure.UserJpaRepository
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.RepeatedTest
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@DisplayName("관리자 둘이 동시에 탈퇴")
class AdminConcurrentWithdrawPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var userWithdrawalService: UserWithdrawalService

    @Autowired private lateinit var userJpaRepository: UserJpaRepository

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    private var parked: List<Long> = emptyList()
    private var mine: List<Long> = emptyList()

    @BeforeEach
    fun parkOtherAdmins() {
        parked =
            jdbcTemplate.queryForList(
                "select id from users where role = 'ADMIN' and account_status = 'APPROVED'",
                Long::class.java,
            )
        parked.forEach { jdbcTemplate.update("update users set account_status = 'SUSPENDED' where id = ?", it) }
    }

    @AfterEach
    fun restoreOtherAdmins() {
        mine.forEach { jdbcTemplate.update("update users set role = 'USER' where id = ?", it) }
        parked.forEach { jdbcTemplate.update("update users set account_status = 'APPROVED' where id = ?", it) }
    }

    @DisplayName("W10 사용 상태 관리자가 둘뿐일 때 둘이 동시에 탈퇴하면 하나만 탈퇴하고 다른 하나는 WITHDRAW_BLOCKED_LAST_ADMIN 이다")
    @RepeatedTest(ROUNDS)
    fun onlyOneOfTwoAdminsWithdraws() {
        // given
        val admins = listOf(admin(), admin())
        mine = admins.map { it.id }
        val barrier = CyclicBarrier(admins.size)
        val pool = Executors.newFixedThreadPool(admins.size)

        // when
        val outcomes =
            pool
                .invokeAll(admins.map { Callable { withdrawTogether(barrier, it.id) } })
                .map { it.get(WAIT_SECONDS, TimeUnit.SECONDS) }
        pool.shutdown()

        // then
        assertEquals(listOf("WITHDRAWN", "WITHDRAW_BLOCKED_LAST_ADMIN"), outcomes.sorted())
        assertEquals(1, activeAdminCount())
    }

    @DisplayName("W11 관리자가 둘일 때 같은 관리자의 탈퇴가 동시에 두 번 오면 둘 다 탈퇴로 끝나고 남은 관리자는 그대로다")
    @RepeatedTest(ROUNDS)
    fun sameAdminWithdrawnTwiceAtOnce() {
        // given
        val staying = admin()
        val leaving = admin()
        mine = listOf(staying.id, leaving.id)
        val barrier = CyclicBarrier(2)
        val pool = Executors.newFixedThreadPool(2)

        // when
        val outcomes =
            pool
                .invokeAll(List(2) { Callable { withdrawTogether(barrier, leaving.id) } })
                .map { it.get(WAIT_SECONDS, TimeUnit.SECONDS) }
        pool.shutdown()

        // then
        assertEquals(listOf("WITHDRAWN", "WITHDRAWN"), outcomes)
        assertEquals(1, activeAdminCount())
        assertEquals(
            "WITHDRAWN",
            jdbcTemplate.queryForObject(
                "select account_status from users where id = ?",
                String::class.java,
                leaving.id,
            ),
        )
    }

    private fun withdrawTogether(
        barrier: CyclicBarrier,
        userId: Long,
    ): String {
        barrier.await(WAIT_SECONDS, TimeUnit.SECONDS)
        return try {
            userWithdrawalService.withdraw(userId)
            "WITHDRAWN"
        } catch (blocked: CustomException) {
            blocked.getExceptionType().errorCode
        }
    }

    private fun activeAdminCount(): Int =
        jdbcTemplate.queryForObject(
            "select count(*) from users where role = 'ADMIN' and account_status = 'APPROVED'",
            Int::class.java,
        )!!

    private fun admin(): User {
        val token =
            UUID
                .randomUUID()
                .toString()
                .replace("-", "")
                .take(TOKEN_LENGTH)
        return userJpaRepository.saveAndFlush(
            User(email = "ca$token@test.com", nickname = Nickname.of("c$token"), role = UserRole.ADMIN),
        )
    }

    companion object {
        private const val ROUNDS = 6
        private const val WAIT_SECONDS = 20L
        private const val TOKEN_LENGTH = 9
    }
}
