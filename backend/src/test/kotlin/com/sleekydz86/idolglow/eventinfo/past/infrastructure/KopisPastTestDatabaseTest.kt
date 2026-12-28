package com.sleekydz86.idolglow.eventinfo.past.infrastructure

import com.sleekydz86.idolglow.eventinfo.past.adapter.cli.KopisPastSettings
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.jdbc.datasource.SingleConnectionDataSource
import java.sql.Connection
import java.sql.ResultSet
import java.sql.Statement

@DisplayName("KOPIS 지난 공연 시험 DB 도우미")
class KopisPastTestDatabaseTest {
    @DisplayName("실제 수집 DB 와 서비스 DB 주소는 접속하기 전에 거절한다")
    @ParameterizedTest
    @ValueSource(strings = ["idolglow_kopis_past", "idolglow", "idolglow_test", "idolglow_t35_test2"])
    fun refusesOtherAddress(database: String) {
        // given
        val url = "jdbc:postgresql://localhost:5433/$database"

        // when
        val error = assertThrows<IllegalStateException> { KopisPastTestDatabase.existing(url) }

        // then
        assertEquals("시험 DB 는 이 PC 의 idolglow_t35_test 하나뿐입니다.", error.message)
    }

    @DisplayName("실제 수집 DB 에 연결돼 있으면 이름만 확인하고 아무것도 비우지 않는다")
    @Test
    fun neverResetsRealDatabase() {
        // given
        val connection = mockk<Connection>(relaxed = true)
        val dataSource = mockk<SingleConnectionDataSource>(relaxed = true)
        val statement = mockk<Statement>(relaxed = true)
        val nameRow = mockk<ResultSet>(relaxed = true)
        every { dataSource.connection } returns connection
        every { connection.createStatement() } returns statement
        every { statement.executeQuery("select current_database()") } returns nameRow
        every { nameRow.next() } returnsMany listOf(true, false)
        every { nameRow.metaData.columnCount } returns 1
        every { nameRow.getString(1) } returns KopisPastSettings.DATABASE_NAME

        // when
        val error = assertThrows<IllegalStateException> { KopisPastTestDatabase.reset(dataSource) }

        // then
        assertEquals(
            "비울 수 있는 DB 는 idolglow_t35_test 하나뿐입니다. database=idolglow_kopis_past",
            error.message,
        )
        verify(exactly = 0) { statement.execute(any<String>()) }
        assertNotEquals(KopisPastSettings.DATABASE_NAME, KopisPastTestDatabase.NAME)
    }
}
