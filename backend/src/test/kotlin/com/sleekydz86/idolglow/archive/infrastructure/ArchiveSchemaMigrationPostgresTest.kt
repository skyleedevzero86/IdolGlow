package com.sleekydz86.idolglow.archive.infrastructure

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

@DisplayName("아카이브 표의 SQL 과 엔티티 맞춤 (Postgres)")
class ArchiveSchemaMigrationPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @DisplayName("ps 마이그레이션으로 만든 아카이브 표의 열 이름·종류·길이·빈 값 허용이 엔티티로 만든 표와 같다")
    @Test
    fun migratedColumnsMatchEntityColumns() {
        // given
        val fromEntities = ARCHIVE_TABLES.associateWith { columns(jdbcTemplate, it) }

        // when
        val fromMigration =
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
                ARCHIVE_TABLES.associateWith { columns(migrated, it) }
            }

        // then
        ARCHIVE_TABLES.forEach { table ->
            assertEquals(fromEntities.getValue(table), fromMigration.getValue(table), table)
        }
    }

    @DisplayName("ps 마이그레이션의 아카이브 표 유일 제약이 엔티티와 같고 엔티티의 색인이 모두 있다")
    @Test
    fun migratedIndexesCoverEntityIndexes() {
        // given
        val fromEntities = ARCHIVE_TABLES.associateWith { indexes(jdbcTemplate, it) }

        // when
        val fromMigration =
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
                ARCHIVE_TABLES.associateWith { indexes(migrated, it) }
            }

        // then
        ARCHIVE_TABLES.forEach { table ->
            val entity = fromEntities.getValue(table)
            val migration = fromMigration.getValue(table)
            assertEquals(true, columns(jdbcTemplate, table).isNotEmpty(), table)
            assertEquals(entity.filter { it.startsWith(UNIQUE) }, migration.filter { it.startsWith(UNIQUE) }, table)
            assertEquals(emptyList<String>(), entity - migration.toSet(), table)
        }
    }

    @DisplayName("ps 마이그레이션의 아카이브 검사 제약은 규칙의 경계 값은 받고 바로 바깥 값은 막는다")
    @Test
    fun migratedChecksFollowRuleBounds() {
        // given
        val expected = CHECK_CASES

        // when
        val actual =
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
                CHECKED_TABLES.forEach { copyWithChecksOnly(migrated, it) }
                expected.keys.associateWith { accepts(migrated, it) }
            }

        // then
        assertEquals(expected, actual)
    }

    private fun copyWithChecksOnly(
        source: JdbcTemplate,
        table: String,
    ) {
        source.execute("create table chk_$table (like $table including constraints)")
        source
            .queryForList(
                "select column_name from information_schema.columns " +
                    "where table_schema = 'public' and table_name = ? and is_nullable = 'NO'",
                String::class.java,
                "chk_$table",
            ).forEach { source.execute("alter table chk_$table alter column $it drop not null") }
    }

    private fun accepts(
        source: JdbcTemplate,
        row: String,
    ): Boolean {
        val (table, values) = row.split(" ", limit = 2)
        val (columns, literals) = values.split("=")
        val failure =
            runCatching { source.update("insert into chk_$table ($columns) values ($literals)") }
                .exceptionOrNull() ?: return true
        if (failure is DataIntegrityViolationException) return false
        throw failure
    }

    private fun indexes(
        source: JdbcTemplate,
        table: String,
    ): List<String> =
        source
            .queryForList(
                "select case when i.indisunique then 'unique:' else 'index:' end || array_to_string(array(" +
                    "select a.attname from unnest(i.indkey) with ordinality k(attnum, ord) " +
                    "join pg_attribute a on a.attrelid = i.indrelid and a.attnum = k.attnum order by k.ord), ',') " +
                    "from pg_index i join pg_class c on c.oid = i.indrelid " +
                    "join pg_namespace n on n.oid = c.relnamespace " +
                    "where n.nspname = 'public' and c.relname = ? and not i.indisprimary",
                String::class.java,
                table,
            ).distinct()
            .sorted()

    private fun columns(
        source: JdbcTemplate,
        table: String,
    ): Map<String, String> =
        source
            .query(
                "select column_name, data_type, character_maximum_length, is_nullable " +
                    "from information_schema.columns where table_schema = 'public' and table_name = ?",
                { rs, _ -> rs.getString(1) to "${rs.getString(2)}|${rs.getString(3)}|${rs.getString(4)}" },
                table,
            ).toMap()
            .toSortedMap()

    companion object {
        private const val UNIQUE = "unique:"
        private val CHECKED_TABLES =
            listOf(
                "archive_schools",
                "archive_school_terms",
                "archive_course_details",
                "archive_guide_places",
                "archive_import_ref",
            )
        private val CHECK_CASES: Map<String, Boolean> =
            listOf("tuition", "application_fee").flatMap { moneyCases("archive_schools", it) }.toMap() +
                moneyCases("archive_course_details", "fee") +
                moneyCases("archive_guide_places", "price") +
                periodCases("archive_schools", "apply_starts_at,apply_ends_at") +
                periodCases("archive_school_terms", "starts_at,ends_at") +
                listOf("FOOD", "METRO", "AREA_REGION", "AREA_SPOT", "ACADEMY")
                    .associate { "archive_guide_places kind='$it'" to true } +
                mapOf(
                    "archive_guide_places kind='SHOP'" to false,
                    "archive_guide_places rating=0" to true,
                    "archive_guide_places rating=5" to true,
                    "archive_guide_places rating=-0.1" to false,
                    "archive_guide_places rating=5.1" to false,
                    "archive_guide_places review_count=0" to true,
                    "archive_guide_places review_count=-1" to false,
                    "archive_guide_places latitude,longitude=-90,-180" to true,
                    "archive_guide_places latitude,longitude=90,180" to true,
                    "archive_guide_places latitude,longitude=90.000001,0" to false,
                    "archive_guide_places latitude,longitude=-90.000001,0" to false,
                    "archive_guide_places latitude,longitude=0,180.000001" to false,
                    "archive_guide_places latitude,longitude=0,-180.000001" to false,
                    "archive_guide_places latitude,longitude=37.5,null" to false,
                    "archive_guide_places latitude,longitude=null,127" to false,
                    "archive_guide_places latitude,longitude=null,null" to true,
                    "archive_import_ref target_type='SCHOOL'" to true,
                    "archive_import_ref target_type='GUIDE_PLACE'" to true,
                    "archive_import_ref target_type='ARTICLE'" to false,
                ) + statusCases("archive_schools") + statusCases("archive_guide_places")

        private fun statusCases(table: String): Map<String, Boolean> =
            listOf("DRAFT", "PUBLISHED", "HIDDEN").associate { "$table status='$it'" to true } +
                mapOf("$table status='published'" to false, "$table status='ARCHIVED'" to false)

        private fun moneyCases(
            table: String,
            column: String,
        ): List<Pair<String, Boolean>> =
            listOf("0" to true, "2000000000" to true, "-1" to false, "2000000001" to false)
                .map { (value, accepted) -> "$table $column=$value" to accepted }

        private fun periodCases(
            table: String,
            columns: String,
        ): Map<String, Boolean> =
            mapOf(
                "$table $columns='2026-03-01','2026-03-01'" to true,
                "$table $columns='2026-03-01','2026-03-02'" to true,
                "$table $columns='2026-03-02','2026-03-01'" to false,
            )
        private val ARCHIVE_TABLES =
            listOf(
                "archive_schools",
                "archive_school_terms",
                "archive_outbox",
                "archive_meta_projection",
                "archive_dead_letter",
                "archive_course_details",
                "archive_guide_places",
                "archive_import_ref",
            )
    }
}
