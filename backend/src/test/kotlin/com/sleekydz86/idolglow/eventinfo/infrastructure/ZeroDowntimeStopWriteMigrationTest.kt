package com.sleekydz86.idolglow.eventinfo.infrastructure

import org.flywaydb.core.Flyway
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.testcontainers.containers.JdbcDatabaseContainer
import org.testcontainers.mysql.MySQLContainer
import org.testcontainers.postgresql.PostgreSQLContainer
import java.sql.Connection
import java.sql.DriverManager

@DisplayName("무중단 전환 5단계 앞부분: 옛 수집 시각 칸을 비어 있어도 되게 바꾸기")
class ZeroDowntimeStopWriteMigrationTest {
    @DisplayName("postgres 마이그레이션 뒤 옛 칸 없이 쓰는 새 서버와 옛 칸에 쓰는 옛 서버가 모두 저장된다")
    @Test
    fun postgresAcceptsNewAndOldServerWrites() {
        // given
        PostgreSQLContainer(POSTGRES_IMAGE).use { container ->
            container.start()
            migrate(container, "classpath:db/migration/postgres", "ps")

            connect(container).use { connection ->
                // when
                execute(connection, NEW_SERVER_INSERT.replace("{tz}", "timestamptz '2026-12-01 03:00:00+00'"))
                execute(connection, OLD_SERVER_INSERT.replace("{tz}", "timestamptz '2026-12-01 03:00:00+00'"))

                // then
                assertEquals("YES", nullable(connection, "public"))
                assertEquals(1L, count(connection, OLD_EMPTY))
                assertEquals(2L, count(connection, NEW_FILLED))
            }
        }
    }

    @DisplayName("mysql 마이그레이션 뒤 옛 칸 없이 쓰는 새 서버와 옛 칸에 쓰는 옛 서버가 모두 저장된다")
    @Test
    fun mysqlAcceptsNewAndOldServerWrites() {
        // given
        MySQLContainer(MYSQL_IMAGE).use { container ->
            container.start()
            migrate(container, "classpath:db/migration/mysql", "ms")

            connect(container).use { connection ->
                // when
                execute(connection, NEW_SERVER_INSERT.replace("{tz}", "timestamp '2026-12-01 03:00:00'"))
                execute(connection, OLD_SERVER_INSERT.replace("{tz}", "timestamp '2026-12-01 03:00:00'"))

                // then
                assertEquals("YES", nullable(connection, container.databaseName))
                assertEquals(1L, count(connection, OLD_EMPTY))
                assertEquals(2L, count(connection, NEW_FILLED))
            }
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

    private fun nullable(
        connection: Connection,
        schema: String,
    ): String? =
        connection
            .prepareStatement(
                "select is_nullable from information_schema.columns " +
                    "where table_schema = ? and table_name = 'event_collect_log' and column_name = 'collected_at'",
            ).use { statement ->
                statement.setString(1, schema)
                statement.executeQuery().use { result -> if (result.next()) result.getString(1) else null }
            }

    private fun count(
        connection: Connection,
        sql: String,
    ): Long =
        connection.createStatement().use { statement ->
            statement.executeQuery(sql).use { result ->
                result.next()
                result.getLong(1)
            }
        }

    private fun execute(
        connection: Connection,
        sql: String,
    ) {
        connection.createStatement().use { it.execute(sql) }
    }

    companion object {
        private const val POSTGRES_IMAGE: String = "postgres:17-alpine"
        private const val MYSQL_IMAGE: String = "mysql:8.4"
        private const val OLD_EMPTY: String =
            "select count(*) from event_collect_log where collected_at is null"
        private const val NEW_FILLED: String =
            "select count(*) from event_collect_log where collected_at_tz is not null"
        private const val NEW_SERVER_INSERT: String =
            "insert into event_collect_log (source, status, item_count, collected_at_tz, created_at, updated_at) " +
                "values ('STOP_WRITE_NEW', 'SUCCESS', 1, {tz}, current_timestamp, current_timestamp)"
        private const val OLD_SERVER_INSERT: String =
            "insert into event_collect_log " +
                "(source, status, item_count, collected_at, collected_at_tz, created_at, updated_at) " +
                "values ('STOP_WRITE_OLD', 'SUCCESS', 1, timestamp '2026-12-01 12:00:00', {tz}, " +
                "current_timestamp, current_timestamp)"
    }
}
