package com.sleekydz86.idolglow.productpackage.reservation.infrastructure

import org.flywaydb.core.Flyway
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.testcontainers.containers.JdbcDatabaseContainer
import org.testcontainers.mysql.MySQLContainer
import org.testcontainers.postgresql.PostgreSQLContainer
import java.sql.Connection
import java.sql.DriverManager
import java.sql.SQLException

@DisplayName("상품 허용 인원·허용 개수 칸 마이그레이션")
class ProductCapacityMigrationTest {
    @DisplayName("postgres 에서 기본값은 장소·1인 최대 1·허용 1·상품 허용 1 이고, 범위 밖 값과 허용 수 초과는 거절한다")
    @Test
    fun postgresStoresAndChecksCapacity() {
        // given
        PostgreSQLContainer(POSTGRES_IMAGE).use { container ->
            container.start()
            migrate(container, "classpath:db/migration/postgres", "ps")
            connect(container).use { connection ->
                // when
                val productId = insertProduct(connection, "pg-ok")
                insertSlot(connection, productId, "10:00", "capacity", "10000")
                val defaults = read(connection, PRODUCT_DEFAULTS, productId)
                val slotDefaults = slotDefaults(connection, productId)
                val failures = violations(connection, productId)

                // then
                assertEquals("PLACE|1|1", defaults)
                assertEquals("1|TIME", slotDefaults)
                assertExpectedViolations(failures)
            }
        }
    }

    @DisplayName("mysql 에서 기본값은 장소·1인 최대 1·허용 1·상품 허용 1 이고, 범위 밖 값과 허용 수 초과는 거절한다")
    @Test
    fun mysqlStoresAndChecksCapacity() {
        // given
        MySQLContainer(MYSQL_IMAGE).use { container ->
            container.start()
            migrate(container, "classpath:db/migration/mysql", "ms")
            connect(container).use { connection ->
                // when
                val productId = insertProduct(connection, "my-ok")
                insertSlot(connection, productId, "10:00", "capacity", "10000")
                val defaults = read(connection, PRODUCT_DEFAULTS, productId)
                val slotDefaults = slotDefaults(connection, productId)
                val failures = violations(connection, productId)

                // then
                assertEquals("PLACE|1|1", defaults)
                assertEquals("1|TIME", slotDefaults)
                assertExpectedViolations(failures)
            }
        }
    }

    private fun violations(
        connection: Connection,
        productId: Long,
    ): Map<String, SQLException> =
        mapOf(
            "kind" to fail { execute(connection, "update products set product_kind = 'SHOP' where id = $productId") },
            "limit0" to fail { execute(connection, "update products set per_member_limit = 0 where id = $productId") },
            "limitOver" to
                fail { execute(connection, "update products set per_member_limit = 10001 where id = $productId") },
            "slotOver" to
                fail { execute(connection, "update products set slot_capacity = 10001 where id = $productId") },
            "limitAboveSlot" to
                fail { execute(connection, "update products set per_member_limit = 2 where id = $productId") },
            "capacityOver" to fail { insertSlot(connection, productId, "12:00", "capacity", "10001") },
            "capacityZero" to fail { insertSlot(connection, productId, "13:00", "capacity", "0") },
            "quantityZero" to fail { insertReservationQuantity(connection, productId, 0) },
            "slotKind" to fail { insertSlot(connection, productId, "15:00", "slot_kind", "'SHOP'") },
        )

    private fun assertExpectedViolations(failures: Map<String, SQLException>) {
        assertTrue(failures.getValue("kind").message!!.contains("chk_products_kind"))
        assertTrue(failures.getValue("limit0").message!!.contains("chk_products_per_member_limit"))
        assertTrue(failures.getValue("limitOver").message!!.contains("chk_products_"))
        assertTrue(failures.getValue("slotOver").message!!.contains("chk_products_slot_capacity"))
        assertTrue(failures.getValue("limitAboveSlot").message!!.contains("chk_products_slot_capacity"))
        assertTrue(failures.getValue("capacityOver").message!!.contains("chk_reservation_slots_capacity"))
        assertTrue(failures.getValue("capacityZero").message!!.contains("chk_reservation_slots_capacity"))
        assertTrue(failures.getValue("quantityZero").message!!.contains("chk_reservations_quantity"))
        assertTrue(failures.getValue("slotKind").message!!.contains("chk_reservation_slots_kind"))
    }

    private fun fail(block: () -> Unit): SQLException = assertThrows<SQLException> { block() }

    private fun slotDefaults(
        connection: Connection,
        productId: Long,
    ): String {
        insertSlot(connection, productId, "11:00", "admin_note", "null")
        return read(connection, SLOT_DEFAULTS, productId)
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

    private fun execute(
        connection: Connection,
        sql: String,
    ) {
        connection.createStatement().use { it.execute(sql) }
    }

    private fun insertProduct(
        connection: Connection,
        name: String,
    ): Long {
        execute(
            connection,
            "insert into products (name, description, base_price, created_at, updated_at) " +
                "values ('$name', '설명', 0, current_timestamp, current_timestamp)",
        )
        return read(connection, "select max(id) from products where name = '$name' and 0 < ?", 1L).toLong()
    }

    private fun insertSlot(
        connection: Connection,
        productId: Long,
        start: String,
        columns: String,
        values: String,
    ) {
        val end = "%02d:00".format(start.substring(0, 2).toInt() + 1)
        execute(
            connection,
            "insert into reservation_slots " +
                "(product_id, reservation_date, start_time, end_time, $columns, created_at, updated_at) " +
                "values ($productId, '2026-12-20', '$start', '$end', $values, current_timestamp, current_timestamp)",
        )
    }

    private fun insertReservationQuantity(
        connection: Connection,
        productId: Long,
        quantity: Int,
    ) {
        val slotId =
            read(connection, "select min(id) from reservation_slots where product_id = ?", productId).toLong()
        execute(
            connection,
            "insert into reservations (reservation_slot_id, user_id, visit_date, visit_start_time, visit_end_time, " +
                "total_price, status, quantity, created_at, updated_at) values ($slotId, 1, '2026-12-20', " +
                "'10:00', '11:00', 0, 'PENDING', $quantity, current_timestamp, current_timestamp)",
        )
    }

    private fun read(
        connection: Connection,
        sql: String,
        id: Long,
    ): String =
        connection.prepareStatement(sql).use { statement ->
            statement.setLong(1, id)
            statement.executeQuery().use { result ->
                result.next()
                result.getString(1)
            }
        }

    companion object {
        private const val POSTGRES_IMAGE: String = "postgres:17-alpine"
        private const val MYSQL_IMAGE: String = "mysql:8.4"
        private const val PRODUCT_DEFAULTS: String =
            "select concat(product_kind, '|', per_member_limit, '|', slot_capacity) from products where id = ?"
        private const val SLOT_DEFAULTS: String =
            "select concat(capacity, '|', slot_kind) " +
                "from reservation_slots where product_id = ? and start_time = '11:00'"
    }
}
