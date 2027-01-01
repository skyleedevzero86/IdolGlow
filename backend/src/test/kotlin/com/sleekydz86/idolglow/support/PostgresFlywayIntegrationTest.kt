package com.sleekydz86.idolglow.support

import org.springframework.boot.test.context.SpringBootTest
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.testcontainers.postgresql.PostgreSQLContainer

@SpringBootTest
@ActiveProfiles("test")
@Suppress("UtilityClassWithPublicConstructor")
abstract class PostgresFlywayIntegrationTest {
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
            registry.add("spring.jpa.open-in-view") { "false" }
            registry.add("spring.jpa.hibernate.ddl-auto") { "validate" }
            registry.add("spring.task.scheduling.enabled") { "false" }
        }
    }
}
