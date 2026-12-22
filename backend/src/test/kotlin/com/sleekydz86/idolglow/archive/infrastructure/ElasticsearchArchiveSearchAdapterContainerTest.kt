package com.sleekydz86.idolglow.archive.infrastructure

import com.sleekydz86.idolglow.archive.application.ArchiveSearchProperties
import com.sleekydz86.idolglow.archive.domain.ArchiveChangeSnapshot
import com.sleekydz86.idolglow.archive.domain.ArchiveSearchDocument
import com.sleekydz86.idolglow.archive.domain.ArchiveSearchIndexOutcome
import com.sleekydz86.idolglow.archive.domain.ArchiveSearchTranslation
import com.sleekydz86.idolglow.archive.domain.ArchiveTargetType
import com.sleekydz86.idolglow.global.infrastructure.search.SearchMetrics
import com.sleekydz86.idolglow.idolglowissue.domain.ArchiveArticleFilter
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.springframework.http.MediaType
import org.springframework.web.reactive.function.client.WebClient
import org.testcontainers.containers.GenericContainer
import org.testcontainers.containers.wait.strategy.Wait
import org.testcontainers.utility.DockerImageName
import tools.jackson.databind.ObjectMapper
import java.time.Duration
import java.util.UUID

@DisplayName("Elasticsearch 아카이브 검색 색인 (실제 Elasticsearch 8.15.3)")
class ElasticsearchArchiveSearchAdapterContainerTest {
    private val baseUrl = "http://${ELASTIC.host}:${ELASTIC.getMappedPort(PORT)}"

    private val indexName = "idolglow-archive-test-${UUID.randomUUID()}"

    private val adapter: ElasticsearchArchiveSearchAdapter =
        ElasticsearchArchiveSearchAdapter(
            WebClient.create(),
            ObjectMapper(),
            ArchiveSearchProperties(enabled = true, baseUrl = baseUrl, index = indexName),
            SearchMetrics(SimpleMeterRegistry()),
        )

    @DisplayName("제목과 요약과 태그의 글자로 찾는다")
    @ParameterizedTest(name = "{0}")
    @CsvSource(
        "성수동, 1",
        "팝업, 1",
        "夜景, 2",
        "ラーメン, 3",
        "맛집, 3",
        "😀, 4",
        "없는낱말, 0",
    )
    fun findsByTitleSummaryAndTags(
        query: String,
        expectedId: Long,
    ) {
        // given
        index(article(1, "성수동 팝업 스토어 지도", summary = "이번 달 새로 연 곳"))
        index(article(2, "서울 야경 명소", summary = "首尔夜景散步路线"))
        index(article(3, "東京のラーメン", tags = listOf("맛집", "여행")))
        index(article(4, "주말 나들이", summary = "가볍게 😀 걷기"))
        adapter.refresh()

        // when
        val found = adapter.search(query, 10).map { it.targetId }

        // then
        assertEquals(listOfNotNull(expectedId.takeIf { it > 0 }), found)
    }

    @DisplayName("늦게 온 낮은 버전은 거절되고 삭제 뒤에 온 낮은 버전의 수정도 글을 되살리지 않는다")
    @Test
    fun rejectsOlderVersionsAndKeepsDeletion() {
        // given
        index(article(1, "새 제목 강좌", version = 2))
        index(article(2, "지워질 강좌", version = 1))
        adapter.index(deleted(2, version = 3), overwriteSameVersion = false)

        // when
        val older = adapter.index(article(1, "옛 제목 강좌", version = 1), overwriteSameVersion = false)
        val revived = adapter.index(article(2, "되살아난 강좌", version = 2), overwriteSameVersion = false)
        adapter.refresh()

        // then
        assertEquals(listOf(ArchiveSearchIndexOutcome.STALE, ArchiveSearchIndexOutcome.STALE), listOf(older, revived))
        assertEquals(listOf("새 제목 강좌"), adapter.search("강좌", 10).map { it.snapshot.title })
    }

