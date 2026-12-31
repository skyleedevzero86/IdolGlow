package com.sleekydz86.idolglow.comment.application

import com.sleekydz86.idolglow.comment.support.CommentNotificationBurst
import com.sleekydz86.idolglow.comment.support.CommentNotificationFailures
import com.sleekydz86.idolglow.comment.support.CommentOutcome
import com.sleekydz86.idolglow.comment.support.ConnectionHoldRecorder
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.ApplicationContext
import org.springframework.context.annotation.Import
import org.springframework.test.context.TestPropertySource

@DisplayName("댓글 알림과 DB 연결 (PostgreSQL)")
@Import(ConnectionHoldRecorder::class)
@TestPropertySource(properties = ["spring.jpa.open-in-view=false"])
class ContentCommentNotificationBurstPostgresTest : PostgresIntegrationTest() {
    @Autowired
    private lateinit var context: ApplicationContext

    @DisplayName("연결 수보다 많은 회원이 동시에 답글을 달아도 연결을 하나씩만 쓰고 댓글과 알림이 모두 한 번씩 저장된다")
    @Test
    fun savesEveryReplyAndNotification() {
        // given
        val burst = CommentNotificationBurst(context)

        // when
        val result = burst.run()

        // then
        println("동시 댓글 측정 $result")
        assertEquals(12 to 10, result.requested to result.poolSize)
        assertEquals(mapOf(CREATED to result.requested), result.statuses)
        assertEquals(result.requested, result.savedReplies)
        assertEquals(result.requested, result.notifications)
        assertEquals(result.requested, result.distinctLinks)
        assertEquals(result.requested to 0, result.notifySucceeded to result.notifyFailed)
        assertEquals(0, result.publishedInTransaction)
        assertEquals(0, result.maxHeldAtPublish)
        assertEquals(1, result.maxHeldTogether)
        assertEquals(0, result.connectionTimeouts)
        assertTrue(result.otherApiCalls > 0)
        assertEquals(0, result.otherApiFailures)
    }

    @DisplayName("알림 저장이 DB 에서 거절돼도 댓글 작성은 201 이고 댓글이 남는다")
    @Test
    fun keepsCommentWhenNotificationFails() {
        // given
        val failures = CommentNotificationFailures(context)

        // when
        val outcome = failures.notificationInsertFails()

        // then
        assertEquals(CommentOutcome(CREATED, false, 1, 1, 0, 0, 1), outcome)
    }

    @DisplayName("댓글을 넣은 뒤 트랜잭션이 되돌려지면 댓글도 알림도 남지 않고 이벤트를 보내지 않는다")
    @Test
    fun skipsNotificationWhenCommentRollsBack() {
        // given
        val failures = CommentNotificationFailures(context)

        // when
        val outcome = failures.commentRollsBackAfterInsert()

        // then
        assertEquals(CommentOutcome(null, true, 0, 0, 0, 0, 0), outcome)
    }

    @DisplayName("바깥 트랜잭션 안에서 부르면 바깥이 커밋된 뒤에 알림을 한 번 만든다")
    @Test
    fun waitsForOuterCommit() {
        // given
        val failures = CommentNotificationFailures(context)

        // when
        val (beforeOuterEnds, outcome) = failures.insideOuterTransaction(rollback = false)

        // then
        assertEquals(0, beforeOuterEnds)
        assertEquals(CommentOutcome(null, false, 1, 1, 1, 1, 0), outcome)
    }

    @DisplayName("바깥 트랜잭션이 되돌려지면 댓글과 알림이 모두 남지 않는다")
    @Test
    fun skipsNotificationWhenOuterRollsBack() {
        // given
        val failures = CommentNotificationFailures(context)

        // when
        val (beforeOuterEnds, outcome) = failures.insideOuterTransaction(rollback = true)

        // then
        assertEquals(0, beforeOuterEnds)
        assertEquals(CommentOutcome(null, false, 1, 0, 0, 0, 0), outcome)
    }

    private companion object {
        const val CREATED = 201
    }
}
