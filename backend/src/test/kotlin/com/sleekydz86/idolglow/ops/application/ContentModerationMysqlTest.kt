package com.sleekydz86.idolglow.ops.application

import com.sleekydz86.idolglow.comment.application.port.out.ContentCommentPort
import com.sleekydz86.idolglow.comment.domain.ContentComment
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.support.ContentTargetType
import com.sleekydz86.idolglow.support.MysqlIntegrationTest
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import com.sleekydz86.idolglow.user.user.infrastructure.UserJpaRepository
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@DisplayName("신고 콘텐츠 처리 제안 동시성 MySQL")
class ContentModerationMysqlTest : MysqlIntegrationTest() {
    @Autowired
    private lateinit var reviewService: ContentModerationReviewService

    @Autowired
    private lateinit var contentCommentPort: ContentCommentPort

    @Autowired
    private lateinit var userJpaRepository: UserJpaRepository

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    @AfterEach
    fun clearSecurity() {
        SecurityContextHolder.clearContext()
    }

    @Test
    @DisplayName("MySQL 에서 같은 댓글에 제안이 동시에 10개 와도 요청은 하나고 나머지는 409 MODERATION_PENDING_EXISTS 다")
    fun sameCommentConcurrentProposals() {
        // given
        val admin = user(UserRole.ADMIN)
        val comment = comment()

        // when
        val outcomes = proposeAtOnce(admin, List(CONCURRENT) { comment.id })

        // then
        assertEquals(1, outcomes.count { it == "OK" }, outcomes.toString())
        assertEquals(CONCURRENT - 1, outcomes.count { it == "MODERATION_PENDING_EXISTS" }, outcomes.toString())
        assertEquals(1, requestCount(comment.id))
    }

    @Test
    @DisplayName("MySQL 에서 서로 다른 댓글 10개에 동시에 제안하면 모두 요청이 만들어진다")
    fun differentCommentsConcurrentProposals() {
        // given
        val admin = user(UserRole.ADMIN)
        val comments = List(CONCURRENT) { comment() }

        // when
        val outcomes = proposeAtOnce(admin, comments.map { it.id })

        // then
        assertEquals(List(CONCURRENT) { "OK" }, outcomes)
        assertEquals(List(CONCURRENT) { 1 }, comments.map { requestCount(it.id) })
    }

    private fun proposeAtOnce(
        actor: User,
        commentIds: List<Long>,
    ): List<String> {
        val pool = Executors.newFixedThreadPool(commentIds.size)
        val ready = CountDownLatch(commentIds.size)
        val start = CountDownLatch(1)
        val futures =
            commentIds.mapIndexed { index, commentId ->
                pool.submit<String> {
                    authenticate(actor)
                    ready.countDown()
                    start.await(WAIT_SECONDS, TimeUnit.SECONDS)
                    runCatching { reviewService.propose("COMMENT", commentId, "BLIND", "동시 제안 $index") }
                        .fold(onSuccess = { "OK" }, onFailure = ::outcomeOf)
                        .also { SecurityContextHolder.clearContext() }
                }
            }
        ready.await(WAIT_SECONDS, TimeUnit.SECONDS)
        start.countDown()
        val outcomes = futures.map { it.get(WAIT_SECONDS, TimeUnit.SECONDS) }
        pool.shutdown()
        return outcomes
    }

    private fun outcomeOf(error: Throwable): String =
        (error as? CustomException)?.getExceptionType()?.errorCode ?: error.javaClass.simpleName

    private fun requestCount(commentId: Long): Int =
        jdbcTemplate.queryForObject(
            "select count(*) from ops_change_request where type = ? and target = ?",
            Int::class.java,
            COMMENT_TYPE,
            commentId.toString(),
        )!!

    private fun comment(): ContentComment =
        contentCommentPort.save(
            ContentComment.create(
                user(UserRole.USER).id,
                ContentTargetType.ARTICLE,
                "article-${token()}",
                "기사 제목",
                null,
                "신고된 댓글",
            ),
        )

    private fun user(role: UserRole): User {
        val token = token()
        return userJpaRepository.save(User.of("mym$token@test.com", "y$token", role))
    }

    private fun token(): String =
        UUID
            .randomUUID()
            .toString()
            .replace("-", "")
            .take(8)

    private fun authenticate(actor: User) {
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken(
                actor.id.toString(),
                "",
                listOf(SimpleGrantedAuthority("ROLE_${actor.role.name}")),
            )
    }

    companion object {
        private const val COMMENT_TYPE = "CONTENT_COMMENT_MODERATION"
        private const val CONCURRENT = 10
        private const val WAIT_SECONDS = 30L
    }
}