    @DisplayName("다시 만들 때 같은 버전은 덮어쓰고 더 높은 버전은 그대로 둔다")
    @Test
    fun reindexOverwritesSameVersionOnly() {
        // given
        index(article(1, "처음 제목 학교", version = 2))
        index(article(2, "높은 버전 학교", version = 5))

        // when
        val ignored = adapter.index(article(1, "무시될 제목 학교", version = 2), overwriteSameVersion = false)
        val same = adapter.index(article(1, "고친 제목 학교", version = 2), overwriteSameVersion = true)
        val lower = adapter.index(article(2, "낮은 버전 학교", version = 4), overwriteSameVersion = true)
        adapter.refresh()

        // then
        val outcomes = listOf(ignored, same, lower).map { it.name }
        assertEquals(listOf("STALE", "INDEXED", "STALE"), outcomes)
        assertEquals(listOf("고친 제목 학교", "높은 버전 학교"), adapter.search("학교", 10).map { it.snapshot.title })
    }

    @DisplayName("맞는 정도가 같으면 대상 종류와 대상 번호 순서로 돌려주고 건수만큼만 준다")
    @Test
    fun ordersTiesByTypeAndId() {
        // given
        index(document(ArchiveTargetType.SCHOOL, 1, "한빛 예술 아카데미"))
        index(document(ArchiveTargetType.ARTICLE, 2, "한빛 예술 아카데미"))
        index(document(ArchiveTargetType.ARTICLE, 1, "한빛 예술 아카데미"))
        adapter.refresh()

        // when
        val all = adapter.search("아카데미", 10).map { "${it.targetType}-${it.targetId}" }
        val two = adapter.search("아카데미", 2).map { "${it.targetType}-${it.targetId}" }

        // then
        assertEquals(listOf("ARTICLE-1", "ARTICLE-2", "SCHOOL-1"), all)
        assertEquals(listOf("ARTICLE-1", "ARTICLE-2"), two)
    }

    @DisplayName("묶음과 하위 메뉴를 주면 그 안에 든 문서만 찾는다")
    @Test
    fun narrowsByGroupAndSubMenu() {
        // given
        index(classified(1, "travel", "mustEat"))
        index(classified(2, "travel", "travelLodging"))
        index(classified(3, "news", null))
        adapter.refresh()

        // when
        val all = adapter.search("강좌", 10).map { it.targetId }
        val travel = adapter.search("강좌", 10, ArchiveArticleFilter.of("travel", null)).map { it.targetId }
        val lodging = adapter.search("강좌", 10, ArchiveArticleFilter.of("travel", "travelLodging")).map { it.targetId }
        val news = adapter.search("강좌", 10, ArchiveArticleFilter.of("news", null)).map { it.targetId }

        // then
        assertEquals(listOf(1L, 2L, 3L), all)
        assertEquals(listOf(1L, 2L), travel)
        assertEquals(listOf(2L), lodging)
        assertEquals(listOf(3L), news)
    }

    @DisplayName("Glow아카이브 묶음으로 좁히면 학교가 함께 나오고 하위 메뉴까지 주면 학교는 빠진다")
    @Test
    fun keepsSchoolsInGlowGroup() {
        // given
        val school = SNAPSHOT.copy(title = "같은 제목 강좌", group = "glow", subMenu = "schoolList")
        index(classified(1, "glow", "academy"))
        index(ArchiveSearchDocument(ArchiveTargetType.SCHOOL, 2, 1, false, school))
        index(classified(3, "travel", "mustEat"))
        adapter.refresh()

        // when
        val glow = adapter.search("강좌", 10, ArchiveArticleFilter.of("glow", null))
        val academy = adapter.search("강좌", 10, ArchiveArticleFilter.of("glow", "academy"))

        // then
        assertEquals(listOf("ARTICLE-1", "SCHOOL-2"), glow.map { "${it.targetType}-${it.targetId}" })
        assertEquals(listOf("ARTICLE-1"), academy.map { "${it.targetType}-${it.targetId}" })
    }

