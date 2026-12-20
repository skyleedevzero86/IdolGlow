package com.sleekydz86.idolglow.coupon.infrastructure

import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import org.flywaydb.core.Flyway
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.datasource.DriverManagerDataSource
import org.testcontainers.postgresql.PostgreSQLContainer
import java.math.BigDecimal

@DisplayName("쿠폰 표의 SQL 과 엔티티 맞춤 (Postgres)")
class CouponSchemaMigrationPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @DisplayName("ps 마이그레이션으로 만든 쿠폰 표와 예약 금액 열의 이름·종류·길이·빈 값 허용이 엔티티로 만든 표와 같다")
    @Test
    fun migratedColumnsMatchEntityColumns() {
        // given
        val fromEntities = TABLES.associateWith { columns(jdbcTemplate, it) }

        // when
        val fromMigration = migrated { source -> TABLES.associateWith { columns(source, it) } }

        // then
        TABLES.forEach { table ->
            assertEquals(true, fromMigration.getValue(table).isNotEmpty(), table)
            assertEquals(fromEntities.getValue(table), fromMigration.getValue(table), table)
        }
    }

    @DisplayName("ps 마이그레이션의 쿠폰 검사 제약은 경계 값은 받고 바로 바깥 값과 규칙을 어긴 행은 막는다")
    @Test
    fun checksFollowRules() {
        // given
        val cases =
            linkedMapOf(
                couponRow("'FIXED_AMOUNT', 1000000, 100, 100") to true,
                couponRow("'FIXED_AMOUNT', 1000001, 100, 0") to false,
                couponRow("'PERCENT', 90, 100, 0") to true,
                couponRow("'PERCENT', 91, 100, 0") to false,
                couponRow("'FIXED_AMOUNT', 1000, 100, 101") to false,
                couponRow("'FIXED_AMOUNT', 1000, 1000000, 0") to true,
                couponRow("'FIXED_AMOUNT', 1000, 1000001, 0") to false,
            )

        // when
        val actual = migrated { source -> cases.keys.associateWith { accepts(source, it) } }

        // then
        assertEquals(cases, actual)
    }

    @DisplayName("발급 쿠폰은 사용 중 상태에 예약·결제가 없거나 같은 회차가 두 번이면 막고 같은 사건 이력도 두 번 막는다")
    @Test
    fun userCouponRulesHold() {
        // given
        val setup =
            listOf(
                "insert into users (id, email, nickname, role) values (1, 'a@t.t', 'a', 'USER')",
                couponRow("'FIXED_AMOUNT', 1000, 100, 1"),
                "insert into user_coupons (id, coupon_id, user_id, issue_seq, status, expires_at, created_at, " +
                    "updated_at) values (1, 1, 1, 1, 'AVAILABLE', now(), now(), now())",
                "insert into coupon_histories (user_coupon_id, event_type, to_status, actor, created_at) " +
                    "values (1, 'ISSUED', 'AVAILABLE', 'SYSTEM', now())",
            )
        val violations =
            listOf(
                "insert into user_coupons (coupon_id, user_id, issue_seq, status, expires_at, created_at, " +
                    "updated_at) values (1, 1, 1, 'AVAILABLE', now(), now(), now())",
                "update user_coupons set status = 'RESERVED' where id = 1",
                "insert into coupon_histories (user_coupon_id, event_type, to_status, actor, created_at) " +
                    "values (1, 'ISSUED', 'AVAILABLE', 'SYSTEM', now())",
                "insert into user_coupons (coupon_id, user_id, issue_seq, status, expires_at, created_at, " +
                    "updated_at) values (1, 1, 11, 'AVAILABLE', now(), now(), now())",
            )

        // when
        val rejected =
            migrated { source ->
                setup.forEach(source::execute)
                violations.map { rejects(source, it) }
            }

        // then
        assertEquals(List(violations.size) { true }, rejected)
    }

    @DisplayName("쿠폰 도입 전에 있던 예약은 마이그레이션 뒤 주문 금액이 결제 금액과 같고 쿠폰 할인액은 0 이다")
    @Test
    fun existingReservationsBackfilled() {
        // given
        val before =
            listOf(
                "insert into users (id, email, nickname, role) values (1, 'a@t.t', 'a', 'USER')",
                "insert into products (id, name, description, created_at, updated_at) " +
                    "values (1, 'p', 'p', now(), now())",
                "insert into reservation_slots (id, product_id, reservation_date, start_time, end_time, created_at, " +
                    "updated_at) values (1, 1, current_date, '10:00', '11:00', now(), now())",
                "insert into reservations (id, reservation_slot_id, user_id, visit_date, visit_start_time, " +
                    "visit_end_time, total_price, status, created_at, updated_at) " +
                    "values (1, 1, 1, current_date, '10:00', '11:00', 9000, 'BOOKED', now(), now())",
            )

        // when
        val row =
            PostgreSQLContainer("postgres:17-alpine").use { container ->
                container.start()
                flyway(container).target("2").load().migrate()
                val source = template(container)
                before.forEach(source::execute)
                flyway(container).load().migrate()
                source.queryForMap("select order_amount, coupon_discount, list_price from reservations where id = 1")
            }

        // then
        assertEquals(BigDecimal("9000.00"), row["order_amount"])
        assertEquals(BigDecimal("0.00"), row["coupon_discount"])
        assertEquals(null, row["list_price"])
    }

    private fun <T> migrated(work: (JdbcTemplate) -> T): T =
        PostgreSQLContainer("postgres:17-alpine").use { container ->
            container.start()
            flyway(container).load().migrate()
            work(template(container))
        }

    private fun flyway(container: PostgreSQLContainer) =
        Flyway
            .configure()
            .dataSource(container.jdbcUrl, container.username, container.password)
            .locations("classpath:db/migration/postgres")
            .sqlMigrationPrefix("ps")

    private fun template(container: PostgreSQLContainer) =
        JdbcTemplate(DriverManagerDataSource(container.jdbcUrl, container.username, container.password))

    private fun couponRow(values: String): String {
        val (type, value, total) = values.split(", ")
        val issued = values.split(", ").last()
        return "insert into coupons (name, discount_type, discount_value, product_scope, issue_mode, " +
            "issue_starts_at, " +
            "issue_ends_at, valid_days, per_user_limit, total_limit, issued_count, created_at, updated_at) values " +
            "('c', $type, $value, 'ALL', 'CLAIM', now(), now() + interval '1 day', 7, 1, $total, $issued, now(), now())"
    }

    private fun accepts(
        source: JdbcTemplate,
        sql: String,
    ): Boolean = !rejects(source, sql)

    private fun rejects(
        source: JdbcTemplate,
        sql: String,
    ): Boolean {
        val failure = runCatching { source.execute(sql) }.exceptionOrNull() ?: return false
        if (failure is DataIntegrityViolationException) return true
        throw failure
    }

    private fun columns(
        source: JdbcTemplate,
        table: String,
    ): List<String> {
        val rows =
            source.query(
                "select column_name, data_type, character_maximum_length, numeric_precision, numeric_scale, " +
                    "is_nullable " +
                    "from information_schema.columns where table_schema = 'public' and table_name = ?",
                { rs, _ ->
                    listOf(1, 2, 3, 4, 5, 6).joinToString("|") { rs.getString(it).orEmpty() }
                },
                table,
            )
        val shown = if (table == RESERVATIONS) rows.filter { it.substringBefore('|') in RESERVATION_COLUMNS } else rows
        return shown.sorted()
    }

    companion object {
        private const val RESERVATIONS = "reservations"
        private val TABLES = listOf("coupons", "coupon_products", "user_coupons", "coupon_histories", RESERVATIONS)
        private val RESERVATION_COLUMNS =
            setOf(
                "list_price",
                "event_discount",
                "order_amount",
                "coupon_discount",
                "user_coupon_id",
                "coupon_snapshot_json",
            )
    }
}
