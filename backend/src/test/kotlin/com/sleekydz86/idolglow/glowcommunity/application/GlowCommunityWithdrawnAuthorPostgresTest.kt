package com.sleekydz86.idolglow.glowcommunity.application

import com.sleekydz86.idolglow.comment.application.dto.ContentCommentTarget
import com.sleekydz86.idolglow.comment.application.dto.ContentCommentViewer
import com.sleekydz86.idolglow.comment.application.dto.CreateContentCommentCommand
import com.sleekydz86.idolglow.comment.application.port.`in`.ContentCommentUseCase
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.glowcommunity.GlowCommunityExceptionType
import com.sleekydz86.idolglow.global.support.ContentTargetType
import com.sleekydz86.idolglow.global.support.OffsetPageRequest
import com.sleekydz86.idolglow.glowcommunity.application.dto.CreateGlowCommunityPostCommand
import com.sleekydz86.idolglow.glowcommunity.application.dto.GlowCommunityPostSearchQuery
import com.sleekydz86.idolglow.glowcommunity.application.dto.GlowCommunityViewer
import com.sleekydz86.idolglow.glowcommunity.application.port.`in`.GlowCommunityAdminUseCase
import com.sleekydz86.idolglow.glowcommunity.application.port.`in`.GlowCommunityPostCommandUseCase
import com.sleekydz86.idolglow.glowcommunity.application.port.`in`.GlowCommunityPostQueryUseCase
import com.sleekydz86.idolglow.glowcommunity.domain.GlowCommunitySort
import com.sleekydz86.idolglow.glowcommunity.domain.GlowCommunityTag
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.vo.Nickname
import com.sleekydz86.idolglow.user.user.infrastructure.UserJpaRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import java.util.UUID

@DisplayName("탈퇴 회원의 커뮤니티 글 가리기")
class GlowCommunityWithdrawnAuthorPostgresTest : PostgresIntegrationTest() {
    @Autowired
    private lateinit var commandUseCase: GlowCommunityPostCommandUseCase

    @Autowired
    private lateinit var queryUseCase: GlowCommunityPostQueryUseCase

    @Autowired
    private lateinit var adminUseCase: GlowCommunityAdminUseCase

    @Autowired
    private lateinit var commentUseCase: ContentCommentUseCase

    @Autowired
    private lateinit var userJpaRepository: UserJpaRepository

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    @DisplayName("H1 탈퇴 회원의 글은 목록과 개수에서 빠지고 다른 회원의 글은 남는다")
    @Test
    fun withdrawnAuthorsPostIsHiddenFromList() {
        // given
        val token = token()
        val leaver = member()
        val stayer = member()
        write(leaver, "$token 떠난 글")
        val kept = write(stayer, "$token 남은 글")

        // when
        setStatus(leaver, "WITHDRAWN")
        val page = search(token)

        // then
        assertEquals(listOf(kept), page.items.map { it.id })
        assertEquals(1L, page.totalElements)
    }

    @DisplayName("H6 관리자는 목록과 단건 조회에서 탈퇴 회원의 글을 그대로 본다")
    @Test
    fun adminStillSeesWithdrawnAuthorsPost() {
        // given
        val token = token()
        val leaver = member()
        val admin = GlowCommunityViewer(userId = member().id, admin = true)
        val postId = write(leaver, "$token 떠난 글")

        // when
        setStatus(leaver, "WITHDRAWN")
        val page = search(token, admin)
        val single = queryUseCase.findPost(postId, admin)

        // then
        assertEquals(listOf(postId), page.items.map { it.id })
        assertEquals(postId, single.id)
    }

    @DisplayName("H2 탈퇴 회원의 글을 번호로 조회하면 GLOW_COMMUNITY_POST_NOT_FOUND 다")
    @Test
    fun withdrawnAuthorsPostIsNotFoundById() {
        // given
        val leaver = member()
        val postId = write(leaver, "${token()} 떠난 글")

        // when
        setStatus(leaver, "WITHDRAWN")
        val thrown = notFound { queryUseCase.findPost(postId, GlowCommunityViewer.ANONYMOUS) }

        // then
        assertEquals(GlowCommunityExceptionType.POST_NOT_FOUND, thrown.getExceptionType())
    }

    @DisplayName("V3 탈퇴 회원의 글에 달린 댓글은 조회도 작성도 GLOW_COMMUNITY_POST_NOT_FOUND 다")
    @Test
    fun commentsOfWithdrawnAuthorsPostAreUnreachable() {
        // given
        val leaver = member()
        val stayer = member()
        val postId = write(leaver, "${token()} 떠난 글")
        comment(stayer, postId)

        // when
        setStatus(leaver, "WITHDRAWN")
        val read = notFound { comments(postId) }
        val written = notFound { comment(stayer, postId) }

        // then
        assertEquals(GlowCommunityExceptionType.POST_NOT_FOUND, read.getExceptionType())
        assertEquals(GlowCommunityExceptionType.POST_NOT_FOUND, written.getExceptionType())
        assertEquals(1, commentRows(postId))
    }

