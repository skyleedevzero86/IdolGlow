package com.sleekydz86.idolglow.eventinfo.support

import com.sleekydz86.idolglow.eventinfo.application.EventMetaDeadLetterService
import com.sleekydz86.idolglow.eventinfo.application.EventMetaProjectionService
import com.sleekydz86.idolglow.eventinfo.application.FailedEventMetaRecord
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.jdbc.core.JdbcTemplate

interface EventMetaDeadLetterRecordContract {
    val service: EventMetaDeadLetterService
    val jdbc: JdbcTemplate

    @AfterEach
    fun clean() {
        jdbc.update("delete from event_meta_dead_letter where event_id like 'record-test-%'")
    }

    @DisplayName("내용이 글자 null 이거나 이벤트 모양이 아니어도 대신 쓰는 번호로 실패 목록에 남긴다")
    @Test
    fun recordsUnreadablePayload() {
        // given
        val payloads = listOf("null", "", "[]", "깨진 글")

        // when
        val recorded = payloads.mapIndexed { index, payload -> service.record(failed(payload, "record-test-$index")) }

        // then
        assertEquals(List(payloads.size) { true }, recorded)
        assertEquals(payloads, payloads.indices.map { saved("record-test-$it") })
    }

    @DisplayName("저장할 수 없는 NUL 글자는 빼고 나머지 내용을 남긴다")
    @Test
    fun recordsPayloadWithNul() {
        // when
        service.record(failed("앞\u0000뒤", "record-test-nul"))

        // then
        assertEquals("앞뒤", saved("record-test-nul"))
    }

    @DisplayName("저장 한도를 넘는 긴 내용은 앞부분을 남기고 글자를 반으로 자르지 않는다")
    @Test
    fun recordsOversizedPayload() {
        // given
        val payload = "가" + "😀".repeat(20_000)

        // when
        service.record(failed(payload, "record-test-long"))

        // then
        val kept = saved("record-test-long")
        assertEquals("가" + "😀".repeat((kept.length - 1) / 2), kept)
        assertEquals(true, kept.length in 10_000..20_000)
    }

    private fun saved(eventId: String): String =
        jdbc.queryForObject(
            "select payload from event_meta_dead_letter where event_id = ?",
            String::class.java,
            eventId,
        )!!

    private fun failed(
        payload: String,
        fallbackEventId: String,
    ): FailedEventMetaRecord =
        FailedEventMetaRecord(
            consumerName = EventMetaProjectionService.CONSUMER,
            payload = payload,
            errorType = "test",
            fallbackEventId = fallbackEventId,
        )
}
