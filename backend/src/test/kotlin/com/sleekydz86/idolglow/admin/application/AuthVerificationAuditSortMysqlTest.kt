package com.sleekydz86.idolglow.admin.application

import com.sleekydz86.idolglow.admin.authverification.application.AuthVerificationAuditService
import com.sleekydz86.idolglow.support.MysqlIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.support.TransactionTemplate

@DisplayName("본인 인증 기록 목록의 정렬 비용 (MySQL)")
class AuthVerificationAuditSortMysqlTest : MysqlIntegrationTest() {
    @Autowired
    private lateinit var service: AuthVerificationAuditService

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    @Autowired
    private lateinit var transactionTemplate: TransactionTemplate

    @BeforeEach
    fun seedLogs() {
        removeLogs()
        transactionTemplate.executeWithoutResult {
            jdbc.execute("set session cte_max_recursion_depth = $ROWS")
            jdbc.update(INSERT_LOGS)
        }
        jdbc.queryForList("analyze table auth_verification_audit_logs")
    }

    @AfterEach
    fun removeLogs() {
        jdbc.update("delete from auth_verification_audit_logs where ip_address = '$MARK'")
    }

    @DisplayName("전체 목록의 첫 쪽은 기록을 다시 정렬하지 않고 읽는다")
    @Test
    fun firstPageIsReadWithoutSorting() {
        // given
        val type: String? = null

        // when
        val (ids, sorted) = readCountingSortedRows(type)

        // then
        assertEquals(expectedIds("1 = 1"), ids)
        assertEquals(0L, sorted)
    }

    @DisplayName("유형을 고른 목록의 첫 쪽은 기록을 다시 정렬하지 않고 읽는다")
    @Test
    fun typedFirstPageIsReadWithoutSorting() {
        // given
        val type = ODD_TYPE

        // when
        val (ids, sorted) = readCountingSortedRows(type)

        // then
        assertEquals(expectedIds("verification_type = '$ODD_TYPE'"), ids)
        assertEquals(0L, sorted)
    }

    private fun readCountingSortedRows(type: String?): Pair<List<Long>, Long> =
        checkNotNull(
            transactionTemplate.execute {
                val before = sortedRows()
                val ids = service.findPage(1, SIZE, type, null).logs.map { it.id }
                ids to sortedRows() - before
            },
        )

    private fun sortedRows(): Long =
        checkNotNull(
            jdbc.queryForObject("show session status like 'Sort_rows'") { row, _ -> row.getLong("Value") },
        )

    private fun expectedIds(condition: String): List<Long> =
        jdbc.queryForList(
            "select id from auth_verification_audit_logs where $condition " +
                "order by created_at desc, id desc limit $SIZE",
            Long::class.java,
        )

    companion object {
        private const val MARK = "sort-cost-test"
        private const val ODD_TYPE = "SORT_ODD"
        private const val SIZE = 20
        private const val ROWS = 10_000
        private const val INSERT_LOGS =
            "insert into auth_verification_audit_logs (verification_type, email, ip_address, success, created_at) " +
                "with recursive seq (n) as (select 1 union all select n + 1 from seq where n < $ROWS) " +
                "select if(n % 2 = 1, '$ODD_TYPE', 'SORT_EVEN'), concat('sort', n, '@idolglow.test'), '$MARK', true, " +
                "timestamp'2999-01-01 00:00:00' - interval floor(n / 50) minute from seq"
    }
}
