package com.sleekydz86.idolglow.comment.application

import com.sleekydz86.idolglow.comment.application.dto.ContentCommentResult
import com.sleekydz86.idolglow.comment.application.dto.ContentCommentTarget
import com.sleekydz86.idolglow.comment.application.dto.ContentCommentViewer
import com.sleekydz86.idolglow.comment.application.dto.CreateContentCommentCommand
import com.sleekydz86.idolglow.comment.application.port.`in`.CommentModerationUseCase
import com.sleekydz86.idolglow.comment.application.port.`in`.CommentReportUseCase
import com.sleekydz86.idolglow.comment.application.port.`in`.ContentCommentUseCase
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.support.ContentTargetType
import com.sleekydz86.idolglow.global.support.OffsetPageRequest
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.translation.application.port.out.TranslationSourcePort
import com.sleekydz86.idolglow.translation.domain.TranslationContentType
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.vo.Nickname
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import com.sleekydz86.idolglow.user.user.infrastructure.UserJpaRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import java.util.UUID

@DisplayName("댓글 신고와 가림")
class CommentReportPostgresTest : PostgresIntegrationTest() {
    @Autowired
    private lateinit var commentUseCase: ContentCommentUseCase

    @Autowired
    private lateinit var reportUseCase: CommentReportUseCase

    @Autowired
    private lateinit var moderationUseCase: CommentModerationUseCase

    @Autowired
    private lateinit var userJpaRepository: UserJpaRepository

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired
    private lateinit var translationSourcePort: TranslationSourcePort

    @DisplayName("같은 회원이 같은 댓글을 두 번 신고하면 409 이고 신고 수는 그대로다")
    @Test
    fun rejectsDuplicateReport() {
        // given
        val comment = create(member())
        val reporter = member()
        reportUseCase.report(comment.id, reporter.id, "광고")

        // when
        val error = rejected { reportUseCase.report(comment.id, reporter.id, "또 신고") }

        // then
        assertEquals("COMMENT_ALREADY_REPORTED", error.getExceptionType().errorCode)
        assertEquals(409, error.getExceptionType().httpStatusCode)
        assertEquals(1L, reportCount(comment.id))
        assertEquals(1, reportRows(comment.id))
    }

    @DisplayName("내 댓글은 신고할 수 없다")
    @Test
    fun rejectsSelfReport() {
        // given
        val writer = member()
        val comment = create(writer)

        // when
        val error = rejected { reportUseCase.report(comment.id, writer.id, null) }

        // then
        assertEquals("COMMENT_SELF_REPORT", error.getExceptionType().errorCode)
        assertEquals(400, error.getExceptionType().httpStatusCode)
        assertEquals(0L, reportCount(comment.id))
    }

