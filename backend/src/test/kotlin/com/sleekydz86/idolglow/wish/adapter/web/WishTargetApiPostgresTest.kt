package com.sleekydz86.idolglow.wish.adapter.web

import com.sleekydz86.idolglow.global.adapter.security.JwtProvider
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.wish.WishExceptionType
import com.sleekydz86.idolglow.luckydraw.domain.LuckyDraw
import com.sleekydz86.idolglow.luckydraw.domain.LuckyDrawDraft
import com.sleekydz86.idolglow.luckydraw.infrastructure.LuckyDrawJpaRepository
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.support.PostgresReservationFixture
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.wish.application.WishToggleService
import com.sleekydz86.idolglow.wish.application.dto.EventInfoWishCommand
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActions
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.ObjectMapper
import java.sql.Timestamp
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@DisplayName("공연·응모 행사 찜과 여러 카드 상태 API PostgreSQL")
class WishTargetApiPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var jwtProvider: JwtProvider

    @Autowired private lateinit var fixture: PostgresReservationFixture

    @Autowired private lateinit var luckyDrawRepository: LuckyDrawJpaRepository

    @Autowired private lateinit var toggleService: WishToggleService

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var transactionManager: PlatformTransactionManager

    private val objectMapper = ObjectMapper()

    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply<DefaultMockMvcBuilder>(springSecurity()).build()
    }

    @DisplayName("E2 공연 찜을 켜면 제목·이미지·기간을 저장하고 다시 누르면 끈다")
    @Test
    fun eventWishStoresSnapshotAndToggles() {
        // given
        val user = fixture.persistUser()
        val contentId = contentId()
        val title = "가😀あ中".repeat(50)

        // when
        val on = toggleEvent(user, contentId, body(title, end = LocalDate.now().plusDays(3)))
        val stored = eventRow(user.id, contentId)
        val off = toggleEvent(user, contentId, null)

        // then
        on.andExpect(status().isOk).andExpect(jsonPath("$.wished").value(true))
        assertEquals(title, stored["title"])
        assertEquals("https://img.test/poster.jpg", stored["image_url"])
        assertEquals(java.sql.Date.valueOf(LocalDate.now().plusDays(3)), stored["ends_on"])
        off.andExpect(status().isOk).andExpect(jsonPath("$.wished").value(false))
        assertEquals(0, eventRows(user.id, contentId))
    }

    @DisplayName("E4 종료일이 어제인 공연을 새로 찜하면 409 WISH_TARGET_ENDED 이고 줄이 생기지 않는다")
    @Test
    fun endedEventCannotBeWished() {
        // given
        val user = fixture.persistUser()
        val contentId = contentId()

        // when
        val result = toggleEvent(user, contentId, body("끝난 공연", end = LocalDate.now().minusDays(1)))

        // then
        result.andExpect(status().isConflict).andExpect(jsonPath("$.errorCode").value("WISH_TARGET_ENDED"))
        assertEquals(0, eventRows(user.id, contentId))
    }

    @DisplayName("E4 이미 켠 공연 찜은 공연이 끝났어도 끌 수 있다")
    @Test
    fun endedEventCanBeUnwished() {
        // given
        val user = fixture.persistUser()
        val contentId = contentId()
        insertEventWish(user.id, contentId, LocalDate.now().minusDays(5), LocalDateTime.now())

        // when
        val result = toggleEvent(user, contentId, null)

        // then
        result.andExpect(status().isOk).andExpect(jsonPath("$.wished").value(false))
        assertEquals(0, eventRows(user.id, contentId))
    }

    @DisplayName("E3 종료일 당일 공연은 찜할 수 있다")
    @Test
    fun eventOnEndDateCanBeWished() {
        // given
        val user = fixture.persistUser()
        val contentId = contentId()

        // when
        val result = toggleEvent(user, contentId, body("오늘 끝나는 공연", end = LocalDate.now()))

        // then
        result.andExpect(status().isOk).andExpect(jsonPath("$.wished").value(true))
        assertEquals(1, eventRows(user.id, contentId))
    }

    @DisplayName("R6 공연 제목이 공백뿐이면 400 WISH_TITLE_INVALID 이고 줄이 생기지 않는다")
    @Test
    fun blankEventTitleRejected() {
        // given
        val user = fixture.persistUser()
        val contentId = contentId()

        // when
        val result = toggleEvent(user, contentId, body("   ", end = LocalDate.now().plusDays(1)))

        // then
        result.andExpect(status().isBadRequest).andExpect(jsonPath("$.errorCode").value("WISH_TITLE_INVALID"))
        assertEquals(0, eventRows(user.id, contentId))
    }

    @DisplayName("R6 공연 제목이 201 코드 포인트면 400 WISH_TITLE_INVALID 다")
    @Test
    fun tooLongEventTitleRejected() {
        // given
        val user = fixture.persistUser()
        val contentId = contentId()

        // when
        val result = toggleEvent(user, contentId, body("😀".repeat(201), end = LocalDate.now().plusDays(1)))

        // then
        result.andExpect(status().isBadRequest).andExpect(jsonPath("$.errorCode").value("WISH_TITLE_INVALID"))
        assertEquals(0, eventRows(user.id, contentId))
    }

    @DisplayName("W1 비로그인 공연·응모 행사 찜과 상태 조회는 401 이다")
    @Test
    fun anonymousRequestsUnauthorized() {
        // given
        val draw = draw(LocalDateTime.now().plusDays(1))
        val contentId = contentId()

        // when
        val event = mockMvc.perform(json(post("/wishes/event-info/KOPIS_PBLPRFR/$contentId"), body("공연"), null))
        val lucky = mockMvc.perform(post("/wishes/lucky-draws/${draw.id}"))
        val statuses = mockMvc.perform(get("/wishes/status").param("luckyDrawIds", draw.id.toString()))

        // then
        event.andExpect(status().isUnauthorized)
        lucky.andExpect(status().isUnauthorized)
        statuses.andExpect(status().isUnauthorized)
        assertEquals(0, count("select count(*) from lucky_draw_wishes where lucky_draw_id = ?", draw.id))
    }

    @DisplayName("L3 응모 마감이 지난 행사는 409 WISH_TARGET_ENDED 이고 켠 찜은 끌 수 있다")
    @Test
    fun endedLuckyDrawRules() {
        // given
        val user = fixture.persistUser()
        val ended = draw(LocalDateTime.now().minusMinutes(1))
        val wished = draw(LocalDateTime.now().minusMinutes(1))
        insertLuckyWish(user.id, wished.id)

        // when
        val turnOn = toggleLucky(user, ended.id)
        val turnOff = toggleLucky(user, wished.id)

        // then
        turnOn.andExpect(status().isConflict).andExpect(jsonPath("$.errorCode").value("WISH_TARGET_ENDED"))
        turnOff.andExpect(status().isOk).andExpect(jsonPath("$.wished").value(false))
        assertEquals(0, luckyRows(user.id, ended.id))
        assertEquals(0, luckyRows(user.id, wished.id))
    }

    @DisplayName("R22 없는 응모 행사를 찜하면 404 다")
    @Test
    fun missingLuckyDrawNotFound() {
        // given
        val user = fixture.persistUser()

        // when
        val result = toggleLucky(user, Long.MAX_VALUE)

        // then
        result.andExpect(status().isNotFound)
    }

    @DisplayName("R16 응모 행사를 지우면 그 찜도 함께 지워진다")
    @Test
    fun deletingLuckyDrawRemovesWish() {
        // given
        val user = fixture.persistUser()
        val draw = draw(LocalDateTime.now().plusDays(1))
        toggleLucky(user, draw.id).andExpect(status().isOk)

        // when
        jdbcTemplate.update("delete from lucky_draws where id = ?", draw.id)

        // then
        assertEquals(0, luckyRows(user.id, draw.id))
    }

    @DisplayName("결정 3 여러 카드 상태는 찜한 것과 끝난 것을 종류별로 한 번에 준다")
    @Test
    fun statusesReturnWishedAndEnded() {
        // given
        val user = fixture.persistUser()
        val other = fixture.persistUser()
        val open = draw(LocalDateTime.now().plusDays(1))
        val closed = draw(LocalDateTime.now().minusMinutes(1))
        val mine = contentId()
        val othersOnly = contentId()
        insertLuckyWish(user.id, open.id)
        insertEventWish(user.id, mine, null, LocalDateTime.now())
        insertEventWish(other.id, othersOnly, null, LocalDateTime.now())

        // when
        val result =
            mockMvc.perform(
                get("/wishes/status")
                    .param("eventKeys", "KOPIS_PBLPRFR:$mine", "KOPIS_PBLPRFR:$othersOnly")
                    .param("luckyDrawIds", open.id.toString(), closed.id.toString())
                    .header(HttpHeaders.AUTHORIZATION, bearer(user)),
            )

        // then
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.wishedEventKeys.length()").value(1))
            .andExpect(jsonPath("$.wishedEventKeys[0]").value("KOPIS_PBLPRFR:$mine"))
            .andExpect(jsonPath("$.wishedLuckyDrawIds[0]").value(open.id))
            .andExpect(jsonPath("$.endedLuckyDrawIds.length()").value(1))
            .andExpect(jsonPath("$.endedLuckyDrawIds[0]").value(closed.id))
            .andExpect(jsonPath("$.wishedProductIds.length()").value(0))
    }

    @DisplayName("결정 3 한 종류를 51개 물으면 400 WISH_STATUS_TOO_MANY 이고 50개는 된다")
    @Test
    fun statusesLimitFiftyPerKind() {
        // given
        val user = fixture.persistUser()
        val fifty = (1L..50L).map { it.toString() }.toTypedArray()
        val fiftyOne = (1L..51L).map { it.toString() }.toTypedArray()

        // when
        val ok = mockMvc.perform(statusRequest(user, fifty))
        val tooMany = mockMvc.perform(statusRequest(user, fiftyOne))

        // then
        ok.andExpect(status().isOk)
        tooMany.andExpect(status().isBadRequest).andExpect(jsonPath("$.errorCode").value("WISH_STATUS_TOO_MANY"))
    }

    @DisplayName("W5 같은 공연 찜이 겹치면 WISH_CONFLICT 이고 찜은 한 줄이다")
    @Test
    fun concurrentEventWishConflicts() {
        // given
        val user = fixture.persistUser()
        val contentId = contentId()
        val held = CountDownLatch(1)
        val release = CountDownLatch(1)
        val holder =
            Thread {
                TransactionTemplate(transactionManager).executeWithoutResult {
                    insertEventWish(user.id, contentId, null, LocalDateTime.now())
                    held.countDown()
                    release.await(10, TimeUnit.SECONDS)
                }
            }
        holder.start()
        assertTrue(held.await(10, TimeUnit.SECONDS))
        val releaser =
            Thread {
                Thread.sleep(HOLD_MILLIS)
                release.countDown()
            }
        releaser.start()

        // when
        val command = EventInfoWishCommand("KOPIS_PBLPRFR", contentId, "겹친 공연", null, null, null)
        val error = runCatching { toggleService.toggleEventInfo(user.id, command) }.exceptionOrNull()
        holder.join(10_000)
        releaser.join(10_000)

        // then
        assertEquals(
            WishExceptionType.CONFLICT_REQUEST,
            (error as? CustomException)?.getExceptionType(),
            "error=$error",
        )
        assertEquals(1, eventRows(user.id, contentId))
    }

    @DisplayName("W5 같은 응모 행사 찜이 겹치면 WISH_CONFLICT 이고 찜은 한 줄이다")
    @Test
    fun concurrentLuckyDrawWishConflicts() {
        // given
        val user = fixture.persistUser()
        val draw = draw(LocalDateTime.now().plusDays(1))
        val held = CountDownLatch(1)
        val release = CountDownLatch(1)
        val holder =
            Thread {
                TransactionTemplate(transactionManager).executeWithoutResult {
                    insertLuckyWish(user.id, draw.id)
                    held.countDown()
                    release.await(10, TimeUnit.SECONDS)
                }
            }
        holder.start()
        assertTrue(held.await(10, TimeUnit.SECONDS))
        val releaser =
            Thread {
                Thread.sleep(HOLD_MILLIS)
                release.countDown()
            }
        releaser.start()

        // when
        val error = runCatching { toggleService.toggleLuckyDraw(user.id, draw.id) }.exceptionOrNull()
        holder.join(10_000)
        releaser.join(10_000)

        // then
        assertEquals(
            WishExceptionType.CONFLICT_REQUEST,
            (error as? CustomException)?.getExceptionType(),
            "error=$error",
        )
        assertEquals(1, luckyRows(user.id, draw.id))
    }

    private fun statusRequest(
        user: User,
        productIds: Array<String>,
    ): MockHttpServletRequestBuilder =
        get("/wishes/status").param("productIds", *productIds).header(HttpHeaders.AUTHORIZATION, bearer(user))

    private fun toggleEvent(
        user: User,
        contentId: String,
        body: Map<String, String>?,
    ): ResultActions = mockMvc.perform(json(post("/wishes/event-info/KOPIS_PBLPRFR/$contentId"), body, user))

    private fun toggleLucky(
        user: User,
        drawId: Long,
    ): ResultActions {
        val request = post("/wishes/lucky-draws/$drawId").header(HttpHeaders.AUTHORIZATION, bearer(user))
        return mockMvc.perform(request)
    }

    private fun json(
        builder: MockHttpServletRequestBuilder,
        body: Map<String, String>?,
        user: User?,
    ): MockHttpServletRequestBuilder {
        body?.let { builder.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(it)) }
        user?.let { builder.header(HttpHeaders.AUTHORIZATION, bearer(it)) }
        return builder
    }

    private fun body(
        title: String,
        end: LocalDate = LocalDate.now().plusDays(1),
    ): Map<String, String> =
        mapOf(
            "title" to title,
            "imageUrl" to "https://img.test/poster.jpg",
            "startDate" to LocalDate.now().minusDays(1).toString(),
            "endDate" to end.toString().replace("-", ""),
        )

    private fun draw(entryEndsAt: LocalDateTime): LuckyDraw =
        luckyDrawRepository.save(
            LuckyDraw.create(
                LuckyDrawDraft("응모 ${contentId()}", "경품", "설명", 1, entryEndsAt.minusDays(3), entryEndsAt, entryEndsAt),
            ),
        )

    private fun insertEventWish(
        userId: Long,
        contentId: String,
        endsOn: LocalDate?,
        at: LocalDateTime,
    ) {
        jdbcTemplate.update(
            "insert into event_info_wishes (user_id, event_key, title, ends_on, created_at, updated_at) " +
                "values (?, ?, ?, ?, ?, ?)",
            userId,
            "KOPIS_PBLPRFR:$contentId",
            "공연 $contentId",
            endsOn?.let { java.sql.Date.valueOf(it) },
            Timestamp.valueOf(at),
            Timestamp.valueOf(at),
        )
    }

    private fun insertLuckyWish(
        userId: Long,
        drawId: Long,
    ) {
        val now = Timestamp.valueOf(LocalDateTime.now())
        jdbcTemplate.update(
            "insert into lucky_draw_wishes (user_id, lucky_draw_id, created_at, updated_at) values (?, ?, ?, ?)",
            userId,
            drawId,
            now,
            now,
        )
    }

    private fun eventRow(
        userId: Long,
        contentId: String,
    ): Map<String, Any?> =
        jdbcTemplate.queryForMap(
            "select title, image_url, ends_on from event_info_wishes where user_id = ? and event_key = ?",
            userId,
            "KOPIS_PBLPRFR:$contentId",
        )

    private fun eventRows(
        userId: Long,
        contentId: String,
    ): Int =
        count(
            "select count(*) from event_info_wishes where user_id = ? and event_key = ?",
            userId,
            "KOPIS_PBLPRFR:$contentId",
        )

    private fun luckyRows(
        userId: Long,
        drawId: Long,
    ): Int = count("select count(*) from lucky_draw_wishes where user_id = ? and lucky_draw_id = ?", userId, drawId)

    private fun count(
        sql: String,
        vararg args: Any,
    ): Int = jdbcTemplate.queryForObject(sql, Int::class.java, *args) ?: 0

    private fun bearer(user: User): String {
        val token = jwtProvider.generateToken(user.id, user.role)
        return "Bearer ${token.accessToken}"
    }

    private fun contentId(): String {
        val raw = UUID.randomUUID().toString()
        return "PF" + raw.replace("-", "").take(10)
    }

    private companion object {
        const val HOLD_MILLIS = 1_000L
    }
}
