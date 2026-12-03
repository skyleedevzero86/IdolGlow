package com.sleekydz86.idolglow.ops.application

import com.sleekydz86.idolglow.comment.application.port.out.ContentCommentPort
import com.sleekydz86.idolglow.comment.domain.ContentComment
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.support.ContentTargetType
import com.sleekydz86.idolglow.glowcommunity.application.port.out.GlowCommunityPostPort
import com.sleekydz86.idolglow.glowcommunity.domain.GlowCommunityPost
import com.sleekydz86.idolglow.glowcommunity.domain.GlowCommunityTag
import com.sleekydz86.idolglow.ops.domain.OpsActorKind
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import com.sleekydz86.idolglow.user.user.infrastructure.UserJpaRepository
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
import java.time.LocalDateTime
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import javax.sql.DataSource

@DisplayName("신고 콘텐츠 처리 요청 경계 PostgreSQL")
class ContentModerationEdgePostgresTest : PostgresIntegrationTest() {
    @Autowired
    private lateinit var reviewService: ContentModerationReviewService

    @Autowired
    private lateinit var opsChangeCommandService: OpsChangeCommandService

    @Autowired
    private lateinit var rules: ContentModerationRules

    @Autowired
    private lateinit var contentCommentPort: ContentCommentPort

    @Autowired
    private lateinit var glowCommunityPostPort: GlowCommunityPostPort

    @Autowired
    private lateinit var userJpaRepository: UserJpaRepository

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired
    private lateinit var dataSource: DataSource

    @AfterEach
    fun clearSecurity() {
        SecurityContextHolder.clearContext()
    }

    @ParameterizedTest(name = "대상 \"{0}\"")
    @ValueSource(strings = ["0%d", " %d", "%d ", "00%d"])
    @DisplayName("관리자 REST 요청이 같은 댓글을 다른 글자로 써도 처리 중 요청이 있으면 409 MODERATION_PENDING_EXISTS 다")
    fun nonCanonicalTargetIsTreatedAsSameComment(format: String) {
        // given
        val comment = comment()
        authenticate(user(UserRole.ADMIN))
        reviewService.propose("COMMENT", comment.id, "BLIND", "첫 제안")
        val command =
            OpsChangeCommand(
                type = COMMENT_TYPE,
                target = format.format(comment.id),
                payload = rules.payloadOf(ModerationAction.BLIND, "둘째 제안"),
                kind = OpsActorKind.USER,
                agentName = null,
            )

        // when
        val error = assertThrows(CustomException::class.java) { opsChangeCommandService.request(command) }

        // then
        assertEquals("MODERATION_PENDING_EXISTS", error.getExceptionType().errorCode)
        assertEquals(409, error.getExceptionType().httpStatusCode)
        assertEquals(1, requestsFor(comment.id).size)
    }

    @Test
    @DisplayName("관리자 REST 요청의 대상은 숫자 ID 로 정리해 저장한다")
    fun storesCanonicalTarget() {
        // given
        val comment = comment()
        authenticate(user(UserRole.ADMIN))
        val command =
            OpsChangeCommand(
                type = COMMENT_TYPE,
                target = "00${comment.id}",
                payload = rules.payloadOf(ModerationAction.BLIND, "관리자 요청"),
                kind = OpsActorKind.USER,
                agentName = null,
            )

        // when
        val saved = opsChangeCommandService.request(command)

        // then
        assertEquals(comment.id.toString(), saved.target)
        assertEquals(listOf(comment.id.toString()), requestsFor(comment.id))
    }

    @Test
    @DisplayName("적용과 새 제안이 같은 댓글에 겹쳐도 교착 없이 적용은 끝나고 제안은 409 다")
    fun applyAndProposeOnSameCommentDoNotDeadlock() {
        // given
        val comment = comment()
        val proposer = user(UserRole.ADMIN)
        val approver = user(UserRole.ADMIN)
        authenticate(proposer)
        val requestId = reviewService.propose("COMMENT", comment.id, "BLIND", "적용할 제안").requestId
        authenticate(approver)
        opsChangeCommandService.approve(requestId)
        SecurityContextHolder.clearContext()
        val pool = Executors.newFixedThreadPool(2)

        // when
        val outcomes =
            dataSource.connection.use { holder ->
                holder.autoCommit = false
                holder.prepareStatement("select id from ops_change_request where id = ? for update").use {
                    it.setLong(1, requestId)
                    it.executeQuery().close()
                }
                val applying = pool.submit(asUser(approver) { opsChangeCommandService.apply(requestId) })
                Thread.sleep(WAIT_MILLIS)
                val proposing =
                    pool.submit(asUser(proposer) { reviewService.propose("COMMENT", comment.id, "BLIND", "겹친 제안") })
                Thread.sleep(WAIT_MILLIS)
                holder.commit()
                listOf(outcome(applying), outcome(proposing))
            }
        pool.shutdown()

        // then
        assertEquals(listOf("OK", "MODERATION_ALREADY_IN_STATE"), outcomes)
        assertEquals(1, requestsFor(comment.id).size)
    }

    @Test
    @DisplayName("가린 댓글을 풀었다가 되돌리면 처음 가린 시각이 돌아온다")
    fun revertRestoresCommentBlindedAt() {
        // given
        val blindedAt = LocalDateTime.of(2026, 11, 1, 10, 20, 30)
        val comment = comment().also { it.blind(blindedAt) }.let { contentCommentPort.save(it) }
        val requestId = appliedRequest("COMMENT", comment.id, "UNBLIND")

        // when
        opsChangeCommandService.revert(requestId)

        // then
        assertEquals(blindedAt, blindedAtOf("content_comments", comment.id))
    }

