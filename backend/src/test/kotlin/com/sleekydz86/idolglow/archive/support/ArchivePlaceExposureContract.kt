package com.sleekydz86.idolglow.archive.support

import com.sleekydz86.idolglow.archive.application.ArchivePlaceDriftMonitor
import com.sleekydz86.idolglow.archive.application.ArchivePlaceReadMetrics
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import tools.jackson.databind.DeserializationFeature
import tools.jackson.databind.cfg.JsonNodeFeature
import tools.jackson.databind.json.JsonMapper
import tools.jackson.databind.node.ObjectNode

interface ArchivePlaceExposureContract {
    val fixture: ArchivePlaceSwitchFixture

    @BeforeEach
    fun prepareRows() = fixture.prepare()

    @AfterEach
    fun cleanRows() = fixture.clean()

    @DisplayName("변경이 전달되지 않아도 숨기거나 지운 장소는 바로 공개 목록에서 빠지고 남은 장소는 조회용 표에서 읽는다")
    @Test
    fun hiddenAndDeletedNeverExposed() {
        // given
        val hidden = fixture.create("hidden")
        val draft = fixture.create("draft")
        val removed = fixture.create("removed")
        fixture.create("kept")
        fixture.switchOn()
        val before = fixture.readCount("projection")

        // when
        fixture.changeStatus(hidden, "HIDDEN")
        fixture.changeStatus(draft, "DRAFT")
        fixture.remove(removed)
        val codes = fixture.publicCodes()

        // then
        assertEquals(listOf("kept"), codes)
        assertEquals(before + 1, fixture.readCount("projection"))
        assertEquals(
            mapOf(hidden to "NOT_HIDDEN", draft to "NOT_HIDDEN", removed to "NOT_DELETED"),
            fixture.reasons(),
        )
    }

    @DisplayName("전달되지 않은 등록·수정·재공개는 원본에서 읽어 새 값을 보여 준다")
    @Test
    fun undeliveredChangesReadOriginal() {
        // given
        val updated = fixture.create("updated")
        val reopened = fixture.create("reopened")
        fixture.switchOn()
        fixture.changeStatus(reopened, "HIDDEN")
        fixture.deliverAll()

        // when
        fixture.update(updated, "updated", changes = mapOf("name" to "새 이름 日本語"))
        val afterUpdate = fixture.publicList()
        val versionFallbacks = fixture.readCount("fallback", "VERSION")
        fixture.deliverAll()
        fixture.changeStatus(reopened, "PUBLISHED")
        val afterReopen = fixture.publicCodes()
        val deletedFallbacks = fixture.readCount("fallback", "WRONGLY_DELETED")
        fixture.deliverAll()
        fixture.create("created")
        val afterCreate = fixture.publicCodes()

        // then
        assertEquals("새 이름 日本語", afterUpdate.first().path("name").asString())
        assertTrue(versionFallbacks > 0)
        assertEquals(listOf("updated", "reopened"), afterReopen)
        assertTrue(deletedFallbacks > 0)
        assertEquals(listOf("updated", "reopened", "created"), afterCreate)
        assertTrue(fixture.readCount("fallback", "MISSING") > 0)
    }

    @DisplayName("조회용 내용의 필수 칸이 없거나 형식이 다르면 원본에서 읽는다")
    @ParameterizedTest(name = "{0}")
    @ValueSource(
        strings = [
            "id", "kind", "code", "name", "price", "imageUrls", "tags", "displayOrder", "version", "contentStatus",
            "parentCode", "category", "latitude", "longitude",
        ],
    )
    fun brokenContentReadsOriginal(field: String) {
        // given
        val id = fixture.create("first")
        fixture.switchOn()
        val original = fixture.publicList()
        val stored = storedContent(id)
        val before = fixture.readCount("fallback", "INVALID_CONTENT")

        // when
        write(id, stored.deepCopy().apply { remove(field) }.toString())
        val withoutField = fixture.publicList()
        val reasons = fixture.reasons()
        write(id, stored.deepCopy().apply { putObject(field) }.toString())
        val wrongShape = fixture.publicList()

        // then
        assertEquals(listOf(original, original), listOf(withoutField, wrongShape))
        assertEquals(mapOf(id to "INVALID_CONTENT"), reasons)
        assertEquals(before + 2, fixture.readCount("fallback", "INVALID_CONTENT"))
    }

    @DisplayName("JSON 이 아니거나 비었거나 다른 장소·숨긴 상태의 내용이면 원본에서 읽는다")
    @Test
    fun foreignContentReadsOriginal() {
        // given
        val id = fixture.create("first")
        fixture.switchOn()
        val original = fixture.publicList()
        val stored = storedContent(id)
        val broken =
            listOf(
                "{",
                "",
                "null",
                "[]",
                stored.deepCopy().apply { put("id", id + 1) }.toString(),
                stored.deepCopy().apply { put("kind", "METRO") }.toString(),
                stored.deepCopy().apply { put("version", 7) }.toString(),
                stored.deepCopy().apply { put("contentStatus", "HIDDEN") }.toString(),
                stored.deepCopy().apply { put("name", " ") }.toString(),
                stored.deepCopy().apply { putNull("latitude") }.toString(),
            )
        val before = fixture.readCount("projection")

        // when
        val results =
            broken.map {
                write(id, it)
                fixture.publicList()
            }

        // then
        assertEquals(List(broken.size) { original }, results)
        assertEquals(before, fixture.readCount("projection"))
    }

