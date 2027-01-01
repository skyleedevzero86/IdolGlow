package com.sleekydz86.idolglow.support

import org.springframework.boot.test.context.SpringBootTest
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.testcontainers.postgresql.PostgreSQLContainer

@SpringBootTest
@ActiveProfiles("test")
@Suppress("UtilityClassWithPublicConstructor")
abstract class PostgresIntegrationTest {
    companion object {
        private const val MAX_CONNECTIONS = 300

        private val database: ExistingTestDatabase by lazy { ExistingTestDatabase.postgres() ?: startContainer() }

        private val usesExistingServer: Boolean by lazy { System.getenv("IDOLGLOW_TEST_PG_URL") != null }

        private fun startContainer(): ExistingTestDatabase {
            val container =
                PostgreSQLContainer("postgres:17-alpine")
                    .withCommand("postgres", "-c", "max_connections=$MAX_CONNECTIONS")
                    .apply { start() }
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
            registry.add("spring.jpa.open-in-view") { "false" }
            registry.add("spring.jpa.hibernate.ddl-auto") { "create" }
            registry.add("spring.datasource.hikari.maximum-pool-size") { if (usesExistingServer) "10" else "30" }
            registry.add("spring.datasource.hikari.minimum-idle") { if (usesExistingServer) "0" else "2" }
            registry.add("spring.datasource.hikari.idle-timeout") { "10000" }
            registry.add("spring.datasource.hikari.connection-init-sql") { "SET lock_timeout TO '3s'" }
            registry.add("payment.toss.enabled") { "true" }
            registry.add("payment.toss.use-toss-provider") { "true" }
            registry.add("payment.toss.secret-key") { "test-toss-secret" }
            registry.add("payment.toss.client-key") { "test-client" }
            registry.add("spring.task.scheduling.enabled") { "false" }
        }
    }
}