    @DisplayName("H1 탈퇴 회원의 글은 인기 글 묶음에서 빠진다")
    @Test
    fun withdrawnAuthorsPostIsHiddenFromHighlights() {
        // given
        val leaver = member()
        val postId = write(leaver, "${token()} 떠난 인기 글")
        jdbcTemplate.update("update glow_community_posts set like_count = ? where id = ?", TOP_LIKES + postId, postId)

        // when
        val before = queryUseCase.findHighlights(GlowCommunityViewer.ANONYMOUS).map { it.id }
        setStatus(leaver, "WITHDRAWN")
        val after = queryUseCase.findHighlights(GlowCommunityViewer.ANONYMOUS).map { it.id }

        // then
        assertTrue(postId in before)
        assertFalse(postId in after)
    }

    @DisplayName("H6 관리자 신고 목록은 탈퇴 회원의 글을 그대로 보여 준다")
    @Test
    fun adminReportedListKeepsWithdrawnAuthorsPost() {
        // given
        val leaver = member()
        val postId = write(leaver, "${token()} 신고된 글")
        val sql =
            "update glow_community_posts set report_count = 1, last_reported_at = now() + interval '1 day' where id = ?"
        jdbcTemplate.update(sql, postId)

        // when
        setStatus(leaver, "WITHDRAWN")
        val reported = adminUseCase.findReportedPosts(OffsetPageRequest.of(0, PAGE_SIZE)).items.map { it.postId }

        // then
        assertTrue(postId in reported)
    }

    @DisplayName("H8 정지 회원의 글은 가리지 않는다")
    @Test
    fun suspendedAuthorsPostStays() {
        // given
        val token = token()
        val suspended = member()
        val postId = write(suspended, "$token 정지 회원 글")

        // when
        setStatus(suspended, "SUSPENDED")
        val page = search(token)
        val single = queryUseCase.findPost(postId, GlowCommunityViewer.ANONYMOUS)

        // then
        assertEquals(listOf(postId), page.items.map { it.id })
        assertEquals(postId, single.id)
    }

    @DisplayName("H7 탈퇴 회원을 사용으로 되돌리면 글이 목록과 단건 조회에 다시 나온다")
    @Test
    fun postReturnsWhenMemberIsRestored() {
        // given
        val token = token()
        val leaver = member()
        val postId = write(leaver, "$token 돌아온 글")
        setStatus(leaver, "WITHDRAWN")

        // when
        setStatus(leaver, "APPROVED")
        val page = search(token)
        val single = queryUseCase.findPost(postId, GlowCommunityViewer.ANONYMOUS)

        // then
        assertEquals(listOf(postId), page.items.map { it.id })
        assertEquals(postId, single.id)
    }

    private fun write(
        user: User,
        title: String,
    ): Long = commandUseCase.create(CreateGlowCommunityPostCommand(user.id, GlowCommunityTag.TALK, title, "본문")).id

    private fun search(
        keyword: String,
        viewer: GlowCommunityViewer = GlowCommunityViewer.ANONYMOUS,
    ) = queryUseCase.findPosts(
        GlowCommunityPostSearchQuery(null, GlowCommunitySort.LATEST, keyword, 0, PAGE_SIZE),
        viewer,
    )

    private fun comment(
        user: User,
        postId: Long,
    ) = commentUseCase.create(
        CreateContentCommentCommand(
            userId = user.id,
            targetType = ContentTargetType.GLOW_COMMUNITY_POST,
            targetKey = postId.toString(),
            targetTitle = "제목",
            targetPath = "/glow?post=$postId",
            contentMarkdown = "댓글",
            parentId = null,
        ),
    )

    private fun comments(postId: Long) =
        commentUseCase.findComments(
            ContentCommentTarget(ContentTargetType.GLOW_COMMUNITY_POST, postId.toString()),
            ContentCommentViewer.ANONYMOUS,
            OffsetPageRequest.of(0, PAGE_SIZE),
            false,
        )

    private fun commentRows(postId: Long): Int =
        jdbcTemplate.queryForObject(
            "select count(*) from content_comments where target_type = 'GLOW_COMMUNITY_POST' and target_key = ?",
            Int::class.java,
            postId.toString(),
        )!!

    private fun setStatus(
        user: User,
        status: String,
    ) {
        jdbcTemplate.update("update users set account_status = ? where id = ?", status, user.id)
    }

    private fun notFound(action: () -> Unit): CustomException = assertThrows(CustomException::class.java) { action() }

    private fun member(): User {
        val suffix = token()
        return userJpaRepository.save(User(email = "gw$suffix@test.com", nickname = Nickname.of("g$suffix")))
    }

    private fun token(): String =
        UUID
            .randomUUID()
            .toString()
            .replace("-", "")
            .take(TOKEN_LENGTH)

    companion object {
        private const val PAGE_SIZE = 20
        private const val TOKEN_LENGTH = 9
        private const val TOP_LIKES = 900_000_000L
    }
}
