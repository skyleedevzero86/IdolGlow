package com.sleekydz86.idolglow.archive.application

import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import com.sleekydz86.idolglow.archive.application.port.out.ArchiveOutboxPort
import com.sleekydz86.idolglow.archive.domain.ArchiveChangeType
import com.sleekydz86.idolglow.archive.domain.ArchiveOutbox
import com.sleekydz86.idolglow.archive.domain.ArchiveTargetType
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.slf4j.LoggerFactory
import org.springframework.kafka.core.KafkaTemplate
import org.springframework.kafka.support.SendResult
import java.util.concurrent.CompletableFuture

@DisplayName("아카이브 중계 실패")
class ArchiveOutboxRelayFailureTest {
    private val archiveOutboxPort = mockk<ArchiveOutboxPort>()
    private val archiveOutboxTxService = mockk<ArchiveOutboxTxService>(relaxed = true)
    private val archiveMetaProjectionService = mockk<ArchiveMetaProjectionService>()
    private val kafkaTemplate = mockk<KafkaTemplate<String, String>>()
    private val relay =
        ArchiveOutboxRelay(
            archiveOutboxPort,
            archiveOutboxTxService,
            archiveMetaProjectionService,
            kafkaTemplate,
            mockk(relaxed = true),
            ArchiveStreamProperties(),
        )
    private val logger = LoggerFactory.getLogger(ArchiveOutboxRelay::class.java) as Logger
    private val appender = ListAppender<ILoggingEvent>()

    @BeforeEach
    fun attach() {
        appender.start()
        logger.addAppender(appender)
    }

    @AfterEach
    fun detach() {
        logger.detachAppender(appender)
    }

    @DisplayName("앞 변경을 보내지 못하면 뒤 변경은 보내지 않고 실패 기록에 원인 예외가 붙는다")
    @Test
    fun stopsAtFirstFailureAndLogsCause() {
        // given
        val rows = listOf(outbox(1), outbox(2), outbox(3))
        every { archiveOutboxPort.findUnsent(any()) } returns rows
        every { kafkaTemplate.send(any<String>(), "ARTICLE:1", any<String>()) } returns sent()
        every { kafkaTemplate.send(any<String>(), "ARTICLE:2", any<String>()) } returns
            CompletableFuture.failedFuture(IllegalStateException(CAUSE))

        // when
        val sentCount = relay.relayOnce()

        // then
        assertEquals(1, sentCount)
        verify(exactly = 1) { archiveOutboxTxService.markSent(1) }
        verify(exactly = 0) { archiveOutboxTxService.markSent(2) }
        verify(exactly = 0) { kafkaTemplate.send(any<String>(), "ARTICLE:3", any<String>()) }
        assertEquals(1, appender.list.size)
        assertEquals(CAUSE, rootMessage(appender.list.single()))
    }

    private fun rootMessage(event: ILoggingEvent): String? {
        var proxy = event.throwableProxy
        while (proxy?.cause != null) proxy = proxy.cause
        return proxy?.message
    }

    private fun sent(): CompletableFuture<SendResult<String, String>> = CompletableFuture.completedFuture(mockk())

    private fun outbox(id: Long): ArchiveOutbox =
        ArchiveOutbox(
            id = id,
            eventId = "event-%d".format(id),
            targetType = ArchiveTargetType.ARTICLE,
            targetId = id,
            changeType = ArchiveChangeType.UPDATED,
            version = 1,
            payload = "{}",
            schemaVersion = 1,
        )

    companion object {
        private const val CAUSE = "브로커에 닿지 못함"
    }
}
