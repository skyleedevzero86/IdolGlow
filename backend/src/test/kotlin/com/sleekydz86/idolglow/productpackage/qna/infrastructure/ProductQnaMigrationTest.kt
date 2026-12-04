package com.sleekydz86.idolglow.productpackage.qna.infrastructure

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

@DisplayName("상품 Q&A 테이블 마이그레이션")
class ProductQnaMigrationTest {
    @DisplayName("Q-7·Q-23 PostgreSQL 은 답변 짝이 안 맞는 행을 막고 상품을 지우면 질문도 함께 지운다")
    @Test
    fun postgres() {
        // given
        PostgreSQLContainer("postgres:17-alpine").use { container ->
            container.start()
            migrate(container, "classpath:db/migration/postgres", "ps")

            // when
            connect(container).use { connection ->
                val outcome = exercise(connection, "returning id")

                // then
                assertEquals(EXPECTED, outcome)
            }
        }
    }

    @DisplayName("Q-7·Q-23 MySQL 은 답변 짝이 안 맞는 행을 막고 상품을 지우면 질문도 함께 지운다")
    @Test
    fun mysql() {
        // given
        MySQLContainer("mysql:8.4").use { container ->
            container.start()
            migrate(container, "classpath:db/migration/mysql", "ms")

            // when
            connect(container).use { connection ->
                val outcome = exercise(connection, null)

                // then
                assertEquals(EXPECTED, outcome)
            }
        }
    }

    private fun exercise(
        connection: Connection,
        returning: String?,
    ): List<Any> {
        val userId = insertAndGetId(connection, userSql(), returning)
        val productId = insertAndGetId(connection, PRODUCT_SQL, returning)
        val answerOnly = rejected(connection, qnaSql(productId, userId, "'답변만'", "null", "null"))
        val byOnly = rejected(connection, qnaSql(productId, userId, "null", "$userId", "null"))
        val complete = rejected(connection, qnaSql(productId, userId, "'답변'", "$userId", "current_timestamp"))
        val unanswered = rejected(connection, qnaSql(productId, userId, "null", "null", "null"))
        val before = count(connection, "select count(*) from product_qnas where product_id = $productId")
        connection.createStatement().use { it.executeUpdate("delete from products where id = $productId") }
        val after = count(connection, "select count(*) from product_qnas where product_id = $productId")
        return listOf(answerOnly, byOnly, complete, unanswered, before, after)
    }

    private fun userSql(): String =
        """
        insert into users (email, nickname, role) values ('mig@test.com', 'mig', 'USER')
        """.trimIndent()

    private fun qnaSql(
        productId: Long,
        userId: Long,
        answer: String,
        answeredBy: String,
        answeredAt: String,
    ): String =
        """
        insert into product_qnas (product_id, author_user_id, question, secret, answer, answered_by, answered_at,
            created_at, updated_at)
        values ($productId, $userId, '질문', false, $answer, $answeredBy, $answeredAt,
            current_timestamp, current_timestamp)
        """.trimIndent()

    private fun rejected(
        connection: Connection,
        sql: String,
    ): Boolean = sqlStateOf(connection, sql) != null

    private fun sqlStateOf(
        connection: Connection,
        sql: String,
    ): String? =
        try {
            connection.createStatement().use { it.executeUpdate(sql) }
            null
        } catch (ex: SQLException) {
            ex.sqlState ?: "unknown"
        }

    private fun insertAndGetId(
        connection: Connection,
        sql: String,
        returning: String?,
    ): Long {
        if (returning != null) {
            return connection.createStatement().use { statement ->
                statement.executeQuery("$sql $returning").use { rows ->
                    rows.next()
                    rows.getLong(1)
                }
            }
        }
        connection.createStatement().use { it.executeUpdate(sql) }
        return count(connection, "select last_insert_id()").toLong()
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
        private const val PRODUCT_SQL =
            "insert into products (name, description, created_at, updated_at) " +
                "values ('삭제 상품', '마이그레이션', current_timestamp, current_timestamp)"
        private val EXPECTED = listOf<Any>(true, true, false, false, 2, 0)
    }
}
