package com.sleekydz86.idolglow.ops.infrastructure

import com.sleekydz86.idolglow.support.MysqlIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import java.util.UUID

@DisplayName("운영 장애 표 ms 마이그레이션 제약 (MySQL)")
class OpsIncidentSchemaMysqlTest : MysqlIntegrationTest() {
    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    private lateinit var assertions: OpsIncidentSchemaAssertions

    @AfterEach
    fun removeInsertedRows() {
        assertEquals(0, assertions.cleanUp())
    }

    @DisplayName("같은 규칙·지문·시작 시각의 경보는 두 번째 행이 막히고 한 행만 남는다")
    @Test
    fun duplicateAlertIsRejected() {
        // given
        assertions = OpsIncidentSchemaAssertions(jdbcTemplate, UUID.randomUUID().toString().take(16))

        // when
        // then
        assertions.duplicateAlertIsRejected()
    }

    @DisplayName("정한 네 상태 밖의 장애 상태는 저장되지 않는다")
    @Test
    fun unknownStatusIsRejected() {
        // given
        assertions = OpsIncidentSchemaAssertions(jdbcTemplate, UUID.randomUUID().toString().take(16))

        // when
        // then
        assertions.unknownStatusIsRejected()
    }

    @DisplayName("같은 장애 기록에 요청·승인 상태의 실패 건 다시 처리 요청은 하나만 저장되고 거절된 요청과 다른 변경 종류는 막지 않는다")
    @Test
    fun activeReprocessRequestIsUnique() {
        // given
        assertions = OpsIncidentSchemaAssertions(jdbcTemplate, UUID.randomUUID().toString().take(16))

        // when
        // then
        assertions.activeReprocessRequestIsUnique()
    }

    @DisplayName("운영 변경 요청 하나에 실행 작업 하나, 작업 하나에 같은 실패 건 하나만, 작업 상태는 정한 값만 저장된다")
    @Test
    fun oneJobPerRequestAndOneItemPerDeadLetter() {
        // given
        assertions = OpsIncidentSchemaAssertions(jdbcTemplate, UUID.randomUUID().toString().take(16))

        // when
        // then
        assertions.oneJobPerRequestAndOneItemPerDeadLetter()
    }
}
