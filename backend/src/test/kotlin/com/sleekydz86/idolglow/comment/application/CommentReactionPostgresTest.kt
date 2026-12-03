package com.sleekydz86.idolglow.comment.application

import com.sleekydz86.idolglow.comment.application.dto.ContentCommentResult
import com.sleekydz86.idolglow.comment.application.dto.ContentCommentTarget
import com.sleekydz86.idolglow.comment.application.dto.ContentCommentViewer
import com.sleekydz86.idolglow.comment.application.dto.CreateContentCommentCommand
import com.sleekydz86.idolglow.comment.application.port.`in`.CommentReactionUseCase
import com.sleekydz86.idolglow.comment.application.port.`in`.ContentCommentUseCase
import com.sleekydz86.idolglow.comment.domain.CommentReaction
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.comment.ContentCommentExceptionType
import com.sleekydz86.idolglow.global.support.ContentTargetType
import com.sleekydz86.idolglow.global.support.OffsetPageRequest
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.vo.Nickname
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import com.sleekydz86.idolglow.user.user.infrastructure.UserJpaRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@DisplayName("댓글 좋아요·싫어요")
class CommentReactionPostgresTest : PostgresIntegrationTest() {
    @Autowired
    private lateinit var commentUseCase: ContentCommentUseCase

    @Autowired
    private lateinit var reactionUseCase: CommentReactionUseCase

    @Autowired
    private lateinit var userJpaRepository: UserJpaRepository

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    @DisplayName("평가는 원하는 상태로 바뀌고 좋아요와 싫어요는 한 회원에 하나만 남는다")
    @ParameterizedTest(name = "{0} 에서 {1} 로 바꾸면 좋아요 {2}줄 싫어요 {3}줄")
    @CsvSource(
        "NONE, LIKE, 1, 0",
        "NONE, DISLIKE, 0, 1",
        "LIKE, DISLIKE, 0, 1",
        "DISLIKE, LIKE, 1, 0",
        "LIKE, NONE, 0, 0",
        "DISLIKE, NONE, 0, 0",
    )
    fun changesReaction(
        from: CommentReaction,
        to: CommentReaction,
        likeRows: Int,
        dislikeRows: Int,
    ) {
        // given
        val comment = create(member())
        val voter = member()
        reactionUseCase.react(comment.id, voter.id, from)

        // when
        val result = reactionUseCase.react(comment.id, voter.id, to)

        // then
        assertEquals(to.name, result.reaction)
        assertEquals(likeRows.toLong(), result.likeCount)
        assertEquals(dislikeRows.toLong(), result.dislikeCount)
        assertEquals(likeRows, likeRows(comment.id, voter.id))
        assertEquals(dislikeRows, dislikeRows(comment.id, voter.id))
    }

    @DisplayName("같은 평가 요청을 두 번 보내도 결과와 저장된 줄이 같다")
    @Test
    fun sameRequestTwiceKeepsOneRow() {
        // given
        val comment = create(member())
        val voter = member()
        reactionUseCase.react(comment.id, voter.id, CommentReaction.DISLIKE)

        // when
        val again = reactionUseCase.react(comment.id, voter.id, CommentReaction.DISLIKE)

        // then
        assertEquals("DISLIKE", again.reaction)
        assertEquals(1L, again.dislikeCount)
        assertEquals(1, dislikeRows(comment.id, voter.id))
        assertEquals(0, likeRows(comment.id, voter.id))
    }

    @DisplayName("같은 회원이 동시에 좋아요와 싫어요를 보내면 둘 중 하나만 남는다")
    @Test
    fun concurrentLikeAndDislikeLeaveOneReaction() {
        // given
        val comment = create(member())
        val voter = member()
        val start = CountDownLatch(1)
        val pool = Executors.newFixedThreadPool(2)

        // when
        val futures =
            listOf(CommentReaction.LIKE, CommentReaction.DISLIKE).map { reaction ->
                pool.submit {
                    start.await()
                    reactionUseCase.react(comment.id, voter.id, reaction)
                }
            }
        start.countDown()
        futures.forEach { it.get(30, TimeUnit.SECONDS) }
        pool.shutdown()

        // then
        assertEquals(1, likeRows(comment.id, voter.id) + dislikeRows(comment.id, voter.id))
    }

