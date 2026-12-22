package com.sleekydz86.idolglow.ops.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

@DisplayName("복구 실행 결과 구분")
class OpsRecoveryOutcomeTest {
    @DisplayName("건별 결과로 전체 성공, 부분 성공, 실패를 가른다")
    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(
        "PROCESSED;PROCESSED, SUCCEEDED",
        "PROCESSED;SKIPPED, SUCCEEDED",
        "SKIPPED, SUCCEEDED",
        "PROCESSED;FAILED, PARTIAL",
        "SKIPPED;FAILED;FAILED, PARTIAL",
        "FAILED;FAILED, FAILED",
        "PENDING, FAILED",
        "PROCESSED;PENDING, PARTIAL",
    )
    fun outcomeOf(
        statuses: String,
        expected: OpsRecoveryOutcome,
    ) {
        // given
        val items = statuses.split(";").map(OpsRecoveryItemStatus::valueOf)

        // when
        val outcome = OpsRecoveryOutcome.of(items)

        // then
        assertEquals(expected, outcome)
    }
}
