package com.sleekydz86.idolglow.archive.infrastructure

import com.sleekydz86.idolglow.support.MysqlIntegrationTest
import org.flywaydb.core.Flyway
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.datasource.DriverManagerDataSource
import org.testcontainers.postgresql.PostgreSQLContainer

@DisplayName("아카이브 표의 MySQL SQL 과 PostgreSQL SQL 맞춤")
class ArchiveSchemaMigrationMysqlTest : MysqlIntegrationTest() {
    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @DisplayName("ms 마이그레이션의 아카이브 표는 ps 마이그레이션과 열 이름·글자 길이·빈 값 허용·유일 제약이 같다")
    @Test
    fun mysqlTablesMatchPostgresTables() {
        // given
        val fromMysql = ARCHIVE_TABLES.associateWith { mysqlShape(it) }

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
                ARCHIVE_TABLES.associateWith { postgresShape(migrated, it) }
            }

        // then
        ARCHIVE_TABLES.forEach { table ->
            assertEquals(true, fromPostgres.getValue(table).isNotEmpty(), table)
            assertEquals(fromPostgres.getValue(table), fromMysql.getValue(table), table)
        }
    }

    private fun mysqlShape(table: String): List<String> {
        val columns =
            jdbcTemplate.query(
                "select column_name, data_type, character_maximum_length, is_nullable " +
                    "from information_schema.columns " +
                    "where table_schema = database() and table_name = ?",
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
                    "from information_schema.columns " +
                    "where table_schema = 'public' and table_name = ?",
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
        private val ARCHIVE_TABLES =
            listOf(
                "archive_schools",
                "archive_school_terms",
                "archive_outbox",
                "archive_meta_projection",
                "archive_read_route",
                "archive_dead_letter",
                "archive_course_details",
                "archive_guide_places",
                "archive_import_ref",
                "archive_place_products",
                "archive_place_daily_views",
            )
    }
}