    @Test
    @DisplayName("자동 가림 게시글을 풀었다가 되돌리면 처음 가린 시각이 돌아온다")
    fun revertRestoresPostBlindedAt() {
        // given
        val blindedAt = LocalDateTime.of(2026, 11, 2, 9, 8, 7)
        val post = autoBlindedPost(blindedAt)
        val requestId = appliedRequest("POST", post.id, "UNBLIND")

        // when
        opsChangeCommandService.revert(requestId)

        // then
        assertEquals(blindedAt, blindedAtOf("glow_community_posts", post.id))
    }

    @Test
    @DisplayName("거절하면 감사 기록에 거절 상태와 처리 사유가 남는다")
    fun rejectIsAudited() {
        // given
        val comment = comment()
        authenticate(user(UserRole.ADMIN))
        val requestId = reviewService.propose("COMMENT", comment.id, "BLIND", "거절될 제안").requestId
        authenticate(user(UserRole.APPROVER))

        // when
        opsChangeCommandService.reject(requestId)

        // then
        val details = auditDetails(requestId)
        assertEquals(2, details.size, details.toString())
        assertTrue(details.last().startsWith("status=REJECTED"), details.toString())
        assertTrue(details.last().contains("reason=거절될 제안"), details.toString())
        assertEquals("REJECTED", statusOf(requestId))
    }

    @Test
    @DisplayName("적용 뒤 댓글을 지우면 되돌리기는 409 MODERATION_REVERT_CONFLICT 이고 요청은 적용됨 그대로다")
    fun revertAfterDeleteIsConflict() {
        // given
        val comment = comment()
        val requestId = appliedRequest("COMMENT", comment.id, "BLIND")
        jdbcTemplate.update("update content_comments set deleted_at = now() where id = ?", comment.id)

        // when
        val error = assertThrows(CustomException::class.java) { opsChangeCommandService.revert(requestId) }

        // then
        assertEquals("MODERATION_REVERT_CONFLICT", error.getExceptionType().errorCode)
        assertEquals(409, error.getExceptionType().httpStatusCode)
        assertEquals("APPLIED", statusOf(requestId))
    }

    @ParameterizedTest(name = "종류 {0} 처리 {1}")
    @CsvSource("VIDEO,BLIND", "COMMENT,DELETE", "COMMENT,''")
    @DisplayName("모르는 대상 종류나 처리는 400 으로 거절하고 요청을 만들지 않는다")
    fun unknownTypeOrActionIsRejected(
        targetType: String,
        action: String,
    ) {
        // given
        val comment = comment()
        authenticate(user(UserRole.ADMIN))

        // when
        val error =
            assertThrows(IllegalArgumentException::class.java) {
                reviewService.propose(targetType, comment.id, action, "모르는 값")
            }

        // then
        assertTrue(error.message.orEmpty().isNotBlank())
        assertEquals(0, requestsFor(comment.id).size)
    }

    private fun appliedRequest(
        targetType: String,
        targetId: Long,
        action: String,
    ): Long {
        authenticate(user(UserRole.ADMIN))
        val requestId = reviewService.propose(targetType, targetId, action, "되돌리기 시험").requestId
        authenticate(user(UserRole.ADMIN))
        opsChangeCommandService.approve(requestId)
        opsChangeCommandService.apply(requestId)
        return requestId
    }

    private fun autoBlindedPost(blindedAt: LocalDateTime): GlowCommunityPost {
        val post =
            glowCommunityPostPort.save(
                GlowCommunityPost.create(user(UserRole.USER).id, GlowCommunityTag.TALK, "게시글 ${token()}", "게시글 본문"),
            )
        repeat(AUTO_BLIND_REPORTS) { post.addReport(blindedAt) }
        return glowCommunityPostPort.save(post)
    }

    private fun blindedAtOf(
        table: String,
        id: Long,
    ): LocalDateTime? =
        jdbcTemplate.queryForObject(
            "select blinded_at from $table where id = ?",
            LocalDateTime::class.java,
            id,
        )

    private fun asUser(
        actor: User,
        work: () -> Any,
    ): Callable<Any> =
        Callable {
            authenticate(actor)
            try {
                work()
            } finally {
                SecurityContextHolder.clearContext()
            }
        }

    private fun outcome(future: Future<Any>): String =
        runCatching { future.get(FUTURE_SECONDS, TimeUnit.SECONDS) }.fold(
            onSuccess = { "OK" },
            onFailure = { error ->
                val cause = error.cause ?: error
                (cause as? CustomException)?.getExceptionType()?.errorCode ?: cause.javaClass.simpleName
            },
        )

    private fun statusOf(requestId: Long): String =
        jdbcTemplate.queryForObject(
            "select status from ops_change_request where id = ?",
            String::class.java,
            requestId,
        )!!

    private fun auditDetails(requestId: Long): List<String> =
        jdbcTemplate.query(
            "select detail from admin_audit_logs " +
                "where target_type = 'OPS_CHANGE_REQUEST' and target_id = ? order by id",
            { rs, _ -> rs.getString("detail") },
            requestId,
        )

    private fun requestsFor(commentId: Long): List<String> =
        jdbcTemplate.queryForList(
            "select target from ops_change_request where type = ? and trim(target) ~ '^[0-9]+$' " +
                "and cast(trim(target) as bigint) = ?",
            String::class.java,
            COMMENT_TYPE,
            commentId,
        )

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
        return userJpaRepository.save(User.of("edge$token@test.com", "e$token", role))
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
        private const val WAIT_MILLIS = 500L
        private const val FUTURE_SECONDS = 20L
        private const val AUTO_BLIND_REPORTS = 3
    }
}
