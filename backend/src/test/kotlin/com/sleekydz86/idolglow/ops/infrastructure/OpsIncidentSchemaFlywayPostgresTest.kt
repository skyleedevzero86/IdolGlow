package com.sleekydz86.idolglow.ops.infrastructure

import com.sleekydz86.idolglow.support.ExistingTestDatabase
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.testcontainers.postgresql.PostgreSQLContainer
import java.util.UUID

@SpringBootTest
@ActiveProfiles("test")
@DisplayName("운영 장애 표 ps 마이그레이션 제약과 엔티티 일치 (PostgreSQL)")
class OpsIncidentSchemaFlywayPostgresTest {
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

    companion object {
        private val database: ExistingTestDatabase by lazy { ExistingTestDatabase.postgres() ?: startContainer() }

        private fun startContainer(): ExistingTestDatabase {
            val container = PostgreSQLContainer("postgres:17-alpine").apply { start() }
            return ExistingTestDatabase(container.jdbcUrl, container.username, container.password)
        }

        @JvmStatic
        @DynamicPropertySource
        fun overrideDatasource(registry: DynamicPropertyRegistry) {
            registry.add("spring.datasource.url") { database.jdbcUrl }
            registry.add("spring.datasource.username") { database.username }
            registry.add("spring.datasource.password") { database.password }
            registry.add("spring.datasource.driver-class-name") { "org.postgresql.Driver" }
            registry.add("spring.jpa.properties.hibernate.dialect") { "org.hibernate.dialect.PostgreSQLDialect" }
            registry.add("spring.flyway.enabled") { "true" }
            registry.add("spring.flyway.locations") { "classpath:db/migration/postgres" }
            registry.add("spring.flyway.sql-migration-prefix") { "ps" }
            registry.add("spring.jpa.hibernate.ddl-auto") { "validate" }
            registry.add("spring.task.scheduling.enabled") { "false" }
        }
    }
}