    @DisplayName("사유는 앞뒤 공백을 뺀 뒤 200 코드 포인트까지 받고 그대로 저장한다")
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = ["가", "😀", "あ", "中"])
    fun acceptsReasonAtLimit(unit: String) {
        // given
        val comment = create(member())
        val reason = unit.repeat(200)

        // when
        reportUseCase.report(comment.id, member().id, "  $reason  ")

        // then
        val stored =
            jdbcTemplate.queryForObject(
                "select reason from comment_reports where comment_id = ?",
                String::class.java,
                comment.id,
            )
        assertEquals(reason, stored)
    }

    @DisplayName("사유가 201 코드 포인트면 400 이고 신고가 남지 않는다")
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = ["가", "😀", "あ", "中"])
    fun rejectsReasonOverLimit(unit: String) {
        // given
        val comment = create(member())

        // when
        val error = rejected { reportUseCase.report(comment.id, member().id, unit.repeat(201)) }

        // then
        assertEquals("COMMENT_REPORT_REASON_TOO_LONG", error.getExceptionType().errorCode)
        assertEquals(400, error.getExceptionType().httpStatusCode)
        assertEquals(0, reportRows(comment.id))
    }

    @DisplayName("신고 3건째에 댓글을 가리고 관리자 알림은 한 번만 보낸다")
    @Test
    fun autoBlindsOnThirdReport() {
        // given
        val admin = member(UserRole.ADMIN)
        val comment = create(member())
        repeat(2) { reportUseCase.report(comment.id, member().id, null) }
        val beforeThird = autoBlindNotifications(admin.id, comment.id)

        // when
        val third = reportUseCase.report(comment.id, member().id, null)
        reportUseCase.report(comment.id, member().id, null)

        // then
        assertEquals(0, beforeThird)
        assertEquals(3L, third.reportCount)
        assertTrue(third.blinded)
        assertEquals(4L, reportCount(comment.id))
        assertEquals(1, autoBlindNotifications(admin.id, comment.id))
    }

    @DisplayName("가린 댓글은 남에게 본문을 비우고 글쓴이와 관리자에게는 보여 준다")
    @Test
    fun hidesBlindedContentFromOthers() {
        // given
        val writer = member()
        val target = key()
        val comment = create(writer, target)
        moderationUseCase.blind(comment.id)

        // when
        val asOther = list(target, ContentCommentViewer(member().id))
        val asAnonymous = list(target, ContentCommentViewer.ANONYMOUS)
        val asWriter = list(target, ContentCommentViewer(writer.id))
        val asAdmin = list(target, ContentCommentViewer(member(UserRole.ADMIN).id, admin = true))

        // then
        assertEquals("", asOther.contentMarkdown)
        assertEquals("", asAnonymous.contentMarkdown)
        assertTrue(asOther.blinded)
        assertEquals(CONTENT, asWriter.contentMarkdown)
        assertEquals(CONTENT, asAdmin.contentMarkdown)
    }

    @DisplayName("가린 댓글은 번역 원문으로 공개되지 않고 가림을 풀면 다시 공개된다")
    @Test
    fun blindedCommentIsNotPublicTranslationSource() {
        // given
        val comment = create(member())
        moderationUseCase.blind(comment.id)

        // when
        val whileBlinded = translationSourcePort.load(TranslationContentType.CONTENT_COMMENT, comment.id.toString())
        moderationUseCase.unblind(comment.id)
        val afterUnblind = translationSourcePort.load(TranslationContentType.CONTENT_COMMENT, comment.id.toString())

        // then
        assertFalse(whileBlinded!!.publicVisible)
        assertTrue(afterUnblind!!.publicVisible)
    }

    @DisplayName("가린 부모 댓글은 내 리뷰의 부모 요약에도 본문이 나오지 않는다")
    @Test
    fun myReviewsHideBlindedParentExcerpt() {
        // given
        val replier = member()
        val target = key()
        val parent = create(member(), target)
        reply(replier, target, parent.id)
        moderationUseCase.blind(parent.id)

        // when
        val review = commentUseCase.findMyReviews(replier.id, OffsetPageRequest.of(0, 20)).items.single()

        // then
        assertFalse(review.parentExcerpt.orEmpty().contains(CONTENT))
        assertTrue(review.parentBlinded)
    }

    @DisplayName("가린 답글은 트리 안에서도 남에게 본문을 비운다")
    @Test
    fun hidesBlindedReplyInTree() {
        // given
        val target = key()
        val parent = create(member(), target)
        val reply = reply(member(), target, parent.id)
        moderationUseCase.blind(reply.id)

        // when
        val shown = list(target, ContentCommentViewer(member().id)).replies.single()

        // then
        assertTrue(shown.blinded)
        assertEquals("", shown.contentMarkdown)
    }

    @DisplayName("관리자가 가림을 풀면 다시 보이고 신고 수는 그대로다")
    @Test
    fun unblindKeepsReportCount() {
        // given
        val target = key()
        val comment = create(member(), target)
        repeat(3) { reportUseCase.report(comment.id, member().id, null) }

        // when
        val result = moderationUseCase.unblind(comment.id)

        // then
        assertFalse(result.blinded)
        assertEquals(3L, result.reportCount)
        val shown = list(target, ContentCommentViewer.ANONYMOUS)
        assertEquals(CONTENT, shown.contentMarkdown)
        assertFalse(shown.blinded)
    }

    @DisplayName("관리자 목록은 최근 신고 순으로 사유를 모아 보인다")
    @Test
    fun adminListOrdersByLatestReport() {
        // given
        val older = create(member())
        val newer = create(member())
        reportUseCase.report(older.id, member().id, "첫 사유")
        reportUseCase.report(newer.id, member().id, null)
        reportUseCase.report(older.id, member().id, "둘째 사유")

        // when
        val items = moderationUseCase.findReported(OffsetPageRequest.of(0, 50)).items

        // then
        val ids = items.map { it.commentId }
        assertTrue(ids.indexOf(older.id) < ids.indexOf(newer.id))
        val olderItem = items.first { it.commentId == older.id }
        assertEquals(listOf("둘째 사유", "첫 사유"), olderItem.reasons)
        assertEquals(2L, olderItem.reportCount)
    }

    private fun create(
        user: User,
        targetKey: String = key(),
    ): ContentCommentResult =
        commentUseCase.create(
            CreateContentCommentCommand(
                userId = user.id,
                targetType = ContentTargetType.ARTICLE,
                targetKey = targetKey,
                targetTitle = "제목 $targetKey",
                targetPath = "/contents/$targetKey",
                contentMarkdown = CONTENT,
                parentId = null,
            ),
        )

    private fun reply(
        user: User,
        targetKey: String,
        parentId: Long,
    ): ContentCommentResult =
        commentUseCase.create(
            CreateContentCommentCommand(
                userId = user.id,
                targetType = ContentTargetType.ARTICLE,
                targetKey = targetKey,
                targetTitle = "제목 $targetKey",
                targetPath = "/contents/$targetKey",
                contentMarkdown = REPLY,
                parentId = parentId,
            ),
        )

    private fun list(
        targetKey: String,
        viewer: ContentCommentViewer,
    ): ContentCommentResult =
        commentUseCase
            .findComments(
                ContentCommentTarget(ContentTargetType.ARTICLE, targetKey),
                viewer,
                OffsetPageRequest.of(0, 20),
                false,
            ).items
            .single()

    private fun reportCount(commentId: Long): Long =
        jdbcTemplate.queryForObject(
            "select report_count from content_comments where id = ?",
            Long::class.java,
            commentId,
        )!!

    private fun reportRows(commentId: Long): Int =
        jdbcTemplate.queryForObject(
            "select count(*) from comment_reports where comment_id = ?",
            Int::class.java,
            commentId,
        )!!

    private fun autoBlindNotifications(
        adminId: Long,
        commentId: Long,
    ): Int =
        jdbcTemplate.queryForObject(
            "select count(*) from notifications where user_id = ? and type = 'ADMIN_POST_AUTO_BLINDED' and link like ?",
            Int::class.java,
            adminId,
            "%#comment-$commentId",
        )!!

    private fun rejected(action: () -> Unit): CustomException = assertThrows(CustomException::class.java) { action() }

    private fun member(role: UserRole = UserRole.USER): User {
        val suffix =
            UUID
                .randomUUID()
                .toString()
                .replace("-", "")
                .take(8)
        val user = User(email = "rp$suffix@test.com", nickname = Nickname.of("p$suffix"), role = role)
        return userJpaRepository.save(user)
    }

    private fun key(): String = UUID.randomUUID().toString().take(12)

    companion object {
        private const val CONTENT = "신고 받을 댓글"
        private const val REPLY = "답글 본문"
    }
}
