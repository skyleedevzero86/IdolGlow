package com.sleekydz86.idolglow.eventinfo.support

import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.RepeatedTest
import org.junit.jupiter.api.Test
import java.util.concurrent.Callable
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

interface EventReadSwitchContract {
    val fixture: EventReadSwitchFixture

    @BeforeEach
    fun prepareFixture() = fixture.prepare()

    @AfterEach
    fun cleanFixture() = fixture.clean()

    @DisplayName("조회용 데이터가 비면 409 로 전환하지 않고 채운 뒤에는 전환되며 파트너 응답은 전환 전과 같다")
    @Test
    fun backfillThenSwitchKeepsResponse() {
        // given
        (1..SMALL).forEach { fixture.saveMaster("sw-$it", order = it) }
        val before = fixture.feed()

        // when
        val rejected = fixture.change("PROJECTION")
        val routeAfterReject = fixture.storedRoute()
        val backfilled = fixture.backfill().second
        val again = fixture.backfill().second
        val switched = fixture.change("PROJECTION")

        // then
        assertEquals(409 to MISMATCH, rejected.first to rejected.second.path("errorCode").asString())
        assertEquals(null, routeAfterReject)
        assertEquals(SMALL to 0, backfilled.path("changed").asInt() to again.path("targets").asInt())
        assertEquals(200 to true, switched.first to switched.second.path("changed").asBoolean())
        assertEquals("PROJECTION" to 1L, fixture.storedRoute())
        assertEquals(before, fixture.feed())
        assertEquals(listOf("EVENT_READ_SWITCH"), fixture.auditActions())
    }

    @DisplayName("전환 뒤 반영이 늦은 공연이 있어도 파트너는 원본의 지금 값과 순서를 받고 커서로 빠짐없이 이어 받는다")
    @Test
    fun lateProjectionNeverServesOldValue() {
        // given
        (1..SMALL).forEach { fixture.saveMaster("sw-$it", order = it) }
        fixture.backfill()
        fixture.change("PROJECTION")
        fixture.editMaster("sw-2", title = "바뀐 제목", version = 2, order = SMALL + 1)

        // when
        val late = fixture.feed()
        val first = fixture.feed(size = 2)
        val rest = fixture.feed(cursor = first.nextCursor, size = SMALL)
        fixture.deliver("sw-2", title = "바뀐 제목", version = 2)

        // then
        assertEquals(listOf("sw-1", "sw-3", "sw-4", "sw-5", "sw-2"), late.items.map { it.globalId })
        assertEquals("바뀐 제목", late.items.last().title)
        assertEquals(late.items, first.items + rest.items)
        assertEquals(late, fixture.feed())
    }

    @DisplayName("전환한 동안에는 버전이 같은 공연을 조회용 데이터에서 읽는다")
    @Test
    fun readsProjectionWhenVersionsMatch() {
        // given
        fixture.saveMaster("sw-1", order = 1)
        fixture.backfill()
        fixture.change("PROJECTION")

        // when
        fixture.jdbc.update("update event_meta_projection set title = '조회용 표시' where global_id = 'sw-1'")
        val switched = fixture.feed().items.single().title
        fixture.change("ORIGINAL")
        val reverted = fixture.feed().items.single().title

        // then
        assertEquals("조회용 표시" to "공연 sw-1", switched to reverted)
    }

    @DisplayName("조회용 데이터가 어긋나도 원본 복귀는 되고 같은 경로로 다시 바꾸면 기록을 남기지 않는다")
    @Test
    fun revertsWithoutComparison() {
        // given
        fixture.saveMaster("sw-1", order = 1)
        fixture.backfill()
        fixture.change("PROJECTION")
        fixture.jdbc.update("delete from event_meta_projection")

        // when
        val reverted = fixture.change("ORIGINAL")
        val repeated = fixture.change("ORIGINAL")

        // then
        assertEquals(listOf(true, false), listOf(reverted, repeated).map { it.second.path("changed").asBoolean() })
        assertEquals("ORIGINAL" to 2L, fixture.storedRoute())
        assertEquals(listOf("EVENT_READ_SWITCH", "EVENT_READ_REVERT"), fixture.auditActions())
    }

    @DisplayName("버전은 같은데 값이 다른 공연이 있으면 전환하지 않고 대조에서 내용 차이로 보인다")
    @Test
    fun contentMismatchBlocksSwitch() {
        // given
        fixture.saveMaster("sw-1", order = 1)
        fixture.saveMaster("sw-2", order = 2)
        fixture.backfill()
        fixture.jdbc.update("update event_meta_projection set venue = null where global_id = 'sw-2'")

        // when
        val rejected = fixture.change("PROJECTION")
        val found = fixture.reconcile().second

        // then
        assertEquals(409 to MISMATCH, rejected.first to rejected.second.path("errorCode").asString())
        assertEquals(listOf(2, 1, 0, 0, 1, 0), COUNTS.map { found.path(it).asInt() })
        assertEquals(
            listOf("sw-2", "CONTENT"),
            listOf("globalId", "reason").map { found.at("/samples/0/$it").asString() },
        )
        assertEquals(null, fixture.storedRoute())
    }

