package com.sleekydz86.idolglow.archive.support

import com.sleekydz86.idolglow.archive.application.ArchiveMetaProjectionService
import com.sleekydz86.idolglow.archive.application.ArchivePlaceProjectionWriter
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.RepeatedTest
import org.junit.jupiter.api.Test
import org.slf4j.LoggerFactory
import org.springframework.dao.ConcurrencyFailureException
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.dao.PessimisticLockingFailureException
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import java.util.concurrent.Callable
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

interface ArchivePlaceLockOrderContract {
    val fixture: ArchivePlaceSwitchFixture

    @BeforeEach
    fun prepareRows() = fixture.prepare()

    @AfterEach
    fun cleanRows() = fixture.clean()

    @DisplayName("한 장소의 채우기가 원본을 기다리는 동안 다른 새 장소의 채우기는 막히지 않는다")
    @Test
    fun waitingBackfillDoesNotBlockOthers() {
        // given
        val (waiting, other) = fixture.create("waiting") to fixture.create("other")
        val writer = fixture.context.getBean(ArchivePlaceProjectionWriter::class.java)

        // when
        val (blocked, changed) =
            whileOriginalIsLocked(waiting, { writer.syncFromOriginal(waiting) }) { writer.syncFromOriginal(other) }

        // then
        assertFalse(blocked)
        assertEquals(true, changed)
        assertEquals(emptyMap<Long, String>(), fixture.reasons())
    }

    @DisplayName("한 장소의 변경 반영이 원본을 기다리는 동안 다른 새 장소의 변경 반영은 막히지 않는다")
    @Test
    fun waitingEventDoesNotBlockOthers() {
        // given
        val waiting = fixture.create("waiting")
        fixture.create("other")
        val (first, second) = fixture.pendingMessages()

        // when
        val (blocked, _) =
            whileOriginalIsLocked(waiting, { fixture.projections.handle(first) }) { fixture.projections.handle(second) }

        // then
        assertFalse(blocked)
        assertEquals(emptyMap<Long, String>(), fixture.reasons())
    }

    @DisplayName("채우기가 원본을 기다리는 동안 조회용 줄을 미리 잠그지 않는다")
    @Test
    fun waitingBackfillLeavesProjectionFree() {
        // given
        val placeId = fixture.create("place")
        fixture.backfill()
        val writer = fixture.context.getBean(ArchivePlaceProjectionWriter::class.java)

        // when
        val (blocked, lockable) =
            whileOriginalIsLocked(placeId, { writer.syncFromOriginal(placeId) }) { canLockProjection(placeId) }

        // then
        assertEquals(false to true, blocked to lockable)
    }

    @DisplayName("변경 반영이 원본을 기다리는 동안 조회용 줄을 미리 잠그지 않는다")
    @Test
    fun waitingEventLeavesProjectionFree() {
        // given
        val placeId = fixture.create("place")
        fixture.backfill()
        fixture.update(placeId, "place", changes = mapOf("price" to 1))
        val message = fixture.pendingMessages().last()

        // when
        val (blocked, lockable) =
            whileOriginalIsLocked(placeId, { fixture.projections.handle(message) }) { canLockProjection(placeId) }

        // then
        assertEquals(false to true, blocked to lockable)
    }

    @DisplayName("서로 다른 새 장소를 동시에 채우고 반영해도 잠금이 부딪히지 않고 모두 저장된다")
    @RepeatedTest(5)
    fun differentNewPlacesDoNotCollide() {
        // given
        val ids = (1..PLACES).map { fixture.create("place$it") }
        val messages = fixture.pendingMessages()
        val writer = fixture.context.getBean(ArchivePlaceProjectionWriter::class.java)
        val barrier = CyclicBarrier(PLACES)
        val pool = Executors.newFixedThreadPool(PLACES)

        // when
        val works =
            ids.mapIndexed { index, id ->
                pool.submit {
                    barrier.await(WAIT_SECONDS, TimeUnit.SECONDS)
                    if (index % 2 == 0) writer.syncFromOriginal(id) else fixture.projections.handle(messages[index])
                }
            }
        val failures = works.map { runCatching { it.get(WAIT_SECONDS, TimeUnit.SECONDS) }.exceptionOrNull()?.cause }
        pool.shutdown()

        // then
        assertEquals(List<Throwable?>(PLACES) { null }, failures)
        assertEquals(List(PLACES) { 1L }, projectedVersions(ids))
        assertEquals(emptyMap<Long, String>(), fixture.reasons())
    }

