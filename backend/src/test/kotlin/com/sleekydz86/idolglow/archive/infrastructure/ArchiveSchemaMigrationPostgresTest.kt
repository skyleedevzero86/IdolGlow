package com.sleekydz86.idolglow.archive.infrastructure

import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import org.flywaydb.core.Flyway
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.datasource.DriverManagerDataSource
import org.testcontainers.postgresql.PostgreSQLContainer

@DisplayName("아카이브 표의 SQL 과 엔티티 맞춤 (Postgres)")
class ArchiveSchemaMigrationPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @DisplayName("T9 ps 마이그레이션으로 만든 아카이브 표의 열 이름·종류·길이·빈 값 허용이 엔티티로 만든 표와 같다")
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

    @DisplayName("T14 ps 마이그레이션의 아카이브 표 유일 제약이 엔티티와 같고 엔티티의 색인이 모두 있다")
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
        private val ARCHIVE_TABLES =
            listOf(
                "archive_schools",
                "archive_school_terms",
                "archive_outbox",
                "archive_meta_projection",
                "archive_dead_letter",
                "archive_course_details",
                "archive_guide_places",
            )
    }
}
