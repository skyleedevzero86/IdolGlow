package com.sleekydz86.idolglow.support

import java.sql.DriverManager

data class ExistingTestDatabase(
    val jdbcUrl: String,
    val username: String,
    val password: String,
) {
    companion object {
        const val NAME: String = "idolglow_test"
        private const val POSTGRES_PORT = 5433
        private const val MYSQL_PORT = 3306
        private const val MYSQL_OPTIONS = "?useSSL=false&allowPublicKeyRetrieval=true"
        private val LOCAL_HOSTS = setOf("localhost", "127.0.0.1")
        private val SERVER_PATTERN = Regex("jdbc:(postgresql|mysql)://([A-Za-z0-9.]+):(\\d+)")

        fun postgres(): ExistingTestDatabase? {
            val server = System.getenv("IDOLGLOW_TEST_PG_URL")?.trim()?.trimEnd('/') ?: return null
            val credentials = credentials("PG")
            val statements =
                listOf(
                    "DROP DATABASE IF EXISTS $NAME WITH (FORCE)",
                    "CREATE DATABASE $NAME TEMPLATE template0 ENCODING 'UTF8' LOCALE 'C.utf8'",
                )
            recreate(server, "postgresql", POSTGRES_PORT, NAME, "$server/postgres", credentials, statements)
            return ExistingTestDatabase("$server/$NAME", credentials.first, credentials.second)
        }

        fun mysql(): ExistingTestDatabase? {
            val server = System.getenv("IDOLGLOW_TEST_MYSQL_URL")?.trim()?.trimEnd('/') ?: return null
            val credentials = credentials("MYSQL")
            val statements =
                listOf(
                    "DROP DATABASE IF EXISTS $NAME",
                    "CREATE DATABASE $NAME CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci",
                )
            recreate(server, "mysql", MYSQL_PORT, NAME, "$server/$MYSQL_OPTIONS", credentials, statements)
            return ExistingTestDatabase("$server/$NAME$MYSQL_OPTIONS", credentials.first, credentials.second)
        }

        fun requireSafeTarget(
            server: String,
            engine: String,
            port: Int,
            database: String,
        ) {
            val match = checkNotNull(SERVER_PATTERN.matchEntire(server)) { "시험 DB 서버 주소 형식이 아닙니다. server=$server" }
            val (actualEngine, host, actualPort) = match.destructured
            check(actualEngine == engine) { "시험 DB 엔진이 다릅니다. expected=$engine actual=$actualEngine" }
            check(host in LOCAL_HOSTS) { "시험 DB 는 이 PC 의 컨테이너에만 만들 수 있습니다. host=$host" }
            check(actualPort.toInt() == port) { "시험 DB 포트가 다릅니다. expected=$port actual=$actualPort" }
            check(database == NAME) { "지우고 다시 만들 수 있는 DB 는 $NAME 하나뿐입니다. database=$database" }
        }

        private fun recreate(
            server: String,
            engine: String,
            port: Int,
            database: String,
            adminUrl: String,
            credentials: Pair<String, String>,
            statements: List<String>,
        ) {
            requireSafeTarget(server, engine, port, database)
            DriverManager.getConnection(adminUrl, credentials.first, credentials.second).use { connection ->
                connection.createStatement().use { statement -> statements.forEach(statement::execute) }
            }
        }

        private fun credentials(engine: String): Pair<String, String> {
            val userKey = "IDOLGLOW_TEST_${engine}_USER"
            val passwordKey = "IDOLGLOW_TEST_${engine}_PASSWORD"
            val username = checkNotNull(System.getenv(userKey)) { "$userKey 환경 변수가 없습니다." }
            val password = checkNotNull(System.getenv(passwordKey)) { "$passwordKey 환경 변수가 없습니다." }
            return username to password
        }
    }
}
