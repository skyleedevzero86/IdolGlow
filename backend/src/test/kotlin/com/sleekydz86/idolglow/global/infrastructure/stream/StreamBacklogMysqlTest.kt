package com.sleekydz86.idolglow.global.infrastructure.stream

import com.sleekydz86.idolglow.support.MysqlIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import java.time.LocalDateTime

@DisplayName("MySQL 에서 이벤트 흐름 적체 조회")
class StreamBacklogMysqlTest : MysqlIntegrationTest() {
    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var reader: StreamBacklogReader

    private lateinit var seed: StreamRowSeed

    private val base = LocalDateTime.of(2026, 12, 8, 10, 0)

    @BeforeEach
    fun setUp() {
        seed = StreamRowSeed(jdbcTemplate)
        clean()
    }

    @AfterEach
    fun clean() {
        seed.clean()
    }

    @DisplayName("보내지 않은 건과 다시 처리하지 않은 실패만 세고 아카이브 대상은 종류:변경과 번호로 읽는다")
    @Test
    fun readsBacklogOnMysql() {
        // given
        val oldest = seed.archiveOutbox(base, targetId = 30)
        seed.archiveOutbox(base.plusHours(1), targetId = 31)
        seed.archiveOutbox(base.minusDays(1), targetId = 32, sentAt = base)
        seed.eventOutbox(base)
        seed.deadLetter("archive_dead_letter")
        seed.deadLetter("archive_dead_letter", reprocessedAt = base)

        // when
        val archive = reader.backlog(StreamKind.ARCHIVE)
        val event = reader.counts(StreamKind.EVENT)

        // then
        assertEquals(2, archive.unsent)
        assertEquals(base, archive.oldestUnsentAt)
        assertEquals(1, archive.pendingDeadLetters)
        assertEquals(oldest, archive.oldestUnsent.first().eventId)
        assertEquals("SCHOOL:UPDATED", archive.oldestUnsent.first().type)
        assertEquals("30", archive.oldestUnsent.first().target)
        assertEquals(1, event.unsent)
        assertEquals(0, event.pendingDeadLetters)
    }
}
