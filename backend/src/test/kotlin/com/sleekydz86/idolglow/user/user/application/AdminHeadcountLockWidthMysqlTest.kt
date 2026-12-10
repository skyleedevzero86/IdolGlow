package com.sleekydz86.idolglow.user.user.application

import com.sleekydz86.idolglow.support.MysqlIntegrationTest
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.UserAccountStatus
import com.sleekydz86.idolglow.user.user.domain.UserHeadcountLock
import com.sleekydz86.idolglow.user.user.domain.vo.Nickname
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import com.sleekydz86.idolglow.user.user.infrastructure.UserJpaRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.support.TransactionTemplate
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@DisplayName("관리자 수 잠금의 범위 MySQL")
class AdminHeadcountLockWidthMysqlTest : MysqlIntegrationTest() {
    @Autowired private lateinit var userHeadcountLock: UserHeadcountLock

    @Autowired private lateinit var userJpaRepository: UserJpaRepository

    @Autowired private lateinit var transactionTemplate: TransactionTemplate

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @DisplayName("W12 관리자 행을 잠근 동안에도 일반 회원 행은 바로 고칠 수 있다")
    @Test
    fun memberRowStaysWritableWhileAdminsAreLocked() {
        // given
        val admin = user(UserRole.ADMIN)
        val member = user(UserRole.USER)
        val locked = CountDownLatch(1)
        val release = CountDownLatch(1)
        val pool = Executors.newSingleThreadExecutor()
        val holder =
            pool.submit<List<Long>> {
                transactionTemplate.execute {
                    val ids =
                        userHeadcountLock.lockIdsByRoleAndAccountStatus(
                            UserRole.ADMIN,
                            UserAccountStatus.APPROVED,
                        )
                    locked.countDown()
                    release.await(WAIT_SECONDS, TimeUnit.SECONDS)
                    ids
                }
            }
        val entered = locked.await(WAIT_SECONDS, TimeUnit.SECONDS)

        // when
        val updated =
            runCatching {
                transactionTemplate.execute {
                    jdbcTemplate.execute("SET SESSION innodb_lock_wait_timeout = $LOCK_WAIT_SECONDS")
                    jdbcTemplate.update("update users set login_fail_count = 1 where id = ?", member.id)
                }
            }
        release.countDown()
        val lockedIds = holder.get(WAIT_SECONDS, TimeUnit.SECONDS)
        pool.shutdown()

        // then
        assertTrue(entered)
        assertTrue(admin.id in lockedIds)
        assertEquals(Result.success(1), updated)
    }

    private fun user(role: UserRole): User {
        val token =
            UUID
                .randomUUID()
                .toString()
                .replace("-", "")
                .take(TOKEN_LENGTH)
        return userJpaRepository.saveAndFlush(
            User(email = "lw$token@test.com", nickname = Nickname.of("l$token"), role = role),
        )
    }

    companion object {
        private const val WAIT_SECONDS = 20L
        private const val LOCK_WAIT_SECONDS = 2
        private const val TOKEN_LENGTH = 9
    }
}