    @DisplayName("대상 종류를 주면 그 종류의 문서만 찾고 묶음 조건과 함께 걸 수 있다")
    @Test
    fun narrowsByTargetType() {
        // given
        val school = SNAPSHOT.copy(title = "같은 제목 강좌", group = "glow", subMenu = "schoolList")
        index(classified(1, "glow", "academy"))
        index(ArchiveSearchDocument(ArchiveTargetType.SCHOOL, 2, 1, false, school))
        index(classified(3, "travel", "mustEat"))
        adapter.refresh()
        val glow = ArchiveArticleFilter.of("glow", null)
        val travel = ArchiveArticleFilter.of("travel", null)

        // when
        val schools = adapter.search("강좌", 10, ArchiveArticleFilter.NONE, ArchiveTargetType.SCHOOL)
        val articles = adapter.search("강좌", 10, ArchiveArticleFilter.NONE, ArchiveTargetType.ARTICLE)
        val glowSchools = adapter.search("강좌", 10, glow, ArchiveTargetType.SCHOOL)
        val travelSchools = adapter.search("강좌", 10, travel, ArchiveTargetType.SCHOOL)

        // then
        assertEquals(listOf("SCHOOL-2"), schools.map { "${it.targetType}-${it.targetId}" })
        assertEquals(listOf("ARTICLE-1", "ARTICLE-3"), articles.map { "${it.targetType}-${it.targetId}" })
        assertEquals(listOf("SCHOOL-2"), glowSchools.map { "${it.targetType}-${it.targetId}" })
        assertEquals(emptyList<String>(), travelSchools.map { "${it.targetType}-${it.targetId}" })
    }

    @DisplayName("색인 문서에는 정해진 항목만 있고 본문 항목이 없다")
    @Test
    fun sourceHasNoBody() {
        // given
        val document = article(1, "성수동 팝업", summary = "요약", tags = listOf("여행"))

        // when
        val source = ElasticsearchArchiveSearchBodies.source(document)
        index(document)
        adapter.refresh()
        val hit = adapter.search("성수동", 1).single()

        // then
        assertEquals(SOURCE_KEYS, source.keys)
        assertEquals(SNAPSHOT.copy(title = "성수동 팝업", summary = "요약", tags = listOf("여행")), hit.snapshot)
    }

    @DisplayName("서버가 떠 있는 동안 색인이 지워져도 다음 색인과 검색이 정해진 색인 모양으로 된다")
    @Test
    fun recreatesDeletedIndex() {
        // given
        index(article(1, "지워지기 전 강좌"))
        deleteIndex()

        // when
        val emptyAfterDelete = adapter.search("강좌", 10)
        index(document(ArchiveTargetType.SCHOOL, 2, "다시 만든 뒤 강좌"))
        index(document(ArchiveTargetType.ARTICLE, 3, "다시 만든 뒤 강좌"))
        adapter.refresh()
        val found = adapter.search("강좌", 10).map { "${it.targetType}-${it.targetId}" }

        // then
        assertEquals(emptyList<String>(), emptyAfterDelete.map { it.snapshot.title })
        assertEquals(listOf("ARTICLE-3", "SCHOOL-2"), found)
    }

    @DisplayName("색인이 지워진 직후의 색인 요청도 정해진 색인 모양을 먼저 만든다")
    @Test
    fun indexingAfterDeletionKeepsMapping() {
        // given
        index(article(1, "지워지기 전 강좌"))
        deleteIndex()

        // when
        index(document(ArchiveTargetType.SCHOOL, 2, "다시 만든 뒤 강좌"))
        index(document(ArchiveTargetType.ARTICLE, 3, "다시 만든 뒤 강좌"))
        adapter.refresh()
        val found = adapter.search("강좌", 10).map { "${it.targetType}-${it.targetId}" }

        // then
        assertEquals(listOf("ARTICLE-3", "SCHOOL-2"), found)
    }