    @DisplayName("내 댓글은 평가할 수 없고 아무 줄도 남지 않는다")
    @Test
    fun rejectsSelfReaction() {
        // given
        val writer = member()
        val comment = create(writer)

        // when
        val error =
            assertThrows(CustomException::class.java) {
                reactionUseCase.react(comment.id, writer.id, CommentReaction.LIKE)
            }

        // then
        assertEquals("COMMENT_SELF_REACTION", error.getExceptionType().errorCode)
        assertEquals(400, error.getExceptionType().httpStatusCode)
        assertEquals(0, likeRows(comment.id, writer.id))
    }

    @DisplayName("지운 댓글은 평가할 수 없다")
    @Test
    fun rejectsDeletedComment() {
        // given
        val writer = member()
        val comment = create(writer)
        commentUseCase.delete(comment.id, ContentCommentViewer(writer.id))

        // when
        val voterId = member().id
        val error =
            assertThrows(CustomException::class.java) {
                reactionUseCase.react(comment.id, voterId, CommentReaction.LIKE)
            }

        // then
        assertEquals(ContentCommentExceptionType.COMMENT_NOT_FOUND, error.getExceptionType())
        assertEquals(404, error.getExceptionType().httpStatusCode)
    }

    @DisplayName("댓글 목록은 좋아요 수, 싫어요 수, 보는 회원의 평가를 담는다")
    @Test
    fun listCarriesCountsAndMyReaction() {
        // given
        val writer = member()
        val target = key()
        val comment = create(writer, target)
        val liker = member()
        val disliker = member()
        reactionUseCase.react(comment.id, liker.id, CommentReaction.LIKE)
        reactionUseCase.react(comment.id, member().id, CommentReaction.LIKE)
        reactionUseCase.react(comment.id, disliker.id, CommentReaction.DISLIKE)

        // when
        val asLiker = list(target, ContentCommentViewer(liker.id)).single()
        val asDisliker = list(target, ContentCommentViewer(disliker.id)).single()
        val asAnonymous = list(target, ContentCommentViewer.ANONYMOUS).single()

        // then
        assertEquals(2L, asAnonymous.likeCount)
        assertEquals(1L, asAnonymous.dislikeCount)
        assertEquals("LIKE", asLiker.myReaction)
        assertEquals("DISLIKE", asDisliker.myReaction)
        assertEquals("NONE", asAnonymous.myReaction)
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
                contentMarkdown = "평가 받을 댓글",
                parentId = null,
            ),
        )

    private fun list(
        targetKey: String,
        viewer: ContentCommentViewer,
    ): List<ContentCommentResult> =
        commentUseCase
            .findComments(
                ContentCommentTarget(ContentTargetType.ARTICLE, targetKey),
                viewer,
                OffsetPageRequest.of(0, 20),
                false,
            ).items

    private fun likeRows(
        commentId: Long,
        userId: Long,
    ): Int =
        jdbcTemplate.queryForObject(
            "select count(*) from content_likes " +
                "where target_type = 'CONTENT_COMMENT' and target_key = ? and user_id = ?",
            Int::class.java,
            commentId.toString(),
            userId,
        )!!

    private fun dislikeRows(
        commentId: Long,
        userId: Long,
    ): Int =
        jdbcTemplate.queryForObject(
            "select count(*) from comment_dislikes where comment_id = ? and user_id = ?",
            Int::class.java,
            commentId,
            userId,
        )!!

    private fun member(): User {
        val suffix =
            UUID
                .randomUUID()
                .toString()
                .replace("-", "")
                .take(8)
        val user = User(email = "cr$suffix@test.com", nickname = Nickname.of("r$suffix"), role = UserRole.USER)
        return userJpaRepository.save(user)
    }

    private fun key(): String = UUID.randomUUID().toString().take(12)
}
