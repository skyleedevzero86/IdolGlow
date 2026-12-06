package com.sleekydz86.idolglow.user.user.application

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

@DisplayName("댓글 수 다시 세기와 동시에 달리는 댓글 PostgreSQL")
class CommentRecountConcurrentPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var commentCounter: CommunityCommentCounter

    @Autowired private lateinit var postRepository: GlowCommunityPostJpaRepository

    @Autowired private lateinit var commentRepository: ContentCommentJpaRepository

    @Autowired private lateinit var userRepository: UserJpaRepository

    @Autowired private lateinit var transactionTemplate: TransactionTemplate

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @DisplayName("N4 다시 세기가 글 잠금을 기다리는 동안 커밋된 댓글도 댓글 수에 들어간다")
    @Test
    fun recountSeesCommentCommittedWhileWaiting() {
        // given
        val leaver = member()
        val stayer = member()
        val post = post(stayer)
        comment(leaver, post)
        jdbcTemplate.update("update glow_community_posts set comment_count = 1 where id = ?", post.id)
        jdbcTemplate.update("update users set account_status = 'WITHDRAWN' where id = ?", leaver.id)
        val locked = CountDownLatch(1)
        val release = CountDownLatch(1)
        val pool = Executors.newFixedThreadPool(2)

        // when
        val writer =
            pool.submit {
                transactionTemplate.executeWithoutResult {
                    jdbcTemplate.queryForList("select id from glow_community_posts where id = ? for update", post.id)
                    comment(stayer, post)
                    jdbcTemplate.update(
                        "update glow_community_posts set comment_count = comment_count + 1 where id = ?",
                        post.id,
                    )
                    locked.countDown()
                    release.await(WAIT_SECONDS, TimeUnit.SECONDS)
                }
            }
        val entered = locked.await(WAIT_SECONDS, TimeUnit.SECONDS)
        val recount =
            pool.submit {
                transactionTemplate.executeWithoutResult { commentCounter.recountCommentsOfAuthor(leaver.id) }
            }
        Thread.sleep(BLOCK_MILLIS)
        release.countDown()
        writer.get(WAIT_SECONDS, TimeUnit.SECONDS)
        recount.get(WAIT_SECONDS, TimeUnit.SECONDS)
        pool.shutdown()

        // then
        assertTrue(entered)
        assertEquals(
            1,
            jdbcTemplate.queryForObject(
                "select comment_count from glow_community_posts where id = ?",
                Int::class.java,
                post.id,
            ),
        )
    }

    private fun post(author: User): GlowCommunityPost =
        postRepository.saveAndFlush(
            GlowCommunityPost.create(author.id, GlowCommunityTag.TALK, "동시 댓글 시험", "본문입니다"),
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
                "동시 댓글 시험",
                null,
                "댓글 본문입니다",
            ),
        )

    private fun member(): User {
        val token =
            UUID
                .randomUUID()
                .toString()
                .replace("-", "")
                .take(TOKEN_LENGTH)
        return userRepository.save(User.of("rc$token@test.com", "r$token", UserRole.USER))
    }

    companion object {
        private const val WAIT_SECONDS = 15L
        private const val BLOCK_MILLIS = 800L
        private const val TOKEN_LENGTH = 8
    }
}
