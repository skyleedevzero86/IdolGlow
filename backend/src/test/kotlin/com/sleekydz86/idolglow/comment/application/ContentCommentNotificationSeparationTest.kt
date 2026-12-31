package com.sleekydz86.idolglow.comment.application

import com.sleekydz86.idolglow.comment.application.dto.CreateContentCommentCommand
import com.sleekydz86.idolglow.comment.application.event.ContentCommentCreatedEvent
import com.sleekydz86.idolglow.comment.application.port.out.CommentReactionPort
import com.sleekydz86.idolglow.comment.application.port.out.ContentCommentAuthorPort
import com.sleekydz86.idolglow.comment.application.port.out.ContentCommentPort
import com.sleekydz86.idolglow.comment.domain.ContentComment
import com.sleekydz86.idolglow.global.support.ContentTargetType
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import io.mockk.verifyOrder
import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.context.ApplicationEventPublisher
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.TransactionSystemException

@DisplayName("댓글 저장과 알림 분리")
class ContentCommentNotificationSeparationTest {
    private val port = mockk<ContentCommentPort>()
    private val authorPort = mockk<ContentCommentAuthorPort>()
    private val reactionPort = mockk<CommentReactionPort>()
    private val publisher = mockk<ApplicationEventPublisher>(relaxed = true)
    private val transactionManager = mockk<PlatformTransactionManager>(relaxed = true)
    private val service =
        ContentCommentService(port, authorPort, publisher, emptyList(), reactionPort, transactionManager)

    @DisplayName("댓글 저장을 커밋한 뒤에 알림 이벤트를 한 번 보낸다")
    @Test
    fun publishesAfterCommit() {
        // given
        every { port.save(any()) } answers { firstArg<ContentComment>() }
        every { authorPort.findNicknames(any()) } returns emptyMap()

        // when
        service.create(command())

        // then
        verifyOrder {
            port.save(any())
            transactionManager.commit(any())
            publisher.publishEvent(any<ContentCommentCreatedEvent>())
        }
        verify(exactly = 1) { publisher.publishEvent(any<ContentCommentCreatedEvent>()) }
    }

    @DisplayName("댓글 저장이 실패하면 되돌리고 알림 이벤트를 보내지 않는다")
    @Test
    fun skipsEventWhenSaveFails() {
        // given
        every { port.save(any()) } throws DataIntegrityViolationException("저장 실패")

        // when
        assertThrows(DataIntegrityViolationException::class.java) { service.create(command()) }

        // then
        verify(exactly = 1) { transactionManager.rollback(any()) }
        verify(exactly = 0) { publisher.publishEvent(any<ContentCommentCreatedEvent>()) }
    }

    @DisplayName("커밋이 실패하면 알림 이벤트를 보내지 않는다")
    @Test
    fun skipsEventWhenCommitFails() {
        // given
        every { port.save(any()) } answers { firstArg<ContentComment>() }
        every { authorPort.findNicknames(any()) } returns emptyMap()
        every { transactionManager.commit(any()) } throws TransactionSystemException("커밋 실패")

        // when
        assertThrows(TransactionSystemException::class.java) { service.create(command()) }

        // then
        verify(exactly = 0) { publisher.publishEvent(any<ContentCommentCreatedEvent>()) }
    }

    @DisplayName("알림 저장이 실패해도 예외를 넘기지 않고 실패 수만 하나 늘린다")
    @Test
    fun countsNotificationFailure() {
        // given
        val registry = SimpleMeterRegistry()
        val txService = mockk<ContentCommentNotificationTxService>()
        every { txService.notify(any()) } throws IllegalStateException("알림 저장 실패")
        val listener = ContentCommentNotificationListener(txService, registry)

        // when
        assertDoesNotThrow { listener.handle(event()) }

        // then
        assertEquals(1.0, count(registry, "failure"))
        assertEquals(0.0, count(registry, "success"))
    }

    @DisplayName("알림 처리가 예외 없이 끝나면 받을 사람이 없어도 성공 수만 하나 늘린다")
    @Test
    fun countsSuccessWithoutRecipient() {
        // given
        val registry = SimpleMeterRegistry()
        val txService = mockk<ContentCommentNotificationTxService>(relaxed = true)
        val listener = ContentCommentNotificationListener(txService, registry)

        // when
        listener.handle(event().copy(parentAuthorId = null))

        // then
        assertEquals(1.0, count(registry, "success"))
        assertEquals(0.0, count(registry, "failure"))
    }

    private fun count(
        registry: SimpleMeterRegistry,
        result: String,
    ): Double = registry.counter(ContentCommentNotificationListener.METRIC, "result", result).count()

    private fun command() =
        CreateContentCommentCommand(
            userId = 7L,
            targetType = ContentTargetType.ARTICLE,
            targetKey = "a1",
            targetTitle = "기사",
            targetPath = "/articles/1",
            contentMarkdown = "댓글",
            parentId = null,
        )

    private fun event() =
        ContentCommentCreatedEvent(
            commentId = 1L,
            actorUserId = 7L,
            targetType = ContentTargetType.ARTICLE,
            targetKey = "a1",
            targetTitle = "기사",
            targetPath = "/articles/1",
            parentAuthorId = 8L,
        )
}
