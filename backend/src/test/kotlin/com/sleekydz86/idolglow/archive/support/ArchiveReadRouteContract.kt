package com.sleekydz86.idolglow.archive.support

import com.sleekydz86.idolglow.archive.application.ArchiveReadSwitchService
import com.sleekydz86.idolglow.archive.support.ArchivePlaceSwitchFixture.Companion.MEMBER
import com.sleekydz86.idolglow.archive.support.ArchivePlaceSwitchFixture.Companion.OK
import com.sleekydz86.idolglow.archive.support.ArchivePlaceSwitchFixture.Companion.ROUTES
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

interface ArchiveReadRouteContract {
    val fixture: ArchivePlaceSwitchFixture

    @BeforeEach
    fun prepareRows() = fixture.prepare()

    @AfterEach
    fun cleanRows() = fixture.clean()

    @DisplayName("전환 기록이 없으면 모든 종류를 원본에서 읽는다")
    @Test
    fun readsOriginalByDefault() {
        // given
        fixture.create("first")
        val before = fixture.readCount("original")

        // when
        val codes = fixture.publicCodes()
        val routes = fixture.body(fixture.perform(get(ROUTES))).toList()

        // then
        assertEquals(listOf("first"), codes)
        assertEquals(before + 1, fixture.readCount("original"))
        assertEquals(List(5) { "ORIGINAL" }, routes.map { it.path("source").asString() })
        assertNull(fixture.routeRow())
    }

