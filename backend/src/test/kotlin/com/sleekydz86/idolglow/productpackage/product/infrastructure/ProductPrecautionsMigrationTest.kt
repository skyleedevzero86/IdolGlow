package com.sleekydz86.idolglow.productpackage.product.infrastructure

import org.flywaydb.core.Flyway
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.testcontainers.containers.JdbcDatabaseContainer
import org.testcontainers.mysql.MySQLContainer
import org.testcontainers.postgresql.PostgreSQLContainer
import java.sql.Connection
import java.sql.DriverManager

@DisplayName("상품 주의사항 칸 마이그레이션")
class ProductPrecautionsMigrationTest {
    @DisplayName("P-1 PostgreSQL 마이그레이션은 비울 수 있는 text 칸 precautions 를 만들고 2000자를 그대로 저장한다")
    @Test
    fun postgres() {
        // given
        PostgreSQLContainer("postgres:17-alpine").use { container ->
            container.start()
            migrate(container, "classpath:db/migration/postgres", "ps")

            // when
            connect(container).use { connection ->
                val outcome = exercise(connection, "current_schema()")

                // then
                assertEquals(listOf("text", "YES", null, TEXT), outcome)
            }
        }
    }

    @DisplayName("P-1 MySQL 마이그레이션은 비울 수 있는 text 칸 precautions 를 만들고 2000자를 그대로 저장한다")
    @Test
    fun mysql() {
        // given
        MySQLContainer("mysql:8.4").use { container ->
            container.start()
            migrate(container, "classpath:db/migration/mysql", "ms")

            // when
            connect(container).use { connection ->
                val outcome = exercise(connection, "database()")

                // then
                assertEquals(listOf("text", "YES", null, TEXT), outcome)
            }
        }
    }

    private fun exercise(
        connection: Connection,
        schemaFunction: String,
    ): List<String?> {
        val column =
            "select data_type, is_nullable from information_schema.columns " +
                "where table_schema = $schemaFunction and table_name = 'products' and column_name = 'precautions'"
        val (type, nullable) = rowOf(connection, column)
        connection.createStatement().use { it.executeUpdate(insertSql(null)) }
        connection.prepareStatement(insertSql("?")).use {
            it.setString(1, TEXT)
            it.executeUpdate()
        }
        val empty = rowOf(connection, "select precautions, name from products where name = 'empty'").first
        val full = rowOf(connection, "select precautions, name from products where name = 'full'").first
        return listOf(type?.lowercase(), nullable, empty, full)
    }

    private fun insertSql(value: String?): String {
        val name = if (value == null) "'empty'" else "'full'"
        return "insert into products (name, description, created_at, updated_at, precautions) " +
            "values ($name, '마이그레이션', current_timestamp, current_timestamp, ${value ?: "null"})"
    }

    private fun rowOf(
        connection: Connection,
        sql: String,
    ): Pair<String?, String?> =
        connection.createStatement().use { statement ->
            statement.executeQuery(sql).use { rows ->
                rows.next()
                rows.getString(1) to rows.getString(2)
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
        private val TEXT = "줄\n" + "😀".repeat(1998)
    }
}
