package com.sleekydz86.idolglow.productpackage.product.infrastructure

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

@DisplayName("상품 판매 기간 칸 마이그레이션")
class ProductSalePeriodMigrationTest {
    @DisplayName("postgres 에서 판매 기간을 저장하고 읽으며, 한쪽만 있거나 종료가 시작보다 늦지 않으면 거절한다")
    @Test
    fun postgresStoresAndChecksSalePeriod() {
        // given
        PostgreSQLContainer(POSTGRES_IMAGE).use { container ->
            container.start()
            migrate(container, "classpath:db/migration/postgres", "ps")
            connect(container).use { connection ->
                // when
                insert(connection, "'2026-11-01 09:00:00'", "'2026-12-01 01:00:00'", "pg-ok")
                val startOnly =
                    assertThrows<SQLException> { insert(connection, "'2026-11-01 09:00:00'", "null", "pg-a") }
                val sameTime =
                    assertThrows<SQLException> {
                        insert(connection, "'2026-11-01 09:00:00'", "'2026-11-01 09:00:00'", "pg-b")
                    }

                // then
                assertEquals("2026-11-01 09:00:00|2026-12-01 01:00:00", read(connection, POSTGRES_READ, "pg-ok"))
                assertEquals(true, startOnly.message!!.contains("chk_products_sale_period"))
                assertEquals(true, sameTime.message!!.contains("chk_products_sale_period"))
            }
        }
    }

    @DisplayName("mysql 에서 판매 기간을 저장하고 읽으며, 한쪽만 있거나 종료가 시작보다 늦지 않으면 거절한다")
    @Test
    fun mysqlStoresAndChecksSalePeriod() {
        // given
        MySQLContainer(MYSQL_IMAGE).use { container ->
            container.start()
            migrate(container, "classpath:db/migration/mysql", "ms")
            connect(container).use { connection ->
                // when
                insert(connection, "'2026-11-01 09:00:00'", "'2026-12-01 01:00:00'", "my-ok")
                val endOnly = assertThrows<SQLException> { insert(connection, "null", "'2026-12-01 01:00:00'", "my-a") }
                val endBefore =
                    assertThrows<SQLException> {
                        insert(connection, "'2026-11-01 09:00:00'", "'2026-11-01 08:00:00'", "my-b")
                    }

                // then
                assertEquals("2026-11-01 09:00:00|2026-12-01 01:00:00", read(connection, MYSQL_READ, "my-ok"))
                assertEquals(true, endOnly.message!!.contains("chk_products_sale_period"))
                assertEquals(true, endBefore.message!!.contains("chk_products_sale_period"))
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

    private fun insert(
        connection: Connection,
        start: String,
        end: String,
        name: String,
    ) {
        connection.createStatement().use {
            it.execute(
                "insert into products " +
                    "(name, description, base_price, sale_starts_at, sale_ends_at, created_at, updated_at) " +
                    "values ('$name', '설명', 0, $start, $end, current_timestamp, current_timestamp)",
            )
        }
    }

    private fun read(
        connection: Connection,
        sql: String,
        name: String,
    ): String =
        connection.prepareStatement(sql).use { statement ->
            statement.setString(1, name)
            statement.executeQuery().use { result ->
                result.next()
                result.getString(1)
            }
        }

    companion object {
        private const val POSTGRES_IMAGE: String = "postgres:17-alpine"
        private const val MYSQL_IMAGE: String = "mysql:8.4"
        private const val POSTGRES_READ: String =
            "select to_char(sale_starts_at, 'YYYY-MM-DD HH24:MI:SS') || '|' || " +
                "to_char(sale_ends_at, 'YYYY-MM-DD HH24:MI:SS') from products where name = ?"
        private const val MYSQL_READ: String =
            "select concat(date_format(sale_starts_at, '%Y-%m-%d %H:%i:%s'), '|', " +
                "date_format(sale_ends_at, '%Y-%m-%d %H:%i:%s')) from products where name = ?"
    }
}
