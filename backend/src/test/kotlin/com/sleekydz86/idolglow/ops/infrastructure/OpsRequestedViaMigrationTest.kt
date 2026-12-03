package com.sleekydz86.idolglow.ops.infrastructure

import org.flywaydb.core.Flyway
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.testcontainers.containers.JdbcDatabaseContainer
import org.testcontainers.mysql.MySQLContainer
import org.testcontainers.postgresql.PostgreSQLContainer
import java.sql.Connection
import java.sql.DriverManager

@DisplayName("운영 변경 요청 관리자 칸 마이그레이션")
class OpsRequestedViaMigrationTest {
    @DisplayName("postgres 에서 요청 관리자 칸에 값을 저장하고 비워 둘 수도 있다")
    @Test
    fun postgresStoresRequestedVia() {
        // given
        PostgreSQLContainer(POSTGRES_IMAGE).use { container ->
            container.start()
            migrate(container, "classpath:db/migration/postgres", "ps")
            connect(container).use { connection ->
                // when
                val stored = insertAndRead(connection)

                // then
                assertEquals(listOf("7", "null"), stored)
            }
        }
    }

    @DisplayName("mysql 에서 요청 관리자 칸에 값을 저장하고 비워 둘 수도 있다")
    @Test
    fun mysqlStoresRequestedVia() {
        // given
        MySQLContainer(MYSQL_IMAGE).use { container ->
            container.start()
            migrate(container, "classpath:db/migration/mysql", "ms")
            connect(container).use { connection ->
                // when
                val stored = insertAndRead(connection)

                // then
                assertEquals(listOf("7", "null"), stored)
            }
        }
    }

    private fun insertAndRead(connection: Connection): List<String> {
        insert(connection, "with-caller", "7")
        insert(connection, "old-row", "null")
        return connection.createStatement().use { statement ->
            statement
                .executeQuery(
                    "select requested_via_user_id from ops_change_request " +
                        "where target in ('with-caller', 'old-row') order by id",
                ).use { rows ->
                    generateSequence { if (rows.next()) rows.getString(1) ?: "null" else null }.toList()
                }
        }
    }

    private fun insert(
        connection: Connection,
        target: String,
        requestedVia: String,
    ) {
        connection.createStatement().use {
            it.execute(
                "insert into ops_change_request " +
                    "(type, target, payload, requested_by, requested_by_kind, status, requested_via_user_id) " +
                    "values ('CONTENT_COMMENT_MODERATION', '$target', '{}', " +
                    "'agent', 'AGENT', 'REQUESTED', $requestedVia)",
            )
        }
    }

    private fun migrate(
        container: JdbcDatabaseContainer<*>,
        location: String,
        prefix: String,
    ) {
        Flyway
            .configure()
            .dataSource(container.jdbcUrl, container.username, container.password)
            .locations(location)
            .sqlMigrationPrefix(prefix)
            .load()
            .migrate()
    }

    private fun connect(container: JdbcDatabaseContainer<*>): Connection =
        DriverManager.getConnection(container.jdbcUrl, container.username, container.password)

    companion object {
        private const val POSTGRES_IMAGE: String = "postgres:17-alpine"
        private const val MYSQL_IMAGE: String = "mysql:8.4"
    }
}
