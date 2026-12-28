package com.sleekydz86.idolglow.eventinfo.past.infrastructure

import org.springframework.core.io.ClassPathResource
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.datasource.SingleConnectionDataSource
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator
import org.testcontainers.postgresql.PostgreSQLContainer

data class KopisPastTestConnection(
    val url: String,
    val username: String,
    val password: String,
)

object KopisPastTestDatabase {
    const val NAME: String = "idolglow_t35_test"
    private val EXISTING_URL = Regex("jdbc:postgresql://(localhost|127\\.0\\.0\\.1):5433/$NAME")

    val connection: KopisPastTestConnection by lazy {
        System.getenv("IDOLGLOW_T35_TEST_PG_URL")?.let(::existing) ?: startContainer()
    }

    fun connect(): SingleConnectionDataSource =
        SingleConnectionDataSource(connection.url, connection.username, connection.password, true)

    fun reset(dataSource: SingleConnectionDataSource) {
        val template = JdbcTemplate(dataSource)
        val database = template.queryForObject("select current_database()", String::class.java)
        check(database == NAME) { "비울 수 있는 DB 는 $NAME 하나뿐입니다. database=$database" }
        val schema = ClassPathResource("db/kopis-past/postgres.sql")
        ResourceDatabasePopulator(false, false, Charsets.UTF_8.name(), schema).execute(dataSource)
        template.execute(
            "truncate kopis_past_performance, kopis_past_failure, kopis_past_segment, kopis_past_daily_usage",
        )
    }

    fun existing(url: String): KopisPastTestConnection {
        check(EXISTING_URL.matches(url)) { "시험 DB 는 이 PC 의 $NAME 하나뿐입니다." }
        return KopisPastTestConnection(
            url = url,
            username = required("IDOLGLOW_T35_TEST_PG_USER"),
            password = required("IDOLGLOW_T35_TEST_PG_PASSWORD"),
        )
    }

    private fun required(name: String): String = checkNotNull(System.getenv(name)) { "$name 환경 변수가 없습니다." }

    private fun startContainer(): KopisPastTestConnection {
        val container = PostgreSQLContainer("postgres:17-alpine").withDatabaseName(NAME).apply { start() }
        return KopisPastTestConnection(container.jdbcUrl.substringBefore("?"), container.username, container.password)
    }
}