    @DisplayName("공개 번역의 영어·일본어·중국어 제목으로 찾은 첫 결과가 그 장소이고 한국어 원문으로도 찾는다")
    @ParameterizedTest(name = "{0}")
    @CsvSource(
        "Seongsu,GUIDE_PLACE-11",
        "聖水,GUIDE_PLACE-11",
        "圣水,GUIDE_PLACE-11",
        "성수,GUIDE_PLACE-11",
        "グリル,GUIDE_PLACE-11",
        "烤肉,GUIDE_PLACE-11",
        "Jamsil,GUIDE_PLACE-13",
    )
    fun findsByVisibleTranslations(
        query: String,
        expected: String,
    ) {
        // given
        index(translated(11, "성수 한우 구이", SEONGSU))
        index(translated(13, "잠실 전망 식당", mapOf("en" to ArchiveSearchTranslation("Jamsil View Restaurant", null))))
        adapter.refresh()

        // when
        val found = adapter.search(query, 10).map { "${it.targetType}-${it.targetId}" }

        // then
        assertEquals(expected, found.first())
    }

    @DisplayName("번역이 빠진 뒤 다시 색인하면 그 언어로는 찾지 못한다")
    @Test
    fun removedTranslationIsNotSearchable() {
        // given
        index(translated(11, "성수 한우 구이", SEONGSU))

        // when
        val outcome = adapter.index(translated(11, "성수 한우 구이", emptyMap()), overwriteSameVersion = true)
        adapter.refresh()

        // then
        assertEquals(ArchiveSearchIndexOutcome.INDEXED, outcome)
        assertEquals(emptyList<Long>(), adapter.search("Seongsu", 10).map { it.targetId })
        assertEquals(listOf(11L), adapter.search("성수", 10).map { it.targetId })
    }

    @DisplayName("훑기는 삭제 표시까지 모든 문서의 버전과 번역 지문을 쪽 경계를 넘어 돌려준다")
    @Test
    fun scansEveryDocument() {
        // given
        (1L..SCAN_COUNT).forEach { index(article(it, "강좌 $it")) }
        index(translated(11, "성수 한우 구이", SEONGSU))
        adapter.index(deleted(1, 2), overwriteSameVersion = false)
        adapter.refresh()

        // when
        val entries = adapter.scan().associateBy { "${it.targetType}-${it.targetId}" }

        // then
        assertEquals(SCAN_COUNT.toInt() + 1, entries.size)
        assertEquals(true to 2L, entries.getValue("ARTICLE-1").let { it.deleted to it.version })
        assertEquals(ArchiveSearchTranslation.hashOf(SEONGSU), entries.getValue("GUIDE_PLACE-11").translationHash)
        assertEquals("", entries.getValue("ARTICLE-2").translationHash)
    }

    @DisplayName("훑기는 자동 새로 고침을 기다리지 않고 방금 고친 문서의 버전과 번역 지문을 돌려준다")
    @Test
    fun scanSeesWritesBeforeAutomaticRefresh() {
        // given
        index(article(1, "강좌"))
        adapter.refresh()
        disableAutomaticRefresh()
        adapter.index(article(1, "강좌", version = 2), overwriteSameVersion = false)
        index(translated(11, "성수 한우 구이", SEONGSU))

        // when
        val entries = adapter.scan().associateBy { "${it.targetType}-${it.targetId}" }

        // then
        assertEquals(2L, entries.getValue("ARTICLE-1").version)
        assertEquals(ArchiveSearchTranslation.hashOf(SEONGSU), entries.getValue("GUIDE_PLACE-11").translationHash)
    }

    @DisplayName("다국어 항목이 없던 기존 색인에도 글자 조각 검색 항목을 더해 번역의 일부로 찾는다")
    @Test
    fun addsTranslationFieldsToExistingIndex() {
        // given
        createIndexWithoutTranslations()
        val restarted =
            ElasticsearchArchiveSearchAdapter(
                WebClient.create(),
                ObjectMapper(),
                ArchiveSearchProperties(enabled = true, baseUrl = baseUrl, index = indexName),
                SearchMetrics(SimpleMeterRegistry()),
            )

        // when
        restarted.index(translated(11, "성수 한우 구이", SEONGSU), overwriteSameVersion = false)
        restarted.refresh()

        // then
        assertEquals(listOf(11L), restarted.search("グリ", 10).map { it.targetId })
    }

