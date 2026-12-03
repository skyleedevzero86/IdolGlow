package com.sleekydz86.idolglow.ops.application

import com.sleekydz86.idolglow.comment.application.port.`in`.CommentModerationUseCase
import com.sleekydz86.idolglow.comment.application.port.out.CommentReportPort
import com.sleekydz86.idolglow.comment.application.port.out.ContentCommentPort
import com.sleekydz86.idolglow.comment.domain.CommentReport
import com.sleekydz86.idolglow.comment.domain.ContentComment
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.support.ContentTargetType
import com.sleekydz86.idolglow.glowcommunity.application.port.out.GlowCommunityPostPort
import com.sleekydz86.idolglow.glowcommunity.domain.GlowCommunityPost
import com.sleekydz86.idolglow.glowcommunity.domain.GlowCommunityTag
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import com.sleekydz86.idolglow.user.user.infrastructure.UserJpaRepository
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
import tools.jackson.databind.ObjectMapper
import java.time.LocalDateTime
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@DisplayName("신고 콘텐츠 AI 처리 제안 PostgreSQL")
class ContentModerationPostgresTest : PostgresIntegrationTest() {
    @Autowired
    private lateinit var reviewService: ContentModerationReviewService

    @Autowired
    private lateinit var opsChangeCommandService: OpsChangeCommandService

    @Autowired
    private lateinit var contentCommentPort: ContentCommentPort

    @Autowired
    private lateinit var commentReportPort: CommentReportPort

    @Autowired
    private lateinit var commentModerationUseCase: CommentModerationUseCase

    @Autowired
    private lateinit var glowCommunityPostPort: GlowCommunityPostPort

    @Autowired
    private lateinit var userJpaRepository: UserJpaRepository

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired
    private lateinit var objectMapper: ObjectMapper

    @AfterEach
    fun clearSecurity() {
        SecurityContextHolder.clearContext()
    }

    @Test
    @DisplayName("제안은 요청만 만들고 댓글 가림 상태는 바꾸지 않는다")
    fun proposalOnlyCreatesRequest() {
        // given
        val admin = user(UserRole.ADMIN)
        val comment = reportedComment(reports = 1)
        authenticate(admin)

        // when
        val proposal = reviewService.propose("COMMENT", comment.id, "BLIND", "  욕설이 섞인 댓글  ")

        // then
        val row = requestRow(proposal.requestId)
        assertEquals("REQUESTED", row["status"])
        assertEquals("AGENT", row["requested_by_kind"])
        assertEquals("content-moderation-agent", row["requested_by"])
        assertEquals(admin.id, (row["requested_via_user_id"] as Number).toLong())
        val payload = objectMapper.readTree(row["payload"] as String)
        assertEquals("BLIND", payload.path("action").asText(""))
        assertEquals("욕설이 섞인 댓글", payload.path("reason").asText(""))
        assertEquals(false, commentBlinded(comment.id))
    }

    @Test
    @DisplayName("일반 회원은 목록 조회와 제안을 하지 못한다")
    fun memberCannotListOrPropose() {
        // given
        val comment = reportedComment(reports = 1)
        authenticate(user(UserRole.USER))

        // when
        val listError = assertThrows(IllegalArgumentException::class.java) { reviewService.listReported() }
        val proposeError =
            assertThrows(IllegalArgumentException::class.java) {
                reviewService.propose("COMMENT", comment.id, "BLIND", "이유")
            }

        // then
        assertTrue(listError.message!!.contains("신고 콘텐츠 처리 권한이 없습니다"))
        assertTrue(proposeError.message!!.contains("신고 콘텐츠 처리 권한이 없습니다"))
        assertEquals(0, requestCount(COMMENT_TYPE, comment.id))
    }

    @Test
    @DisplayName("이미 그 상태인 댓글 제안은 409 MODERATION_ALREADY_IN_STATE 로 거절한다")
    fun alreadyInStateIsRejected() {
        // given
        val comment = reportedComment(reports = 3)
        authenticate(user(UserRole.ADMIN))

        // when
        val error = moderationError { reviewService.propose("COMMENT", comment.id, "BLIND", "이유") }

        // then
        assertEquals("MODERATION_ALREADY_IN_STATE", error.getExceptionType().errorCode)
        assertEquals(409, error.getExceptionType().httpStatusCode)
        assertEquals(0, requestCount(COMMENT_TYPE, comment.id))
    }