    @DisplayName("버전이 같아도 내용이 다르면 대조가 다른 칸 이름을 알려 준다")
    @Test
    fun reconciliationNamesDifferentFields() {
        // given
        val id = fixture.create("first")
        fixture.create("second", changes = mapOf("displayOrder" to 2))
        fixture.backfill()
        val changes: Map<String, (ObjectNode) -> Unit> =
            mapOf(
                "code" to { it.put("code", "other") },
                "parentCode" to { it.put("parentCode", "other") },
                "category" to { it.putNull("category") },
                "name" to { it.put("name", "다른 이름") },
                "price" to { it.put("price", 1) },
                "latitude" to { it.put("latitude", 1.5) },
                "longitude" to { it.put("longitude", 1.5) },
                "imageUrls" to { it.putArray("imageUrls").add("https://example.com/나.jpg") },
                "tags" to { it.putArray("tags").add("hansik").add("jongno") },
                "displayOrder" to { it.put("displayOrder", 5) },
            )
        val stored = storedContent(id)

        // when
        val found =
            changes.mapValues { (_, change) ->
                write(id, stored.deepCopy().also(change).toString())
                val result = fixture.reconcile()
                val difference = result.path("differences").single()
                assertEquals("CONTENT", difference.path("reason").asString())
                assertEquals(1, result.path("same").asInt())
                difference.path("fields").toList().map { it.asString() }
            }

        // then
        assertEquals(changes.keys.associateWith { listOf(it) }, found)
    }

    @DisplayName("채우기는 다른 것만 고치고 다시 실행하면 바뀌는 것이 없으며 더 새 버전은 덮지 않는다")
    @Test
    fun backfillRepairsOnlyDifferences() {
        // given
        val empty = fixture.create("empty")
        val marked = fixture.create("marked")
        val hidden = fixture.create("hidden")
        val removed = fixture.create("removed")
        val newer = fixture.create("newer")
        val missing = fixture.create("missing")
        fixture.deliverAll()
        fixture.jdbc.update("update archive_meta_projection set content = null where target_id = ?", empty)
        fixture.jdbc.update("update archive_meta_projection set deleted = true where target_id = ?", marked)
        fixture.jdbc.update("update archive_meta_projection set version = 9 where target_id = ?", newer)
        fixture.jdbc.update("delete from archive_meta_projection where target_id = ?", missing)
        fixture.changeStatus(hidden, "HIDDEN")
        fixture.remove(removed)
        val originals = originals()

        // when
        val first = fixture.backfill()
        val second = fixture.backfill()

        // then
        assertEquals(5, first.path("changed").asInt(), first.toString())
        assertEquals(0, first.path("failedPlaceIds").size())
        assertEquals(0, second.path("changed").asInt(), second.toString())
        assertEquals(mapOf(newer to "VERSION"), fixture.reasons())
        assertEquals(originals, originals())
    }

    @DisplayName("조회용 줄의 종류만 달라도 대조가 찾고 채우기가 맞춘다")
    @Test
    fun wrongProjectionKindIsFound() {
        // given
        val id = fixture.create("first")
        fixture.backfill()
        fixture.jdbc.update("update archive_meta_projection set archive_sub_menu = 'METRO' where target_id = ?", id)

        // when
        val found = fixture.reasons()
        val filled = fixture.backfill()

        // then
        assertEquals(mapOf(id to "CONTENT"), found)
        assertEquals(1, filled.path("changed").asInt())
        assertEquals(emptyMap<Long, String>(), fixture.reasons())
    }

    @DisplayName("전환한 종류가 원본과 다르면 측정값에 건수가 나오고 맞추면 0 으로 돌아온다")
    @Test
    fun monitorReportsDrift() {
        // given
        val monitor = fixture.context.getBean(ArchivePlaceDriftMonitor::class.java)
        fixture.create("first")
        fixture.switchOn()
        fixture.create("notDelivered")
        val old = java.sql.Timestamp.valueOf(java.time.LocalDateTime.now().minusMinutes(6))
        fixture.jdbc.update("update archive_guide_places set updated_at = ? where code = 'notDelivered'", old)

        // when
        monitor.check()
        val drift = fixture.gauge(ArchivePlaceReadMetrics.DRIFT_COUNT)
        val seconds = fixture.gauge(ArchivePlaceReadMetrics.DRIFT_SECONDS)
        fixture.deliverAll()
        monitor.check()

        // then
        assertEquals(1.0, drift)
        assertTrue(seconds in 360.0..420.0, "$seconds")
        assertEquals(0.0, fixture.gauge(ArchivePlaceReadMetrics.DRIFT_COUNT))
        assertEquals(0.0, fixture.gauge(ArchivePlaceReadMetrics.DRIFT_SECONDS))
    }

    private fun storedContent(id: Long): ObjectNode =
        EXACT_MAPPER.readTree(
            fixture.jdbc.queryForObject(
                "select content from archive_meta_projection where target_id = ?",
                String::class.java,
                id,
            )!!,
        ) as ObjectNode

    private fun write(
        id: Long,
        content: String,
    ) = fixture.jdbc.update("update archive_meta_projection set content = ? where target_id = ?", content, id)

    private fun originals(): List<Map<String, Any?>> =
        fixture.jdbc.queryForList("select * from archive_guide_places order by id").map { it.toMap() }

    companion object {
        private val EXACT_MAPPER: JsonMapper =
            JsonMapper
                .builder()
                .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
                .disable(JsonNodeFeature.STRIP_TRAILING_BIGDECIMAL_ZEROES)
                .build()
    }
}