    private fun createIndexWithoutTranslations() {
        val definition = ElasticsearchArchiveSearchBodies.indexDefinition()
        val mappings = definition.getValue("mappings") as Map<*, *>
        val properties = (mappings["properties"] as Map<*, *>).filterKeys { it != "i18n" && it != "translationHash" }
        val legacy = definition + ("mappings" to mapOf("properties" to properties))
        WebClient
            .create()
            .put()
            .uri("$baseUrl/$indexName")
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(ObjectMapper().writeValueAsString(legacy))
            .retrieve()
            .toBodilessEntity()
            .block()
    }

    private fun translated(
        id: Long,
        title: String,
        translations: Map<String, ArchiveSearchTranslation>,
    ): ArchiveSearchDocument =
        ArchiveSearchDocument(ArchiveTargetType.GUIDE_PLACE, id, 1, false, SNAPSHOT.copy(title = title), translations)

    private fun disableAutomaticRefresh() {
        WebClient
            .create()
            .put()
            .uri("$baseUrl/$indexName/_settings")
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue("""{"index":{"refresh_interval":"-1"}}""")
            .retrieve()
            .toBodilessEntity()
            .block()
    }

    private fun deleteIndex() {
        WebClient
            .create()
            .delete()
            .uri("$baseUrl/$indexName")
            .retrieve()
            .toBodilessEntity()
            .block()
    }

    private fun index(document: ArchiveSearchDocument) {
        assertEquals(ArchiveSearchIndexOutcome.INDEXED, adapter.index(document, overwriteSameVersion = false))
    }

    private fun article(
        id: Long,
        title: String,
        version: Long = 1,
        summary: String? = null,
        tags: List<String> = emptyList(),
    ): ArchiveSearchDocument =
        ArchiveSearchDocument(
            ArchiveTargetType.ARTICLE,
            id,
            version,
            false,
            SNAPSHOT.copy(title = title, summary = summary, tags = tags),
        )

    private fun classified(
        id: Long,
        group: String,
        subMenu: String?,
    ): ArchiveSearchDocument =
        ArchiveSearchDocument(
            ArchiveTargetType.ARTICLE,
            id,
            1,
            false,
            SNAPSHOT.copy(title = "같은 제목 강좌", group = group, subMenu = subMenu),
        )

    private fun document(
        type: ArchiveTargetType,
        id: Long,
        title: String,
    ): ArchiveSearchDocument = ArchiveSearchDocument(type, id, 1, false, SNAPSHOT.copy(title = title))

    private fun deleted(
        id: Long,
        version: Long,
    ): ArchiveSearchDocument = ArchiveSearchDocument(ArchiveTargetType.ARTICLE, id, version, true, null)

    companion object {
        private const val PORT: Int = 9200
        private const val SCAN_COUNT: Long = 520
        private val SEONGSU =
            mapOf(
                "en" to ArchiveSearchTranslation("Seongsu Hanwoo Grill", null),
                "ja" to ArchiveSearchTranslation("聖水 韓牛グリル", null),
                "zh" to ArchiveSearchTranslation("圣水 韩牛烤肉", null),
            )
        private val SNAPSHOT = ArchiveChangeSnapshot("", null, emptyList(), "travel", "mustEat", true)
        private val SOURCE_KEYS =
            setOf(
                "targetType",
                "targetId",
                "deleted",
                "title",
                "summary",
                "tags",
                "group",
                "subMenu",
                "membersOnly",
                "version",
                "i18n",
                "translationHash",
            )

        private val ELASTIC: GenericContainer<*> =
            GenericContainer(DockerImageName.parse("docker.elastic.co/elasticsearch/elasticsearch:8.15.3"))
                .withEnv("discovery.type", "single-node")
                .withEnv("xpack.security.enabled", "false")
                .withEnv("ES_JAVA_OPTS", "-Xms512m -Xmx512m")
                .withExposedPorts(PORT)
                .waitingFor(Wait.forHttp("/_cluster/health").forPort(PORT).forStatusCode(200))
                .withStartupTimeout(Duration.ofMinutes(5))
                .apply { start() }
    }
}