    @DisplayName("수정과 채우기와 변경 반영이 겹쳐도 수정이 사라지지 않고 장소마다 한 줄이며 변경은 한 번씩만 처리된다")
    @RepeatedTest(5)
    fun overlappedChangesStayConsistent() {
        // given
        val ids = (1..PLACES).map { fixture.create("place$it") }
        val pool = Executors.newFixedThreadPool(WORKERS)

        // when
        val editing = pool.submit(Callable { (1..EDITS).forEach { price -> editAll(ids, price) } })
        val syncing =
            (2..WORKERS).map { worker ->
                pool.submit(Callable { (1..EDITS).sumOf { if (worker % 2 == 0) failedPlaces() else deliverOnce() } })
            }
        editing.get(WAIT_SECONDS, TimeUnit.SECONDS)
        val lockFailures = syncing.sumOf { it.get(WAIT_SECONDS, TimeUnit.SECONDS) }
        pool.shutdown()
        fixture.deliverAll()

        // then
        assertEquals(0, lockFailures)
        assertEquals(List(PLACES) { 1L + EDITS to EDITS.toLong() }, ids.map(::versionAndPrice))
        assertEquals(List(PLACES) { 1L + EDITS }, projectedVersions(ids))
        assertEquals(emptyMap<Long, String>(), fixture.reasons())
        assertEquals(fixture.pendingMessages().size, handledEvents())
    }

    private fun editAll(
        ids: List<Long>,
        price: Int,
    ) = ids.forEachIndexed { index, id -> fixture.update(id, "place${index + 1}", changes = mapOf("price" to price)) }

    private fun failedPlaces(): Int = fixture.backfill().path("failedPlaceIds").size()

    private fun deliverOnce(): Int =
        fixture.pendingMessages().count { message ->
            try {
                fixture.projections.handle(message)
                false
            } catch (e: ConcurrencyFailureException) {
                LOG.warn("잠금이 부딪혀 변경을 반영하지 못했습니다. eventId={}", message.eventId, e)
                true
            } catch (e: DataIntegrityViolationException) {
                LOG.info("같은 변경을 동시에 처리해 끝난 뒤 다시 전달합니다. eventId={}", message.eventId, e)
                false
            }
        }

    private fun canLockProjection(placeId: Long): Boolean =
        TransactionTemplate(fixture.context.getBean(PlatformTransactionManager::class.java)).execute { status ->
            try {
                fixture.jdbc.queryForObject(LOCK_PROJECTION, Long::class.java, placeId)
                true
            } catch (e: PessimisticLockingFailureException) {
                LOG.info("조회용 줄이 이미 잠겨 있습니다. placeId={}", placeId, e)
                status.setRollbackOnly()
                false
            }
        }!!

    private fun versionAndPrice(id: Long): Pair<Long, Long> =
        fixture.jdbc.queryForObject("select version, price from archive_guide_places where id = ?", { rs, _ ->
            rs.getLong(1) to rs.getLong(2)
        }, id)!!

    private fun projectedVersions(ids: List<Long>): List<Long> =
        ids.flatMap {
            fixture.jdbc.queryForList(
                "select version from archive_meta_projection where target_type = 'GUIDE_PLACE' and target_id = ?",
                Long::class.java,
                it,
            )
        }

    private fun handledEvents(): Int =
        fixture.jdbc.queryForObject(
            "select count(*) from consumed_event where consumer_name = ?",
            Int::class.java,
            ArchiveMetaProjectionService.CONSUMER,
        )!!

    private fun <T : Any> whileOriginalIsLocked(
        placeId: Long,
        waitingWork: () -> Any,
        otherWork: () -> T,
    ): Pair<Boolean, T> {
        val pool = Executors.newFixedThreadPool(2)
        val transaction = TransactionTemplate(fixture.context.getBean(PlatformTransactionManager::class.java))
        try {
            val (waiting, done) =
                transaction.execute {
                    fixture.jdbc.queryForObject(LOCK_ORIGINAL, Long::class.java, placeId)
                    val waiting = pool.submit(Callable { waitingWork() })
                    TimeUnit.MILLISECONDS.sleep(SETTLE_MILLIS)
                    val other = pool.submit(Callable { otherWork() })
                    val finished = runCatching { other.get(LIMIT_SECONDS, TimeUnit.SECONDS) }.isSuccess
                    check(!waiting.isDone) { "기다려야 할 작업이 먼저 끝났습니다." }
                    (waiting to other) to finished
                }!!
            waiting.first.get(WAIT_SECONDS, TimeUnit.SECONDS)
            return !done to waiting.second.get(WAIT_SECONDS, TimeUnit.SECONDS)
        } finally {
            pool.shutdown()
        }
    }

    companion object {
        private val LOG = LoggerFactory.getLogger(ArchivePlaceLockOrderContract::class.java)
        private const val PLACES = 6
        private const val WORKERS = 5
        private const val EDITS = 4
        private const val LOCK_ORIGINAL = "select id from archive_guide_places where id = ? for update"
        private const val LOCK_PROJECTION =
            "select id from archive_meta_projection where target_type = 'GUIDE_PLACE' and target_id = ? for update nowait"
        private const val SETTLE_MILLIS = 700L
        private const val LIMIT_SECONDS = 3L
        private const val WAIT_SECONDS = 30L
    }
}
