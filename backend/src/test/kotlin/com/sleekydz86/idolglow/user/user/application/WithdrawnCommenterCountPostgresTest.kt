package com.sleekydz86.idolglow.user.user.application

import com.sleekydz86.idolglow.comment.application.ContentCommentService
import com.sleekydz86.idolglow.comment.application.dto.ContentCommentViewer
import com.sleekydz86.idolglow.comment.domain.ContentComment
import com.sleekydz86.idolglow.comment.infrastructure.ContentCommentJpaRepository
import com.sleekydz86.idolglow.global.support.ContentTargetType
import com.sleekydz86.idolglow.glowcommunity.domain.CommunityCommentCounter
import com.sleekydz86.idolglow.glowcommunity.domain.GlowCommunityPost
import com.sleekydz86.idolglow.glowcommunity.domain.GlowCommunityTag
import com.sleekydz86.idolglow.glowcommunity.infrastructure.GlowCommunityPostJpaRepository
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import com.sleekydz86.idolglow.user.user.infrastructure.UserJpaRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.support.TransactionTemplate
import java.time.LocalDateTime
import java.util.UUID

@DisplayName("탈퇴 회원의 댓글을 커뮤니티 글의 댓글 수에서 빼기 PostgreSQL")
class WithdrawnCommenterCountPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var userWithdrawalService: UserWithdrawalService

    @Autowired private lateinit var commentCounter: CommunityCommentCounter

    @Autowired private lateinit var commentService: ContentCommentService

    @Autowired private lateinit var postRepository: GlowCommunityPostJpaRepository

    @Autowired private lateinit var commentRepository: ContentCommentJpaRepository

    @Autowired private lateinit var userRepository: UserJpaRepository

    @Autowired private lateinit var transactionTemplate: TransactionTemplate

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @DisplayName("N1 탈퇴하면 그 회원이 댓글을 단 글의 댓글 수에서 그 회원의 댓글만 빠지고 다른 글의 댓글 수는 그대로다")
    @Test
    fun withdrawalRemovesOwnCommentsFromCount() {
        // given
        val leaver = member()
        val stayer = member()
        val post = post(stayer)
        val untouched = post(stayer)
        comment(leaver, post)
        comment(leaver, post)
        comment(stayer, post)
        comment(stayer, post).also { deleted ->
            deleted.delete(LocalDateTime.now())
            commentRepository.saveAndFlush(deleted)
        }
        store(post, STORED_BEFORE)
        store(untouched, UNRELATED_COUNT)

        // when
        userWithdrawalService.withdraw(leaver.id)

        // then
        assertEquals(1, stored(post))
        assertEquals(UNRELATED_COUNT, stored(untouched))
    }

    @DisplayName("N2 탈퇴 회원을 사용으로 되돌리고 다시 세면 댓글 수가 돌아온다")
    @Test
    fun restoreBringsCommentsBack() {
        // given
        val leaver = member()
        val stayer = member()
        val post = post(stayer)
        comment(leaver, post)
        comment(stayer, post)
        store(post, 2)
        userWithdrawalService.withdraw(leaver.id)
        val whileWithdrawn = stored(post)

        // when
        jdbcTemplate.update("update users set account_status = 'APPROVED' where id = ?", leaver.id)
        transactionTemplate.executeWithoutResult { commentCounter.recountCommentsOfAuthor(leaver.id) }

        // then
        assertEquals(1, whileWithdrawn)
        assertEquals(2, stored(post))
    }

    @DisplayName("N3 탈퇴 회원의 댓글을 관리자가 지워도 댓글 수는 그대로이고 남은 회원의 댓글을 지우면 1 줄어든다")
    @Test
    fun deletingWithdrawnMembersCommentKeepsCount() {
        // given
        val leaver = member()
        val stayer = member()
        val post = post(stayer)
        val gone = comment(leaver, post)
        val kept = comment(stayer, post)
        store(post, 2)
        userWithdrawalService.withdraw(leaver.id)
        val admin = ContentCommentViewer(userId = stayer.id, admin = true)

        // when
        commentService.delete(gone.id, admin)
        val afterGone = stored(post)
        commentService.delete(kept.id, admin)

        // then
        assertEquals(1, afterGone)
        assertEquals(0, stored(post))
    }

    private fun post(author: User): GlowCommunityPost =
        postRepository.saveAndFlush(
            GlowCommunityPost.create(author.id, GlowCommunityTag.TALK, "댓글 수 시험", "본문입니다"),
        )

    private fun comment(
        author: User,
        post: GlowCommunityPost,
    ): ContentComment =
        commentRepository.saveAndFlush(
            ContentComment.create(
                author.id,
                ContentTargetType.GLOW_COMMUNITY_POST,
                post.id.toString(),
                "댓글 수 시험",
                null,
                "댓글 본문입니다",
            ),
        )

    private fun store(
        post: GlowCommunityPost,
        count: Int,
    ) {
        jdbcTemplate.update("update glow_community_posts set comment_count = ? where id = ?", count, post.id)
    }

    private fun stored(post: GlowCommunityPost): Int =
        jdbcTemplate.queryForObject(
            "select comment_count from glow_community_posts where id = ?",
            Int::class.java,
            post.id,
        )!!

    private fun member(): User {
        val token =
            UUID
                .randomUUID()
                .toString()
                .replace("-", "")
                .take(TOKEN_LENGTH)
        return userRepository.save(User.of("cc$token@test.com", "c$token", UserRole.USER))
    }

    companion object {
        private const val STORED_BEFORE = 3
        private const val UNRELATED_COUNT = 7
        private const val TOKEN_LENGTH = 8
    }
}