    @DisplayName("채우고 전환해도 응답의 값과 순서가 원본과 같고 그 종류만 조회용 표에서 읽는다")
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = ["FOOD", "METRO", "AREA_REGION", "AREA_SPOT", "ACADEMY"])
    fun switchKeepsResponse(kind: String) {
        // given
        val parent = if (kind == "AREA_SPOT") "parentRegion".also { fixture.create(it, "AREA_REGION") } else null
        val none = mapOf("parentCode" to parent)
        val bare = none + mapOf("category" to null, "latitude" to null, "longitude" to null)
        fixture.create("later", kind, none + mapOf("displayOrder" to 9, "price" to 0))
        fixture.create("bare", kind, bare + mapOf("imageUrls" to emptyList<String>(), "tags" to emptyList<String>()))
        fixture.create("zero", kind, none + mapOf("latitude" to 0, "longitude" to -0.000001))
        val original = fixture.publicList(kind)
        val before = fixture.readCount("projection", kind = kind)

        // when
        fixture.switchOn(kind)
        val projected = fixture.publicList(kind)
        val graph = fixture.graphql("{ archiveGuidePlaces(kind: \"$kind\") { code } }", null)

        // then
        assertEquals(original, projected)
        assertEquals(listOf("bare", "zero", "later"), projected.map { it.path("code").asString() })
        assertEquals(
            listOf("bare", "zero", "later"),
            graph.path("data").path("archiveGuidePlaces").toList().map { it.path("code").asString() },
        )
        assertEquals(before + 2, fixture.readCount("projection", kind = kind))
        assertEquals("PROJECTION" to 1L, fixture.routeRow(kind))
        assertNull(fixture.routeRow(if (kind == "FOOD") "METRO" else "FOOD"))
    }

    @DisplayName("대조가 하나라도 다르면 전환을 409 로 막고 경로와 기록을 남기지 않는다")
    @Test
    fun mismatchBlocksSwitch() {
        // given
        fixture.create("filled")
        fixture.backfill()
        val missing = fixture.create("missing")

        // when
        val result = fixture.changeRoute("PROJECTION")

        // then
        result
            .andExpect(status().isConflict)
            .andExpect(jsonPath("$.errorCode").value("ARCHIVE_READ_SWITCH_MISMATCH"))
        assertEquals(mapOf(missing to "MISSING"), fixture.reasons())
        assertNull(fixture.routeRow())
        assertEquals(0, fixture.auditCount())
    }

    @DisplayName("수정만 늦게 반영된 상태이면 그 장소를 채운 뒤 전환하고 기록은 한 건이다")
    @Test
    fun lateUpdateIsFilledBeforeSwitch() {
        // given
        val id = fixture.create("late")
        fixture.create("same")
        fixture.backfill()
        fixture.update(id, "late", changes = mapOf("price" to 777))
        assertEquals(mapOf(id to "VERSION"), fixture.reasons())
        val before = fixture.readCount("projection")

        // when
        val result = fixture.changeRoute("PROJECTION")
        val price = fixture.publicList().first { it.path("code").asString() == "late" }.path("price").asInt()

        // then
        result.andExpect(status().isOk).andExpect(jsonPath("$.changed").value(true))
        assertEquals(777, price)
        assertEquals(before + 1, fixture.readCount("projection"))
        assertEquals(emptyMap<Long, String>(), fixture.reasons())
        assertEquals("PROJECTION" to 1L, fixture.routeRow())
        assertEquals(1, fixture.auditCount())
    }

    @DisplayName("늦게 반영된 수정이 100건을 넘어도 모두 채운 뒤 전환하고 기록은 한 건이다")
    @Test
    fun manyLateUpdatesAreFilledBeforeSwitch() {
        // given
        val ids = lateUpdates(MANY)
        assertEquals(MANY, fixture.reconcile().path("different").asInt())

        // when
        val result = fixture.changeRoute("PROJECTION")

        // then
        result.andExpect(status().isOk).andExpect(jsonPath("$.changed").value(true))
        assertEquals(0, fixture.reconcile().path("different").asInt())
        assertEquals(List(ids.size) { LATE_PRICE }, fixture.publicList().map { it.path("price").asInt() })
        assertEquals("PROJECTION" to 1L, fixture.routeRow())
        assertEquals(1, fixture.auditCount())
    }

    @DisplayName("늦은 수정이 100건을 넘어도 누락이 한 건 섞여 있으면 아무것도 채우지 않고 409 로 막는다")
    @Test
    fun manyLateUpdatesWithMissingBlockSwitch() {
        // given
        lateUpdates(MANY)
        fixture.create("missing")

        // when
        val result = fixture.changeRoute("PROJECTION")

        // then
        result
            .andExpect(status().isConflict)
            .andExpect(jsonPath("$.errorCode").value("ARCHIVE_READ_SWITCH_MISMATCH"))
        assertEquals(MANY + 1, fixture.reconcile().path("different").asInt())
        assertNull(fixture.routeRow())
    }

    @DisplayName("늦은 수정에 누락이 섞여 있으면 아무것도 채우지 않고 전환을 409 로 막는다")
    @Test
    fun lateUpdateWithMissingBlocksSwitch() {
        // given
        val late = fixture.create("late")
        fixture.backfill()
        fixture.update(late, "late", changes = mapOf("price" to 777))
        val missing = fixture.create("missing")

        // when
        val result = fixture.changeRoute("PROJECTION")

        // then
        result
            .andExpect(status().isConflict)
            .andExpect(jsonPath("$.errorCode").value("ARCHIVE_READ_SWITCH_MISMATCH"))
        assertEquals(mapOf(late to "VERSION", missing to "MISSING"), fixture.reasons())
        assertNull(fixture.routeRow())
        assertEquals(0, fixture.auditCount())
    }

    @DisplayName("복귀는 대조가 달라도 되고 이미 같은 경로이면 아무것도 남기지 않는다")
    @Test
    fun revertNeedsNoReconciliation() {
        // given
        fixture.create("first")
        fixture.switchOn()
        fixture.create("notDelivered")

        // when
        val reverted = fixture.changeRoute("ORIGINAL", "내용이 달라 복귀")
        val again = fixture.changeRoute("ORIGINAL", "한 번 더")

        // then
        reverted.andExpect(status().isOk).andExpect(jsonPath("$.changed").value(true))
        again.andExpect(status().isOk).andExpect(jsonPath("$.changed").value(false))
        assertEquals("ORIGINAL" to 2L, fixture.routeRow())
        assertEquals(2, fixture.auditCount())
    }

    @DisplayName("전환한 적이 없는 종류를 원본으로 바꾸라고 하면 아무 행도 만들지 않는다")
    @Test
    fun revertWithoutRowStoresNothing() {
        // given
        val source = "ORIGINAL"

        // when
        val result = fixture.changeRoute(source)

        // then
        result.andExpect(status().isOk).andExpect(jsonPath("$.changed").value(false))
        assertNull(fixture.routeRow())
        assertEquals(0, fixture.auditCount())
    }

    @DisplayName("남은 DB 연결이 하나뿐이어도 공개 조회·여러 번 묶은 GraphQL·대조·채우기·전환·복귀가 끝난다")
    @Test
    fun worksWithSingleConnection() {
        // given
        fixture.create("first")
        fixture.switchOn()
        fixture.create("notDelivered")
        val aliases = (1..4).joinToString(" ") { "a$it: archiveGuidePlaces(kind: \"FOOD\") { code }" }

        // when
        val results =
            fixture.withSingleConnection {
                val fallback = fixture.graphql("{ $aliases }", null)
                val filled = fixture.backfill()
                val projected = fixture.graphql("{ $aliases }", null)
                val codes = fixture.publicCodes()
                val statuses = listOf("ORIGINAL", "PROJECTION").map { fixture.statusOf(fixture.changeRoute(it)) }
                Triple(listOf(fallback, projected), filled.path("changed").asInt() to codes, statuses)
            }

        // then
        val (graphs, filledAndCodes, statuses) = results
        graphs.forEach { graph ->
            assertTrue(graph.path("errors").isMissingNode, graph.toString())
            (1..4).forEach { assertEquals(2, graph.path("data").path("a$it").size(), graph.toString()) }
        }
        assertEquals(1 to listOf("first", "notDelivered"), filledAndCodes)
        assertEquals(listOf(OK, OK), statuses)
    }

    @DisplayName("전환과 복귀 기록에 실행자·종류·전후 경로·사유·시각이 남고 건수가 바뀐 횟수와 같다")
    @Test
    fun historyMatchesRoute() {
        // given
        fixture.create("first")
        fixture.backfill()

        // when
        fixture.changeRoute("PROJECTION", "  대조 0건 확인 😀  ")
        fixture.changeRoute("ORIGINAL", "응답 지연")
        fixture.changeRoute("PROJECTION", "다시 전환")
        val history = fixture.history()

        // then
        assertEquals(listOf("다시 전환", "응답 지연", "대조 0건 확인 😀"), history.map { it.path("reason").asString() })
        assertEquals(
            listOf("ARCHIVE_READ_SWITCH", "ARCHIVE_READ_REVERT", "ARCHIVE_READ_SWITCH"),
            history.map { it.path("actionCode").asString() },
        )
        assertEquals(listOf(3L, 2L, 1L), history.map { it.path("version").asLong() })
        history.forEach {
            assertEquals(fixture.adminId, it.path("adminUserId").asLong())
            assertEquals("FOOD", it.path("kind").asString())
            assertTrue(it.path("from").asString() != it.path("to").asString())
            assertTrue(it.path("changedAt").asString().isNotBlank())
        }
        assertEquals(history.first().path("to").asString() to history.size.toLong(), fixture.routeRow())
    }

    @DisplayName("감사 기록을 남기지 못하면 전환도 취소한다")
    @Test
    fun auditFailureCancelsSwitch() {
        // given
        fixture.create("first")
        fixture.backfill()
        val service = fixture.context.getBean(ArchiveReadSwitchService::class.java)

        // when
        assertThrows<RuntimeException> { service.change("FOOD", "PROJECTION", "로그인 없이") }

        // then
        assertNull(fixture.routeRow())
        assertEquals(0, fixture.auditCount())
    }

    @DisplayName("사유는 앞뒤 공백을 뺀 1~300자이고 줄바꿈이 있으면 거절한다")
    @Test
    fun checksReason() {
        // given
        fixture.create("first")
        fixture.backfill()
        val rejected = listOf(null, "", "   ", "\u00A0", "첫 줄\n둘째 줄", "😀".repeat(301))

        // when
        val results = rejected.map { fixture.changeRoute("PROJECTION", it) }
        val accepted = fixture.changeRoute("PROJECTION", "😀".repeat(300))

        // then
        results.forEach {
            it.andExpect(status().isBadRequest).andExpect(jsonPath("$.errorCode").value("ARCHIVE_READ_REASON_INVALID"))
        }
        accepted.andExpect(status().isOk)
        assertEquals("😀".repeat(300), fixture.history().first().path("reason").asString())
    }

    @DisplayName("목록에 없는 경로와 종류는 400 이고 아무것도 바꾸지 않는다")
    @Test
    fun checksSourceAndKind() {
        // given
        val sources = listOf(null, "projection", "PROJECTİON", "CACHE")

        // when
        val results = sources.map { fixture.changeRoute(it) }
        val kind = fixture.changeRoute("ORIGINAL", kind = "SCHOOL")

        // then
        results.forEach {
            it.andExpect(status().isBadRequest).andExpect(jsonPath("$.errorCode").value("ARCHIVE_READ_SOURCE_INVALID"))
        }
        kind.andExpect(status().isBadRequest).andExpect(jsonPath("$.errorCode").value("ARCHIVE_GUIDE_PLACE_INVALID"))
        assertEquals(0, fixture.auditCount())
    }

    @DisplayName("비로그인은 401, 일반 회원은 403 이고 GraphQL 도 거절하며 경로와 데이터가 그대로다")
    @Test
    fun onlyAdminUsesRoutes() {
        // given
        fixture.create("first")
        val reads = listOf(ROUTES, "$ROUTES/history", "$ROUTES/FOOD/reconciliation")
        val queries =
            listOf(
                "{ adminArchiveReadRoutes { kind } }",
                "{ adminArchiveReadSwitchHistory { auditId } }",
                "{ adminArchivePlaceReconciliation(kind: \"FOOD\") { same } }",
                "mutation { backfillArchivePlaces(kind: \"FOOD\") { changed } }",
                "mutation { changeArchiveReadRoute(kind: \"FOOD\", source: \"ORIGINAL\", reason: \"시험\") " +
                    "{ changed } }",
            )

        // when
        val anonymous = reads.map { fixture.perform(get(it), null) } + fixture.changeRoute("ORIGINAL", actor = null)
        val anonymousFill = fixture.perform(post("$ROUTES/FOOD/backfill"), null)
        val member = reads.map { fixture.perform(get(it), MEMBER) } + fixture.changeRoute("ORIGINAL", actor = MEMBER)
        val memberFill = fixture.perform(post("$ROUTES/FOOD/backfill"), MEMBER)
        val graphs = queries.flatMap { listOf(fixture.graphql(it, null), fixture.graphql(it, MEMBER)) }

        // then
        (anonymous + anonymousFill).forEach { assertEquals(401, fixture.statusOf(it)) }
        (member + memberFill).forEach { assertEquals(403, fixture.statusOf(it)) }
        graphs.forEach { assertTrue(!it.path("errors").isEmpty, it.toString()) }
        assertNull(fixture.routeRow())
        assertEquals(1, fixture.reasons().size)
    }

    @DisplayName("관리자는 GraphQL 로 채우고 대조하고 전환하고 기록을 본다")
    @Test
    fun adminUsesGraphql() {
        // given
        fixture.create("first")
        val admin = fixture.admin

        // when
        val filled =
            fixture.graphql(
                "mutation { backfillArchivePlaces(kind: \"FOOD\") { changed failedPlaceIds elapsedMillis } }",
                admin,
            )
        val changed =
            fixture.graphql(
                "mutation { changeArchiveReadRoute(kind: \"FOOD\", source: \"PROJECTION\", reason: \"시험\") " +
                    "{ changed route { source version changedAt } reconciliation { same different } } }",
                admin,
            )
        val read =
            fixture.graphql(
                "{ adminArchiveReadRoutes { kind source } adminArchiveReadSwitchHistory { from to changedAt } " +
                    "adminArchivePlaceReconciliation(kind: \"FOOD\") " +
                    "{ originals counts { reason } differences { since } } }",
                admin,
            )

        // then
        assertEquals(1, filled.path("data").path("backfillArchivePlaces").path("changed").asInt(), filled.toString())
        val result = changed.path("data").path("changeArchiveReadRoute")
        assertTrue(result.path("changed").asBoolean(), changed.toString())
        assertEquals("PROJECTION", result.path("route").path("source").asString())
        assertTrue(result.path("route").path("changedAt").isString, changed.toString())
        assertEquals(1, result.path("reconciliation").path("same").asInt())
        assertTrue(read.path("errors").isMissingNode, read.toString())
        val latest = read.path("data").path("adminArchiveReadSwitchHistory").first()
        assertEquals("ORIGINAL", latest.path("from").asString())
        assertEquals(OK, fixture.statusOf(fixture.changeRoute("ORIGINAL")))
    }

    private fun lateUpdates(count: Int): List<Long> {
        val ids = (1..count).map { fixture.create("late$it") }
        fixture.backfill()
        fixture.jdbc.update("update archive_guide_places set price = ?, version = version + 1", LATE_PRICE)
        return ids
    }

    companion object {
        private const val MANY = 120
        private const val LATE_PRICE = 777
    }
}
