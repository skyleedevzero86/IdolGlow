package com.sleekydz86.idolglow.support

import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

@DisplayName("기존 컨테이너 시험 DB 를 지우기 전 안전장치")
class ExistingTestDatabaseGuardTest {
    @DisplayName("이 PC 의 PostgreSQL 5433 과 MySQL 3306 에서 idolglow_test 만 허용한다")
    @Test
    fun allowsOnlyLocalTestDatabase() {
        // given
        val postgres = "jdbc:postgresql://localhost:5433"
        val mysql = "jdbc:mysql://127.0.0.1:3306"

        // when
        val checks =
            listOf(
                { ExistingTestDatabase.requireSafeTarget(postgres, "postgresql", 5433, "idolglow_test") },
                { ExistingTestDatabase.requireSafeTarget(mysql, "mysql", 3306, "idolglow_test") },
            )

        // then
        checks.forEach { assertDoesNotThrow(it) }
    }

    @DisplayName("다른 DB 이름·원격 주소·다른 포트·다른 엔진·DB 경로가 붙은 주소는 지우기 전에 막는다")
    @ParameterizedTest(name = "{0} {1} {2} {3}")
    @CsvSource(
        "jdbc:postgresql://localhost:5433, postgresql, 5433, idolglow",
        "jdbc:postgresql://localhost:5433, postgresql, 5433, health_mr",
        "jdbc:mysql://localhost:3306, mysql, 3306, health_mr_test",
        "jdbc:postgresql://localhost:5433, postgresql, 5433, IDOLGLOW_TEST",
        "jdbc:postgresql://db.example.com:5433, postgresql, 5433, idolglow_test",
        "jdbc:postgresql://localhost:5432, postgresql, 5433, idolglow_test",
        "jdbc:mysql://localhost:5433, postgresql, 5433, idolglow_test",
        "jdbc:postgresql://localhost:5433/idolglow, postgresql, 5433, idolglow_test",
        "jdbc:mysql://localhost:3306?allowMultiQueries=true, mysql, 3306, idolglow_test",
    )
    fun rejectsOtherTargets(
        server: String,
        engine: String,
        port: Int,
        database: String,
    ) {
        // given
        val target = Triple(server, engine, port)

        // when
        val check = { ExistingTestDatabase.requireSafeTarget(target.first, target.second, target.third, database) }

        // then
        assertThrows(IllegalStateException::class.java) { check() }
    }
}
