package com.sleekydz86.idolglow.wish.adapter.web

import com.sleekydz86.idolglow.global.adapter.security.JwtProvider
import com.sleekydz86.idolglow.productpackage.product.domain.Product
import com.sleekydz86.idolglow.productpackage.product.domain.ProductEventPriceType
import com.sleekydz86.idolglow.productpackage.product.infrastructure.ProductCommandRepository
import com.sleekydz86.idolglow.productpackage.reservation.domain.ReservationSlot
import com.sleekydz86.idolglow.productpackage.reservation.infrastructure.ReservationSlotJpaRepository
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.support.PostgresReservationFixture
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import com.sleekydz86.idolglow.wish.domain.SlotWish
import com.sleekydz86.idolglow.wish.domain.Wish
import com.sleekydz86.idolglow.wish.infrastructure.SlotWishJpaRepository
import com.sleekydz86.idolglow.wish.infrastructure.WishJpaRepository
import org.hamcrest.Matchers.contains
import org.hamcrest.Matchers.nullValue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpHeaders
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActions
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import java.math.BigDecimal
import java.sql.Timestamp
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.UUID

@DisplayName("찜 갤러리·상태 API PostgreSQL")
class WishGalleryApiPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var jwtProvider: JwtProvider

    @Autowired private lateinit var fixture: PostgresReservationFixture

    @Autowired private lateinit var productCommandRepository: ProductCommandRepository

    @Autowired private lateinit var slotRepository: ReservationSlotJpaRepository

    @Autowired private lateinit var wishRepository: WishJpaRepository

    @Autowired private lateinit var slotWishRepository: SlotWishJpaRepository

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply<DefaultMockMvcBuilder>(springSecurity()).build()
    }

    @DisplayName("G1·R16 상품 찜과 시간 칸 찜을 섞어 최신순으로 주고 같은 시각이면 시간 칸 찜이 먼저다")
    @Test
    fun mixesKindsNewestFirst() {
        // given
        val user = fixture.persistUser()
        val older = productWish(user, product(future()), AT)
        val slotWish = slotWish(user, firstSlot(product(future())), AT.plusMinutes(1))
        val sameTime = productWish(user, product(future()), AT.plusMinutes(1))

        // when
        val result = gallery(user, "")

        // then
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.totalElements").value(3))
            .andExpect(jsonPath("$.items[*].kind", contains("SLOT", "PRODUCT", "PRODUCT")))
            .andExpect(jsonPath("$.items[*].wishId", contains(slotWish.toInt(), sameTime.toInt(), older.toInt())))
    }

    @DisplayName("G4·G6 끝난 찜도 목록에 남아 ended 가 true 이고 시간 칸 찜은 날짜와 시각을 준다")
    @Test
    fun endedItemsStayWithSlotDetail() {
        // given
        val user = fixture.persistUser()
        val pastSlot = firstSlot(product(LocalDate.now().minusDays(1)))
        slotWish(user, pastSlot, AT)
        productWish(user, product(future(), tags = listOf("뷰티", "헤어", "네일", "메이크업")), AT.plusMinutes(1))

        // when
        val result = gallery(user, "")

        // then
        result
            .andExpect(jsonPath("$.items[0].kind").value("PRODUCT"))
            .andExpect(jsonPath("$.items[0].ended").value(false))
            .andExpect(jsonPath("$.items[0].tagNames.length()").value(3))
            .andExpect(jsonPath("$.items[0].thumbnailUrl").value(nullValue()))
            .andExpect(jsonPath("$.items[0].slotId").value(nullValue()))
            .andExpect(jsonPath("$.items[1].kind").value("SLOT"))
            .andExpect(jsonPath("$.items[1].ended").value(true))
            .andExpect(jsonPath("$.items[1].slotId").value(pastSlot.id.toInt()))
            .andExpect(jsonPath("$.items[1].reservationDate").value(pastSlot.reservationDate.toString()))
            .andExpect(jsonPath("$.items[1].startTime").value("09:00:00"))
    }

    @DisplayName("R3·R6 판매 중 상품의 예약된 칸 찜과 이벤트가 끝난 상품의 남은 칸 찜은 끝났고, 판매 중 상품 찜은 끝나지 않았다")
    @Test
    fun slotEndedIndependentOfProduct() {
        // given
        val user = fixture.persistUser()
        val open = product(future())
        val booked = firstSlot(open)
        val now = LocalDateTime.now()
        booked.hold(reservationId = 72L, expiresAt = now.plusMinutes(10), now = now)
        booked.confirmBooking(reservationId = 72L, now = now)
        slotRepository.saveAndFlush(booked)
        val eventEnded = product(future())
        eventEnded.changeEventSale(
            LocalDate.now().minusDays(9),
            LocalDate.now().minusDays(1),
            ProductEventPriceType.DISCOUNT_RATE,
            10,
            null,
        )
        productCommandRepository.save(eventEnded)
        slotWish(user, booked, AT)
        slotWish(user, firstSlot(eventEnded), AT.plusMinutes(1))
        productWish(user, open, AT.plusMinutes(2))

        // when
        val result = gallery(user, "")

        // then
        result
            .andExpect(jsonPath("$.items[*].kind", contains("PRODUCT", "SLOT", "SLOT")))
            .andExpect(jsonPath("$.items[*].ended", contains(false, true, true)))
    }

    @DisplayName("G2 쪽 크기 0 은 1, 51 은 50, 음수 쪽은 0, 크기를 안 주면 12 로 바뀐다")
    @Test
    fun clampsPaging() {
        // given
        val user = fixture.persistUser()
        repeat(13) { productWish(user, product(future()), AT.plusMinutes(it.toLong())) }

        // when
        val zero = gallery(user, "?size=0")
        val big = gallery(user, "?size=51")
        val negative = gallery(user, "?page=-1&size=5")
        val default = gallery(user, "")
        val second = gallery(user, "?page=1")

        // then
        zero.andExpect(jsonPath("$.size").value(1)).andExpect(jsonPath("$.items.length()").value(1))
        big.andExpect(jsonPath("$.size").value(50)).andExpect(jsonPath("$.items.length()").value(13))
        negative.andExpect(jsonPath("$.page").value(0)).andExpect(jsonPath("$.items.length()").value(5))
        default
            .andExpect(jsonPath("$.size").value(12))
            .andExpect(jsonPath("$.items.length()").value(12))
            .andExpect(jsonPath("$.totalPages").value(2))
        second.andExpect(jsonPath("$.items.length()").value(1))
    }

    @DisplayName("G7 다른 회원의 찜은 목록과 전체 개수에 들어가지 않는다")
    @Test
    fun otherMembersHidden() {
        // given
        val user = fixture.persistUser()
        val other = fixture.persistUser()
        productWish(other, product(future()), AT)
        slotWish(other, firstSlot(product(future())), AT)
        productWish(user, product(future()), AT)

        // when
        val result = gallery(user, "")

        // then
        result.andExpect(jsonPath("$.totalElements").value(1)).andExpect(jsonPath("$.items.length()").value(1))
    }

    @DisplayName("W1 비로그인은 갤러리와 상태를 볼 수 없고 401 이다")
    @Test
    fun anonymousRejected() {
        // given
        val product = product(future())

        // when
        val page = mockMvc.perform(get("/wishes/page"))
        val state = mockMvc.perform(get("/wishes/${product.id}/status"))

        // then
        page.andExpect(status().isUnauthorized)
        state.andExpect(status().isUnauthorized)
    }

    @DisplayName("S1 상태는 상품 찜 여부, 이 상품의 찜한 시간 칸 번호, 끝났는지를 한 번에 준다")
    @Test
    fun statusShowsWishes() {
        // given
        val user = fixture.persistUser()
        val product = product(future())
        val slot = firstSlot(product)
        productWish(user, product, AT)
        slotWish(user, slot, AT)
        slotWish(fixture.persistUser(), slot, AT)

        // when
        val result = status(user, product.id)
        val ended = status(user, product(LocalDate.now().minusDays(1)).id)

        // then
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.productWished").value(true))
            .andExpect(jsonPath("$.wishedSlotIds", contains(slot.id.toInt())))
            .andExpect(jsonPath("$.productEnded").value(false))
        ended
            .andExpect(jsonPath("$.productWished").value(false))
            .andExpect(jsonPath("$.wishedSlotIds.length()").value(0))
            .andExpect(jsonPath("$.productEnded").value(true))
    }

    @DisplayName("R21 없는 상품의 상태는 404 NOT_FOUND 다")
    @Test
    fun missingProductStatus() {
        // when
        val result = status(fixture.persistUser(), 987_654_321L)

        // then
        result.andExpect(status().isNotFound).andExpect(jsonPath("$.errorCode").value("NOT_FOUND"))
    }

    private fun gallery(
        user: User,
        query: String,
    ): ResultActions = mockMvc.perform(get("/wishes/page$query").header(HttpHeaders.AUTHORIZATION, bearer(user)))

    private fun status(
        user: User,
        productId: Long,
    ): ResultActions =
        mockMvc.perform(get("/wishes/$productId/status").header(HttpHeaders.AUTHORIZATION, bearer(user)))

    private fun bearer(user: User): String = "Bearer ${jwtProvider.generateToken(user.id, UserRole.USER).accessToken}"

    private fun future(): LocalDate = LocalDate.now().plusDays(3)

    private fun product(
        slotDate: LocalDate,
        tags: List<String> = emptyList(),
    ): Product =
        productCommandRepository.save(
            Product.createWithTimeSlots(
                name = "갤러리${UUID.randomUUID().toString().take(8)}",
                description = "설명",
                basePrice = BigDecimal("10000"),
                options = emptyList(),
                tagNames = tags,
                slotStartDate = slotDate,
                slotEndDate = slotDate,
                slotEndTime = LocalTime.of(11, 0),
            ),
        )

    private fun firstSlot(product: Product): ReservationSlot =
        slotRepository.findAllByProductIdOrderByReservationDateAscStartTimeAsc(product.id).first()

    private fun productWish(
        user: User,
        product: Product,
        at: LocalDateTime,
    ): Long {
        val id = wishRepository.saveAndFlush(Wish(user = user, product = product)).id
        jdbcTemplate.update("update wishes set created_at = ? where id = ?", Timestamp.valueOf(at), id)
        return id
    }

    private fun slotWish(
        user: User,
        slot: ReservationSlot,
        at: LocalDateTime,
    ): Long {
        val id = slotWishRepository.saveAndFlush(SlotWish(userId = user.id, reservationSlot = slot)).id
        jdbcTemplate.update("update slot_wishes set created_at = ? where id = ?", Timestamp.valueOf(at), id)
        return id
    }

    private companion object {
        val AT: LocalDateTime = LocalDateTime.of(2026, 11, 20, 10, 0)
    }
}
