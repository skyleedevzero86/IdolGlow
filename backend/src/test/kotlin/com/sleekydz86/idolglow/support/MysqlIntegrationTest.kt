package com.sleekydz86.idolglow.support

import org.springframework.boot.test.context.SpringBootTest
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.testcontainers.mysql.MySQLContainer

@SpringBootTest
@ActiveProfiles("test")
@Suppress("UtilityClassWithPublicConstructor")
abstract class MysqlIntegrationTest {
    companion object {
        private val database: ExistingTestDatabase by lazy { ExistingTestDatabase.mysql() ?: startContainer() }

        private val usesExistingServer: Boolean by lazy { System.getenv("IDOLGLOW_TEST_MYSQL_URL") != null }

        private fun startContainer(): ExistingTestDatabase {
            val container =
                MySQLContainer("mysql:8.4")
                    .withCommand("--innodb-lock-wait-timeout=10")
                    .apply { start() }
            return ExistingTestDatabase(container.jdbcUrl, container.username, container.password)
        }

        @JvmStatic
        @DynamicPropertySource
        fun overrideDatasource(registry: DynamicPropertyRegistry) {
            registry.add("spring.datasource.url") { "${database.jdbcUrl}${separator()}serverTimezone=Asia/Seoul" }
            registry.add("spring.datasource.username") { database.username }
            registry.add("spring.datasource.password") { database.password }
            registry.add("spring.datasource.driver-class-name") { "com.mysql.cj.jdbc.Driver" }
            registry.add("spring.flyway.enabled") { "true" }
            registry.add("spring.flyway.locations") { "classpath:db/migration/mysql" }
            registry.add("spring.flyway.sql-migration-prefix") { "ms" }
            registry.add("spring.jpa.open-in-view") { "false" }
            registry.add("spring.jpa.hibernate.ddl-auto") { "validate" }
            registry.add("spring.jpa.properties.hibernate.dialect") { "org.hibernate.dialect.MySQLDialect" }
            registry.add("spring.datasource.hikari.maximum-pool-size") { if (usesExistingServer) "10" else "30" }
            registry.add("spring.datasource.hikari.connection-init-sql") { "SET SESSION innodb_lock_wait_timeout = 10" }
            registry.add("spring.task.scheduling.enabled") { "false" }
        }

        private fun separator(): String = if ('?' in database.jdbcUrl) "&" else "?"
    }
}
