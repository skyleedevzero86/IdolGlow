package com.sleekydz86.idolglow.archive.adapter.web

import com.sleekydz86.idolglow.archive.application.ArchivePlaceViewProperties
import com.sleekydz86.idolglow.archive.application.ArchivePlaceViewRateLimiter
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import jakarta.servlet.http.Cookie
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActions
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.security.SecureRandom
import java.time.LocalDate
import java.util.Base64
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@DisplayName("안내 장소 화면 언어 기준 열람 기록과 인기 순위")
class ArchivePlaceRankingPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var objectMapper: ObjectMapper

    @Autowired private lateinit var viewProperties: ArchivePlaceViewProperties

    @Autowired private lateinit var rateLimiter: ArchivePlaceViewRateLimiter

    private lateinit var mockMvc: MockMvc
    private lateinit var seed: ArchivePlaceSeed
    private val issued = CopyOnWriteArrayList<String>()

    @BeforeEach
    fun setUp() {
        mockMvc =
            MockMvcBuilders
                .webAppContextSetup(context)
                .apply<DefaultMockMvcBuilder>(springSecurity())
                .build()
        seed = ArchivePlaceSeed(jdbcTemplate)
        clean()
        viewProperties.hmacKey = TEST_KEY
        rateLimiter.reset()
    }

    @AfterEach
    fun clean() {
        viewProperties.hmacKey = ""
        jdbcTemplate.update("delete from archive_place_view_marks")
        jdbcTemplate.update("delete from archive_place_daily_views")
        issued.forEach { jdbcTemplate.update("delete from site_visitors where visitor_id = ?", it) }
        issued.clear()
        seed.clean()
    }

    @DisplayName("같은 방문자·장소·언어는 하루 한 번만 세고 다른 방문자나 다른 언어는 따로 센다")
    @Test
    fun countsOncePerVisitorPlaceLocaleDay() {
        // given
        val place = seed.place("dedup")
        val visitor = UUID.randomUUID().toString()

        // when
        val first = view(place, "en", visitor)
        val again = view(place, "en", visitor)
        view(place, "en", UUID.randomUUID().toString())
        view(place, "ja", visitor)

        // then
        first.andExpect(status().isNoContent)
        again.andExpect(status().isNoContent)
        assertEquals(2, stored(place, "en"))
        assertEquals(1, stored(place, "ja"))
    }

    @DisplayName("목록 밖 언어는 400, 공개되지 않은 장소는 404 이고 아무것도 세지 않는다")
    @Test
    fun rejectsUnknownLocaleAndPrivatePlace() {
        // given
        val shown = seed.place("shown")
        val hidden = seed.place("hidden", status = "HIDDEN")

        // when
        val french = view(shown, "fr", UUID.randomUUID().toString())
        val upper = view(shown, "EN", UUID.randomUUID().toString())
        val privatePlace = view(hidden, "en", UUID.randomUUID().toString())

        // then
        french.andExpect(status().isBadRequest).andExpect(jsonPath("$.errorCode").value("ARCHIVE_GUIDE_PLACE_INVALID"))
        upper.andExpect(status().isBadRequest)
        privatePlace.andExpect(status().isNotFound)
            .andExpect(jsonPath("$.errorCode").value("ARCHIVE_GUIDE_PLACE_NOT_FOUND"))
        assertEquals(0, jdbcTemplate.queryForObject("select count(*) from archive_place_daily_views", Int::class.java))
    }

    @DisplayName("열람 기록 표에는 날짜·장소·언어·수만 있고 개인 식별 값 칸이 없다")
    @Test
    fun storesNoPersonalValues() {
        // given
        val table = "archive_place_daily_views"

        // when
        val columns =
            jdbcTemplate.queryForList(
                "select column_name from information_schema.columns where table_schema = 'public' and table_name = ? " +
                    "order by column_name",
                String::class.java,
                table,
            )

        // then
        assertEquals(listOf("locale", "place_id", "view_count", "view_date"), columns)
    }

    @DisplayName("다른 방문자 20명이 같은 장소를 동시에 열어도 20 으로 센다")
    @Test
    fun concurrentFirstViewsAreAllCounted() {
        // given
        val place = seed.place("concurrent")
        val pool = Executors.newFixedThreadPool(THREADS)

        // when
        val results =
            pool.invokeAll((1..THREADS).map { Callable { view(place, "zh", UUID.randomUUID().toString()) } })
        pool.shutdown()
        pool.awaitTermination(WAIT_SECONDS, TimeUnit.SECONDS)

        // then
        results.forEach { it.get().andExpect(status().isNoContent) }
        assertEquals(THREADS, stored(place, "zh"))
    }

    @DisplayName("순위는 최근 30일 그 언어 열람 수 순서이고 30일 밖과 비공개 장소는 빼며 같으면 번호 순이다")
    @Test
    fun rankingUsesWindowAndPublishedPlaces() {
        // given
        val today = LocalDate.now()
        val top = seed.place("top")
        val tieFirst = seed.place("tieFirst")
        val tieSecond = seed.place("tieSecond")
        val old = seed.place("old")
        val hidden = seed.place("hiddenRank", status = "HIDDEN")
        insertViews(today, top, "en", 20)
        insertViews(today.minusDays(29), tieFirst, "en", 6)
        insertViews(today.minusDays(1), tieSecond, "en", 6)
        insertViews(today.minusDays(30), old, "en", 500)
        insertViews(today, hidden, "en", 900)

        // when
        val result = mockMvc.perform(get(RANKING_PATH).param("kind", "FOOD").param("locale", "en"))

        // then
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.status").value("READY"))
            .andExpect(jsonPath("$.totalViews").value(32))
            .andExpect(jsonPath("$.places.length()").value(3))
            .andExpect(jsonPath("$.places[0].code").value("top"))
            .andExpect(jsonPath("$.places[1].code").value("tieFirst"))
            .andExpect(jsonPath("$.places[2].code").value("tieSecond"))
            .andExpect(jsonPath("$.recordingSince").value(today.minusDays(30).toString()))
    }

    @DisplayName("그 언어 30일 열람 수가 29 이면 COLLECTING 이고 30 이면 READY 이며 기록이 없으면 시작일도 없다")
    @Test
    fun collectingBelowThreshold() {
        // given
        val today = LocalDate.now()
        insertViews(today, seed.place("ja29"), "ja", 29)
        insertViews(today, seed.place("ko30"), "ko", 30)

        // when
        val ja = mockMvc.perform(get(RANKING_PATH).param("kind", "FOOD").param("locale", "ja"))
        val ko = mockMvc.perform(get(RANKING_PATH).param("kind", "FOOD").param("locale", "ko"))
        val zh = mockMvc.perform(get(RANKING_PATH).param("kind", "FOOD").param("locale", "zh"))

        // then
        ja.andExpect(jsonPath("$.status").value("COLLECTING")).andExpect(jsonPath("$.places.length()").value(0))
        ko.andExpect(jsonPath("$.status").value("READY")).andExpect(jsonPath("$.places[0].code").value("ko30"))
        zh.andExpect(jsonPath("$.status").value("COLLECTING")).andExpect(jsonPath("$.recordingSince").doesNotExist())
    }

    @DisplayName("세지 않은 요청으로 생긴 0 행 장소는 순위와 기록 시작일에 넣지 않는다")
    @Test
    fun zeroRowsStayOutOfRanking() {
        // given
        val today = LocalDate.now()
        insertViews(today, seed.place("counted"), "en", 30)
        insertViews(today.minusDays(5), seed.place("zero"), "en", 0)

        // when
        val result = mockMvc.perform(get(RANKING_PATH).param("kind", "FOOD").param("locale", "en"))

        // then
        result
            .andExpect(jsonPath("$.status").value("READY"))
            .andExpect(jsonPath("$.places.length()").value(1))
            .andExpect(jsonPath("$.places[0].code").value("counted"))
            .andExpect(jsonPath("$.recordingSince").value(today.toString()))
    }

    @DisplayName("순위는 상위 10곳까지만 준다")
    @Test
    fun rankingKeepsTopTen() {
        // given
        val today = LocalDate.now()
        (1..12).forEach { insertViews(today, seed.place("p$it"), "en", 10 + it) }

        // when
        val result = mockMvc.perform(get(RANKING_PATH).param("kind", "FOOD").param("locale", "en"))

        // then
        result
            .andExpect(jsonPath("$.places.length()").value(10))
            .andExpect(jsonPath("$.places[0].code").value("p12"))
            .andExpect(jsonPath("$.places[9].code").value("p3"))
    }

    @DisplayName("GraphQL 열람 기록은 로그인 없이 되고 순위 조회도 REST 와 같은 값을 준다")
    @Test
    fun graphQlRecordsAndRanks() {
        // given
        val place = seed.place("graph")
        insertViews(LocalDate.now(), place, "en", 40)

        // when
        val recorded = graphql("mutation { recordArchiveGuidePlaceView(placeId: $place, locale: \"en\") }")
        val ranked =
            graphql(
                "{ archiveGuidePlaceRanking(kind: \"FOOD\", locale: \"en\") " +
                    "{ status totalViews places { code } } }",
            )

        // then
        assertEquals(true, recorded.path("data").path("recordArchiveGuidePlaceView").asBoolean())
        assertEquals(41, stored(place, "en"))
        val ranking = ranked.path("data").path("archiveGuidePlaceRanking")
        assertEquals("READY", ranking.path("status").asString())
        assertEquals("graph", ranking.path("places").path(0).path("code").asString())
        assertTrue(recorded.path("errors").isMissingNode)
    }

    @DisplayName("REST 와 GraphQL 은 같은 접속 주소를 쓰고 발급되지 않은 쿠키·쿠키 없음은 주소로 하루 1 이며 발급 쿠키와 다른 주소는 따로 센다")
    @Test
    fun restAndGraphQlShareVisitorRules() {
        // given
        val place = seed.place("channels")
        val mutation = "mutation { recordArchiveGuidePlaceView(placeId: $place, locale: \"ja\") }"
        val issuedVisitor = UUID.randomUUID().toString()
        issue(issuedVisitor)

        // when
        mockMvc
            .perform(
                post("/api/idolglow/archive/guide-places/$place/views")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(mapOf("locale" to "ja")))
                    .cookie(Cookie("ig_vid", UUID.randomUUID().toString())),
            ).andExpect(status().isNoContent)
        val forged = graphql(mutation)
        val noCookie = graphql(mutation, visitor = null)
        val afterSameAddress = stored(place, "ja")
        val issuedResult = graphql(mutation, visitor = issuedVisitor)
        val otherAddress = graphql(mutation, visitor = null, address = "203.0.113.9")

        // then
        assertEquals(1, afterSameAddress)
        assertEquals(3, stored(place, "ja"))
        listOf(forged, noCookie, issuedResult, otherAddress).forEach {
            assertEquals(true, it.path("data").path("recordArchiveGuidePlaceView").asBoolean())
            assertTrue(it.path("errors").isMissingNode)
        }
    }

    private fun view(
        place: Long,
        locale: String,
        visitor: String,
    ): ResultActions {
        issue(visitor)
        return mockMvc.perform(
            post("/api/idolglow/archive/guide-places/$place/views")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(mapOf("locale" to locale)))
                .cookie(Cookie("ig_vid", visitor)),
        )
    }

    private fun issue(visitor: String) {
        if (visitor in issued) return
        jdbcTemplate.update(
            "insert into site_visitors (visitor_id, first_visit_date, last_visit_date, created_at, updated_at) " +
                "values (?, ?, ?, current_timestamp, current_timestamp)",
            visitor,
            LocalDate.now(),
            LocalDate.now(),
        )
        issued += visitor
    }

    private fun insertViews(
        date: LocalDate,
        place: Long,
        locale: String,
        count: Int,
    ) {
        jdbcTemplate.update(
            "insert into archive_place_daily_views (view_date, place_id, locale, view_count) values (?, ?, ?, ?)",
            date,
            place,
            locale,
            count,
        )
    }

    private fun stored(
        place: Long,
        locale: String,
    ): Int =
        jdbcTemplate.queryForObject(
            "select coalesce(sum(view_count), 0) from archive_place_daily_views where place_id = ? and locale = ?",
            Int::class.java,
            place,
            locale,
        )!!

    private fun graphql(
        query: String,
        visitor: String? = UUID.randomUUID().toString(),
        address: String = LOCAL_ADDRESS,
    ): JsonNode {
        val content = objectMapper.writeValueAsString(mapOf("query" to query))
        val request =
            post("/graphql")
                .contentType(MediaType.APPLICATION_JSON)
                .content(content)
                .with { it.apply { remoteAddr = address } }
        visitor?.let { request.cookie(Cookie("ig_vid", it)) }
        val result = mockMvc.perform(request).andReturn()
        val finished = if (result.request.isAsyncStarted) mockMvc.perform(asyncDispatch(result)).andReturn() else result
        return objectMapper.readTree(finished.response.contentAsString)
    }

    companion object {
        private const val RANKING_PATH = "/api/idolglow/archive/guide-places/ranking"
        private const val LOCAL_ADDRESS = "127.0.0.1"
        private const val THREADS = 20
        private const val WAIT_SECONDS = 30L
        private val TEST_KEY: String =
            Base64.getEncoder().encodeToString(ByteArray(48).also { SecureRandom().nextBytes(it) })
    }
}