    @Test
    @DisplayName("처리 중 요청이 있으면 409 MODERATION_PENDING_EXISTS 로 거절한다")
    fun pendingRequestIsRejected() {
        // given
        val comment = reportedComment(reports = 1)
        authenticate(user(UserRole.ADMIN))
        reviewService.propose("COMMENT", comment.id, "BLIND", "첫 제안")

        // when
        val error = moderationError { reviewService.propose("COMMENT", comment.id, "BLIND", "둘째 제안") }

        // then
        assertEquals("MODERATION_PENDING_EXISTS", error.getExceptionType().errorCode)
        assertEquals(409, error.getExceptionType().httpStatusCode)
        assertEquals(1, requestCount(COMMENT_TYPE, comment.id))
    }

    @Test
    @DisplayName("없거나 지운 대상은 404 MODERATION_TARGET_NOT_FOUND 로 거절한다")
    fun missingOrDeletedTargetIsRejected() {
        // given
        val deleted = reportedComment(reports = 1)
        deleted.delete(LocalDateTime.now())
        contentCommentPort.save(deleted)
        authenticate(user(UserRole.ADMIN))

        // when
        val missing = moderationError { reviewService.propose("POST", Long.MAX_VALUE, "BLIND", "이유") }
        val gone = moderationError { reviewService.propose("COMMENT", deleted.id, "BLIND", "이유") }

        // then
        assertEquals("MODERATION_TARGET_NOT_FOUND", missing.getExceptionType().errorCode)
        assertEquals("MODERATION_TARGET_NOT_FOUND", gone.getExceptionType().errorCode)
        assertEquals(404, gone.getExceptionType().httpStatusCode)
        assertEquals(0, requestCount(COMMENT_TYPE, deleted.id))
    }

    @Test
    @DisplayName("이유가 501자면 요청을 만들지 않는다")
    fun tooLongReasonCreatesNothing() {
        // given
        val comment = reportedComment(reports = 1)
        authenticate(user(UserRole.ADMIN))

        // when
        val error = moderationError { reviewService.propose("COMMENT", comment.id, "BLIND", "가".repeat(501)) }

        // then
        assertEquals("MODERATION_REASON_INVALID", error.getExceptionType().errorCode)
        assertEquals(0, requestCount(COMMENT_TYPE, comment.id))
    }

    @Test
    @DisplayName("에이전트를 부른 관리자는 그 제안을 승인하지 못하고 다른 관리자는 승인한다")
    fun callerCannotApproveOwnAgentProposal() {
        // given
        val caller = user(UserRole.ADMIN)
        val other = user(UserRole.ADMIN)
        val comment = reportedComment(reports = 1)
        val requestId = propose(caller, "COMMENT", comment.id, "BLIND")

        // when
        val error = assertThrows(IllegalArgumentException::class.java) { opsChangeCommandService.approve(requestId) }
        val statusAfterSelf = requestRow(requestId)["status"]
        authenticate(other)
        opsChangeCommandService.approve(requestId)

        // then
        assertTrue(error.message!!.contains("다른 승인자가 승인해야 합니다"))
        assertEquals("REQUESTED", statusAfterSelf)
        assertEquals("APPROVED", requestRow(requestId)["status"])
    }

    @Test
    @DisplayName("승인·적용하면 댓글이 가려지고 되돌리면 원래대로 돌아오며 감사 상세에 처리 사유는 남고 본문은 없다")
    fun applyAndRevertComment() {
        // given
        val comment = reportedComment(reports = 1, body = "감사에 남으면 안 되는 본문")
        val requestId = approvedRequest("COMMENT", comment.id, "BLIND", "욕설 신고 3건 확인")

        // when
        opsChangeCommandService.apply(requestId)
        val blindedAfterApply = commentBlinded(comment.id)
        opsChangeCommandService.revert(requestId)

        // then
        assertEquals(true, blindedAfterApply)
        assertEquals(false, commentBlinded(comment.id))
        assertEquals("REVERTED", requestRow(requestId)["status"])
        val snapshot = objectMapper.readTree(requestRow(requestId)["before_snapshot"] as String)
        assertEquals(false, snapshot.path("blinded").asBoolean(true))
        val details = auditDetails(requestId)
        assertEquals(4, details.size)
        assertTrue(details.all { it.contains("action=BLIND reason=욕설 신고 3건 확인") }, details.toString())
        assertFalse(details.any { it.contains("감사에 남으면 안 되는 본문") }, details.toString())
    }

