package com.sleekydz86.idolglow.support

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.testcontainers.postgresql.PostgreSQLContainer

@SpringBootTest
@ActiveProfiles("test")
@DisplayName("포스트그레스 Flyway 스키마와 JPA 엔티티 일치")
class PostgresFlywayValidationTest {
    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @DisplayName("ps 마이그레이션으로 만든 DB 에서 ddl-auto validate 로 서버 문맥이 뜨고 열람 표시 해시 칸은 CHAR 다")
    @Test
    fun entitiesMatchFlywaySchema() {
        // given
        val query =
            "select data_type from information_schema.columns " +
                "where table_name = 'archive_place_view_marks' and column_name = 'visitor_hash'"

        // when
        val dataType = jdbcTemplate.queryForObject(query, String::class.java)

        // then
        assertEquals("character", dataType)
    }

    companion object {
        @JvmStatic
        val postgres: PostgreSQLContainer = PostgreSQLContainer("postgres:17-alpine").apply { start() }

        @JvmStatic
        @DynamicPropertySource
        fun overrideDatasource(registry: DynamicPropertyRegistry) {
            registry.add("spring.datasource.url", postgres::getJdbcUrl)
            registry.add("spring.datasource.username", postgres::getUsername)
            registry.add("spring.datasource.password", postgres::getPassword)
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
