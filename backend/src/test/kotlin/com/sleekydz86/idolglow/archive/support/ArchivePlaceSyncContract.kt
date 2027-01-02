package com.sleekydz86.idolglow.archive.support

import com.sleekydz86.idolglow.archive.application.ArchiveDeadLetterService
import com.sleekydz86.idolglow.archive.application.ArchiveMetaProjectionService
import com.sleekydz86.idolglow.archive.application.FailedArchiveChange
import com.sleekydz86.idolglow.archive.support.ArchivePlaceSwitchFixture.Companion.OK
import com.sleekydz86.idolglow.eventinfo.domain.EventMetaApplyResult
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.RepeatedTest
import org.junit.jupiter.api.Test
import org.springframework.dao.ConcurrencyFailureException
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

interface ArchivePlaceSyncContract {
    val fixture: ArchivePlaceSwitchFixture

    @BeforeEach
    fun prepareRows() = fixture.prepare()

    @AfterEach
    fun cleanRows() = fixture.clean()

    @DisplayName("중복·역순·섞인 전달 뒤에도 원본과 같고 지운 장소가 되살아나지 않는다")
    @Test
    fun convergesAfterDisorder() {
        // given
        changeEverything()
        val messages = fixture.pendingMessages()
        val orders = listOf(messages.reversed(), messages + messages, messages.shuffled(kotlin.random.Random(7)))

        // when
        val results =
            orders.map { order ->
                fixture.jdbc.update("delete from archive_meta_projection")
                fixture.jdbc.update(
                    "delete from consumed_event where consumer_name = ?",
                    ArchiveMetaProjectionService.CONSUMER,
                )
                fixture.deliverAll(order)
                fixture.reconcile()
            }

        // then
        results.forEach {
            assertEquals(0, it.path("different").asInt(), it.toString())
            assertEquals(2, it.path("published").asInt())
        }
        assertEquals(2, aliveCount())
    }

    @DisplayName("전달이 빠지면 대조가 찾아내고 채우기가 맞추며 뒤늦게 온 변경이 결과를 바꾸지 않는다")
    @Test
    fun backfillRecoversLostEvents() {
        // given
        changeEverything()
        val messages = fixture.pendingMessages()
        fixture.deliverAll(messages.take(2))
        val lost = fixture.reconcile().path("different").asInt()

        // when
        fixture.backfill()
        val repaired = fixture.reconcile()
        fixture.deliverAll(messages)
        val late = fixture.reconcile()

        // then
        assertTrue(lost > 0)
        assertEquals(0, repaired.path("different").asInt(), repaired.toString())
        assertEquals(0, late.path("different").asInt(), late.toString())
    }

    @DisplayName("실패 목록에 남은 변경을 다시 처리하면 원본과 같아진다")
    @Test
    fun reprocessConverges() {
        // given
        val id = fixture.create("first")
        fixture.deliverAll()
        fixture.update(id, "first", changes = mapOf("price" to 9_000))
        val failed = fixture.jdbc.queryForObject(LAST_PAYLOAD, String::class.java)!!
        val service = fixture.context.getBean(ArchiveDeadLetterService::class.java)
        service.record(FailedArchiveChange(ArchiveMetaProjectionService.CONSUMER, failed, "시험 오류", "fallback"))
        val before = fixture.reasons()
        val letterId = fixture.jdbc.queryForObject("select id from archive_dead_letter", Long::class.java)!!

        // when
        asAdmin { service.reprocess(letterId) }

        // then
        assertEquals(mapOf(id to "VERSION"), before)
        assertEquals(emptyMap<Long, String>(), fixture.reasons())
    }

    @DisplayName("실패 목록에 남은 서로 다른 새 장소를 동시에 다시 처리해도 모두 성공한다")
    @RepeatedTest(10)
    fun concurrentReprocessSucceeds() {
        // given
        repeat(WORKERS) { fixture.create("new$it") }
        val service = fixture.context.getBean(ArchiveDeadLetterService::class.java)
        fixture.jdbc.queryForList("select payload from archive_outbox", String::class.java).forEach {
            service.record(FailedArchiveChange(ArchiveMetaProjectionService.CONSUMER, it, "시험 오류", "fallback"))
        }
        val letterIds = fixture.jdbc.queryForList("select id from archive_dead_letter", Long::class.java)

        // when
        val failures =
            race(WORKERS) { index ->
                runCatching { asAdmin { service.reprocess(letterIds[index]) } }.exceptionOrNull()?.toString().orEmpty()
            }

        // then
        assertEquals(List(WORKERS) { "" }, failures)
        assertEquals(WORKERS, aliveCount())
        assertEquals(0, pendingLetters())
        assertEquals(emptyMap<Long, String>(), fixture.reasons())
    }

    @DisplayName("늦게 온 등록 변경은 그때의 값이 아니라 지금 원본 값으로 반영한다")
    @Test
    fun lateEventStoresCurrentOriginal() {
        // given
        val id = fixture.create("first")
        val created = fixture.pendingMessages().single()
        fixture.update(id, "first", changes = mapOf("name" to "지금 이름"))

        // when
        val first = fixture.projections.handle(created)
        val second = fixture.projections.handle(fixture.pendingMessages().last())

        // then
        assertEquals(EventMetaApplyResult.APPLIED, first)
        assertEquals(EventMetaApplyResult.STALE, second)
        assertEquals(emptyMap<Long, String>(), fixture.reasons())
    }

