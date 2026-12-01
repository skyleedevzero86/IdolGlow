package com.sleekydz86.idolglow.eventinfo.infrastructure

import org.flywaydb.core.Flyway
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.testcontainers.containers.JdbcDatabaseContainer
import org.testcontainers.mysql.MySQLContainer
import org.testcontainers.postgresql.PostgreSQLContainer
import java.sql.Connection
import java.sql.DriverManager
import java.sql.SQLException

@DisplayName("무중단 전환 5단계 뒷부분: 옛 수집 시각 칸 지우기")
class ZeroDowntimeContractMigrationTest {
    @DisplayName("postgres 마이그레이션 뒤 옛 칸은 없고 새 칸만 남으며 새 서버 저장은 된다")
    @Test
    fun postgresDropsOldColumn() {
        // given
        PostgreSQLContainer(POSTGRES_IMAGE).use { container ->
            container.start()

            // when
            migrate(container, "classpath:db/migration/postgres", "ps")

            // then
            connect(container).use { connection ->
                assertEquals(listOf("collected_at_tz"), collectedColumns(connection, "public"))
                execute(connection, NEW_SERVER_INSERT.replace("{tz}", "timestamptz '2026-12-01 03:00:00+00'"))
                assertEquals(1L, count(connection, NEW_FILLED))
                assertThrows<SQLException> { execute(connection, OLD_SERVER_INSERT) }
            }
        }
    }

    @DisplayName("mysql 마이그레이션 뒤 옛 칸은 없고 새 칸만 남으며 새 서버 저장은 된다")
    @Test
    fun mysqlDropsOldColumn() {
        // given
        MySQLContainer(MYSQL_IMAGE).use { container ->
            container.start()

            // when
            migrate(container, "classpath:db/migration/mysql", "ms")

            // then
            connect(container).use { connection ->
                assertEquals(listOf("collected_at_tz"), collectedColumns(connection, container.databaseName))
                execute(connection, NEW_SERVER_INSERT.replace("{tz}", "timestamp '2026-12-01 03:00:00'"))
                assertEquals(1L, count(connection, NEW_FILLED))
                assertThrows<SQLException> { execute(connection, OLD_SERVER_INSERT) }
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

    private fun collectedColumns(
        connection: Connection,
        schema: String,
    ): List<String> =
        connection
            .prepareStatement(
                "select column_name from information_schema.columns " +
                    "where table_schema = ? and table_name = 'event_collect_log' " +
                    "and column_name like 'collected_at%' order by column_name",
            ).use { statement ->
                statement.setString(1, schema)
                statement.executeQuery().use { result ->
                    buildList { while (result.next()) add(result.getString(1).lowercase()) }
                }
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
        private const val NEW_FILLED: String =
            "select count(*) from event_collect_log where collected_at_tz is not null"
        private const val NEW_SERVER_INSERT: String =
            "insert into event_collect_log (source, status, item_count, collected_at_tz, created_at, updated_at) " +
                "values ('CONTRACT_NEW', 'SUCCESS', 1, {tz}, current_timestamp, current_timestamp)"
        private const val OLD_SERVER_INSERT: String =
            "insert into event_collect_log (source, status, item_count, collected_at, created_at, updated_at) " +
                "values ('CONTRACT_OLD', 'SUCCESS', 1, timestamp '2026-12-01 12:00:00', " +
                "current_timestamp, current_timestamp)"
    }
}