    @DisplayName("늦게 반영된 변경이 100건을 넘어도 모두 채운 뒤 전환하고 기록은 한 건이다")
    @Test
    fun manyLateChangesAreFilled() {
        // given
        (1..MANY).forEach { fixture.saveMaster("sw-$it", order = it) }
        fixture.backfill()
        fixture.jdbc.update("update event_master set title = '늦은 제목', meta_version = 2")

        // when
        val switched = fixture.change("PROJECTION")

        // then
        assertEquals(200, switched.first)
        assertEquals(MANY, lateTitles())
        assertEquals(listOf("EVENT_READ_SWITCH"), fixture.auditActions())
    }

    @DisplayName("채우기와 이벤트 반영이 겹쳐도 옛 버전이 새 버전을 덮지 않는다")
    @RepeatedTest(10)
    fun backfillNeverOverwritesNewerVersion() {
        // given
        (1..RACE).forEach { fixture.saveMaster("sw-$it", order = it) }

        // when
        val outcomes =
            race(
                { fixture.backfill() },
                {
                    (1..RACE).forEach {
                        fixture.editMaster("sw-$it", "새 제목", version = 2, order = it)
                        retryDelivery("sw-$it")
                    }
                },
                { fixture.backfill() },
            )

        // then
        assertEquals(emptyList<String>(), outcomes.mapNotNull { it.exceptionOrNull()?.toString() })
        assertEquals(List(RACE) { 2L to "새 제목" }, (1..RACE).map { fixture.projected("sw-$it") })
    }

    @DisplayName("원본에 없는 조회용 줄은 개수로 보이고 파트너 응답에 나오지 않는다")
    @Test
    fun orphanIsCountedButNeverServed() {
        // given
        fixture.saveMaster("sw-1", order = 1)
        fixture.backfill()
        fixture.deliver("sw-gone", title = "없는 공연", version = 1)

        // when
        val orphans = fixture.reconcile().second.path("orphans").asInt()
        val switched = fixture.change("PROJECTION").first

        // then
        assertEquals(1 to 200, orphans to switched)
        assertEquals(listOf("sw-1"), fixture.feed().items.map { it.globalId })
    }

    @DisplayName("읽는 곳이 목록에 없거나 사유가 비거나 300자를 넘으면 400 이고 경로는 그대로다")
    @Test
    fun rejectsInvalidRequest() {
        // when
        val codes =
            listOf("CACHE" to "사유", "PROJECTION" to " ", "PROJECTION" to "가".repeat(301))
                .map { (source, reason) -> fixture.change(source, reason = reason) }
                .map { it.first to it.second.path("errorCode").asString() }
        val longest = fixture.change("ORIGINAL", reason = "😀".repeat(300)).first

        // then
        val reasonInvalid = 400 to "EVENT_READ_REASON_INVALID"
        assertEquals(listOf(400 to "EVENT_READ_SOURCE_INVALID", reasonInvalid, reasonInvalid), codes)
        assertEquals(200, longest)
        assertEquals(null, fixture.storedRoute())
    }

    private fun lateTitles(): Int =
        fixture.jdbc.queryForObject(
            "select count(*) from event_meta_projection where title = '늦은 제목' and meta_version = 2",
            Int::class.java,
        )!!

    private fun retryDelivery(globalId: String) {
        repeat(DELIVERY_ATTEMPTS) {
            if (runCatching { fixture.deliver(globalId, "새 제목", version = 2) }.isSuccess) return
        }
        error("이벤트를 반영하지 못했습니다. globalId=$globalId")
    }

    private fun race(vararg actions: () -> Any): List<Result<Any>> {
        val pool = Executors.newFixedThreadPool(actions.size)
        val barrier = CyclicBarrier(actions.size)
        val tasks =
            actions.map { action ->
                pool.submit(
                    Callable {
                        barrier.await(WAIT_SECONDS, TimeUnit.SECONDS)
                        runCatching(action)
                    },
                )
            }
        return tasks.map { it.get(WAIT_SECONDS, TimeUnit.SECONDS) }.also { pool.shutdown() }
    }

    companion object {
        private const val SMALL = 5
        private const val RACE = 15
        private const val MANY = 120
        private const val DELIVERY_ATTEMPTS = 5
        private const val WAIT_SECONDS = 60L
        private const val MISMATCH = "EVENT_READ_SWITCH_MISMATCH"
        private val COUNTS =
            listOf("originals", "different", "missing", "versionMismatch", "contentMismatch", "orphans")
    }
}