    @DisplayName("같은 종류를 여러 관리자가 동시에 전환하면 한 번만 바뀌고 기록도 한 건이다")
    @RepeatedTest(5)
    fun concurrentSwitchChangesOnce() {
        // given
        fixture.create("first")
        fixture.backfill()

        // when
        val results = race(WORKERS) { fixture.changeRoute("PROJECTION", "관리자 $it") }.map { it.andReturn().response }

        // then
        assertTrue(results.all { it.status == OK || it.status == CONFLICT }, results.map { it.status }.toString())
        assertEquals(1, results.count { it.status == OK && it.contentAsString.contains("\"changed\":true") })
        assertEquals("PROJECTION" to 1L, fixture.routeRow())
        assertEquals(1, fixture.auditCount())
    }

    @DisplayName("전환과 복귀가 엇갈려도 바뀐 횟수와 기록 건수가 같고 마지막 기록이 지금 경로다")
    @RepeatedTest(3)
    fun mixedSwitchKeepsHistoryInOrder() {
        // given
        fixture.create("first")
        fixture.switchOn()

        // when
        val results =
            race(WORKERS) { fixture.changeRoute(if (it % 2 == 0) "ORIGINAL" else "PROJECTION", "관리자 $it") }

        // then
        assertTrue(results.all { fixture.statusOf(it) == OK || fixture.statusOf(it) == CONFLICT })
        val route = fixture.routeRow()!!
        val history = fixture.history()
        assertEquals(route.second, history.size.toLong())
        assertEquals(route.first, history.first().path("to").asString())
        assertEquals((route.second downTo 1).toList(), history.map { it.path("version").asLong() })
        history.zipWithNext { later, earlier ->
            assertEquals(earlier.path("to").asString(), later.path("from").asString())
        }
    }

    @DisplayName("읽는 도중 등록·수정·숨김·삭제·전환·복귀가 겹쳐도 실패가 없고 숨긴 장소가 나오지 않으며 끝나면 원본과 같다")
    @Test
    fun readsStaySafeDuringChanges() {
        // given
        val ids = (1..PLACES).associate { "place$it" to fixture.create("place$it") }
        fixture.backfill()
        val gone = ConcurrentHashMap.newKeySet<String>()
        val running = AtomicBoolean(true)
        val exposed = AtomicInteger()
        val reads = AtomicInteger()
        val pool = Executors.newFixedThreadPool(READERS + 1)
        val readers =
            (1..READERS).map {
                pool.submit {
                    while (running.get()) {
                        val goneBefore = gone.toSet()
                        if (fixture.publicCodes().any { code -> code in goneBefore }) exposed.incrementAndGet()
                        reads.incrementAndGet()
                    }
                }
            }

        // when
        val switching =
            pool.submit(
                Callable {
                    (1..SWITCHES).map {
                        fixture.backfill()
                        fixture.statusOf(fixture.changeRoute(if (it % 2 == 1) "PROJECTION" else "ORIGINAL", "겹침 $it"))
                    }
                },
            )
        ids.entries.forEachIndexed { index, (code, id) ->
            when (index % 3) {
                0 -> fixture.update(id, code, changes = mapOf("price" to index))
                1 -> fixture.changeStatus(id, "HIDDEN").also { gone.add(code) }
                else -> fixture.remove(id).also { gone.add(code) }
            }
            fixture.create("added$index")
            if (index % 2 == 0) deliverWithRetry()
        }
        val statuses = switching.get(WAIT_SECONDS, TimeUnit.SECONDS)
        running.set(false)
        readers.forEach { it.get(WAIT_SECONDS, TimeUnit.SECONDS) }
        pool.shutdown()
        deliverWithRetry()

        // then
        assertEquals(0, exposed.get())
        assertTrue(reads.get() > READERS, "${reads.get()}")
        assertTrue(statuses.all { it == OK || it == CONFLICT }, statuses.toString())
        assertEquals(0, fixture.reconcile().path("different").asInt(), fixture.reconcile().toString())
        assertEquals(fixture.routeRow()?.second ?: 0L, fixture.auditCount().toLong())
    }

    @DisplayName("전환과 원본 변경을 같은 순간에 시작하기를 30번 되풀이해도 변경이 남고 숨긴 장소가 나오지 않는다")
    @Test
    fun switchRacesWithChange() {
        // given
        val id = fixture.create("target")
        fixture.create("other", changes = mapOf("displayOrder" to 2))
        fixture.deliverAll()

        // when
        val rounds =
            (1..ROUNDS).map { round ->
                race(2) {
                    if (it == 0) switchTo(round) else change(id, round)
                }
                val visible = fixture.publicList().firstOrNull { it.path("code").asString() == "target" }
                deliverWithRetry()
                Triple(round, visible?.path("price")?.asLong(), fixture.reconcile().path("different").asInt())
            }

        // then
        rounds.forEach { (round, price, different) ->
            assertEquals(if (round % 3 == 0) null else round.toLong(), price, "round $round")
            assertEquals(0, different, "round $round")
        }
        assertEquals(fixture.routeRow()?.second ?: 0L, fixture.auditCount().toLong())
    }

