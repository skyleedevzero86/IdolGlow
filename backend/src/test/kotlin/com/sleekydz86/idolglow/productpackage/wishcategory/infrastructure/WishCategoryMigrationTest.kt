package com.sleekydz86.idolglow.productpackage.wishcategory.infrastructure

import org.flywaydb.core.Flyway
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.testcontainers.containers.JdbcDatabaseContainer
import org.testcontainers.mysql.MySQLContainer
import org.testcontainers.postgresql.PostgreSQLContainer
import java.sql.Connection
import java.sql.DriverManager
import java.sql.SQLException

@DisplayName("WISH 분류 테이블 마이그레이션")
class WishCategoryMigrationTest {
    @DisplayName("K-17·K-18 PostgreSQL 마이그레이션은 처음 분류 24개와 태그 64개를 넣고 제약을 어기는 행은 한 가지씩 막는다")
    @Test
    fun postgres() {
        // given
        PostgreSQLContainer("postgres:17-alpine").use { container ->
            container.start()
            migrate(container, "classpath:db/migration/postgres", "ps")

            // when
            connect(container).use { connection ->
                val seeded = seededCounts(connection)
                val failures = violations(connection)
                val afterDelete = deleteCascades(connection)

                // then
                assertEquals(SEEDED, seeded)
                assertEquals(VIOLATION_COUNT, failures.size)
                assertEquals(0, afterDelete)
            }
        }
    }

    @DisplayName("K-17·K-18 MySQL 마이그레이션은 처음 분류 24개와 태그 64개를 넣고 제약을 어기는 행은 한 가지씩 막는다")
    @Test
    fun mysql() {
        // given
        MySQLContainer("mysql:8.4").use { container ->
            container.start()
            migrate(container, "classpath:db/migration/mysql", "ms")

            // when
            connect(container).use { connection ->
                val seeded = seededCounts(connection)
                val failures = violations(connection)
                val afterDelete = deleteCascades(connection)

                // then
                assertEquals(SEEDED, seeded)
                assertEquals(VIOLATION_COUNT, failures.size)
                assertEquals(0, afterDelete)
            }
        }
    }

    private fun seededCounts(connection: Connection): List<Int> =
        listOf(
            count(connection, "select count(*) from wish_categories"),
            count(connection, "select count(*) from wish_categories where group_code = 'TRAVEL'"),
            count(connection, "select count(*) from wish_category_tags"),
            count(connection, "select count(*) from wish_categories where filter_type = 'HOT' and name_ko = '뜨거워'"),
            count(
                connection,
                "select count(*) from wish_categories where filter_type = 'EVENT_SALE' and name_ko = '예약 판매'",
            ),
            count(
                connection,
                "select count(*) from wish_categories where name_ja is null or name_zh is null or name_en is null",
            ),
        )

    private fun violations(connection: Connection): List<String?> =
        listOf(
            { insertCategory(connection, group = "ASIA") },
            { insertCategory(connection, filter = "NEW") },
            { insertCategory(connection, sortOrder = -1) },
            { insertCategory(connection, nameKey = "뜨거워") },
            { insertTag(connection, "퍼스널컬러") },
        ).mapNotNull { action ->
            try {
                action()
                null
            } catch (ex: SQLException) {
                ex.sqlState ?: "unknown"
            }
        }

    private fun deleteCascades(connection: Connection): Int {
        val id = categoryId(connection, "색상 분석", "BEAUTY")
        connection.createStatement().use { it.executeUpdate("delete from wish_categories where id = $id") }
        return count(connection, "select count(*) from wish_category_tags where category_id = $id")
    }

    private fun insertCategory(
        connection: Connection,
        group: String = "TRAVEL",
        filter: String = "TAG",
        sortOrder: Int = 0,
        nameKey: String = "새 분류",
    ) {
        connection
            .prepareStatement(
                """
                insert into wish_categories (group_code, filter_type, name_ko, name_key, sort_order, visible,
                    created_at, updated_at)
                values (?, ?, '새 분류', ?, ?, true, current_timestamp, current_timestamp)
                """.trimIndent(),
            ).use { statement ->
                statement.setString(1, group)
                statement.setString(2, filter)
                statement.setString(3, nameKey)
                statement.setInt(4, sortOrder)
                statement.executeUpdate()
            }
    }

    private fun insertTag(
        connection: Connection,
        tag: String,
    ) {
        val id = categoryId(connection, "색상 분석", "TRAVEL")
        val sql = "insert into wish_category_tags (category_id, tag_name) values (?, ?)"
        connection.prepareStatement(sql).use { statement ->
            statement.setLong(1, id)
            statement.setString(2, tag)
            statement.executeUpdate()
        }
    }

    private fun categoryId(
        connection: Connection,
        name: String,
        group: String,
    ): Long {
        val sql = "select id from wish_categories where name_ko = ? and group_code = ?"
        return connection.prepareStatement(sql).use { statement ->
            statement.setString(1, name)
            statement.setString(2, group)
            statement.executeQuery().use { rows ->
                rows.next()
                rows.getLong(1)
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

    private fun count(
        connection: Connection,
        sql: String,
    ): Int =
        connection.createStatement().use { statement ->
            statement.executeQuery(sql).use { rows ->
                rows.next()
                rows.getInt(1)
            }
        }

    companion object {
        private val SEEDED = listOf(24, 17, 64, 1, 1, 0)
        private const val VIOLATION_COUNT = 5
    }
}
