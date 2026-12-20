package com.sleekydz86.idolglow.coupon.infrastructure

import com.sleekydz86.idolglow.support.MysqlIntegrationTest
import org.flywaydb.core.Flyway
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.datasource.DriverManagerDataSource
import org.testcontainers.postgresql.PostgreSQLContainer
import java.sql.SQLException

@DisplayName("쿠폰 표의 MySQL SQL 과 PostgreSQL SQL 맞춤")
class CouponSchemaMigrationMysqlTest : MysqlIntegrationTest() {
    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @AfterEach
    fun clean() {
        jdbcTemplate.execute("delete from coupon_histories")
        jdbcTemplate.execute("delete from user_coupons")
        jdbcTemplate.execute("delete from coupons")
        jdbcTemplate.execute("delete from users where email = 'coupon-mysql@t.t'")
    }

    @DisplayName("ms 마이그레이션의 쿠폰 표는 ps 마이그레이션과 열 이름·글자 길이·빈 값 허용·유일 제약이 같다")
    @Test
    fun mysqlTablesMatchPostgresTables() {
        // given
        val fromMysql = TABLES.associateWith { mysqlShape(it) }

        // when
        val fromPostgres =
            PostgreSQLContainer("postgres:17-alpine").use { container ->
                container.start()
                Flyway
                    .configure()
                    .dataSource(container.jdbcUrl, container.username, container.password)
                    .locations("classpath:db/migration/postgres")
                    .sqlMigrationPrefix("ps")
                    .load()
                    .migrate()
                val migrated =
                    JdbcTemplate(DriverManagerDataSource(container.jdbcUrl, container.username, container.password))
                TABLES.associateWith { postgresShape(migrated, it) }
            }

        // then
        TABLES.forEach { table ->
            assertEquals(true, fromPostgres.getValue(table).isNotEmpty(), table)
            assertEquals(fromPostgres.getValue(table), fromMysql.getValue(table), table)
        }
    }

    @DisplayName("MySQL 에서도 총 발급 수 초과·사용 중 묶임 없음·같은 회차·같은 사건 이력·할인 값 범위 밖은 막는다")
    @Test
    fun mysqlChecksHold() {
        // given
        val user =
            jdbcTemplate.queryForObject(
                "select coalesce(max(id), 0) + 1 from users",
                Long::class.java,
            )!!
        jdbcTemplate.execute(
            "insert into users (id, email, nickname, role, account_status, login_fail_count, " +
                "password_change_daily_count, temporary_password_required) " +
                "values ($user, 'coupon-mysql@t.t', 'cm', 'USER', 'APPROVED', 0, 0, false)",
        )
        jdbcTemplate.execute(coupon(1, "'FIXED_AMOUNT', 1000, 100, 1"))
        jdbcTemplate.execute(userCoupon(1, user, 1, "'AVAILABLE'"))
        jdbcTemplate.execute(history(1))
        val violations =
            listOf(
                coupon(2, "'FIXED_AMOUNT', 1000, 100, 101"),
                coupon(3, "'PERCENT', 91, 100, 0"),
                coupon(4, "'FIXED_AMOUNT', 1000001, 100, 0"),
                userCoupon(2, user, 1, "'AVAILABLE'"),
                "update user_coupons set status = 'RESERVED' where id = 1",
                history(1),
            )

        // when
        val rejected = violations.map(::rejects)

        // then
        assertEquals(List(violations.size) { true }, rejected)
    }

    private fun coupon(
        id: Int,
        values: String,
    ): String {
        val (type, value, total) = values.split(", ")
        val issued = values.split(", ").last()
        return "insert into coupons (id, name, discount_type, discount_value, product_scope, issue_mode, " +
            "issue_starts_at, issue_ends_at, valid_days, per_user_limit, total_limit, issued_count, created_at, " +
            "updated_at) values ($id, '쿠폰', $type, $value, 'ALL', 'CLAIM', now(6), now(6) + interval 1 day, 7, 1, " +
            "$total, $issued, now(6), now(6))"
    }

    private fun userCoupon(
        id: Int,
        user: Long,
        seq: Int,
        status: String,
    ): String =
        "insert into user_coupons (id, coupon_id, user_id, issue_seq, status, expires_at, created_at, updated_at) " +
            "values ($id, 1, $user, $seq, $status, now(6), now(6), now(6))"

    private fun history(userCoupon: Int): String =
        "insert into coupon_histories (user_coupon_id, event_type, to_status, actor, created_at) " +
            "values ($userCoupon, 'ISSUED', 'AVAILABLE', 'SYSTEM', now(6))"

    private fun rejects(sql: String): Boolean {
        val failure = runCatching { jdbcTemplate.execute(sql) }.exceptionOrNull() ?: return false
        val rejected =
            failure is DataIntegrityViolationException ||
                (failure.cause as? SQLException)?.errorCode == CHECK_VIOLATED
        if (!rejected) throw failure
        return true
    }

    private fun mysqlShape(table: String): List<String> {
        val columns =
            jdbcTemplate.query(
                "select column_name, data_type, character_maximum_length, is_nullable " +
                    "from information_schema.columns where table_schema = database() and table_name = ?",
                { rs, _ -> column(rs.getString(1), rs.getString(2) == "varchar", rs.getString(3), rs.getString(4)) },
                table,
            )
        val uniques =
            jdbcTemplate.queryForList(
                "select group_concat(column_name order by seq_in_index) from information_schema.statistics " +
                    "where table_schema = database() and table_name = ? and non_unique = 0 " +
                    "and index_name <> 'PRIMARY' group by index_name",
                String::class.java,
                table,
            )
        return (columns + uniques.map { "$UNIQUE$it" }).sorted()
    }

    private fun postgresShape(
        source: JdbcTemplate,
        table: String,
    ): List<String> {
        val columns =
            source.query(
                "select column_name, data_type, character_maximum_length, is_nullable " +
                    "from information_schema.columns where table_schema = 'public' and table_name = ?",
                { rs, _ ->
                    column(rs.getString(1), rs.getString(2) == "character varying", rs.getString(3), rs.getString(4))
                },
                table,
            )
        val uniques =
            source.queryForList(
                "select array_to_string(array(" +
                    "select a.attname from unnest(i.indkey) with ordinality k(attnum, ord) " +
                    "join pg_attribute a on a.attrelid = i.indrelid and a.attnum = k.attnum order by k.ord), ',') " +
                    "from pg_index i join pg_class c on c.oid = i.indrelid " +
                    "join pg_namespace n on n.oid = c.relnamespace " +
                    "where n.nspname = 'public' and c.relname = ? and i.indisunique and not i.indisprimary",
                String::class.java,
                table,
            )
        return (columns + uniques.map { "$UNIQUE$it" }).sorted()
    }

    private fun column(
        name: String,
        varchar: Boolean,
        length: String?,
        nullable: String,
    ): String = "$name|${if (varchar) length else "-"}|$nullable"

    companion object {
        private const val UNIQUE = "unique:"
        private const val CHECK_VIOLATED = 3819
        private val TABLES = listOf("coupons", "coupon_products", "user_coupons", "coupon_histories")
    }
}
