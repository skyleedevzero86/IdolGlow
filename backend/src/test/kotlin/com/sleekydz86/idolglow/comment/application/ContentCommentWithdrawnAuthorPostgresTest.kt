package com.sleekydz86.idolglow.comment.application

import com.sleekydz86.idolglow.comment.application.dto.ContentCommentResult
import com.sleekydz86.idolglow.comment.application.dto.ContentCommentTarget
import com.sleekydz86.idolglow.comment.application.dto.ContentCommentViewer
import com.sleekydz86.idolglow.comment.application.dto.CreateContentCommentCommand
import com.sleekydz86.idolglow.comment.application.port.`in`.ContentCommentUseCase
import com.sleekydz86.idolglow.global.support.ContentTargetType
import com.sleekydz86.idolglow.global.support.OffsetPageRequest
import com.sleekydz86.idolglow.global.support.OffsetPageResult
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.vo.Nickname
import com.sleekydz86.idolglow.user.user.infrastructure.UserJpaRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import java.util.UUID

@DisplayName("탈퇴 회원의 댓글 가리기")
class ContentCommentWithdrawnAuthorPostgresTest : PostgresIntegrationTest() {
    @Autowired
    private lateinit var commentUseCase: ContentCommentUseCase

    @Autowired
    private lateinit var userJpaRepository: UserJpaRepository

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    @DisplayName("H1 탈퇴 회원의 댓글은 목록과 개수에서 빠지고 다른 회원의 댓글은 남는다")
    @Test
    fun withdrawnAuthorsRootIsHidden() {
        // given
        val key = key()
        val leaver = member()
        val stayer = member()
        write(leaver, key, "떠난 회원 댓글")
        write(stayer, key, "남은 회원 댓글")

        // when
        setStatus(leaver, "WITHDRAWN")
        val page = page(key)

        // then
        assertEquals(listOf("남은 회원 댓글"), page.items.map { it.contentMarkdown })
        assertEquals(1L, page.totalElements)
    }

    @DisplayName("H4 탈퇴 회원의 댓글에 달린 다른 회원의 답글도 함께 빠진다")
    @Test
    fun repliesUnderWithdrawnRootAreHidden() {
        // given
        val key = key()
        val leaver = member()
        val stayer = member()
        val root = write(leaver, key, "떠난 회원 댓글")
        write(stayer, key, "남은 회원 답글", root.id)

        // when
        setStatus(leaver, "WITHDRAWN")
        val page = page(key)

        // then
        assertEquals(emptyList<String>(), page.items.map { it.contentMarkdown })
        assertEquals(0L, page.totalElements)
    }

    @DisplayName("H4 탈퇴 회원의 답글과 그 아래 답글만 빠지고 같은 댓글의 다른 답글은 남는다")
    @Test
    fun withdrawnReplyAndItsDescendantsAreHidden() {
        // given
        val key = key()
        val leaver = member()
        val stayer = member()
        val root = write(stayer, key, "남은 회원 댓글")
        val leaverReply = write(leaver, key, "떠난 회원 답글", root.id)
        write(stayer, key, "떠난 답글 아래 답글", leaverReply.id)
        write(stayer, key, "남은 회원 답글", root.id)

        // when
        setStatus(leaver, "WITHDRAWN")
        val page = page(key)

        // then
        val shown = page.items.single()
        assertEquals(listOf("남은 회원 답글"), shown.replies.map { it.contentMarkdown })
        assertEquals(emptyList<ContentCommentResult>(), shown.replies.single().replies)
        assertEquals(1L, page.totalElements)
    }

    @DisplayName("H3 지워진 댓글에 탈퇴 회원의 답글만 남았으면 목록과 개수에서 빠진다")
    @Test
    fun deletedRootWithOnlyWithdrawnReplyIsHidden() {
        // given
        val key = key()
        val leaver = member()
        val stayer = member()
        val root = write(stayer, key, "지울 댓글")
        write(leaver, key, "떠난 회원 답글", root.id)
        commentUseCase.delete(root.id, ContentCommentViewer(stayer.id))

        // when
        val before = page(key)
        setStatus(leaver, "WITHDRAWN")
        val after = page(key)

        // then
        assertEquals(1L, before.totalElements)
        assertEquals(0L, after.totalElements)
        assertEquals(emptyList<ContentCommentResult>(), after.items)
    }

