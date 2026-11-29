package com.sleekydz86.idolglow.wish.infrastructure

import org.flywaydb.core.Flyway
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.testcontainers.postgresql.PostgreSQLContainer
import java.sql.Connection
import java.sql.DriverManager

@DisplayName("시간 칸 찜 마이그레이션")
class SlotWishMigrationTest {
    @Test
    @DisplayName("W4·W7 postgres 마이그레이션이 slot_wishes 를 만들고 같은 회원·칸 고유 제약과 칸 삭제 연쇄를 건다")
    fun postgresMigrationCreatesSlotWishes() {
        // given
        PostgreSQLContainer("postgres:17-alpine").use { container ->
            container.start()

            // when
            Flyway
                .configure()
                .dataSource(container.jdbcUrl, container.username, container.password)
                .locations("classpath:db/migration/postgres")
                .sqlMigrationPrefix("ps")
                .load()
                .migrate()

            // then
            DriverManager.getConnection(container.jdbcUrl, container.username, container.password).use { connection ->
                assertEquals(EXPECTED_COLUMNS, names(connection, COLUMNS_SQL))
                assertEquals(EXPECTED_INDEXES, names(connection, INDEXES_SQL))
                assertEquals(EXPECTED_CONSTRAINTS, names(connection, CONSTRAINTS_SQL))
            }
        }
    }

    private fun names(
        connection: Connection,
        sql: String,
    ): Set<String> =
        connection.prepareStatement(sql).executeQuery().use { rows ->
            buildSet {
                while (rows.next()) add(rows.getString(1))
            }
        }

    companion object {
        private const val COLUMNS_SQL =
            "select column_name from information_schema.columns where table_name = 'slot_wishes'"
        private const val INDEXES_SQL =
            "select indexname from pg_indexes where tablename = 'slot_wishes' and indexname like 'idx_%'"
        private const val CONSTRAINTS_SQL =
            "select conname || ':' || contype::text || ':' || confdeltype::text from pg_constraint " +
                "where conrelid = 'slot_wishes'::regclass and contype in ('u', 'f')"
        private val EXPECTED_COLUMNS = setOf("id", "user_id", "reservation_slot_id", "created_at", "updated_at")
        private val EXPECTED_INDEXES = setOf("idx_slot_wishes_user_created", "idx_slot_wishes_slot")
        private val EXPECTED_CONSTRAINTS =
            setOf(
                "uk_slot_wishes_user_slot:u: ",
                "fk_slot_wishes_user:f:a",
                "fk_slot_wishes_slot:f:c",
            )
    }
}