    @Test
    @DisplayName("자동 가림 게시글을 풀었다가 되돌리면 자동 가림 사유가 돌아온다")
    fun applyAndRevertAutoBlindedPost() {
        // given
        val post = reportedPost(reports = 3)
        val requestId = approvedRequest("POST", post.id, "UNBLIND", "정상 후기라 잘못 가려짐")

        // when
        opsChangeCommandService.apply(requestId)
        val afterApply = postState(post.id)
        opsChangeCommandService.revert(requestId)

        // then
        assertEquals(false to null, afterApply)
        assertEquals(true to GlowCommunityPost.AUTO_BLIND_REASON, postState(post.id))
    }

    @Test
    @DisplayName("AI 제안으로 게시글을 가리면 사유는 관리자 블라인드다")
    fun postBlindUsesAdminReason() {
        // given
        val post = reportedPost(reports = 1)
        val requestId = approvedRequest("POST", post.id, "BLIND", "광고 글")

        // when
        opsChangeCommandService.apply(requestId)

        // then
        assertEquals(true to GlowCommunityPost.ADMIN_BLIND_REASON, postState(post.id))
    }

    @Test
    @DisplayName("승인 뒤 관리자가 먼저 가리면 적용은 409 이고 요청은 승인됨 그대로라 거절할 수 있다")
    fun applyBlockedWhenStateChangedFirst() {
        // given
        val comment = reportedComment(reports = 1)
        val requestId = approvedRequest("COMMENT", comment.id, "BLIND", "이유")
        commentModerationUseCase.blind(comment.id)

        // when
        val error = moderationError { opsChangeCommandService.apply(requestId) }
        val statusAfterApply = requestRow(requestId)["status"]
        opsChangeCommandService.reject(requestId)

        // then
        assertEquals("MODERATION_ALREADY_IN_STATE", error.getExceptionType().errorCode)
        assertEquals("APPROVED", statusAfterApply)
        assertEquals("REJECTED", requestRow(requestId)["status"])
    }

    @Test
    @DisplayName("적용 뒤 상태가 바뀌면 되돌리기는 409 MODERATION_REVERT_CONFLICT 이고 아무것도 바꾸지 않는다")
    fun revertBlockedWhenStateChangedAfterApply() {
        // given
        val comment = reportedComment(reports = 1)
        val requestId = approvedRequest("COMMENT", comment.id, "BLIND", "이유")
        opsChangeCommandService.apply(requestId)
        commentModerationUseCase.unblind(comment.id)

        // when
        val error = moderationError { opsChangeCommandService.revert(requestId) }

        // then
        assertEquals("MODERATION_REVERT_CONFLICT", error.getExceptionType().errorCode)
        assertEquals(409, error.getExceptionType().httpStatusCode)
        assertEquals("APPLIED", requestRow(requestId)["status"])
        assertEquals(false, commentBlinded(comment.id))
    }

    @Test
    @DisplayName("같은 댓글에 제안이 동시에 10개 와도 요청은 하나만 생긴다")
    fun concurrentProposalsCreateOneRequest() {
        // given
        val admin = user(UserRole.ADMIN)
        val comment = reportedComment(reports = 1)
        val start = CountDownLatch(1)
        val pool = Executors.newFixedThreadPool(CONCURRENT)
        val results =
            (1..CONCURRENT).map { index ->
                pool.submit<String> {
                    start.await()
                    authenticate(admin)
                    try {
                        reviewService.propose("COMMENT", comment.id, "BLIND", "동시 제안 $index")
                        "OK"
                    } catch (error: CustomException) {
                        error.getExceptionType().errorCode
                    } finally {
                        SecurityContextHolder.clearContext()
                    }
                }
            }

        // when
        start.countDown()
        val codes = results.map { it.get(30, TimeUnit.SECONDS) }
        pool.shutdown()

        // then
        assertEquals(1, codes.count { it == "OK" })
        assertEquals(CONCURRENT - 1, codes.count { it == "MODERATION_PENDING_EXISTS" })
        assertEquals(1, requestCount(COMMENT_TYPE, comment.id))
    }