    @DisplayName("H8 정지 회원의 댓글은 가리지 않는다")
    @Test
    fun suspendedAuthorsCommentStays() {
        // given
        val key = key()
        val suspended = member()
        write(suspended, key, "정지 회원 댓글")

        // when
        setStatus(suspended, "SUSPENDED")
        val page = page(key)

        // then
        assertEquals(listOf("정지 회원 댓글"), page.items.map { it.contentMarkdown })
        assertEquals(1L, page.totalElements)
    }

    @DisplayName("H7 탈퇴 회원을 사용으로 되돌리면 댓글과 답글이 다시 보인다")
    @Test
    fun commentsReturnWhenMemberIsRestored() {
        // given
        val key = key()
        val leaver = member()
        val stayer = member()
        val root = write(leaver, key, "떠난 회원 댓글")
        write(stayer, key, "남은 회원 답글", root.id)
        setStatus(leaver, "WITHDRAWN")

        // when
        setStatus(leaver, "APPROVED")
        val page = page(key)

        // then
        assertEquals(listOf("떠난 회원 댓글"), page.items.map { it.contentMarkdown })
        val shown = page.items.single()
        assertEquals(listOf("남은 회원 답글"), shown.replies.map { it.contentMarkdown })
        assertEquals(1L, page.totalElements)
    }

    @DisplayName("V16 내 댓글 목록에서 탈퇴 회원인 부모 댓글의 내용은 지워진 댓글 문구로 바뀌고 되돌리면 다시 나온다")
    @Test
    fun myReviewsHideWithdrawnParentExcerpt() {
        // given
        val key = key()
        val leaver = member()
        val stayer = member()
        val root = write(leaver, key, "떠난 회원 댓글")
        write(stayer, key, "남은 회원 답글", root.id)

        // when
        setStatus(leaver, "WITHDRAWN")
        val hidden = commentUseCase.findMyReviews(stayer.id, OffsetPageRequest.of(0, PAGE_SIZE)).items.single()
        setStatus(leaver, "APPROVED")
        val restored = commentUseCase.findMyReviews(stayer.id, OffsetPageRequest.of(0, PAGE_SIZE)).items.single()

        // then
        assertEquals(listOf("삭제된 댓글입니다", true), listOf(hidden.parentExcerpt, hidden.parentDeleted))
        assertEquals(listOf("떠난 회원 댓글", false), listOf(restored.parentExcerpt, restored.parentDeleted))
    }

    private fun page(key: String): OffsetPageResult<ContentCommentResult> =
        commentUseCase.findComments(
            ContentCommentTarget(ContentTargetType.ARTICLE, key),
            ContentCommentViewer.ANONYMOUS,
            OffsetPageRequest.of(0, PAGE_SIZE),
            false,
        )

    private fun write(
        user: User,
        key: String,
        content: String,
        parentId: Long? = null,
    ): ContentCommentResult =
        commentUseCase.create(
            CreateContentCommentCommand(
                userId = user.id,
                targetType = ContentTargetType.ARTICLE,
                targetKey = key,
                targetTitle = "제목",
                targetPath = "/contents/$key",
                contentMarkdown = content,
                parentId = parentId,
            ),
        )

    private fun setStatus(
        user: User,
        status: String,
    ) {
        jdbcTemplate.update("update users set account_status = ? where id = ?", status, user.id)
    }

    private fun member(): User {
        val suffix = key()
        return userJpaRepository.save(User(email = "wd$suffix@test.com", nickname = Nickname.of("w$suffix")))
    }

    private fun key(): String =
        UUID
            .randomUUID()
            .toString()
            .replace("-", "")
            .take(KEY_LENGTH)

    companion object {
        private const val PAGE_SIZE = 20
        private const val KEY_LENGTH = 9
    }
}