    @DisplayName("삭제 표시를 정리한 뒤 예전 변경이 다시 와도 지운 장소가 되살아나지 않는다")
    @Test
    fun oldEventAfterPurgeDoesNotRevive() {
        // given
        val id = fixture.create("removed")
        val created = fixture.pendingMessages()
        fixture.remove(id)
        fixture.deliverAll()
        fixture.projections.purgeDeletedBefore(java.time.LocalDateTime.now().plusMinutes(1))
        val purged = fixture.jdbc.queryForObject("select count(*) from archive_meta_projection", Int::class.java)

        // when
        fixture.deliverAll(created.map { it.copy(eventId = UUID.randomUUID().toString()) })

        // then
        assertEquals(0, purged)
        assertEquals(0, aliveCount())
        assertEquals(0, fixture.reconcile().path("different").asInt())
    }

    @DisplayName("채우기 여러 개와 변경 전달이 같은 장소에서 겹쳐도 한 줄만 남고 원본과 같다")
    @RepeatedTest(3)
    fun concurrentBackfillAndEvents() {
        // given
        (1..PLACES).forEach { fixture.create("place$it") }

        // when
        val failed =
            race(WORKERS) {
                if (it % 2 == 0) fixture.backfill().path("failedPlaceIds").size() else deliverWithRetry()
            }

        // then
        assertEquals(List(WORKERS) { 0 }, failed)
        assertEquals(PLACES, aliveCount())
        assertEquals(0, fixture.reconcile().path("different").asInt())
    }

    private fun sourceOf(round: Int): String = if (round % 2 == 1) "PROJECTION" else "ORIGINAL"

    private fun switchTo(round: Int): Int = fixture.statusOf(fixture.changeRoute(sourceOf(round), "겹침 $round"))

    private fun change(
        id: Long,
        round: Int,
    ): Int {
        fixture.changeStatus(id, if (round % 3 == 0) "HIDDEN" else "PUBLISHED")
        fixture.update(id, "target", changes = mapOf("price" to round))
        return OK
    }

    private fun deliverWithRetry(): Int {
        fixture.pendingMessages().forEach { message ->
            repeat(DELIVERY_ATTEMPTS) {
                try {
                    fixture.projections.handle(message)
                    return@forEach
                } catch (e: ConcurrencyFailureException) {
                    if (it == DELIVERY_ATTEMPTS - 1) throw e
                } catch (e: DataIntegrityViolationException) {
                    if (it == DELIVERY_ATTEMPTS - 1) throw e
                }
            }
        }
        return 0
    }

    private fun changeEverything() {
        val updated = fixture.create("updated")
        val removed = fixture.create("removed")
        val hidden = fixture.create("hidden")
        fixture.create("added", "METRO", mapOf("category" to null))
        fixture.update(updated, "updated", changes = mapOf("name" to "둘째 이름"))
        fixture.update(removed, "removed", changes = mapOf("name" to "지울 이름"))
        fixture.remove(removed)
        fixture.changeStatus(hidden, "HIDDEN")
        fixture.create("last", changes = mapOf("displayOrder" to 3))
    }

    private fun pendingLetters(): Int =
        fixture.jdbc.queryForObject(
            "select count(*) from archive_dead_letter where reprocessed_at is null",
            Int::class.java,
        )!!

    private fun aliveCount(): Int =
        fixture.jdbc.queryForObject(
            "select count(*) from archive_meta_projection where deleted = false and archive_sub_menu = 'FOOD'",
            Int::class.java,
        )!!

    private fun <T : Any> race(
        workers: Int,
        action: (Int) -> T,
    ): List<T> {
        val pool = Executors.newFixedThreadPool(workers)
        val barrier = CyclicBarrier(workers)
        val tasks =
            (0 until workers).map { index ->
                pool.submit(
                    Callable {
                        barrier.await(WAIT_SECONDS, TimeUnit.SECONDS)
                        action(index)
                    },
                )
            }
        return tasks.map { it.get(WAIT_SECONDS, TimeUnit.SECONDS) }.also { pool.shutdown() }
    }

    private fun asAdmin(action: () -> Unit) {
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken("${fixture.adminId}", "", listOf(SimpleGrantedAuthority("ROLE_ADMIN")))
        try {
            action()
        } finally {
            SecurityContextHolder.clearContext()
        }
    }

    companion object {
        private const val LAST_PAYLOAD = "select payload from archive_outbox order by id desc limit 1"
        private const val CONFLICT = 409
        private const val WORKERS = 6
        private const val READERS = 3
        private const val PLACES = 12
        private const val SWITCHES = 8
        private const val ROUNDS = 30
        private const val WAIT_SECONDS = 60L
        private const val DELIVERY_ATTEMPTS = 3
    }
}