    @Test
    @DisplayName("목록은 작성자 없이 자동 가림·신고 수·최근 신고 순이고 지운 대상은 빼며 긴 본문은 자른다")
    fun listOrdersAndHidesAuthor() {
        // given
        val admin = user(UserRole.ADMIN)
        val oneReport = reportedComment(reports = 1)
        val twoReports = reportedComment(reports = 2, body = "가".repeat(2001))
        val autoBlinded = reportedComment(reports = 3)
        val deleted = reportedComment(reports = 2)
        deleted.delete(LocalDateTime.now())
        contentCommentPort.save(deleted)
        hideOtherReportedContent(setOf(oneReport.id, twoReports.id, autoBlinded.id, deleted.id))
        authenticate(admin)
        val pendingId = reviewService.propose("COMMENT", oneReport.id, "BLIND", "이유").requestId

        // when
        val views = reviewService.listReported().filter { it.targetType == "COMMENT" }
        val mine = views.filter { it.targetId in setOf(oneReport.id, twoReports.id, autoBlinded.id, deleted.id) }

        // then
        assertEquals(listOf(autoBlinded.id, twoReports.id, oneReport.id), mine.map { it.targetId })
        assertEquals(true, mine[0].autoBlinded)
        assertEquals(2000, mine[1].body.length)
        assertEquals(true, mine[1].bodyTruncated)
        assertEquals(pendingId, mine[2].openRequestId)
        assertNull(mine[0].openRequestId)
        val json = objectMapper.writeValueAsString(mine)
        assertFalse(json.contains("userId") || json.contains("author") || json.contains("nickname"))
    }

    private fun approvedRequest(
        targetType: String,
        targetId: Long,
        action: String,
        reason: String,
    ): Long {
        val requestId = propose(user(UserRole.ADMIN), targetType, targetId, action, reason)
        authenticate(user(UserRole.ADMIN))
        opsChangeCommandService.approve(requestId)
        return requestId
    }

    private fun propose(
        caller: User,
        targetType: String,
        targetId: Long,
        action: String,
        reason: String = "이유",
    ): Long {
        authenticate(caller)
        return reviewService.propose(targetType, targetId, action, reason).requestId
    }

    private fun reportedComment(
        reports: Int,
        body: String = "신고된 댓글",
    ): ContentComment {
        val writer = user(UserRole.USER)
        val comment =
            contentCommentPort.save(
                ContentComment.create(writer.id, ContentTargetType.ARTICLE, "article-${token()}", "기사 제목", null, body),
            )
        repeat(reports) { index ->
            val reporter = user(UserRole.USER)
            commentReportPort.save(CommentReport(commentId = comment.id, userId = reporter.id, reason = "사유 $index"))
            comment.addReport(LocalDateTime.now())
        }
        return contentCommentPort.save(comment)
    }

    private fun reportedPost(reports: Int): GlowCommunityPost {
        val post =
            glowCommunityPostPort.save(
                GlowCommunityPost.create(user(UserRole.USER).id, GlowCommunityTag.TALK, "게시글 ${token()}", "게시글 본문"),
            )
        repeat(reports) { post.addReport(LocalDateTime.now()) }
        return glowCommunityPostPort.save(post)
    }

    private fun hideOtherReportedContent(keep: Set<Long>) {
        val ids = keep.joinToString(",")
        jdbcTemplate.update(
            "update content_comments set deleted_at = now() " +
                "where deleted_at is null and report_count > 0 and id not in ($ids)",
        )
        jdbcTemplate.update(
            "update glow_community_posts set deleted_at = now() where deleted_at is null and report_count > 0",
        )
    }

    private fun <T> moderationError(action: () -> T): CustomException =
        assertThrows(CustomException::class.java) {
            action()
        }

    private fun commentBlinded(commentId: Long): Boolean =
        jdbcTemplate.queryForObject(
            "select blinded from content_comments where id = ?",
            Boolean::class.java,
            commentId,
        )!!

    private fun postState(postId: Long): Pair<Boolean, String?> =
        jdbcTemplate.queryForObject(
            "select blinded, blind_reason from glow_community_posts where id = ?",
            { rs, _ -> rs.getBoolean("blinded") to rs.getString("blind_reason") },
            postId,
        )!!

    private fun requestRow(requestId: Long): Map<String, Any?> =
        jdbcTemplate.queryForMap("select * from ops_change_request where id = ?", requestId)

    private fun requestCount(
        type: String,
        targetId: Long,
    ): Int =
        jdbcTemplate.queryForObject(
            "select count(*) from ops_change_request where type = ? and target = ?",
            Int::class.java,
            type,
            targetId.toString(),
        )!!

    private fun auditDetails(requestId: Long): List<String> =
        jdbcTemplate.query(
            "select detail from admin_audit_logs " +
                "where target_type = 'OPS_CHANGE_REQUEST' and target_id = ? order by id",
            { rs, _ -> rs.getString("detail") },
            requestId,
        )

    private fun user(role: UserRole): User {
        val token = token()
        return userJpaRepository.save(User.of("mod$token@test.com", "m$token", role))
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
    }
}
