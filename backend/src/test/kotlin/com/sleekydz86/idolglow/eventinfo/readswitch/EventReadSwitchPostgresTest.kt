package com.sleekydz86.idolglow.eventinfo.readswitch

import com.sleekydz86.idolglow.eventinfo.support.EventMetaStreamEnabledConfig
import com.sleekydz86.idolglow.eventinfo.support.EventReadSwitchContract
import com.sleekydz86.idolglow.eventinfo.support.EventReadSwitchFixture
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.web.context.WebApplicationContext

@DisplayName("파트너 공연 읽기 경로 전환과 복귀 (Postgres)")
@Import(EventMetaStreamEnabledConfig::class)
class EventReadSwitchPostgresTest :
    PostgresIntegrationTest(),
    EventReadSwitchContract {
    @Autowired private lateinit var context: WebApplicationContext

    override val fixture: EventReadSwitchFixture by lazy { EventReadSwitchFixture(context) }

    @DisplayName("읽기 경로 조회와 대조와 채우기와 전환은 로그인이 없으면 401 일반 회원이면 403 이다")
    @Test
    fun restAuthorization() {
        // given
        val calls: List<(String?) -> Int> =
            listOf(
                { fixture.route(it).first },
                { fixture.reconcile(it).first },
                { fixture.backfill(it).first },
                { fixture.change("PROJECTION", it).first },
            )

        // when
        val statuses = calls.map { call -> listOf(null, "USER").map(call) }

        // then
        assertEquals(List(4) { listOf(401, 403) }, statuses)
        assertEquals(null, fixture.storedRoute())
    }

    @DisplayName("GraphQL 대조와 채우기와 전환은 UNAUTHORIZED 와 FORBIDDEN 이고 관리자는 결과를 받는다")
    @Test
    fun graphqlAuthorization() {
        // given
        fixture.saveMaster("sw-1", order = 1)
        val queries = listOf(ROUTE, RECONCILE, BACKFILL, CHANGE)

        // when
        val rejected =
            queries.map { query ->
                listOf(null, "USER").map {
                    fixture.graphql(query, it).at("/errors/0/extensions/classification").asString()
                }
            }
        val untouched = fixture.projected("sw-1")
        val results = queries.map { fixture.graphql(it, "ADMIN").path("data") }

        // then
        assertEquals(List(4) { listOf("UNAUTHORIZED", "FORBIDDEN") }, rejected)
        assertEquals(null, untouched)
        assertEquals("ORIGINAL", results[0].at("/adminEventReadRoute/source").asString())
        assertEquals(1, results[1].at("/adminEventMetaReconciliation/missing").asInt())
        assertEquals(1, results[2].at("/backfillEventMetaProjection/changed").asInt())
        assertEquals("PROJECTION", results[3].at("/changeEventReadRoute/route/source").asString())
    }

    companion object {
        private const val ROUTE = "{ adminEventReadRoute { source version } }"
        private const val RECONCILE = "{ adminEventMetaReconciliation { missing samples { globalId reason } } }"
        private const val BACKFILL = "mutation { backfillEventMetaProjection { changed failedGlobalIds elapsedMs } }"
        private const val CHANGE =
            "mutation { changeEventReadRoute(source: \"PROJECTION\", reason: \"전환\") { changed route { source } } }"
    }
}
