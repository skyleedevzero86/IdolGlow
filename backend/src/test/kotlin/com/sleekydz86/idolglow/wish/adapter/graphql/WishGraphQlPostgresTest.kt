package com.sleekydz86.idolglow.wish.adapter.graphql

import com.sleekydz86.idolglow.global.adapter.security.JwtProvider
import com.sleekydz86.idolglow.productpackage.product.domain.Product
import com.sleekydz86.idolglow.productpackage.product.infrastructure.ProductCommandRepository
import com.sleekydz86.idolglow.productpackage.reservation.infrastructure.ReservationSlotJpaRepository
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.support.PostgresReservationFixture
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import org.junit.jupiter.api.Assertions.assertEquals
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
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.ObjectMapper
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

@DisplayName("찜 GraphQL PostgreSQL")
class WishGraphQlPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var jwtProvider: JwtProvider

    @Autowired private lateinit var fixture: PostgresReservationFixture

    @Autowired private lateinit var productCommandRepository: ProductCommandRepository

    @Autowired private lateinit var slotRepository: ReservationSlotJpaRepository

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    private val objectMapper = ObjectMapper()

    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply<DefaultMockMvcBuilder>(springSecurity()).build()
    }

    @DisplayName("Q1 비로그인이 시간 칸 찜 변경을 부르면 오류이고 찜이 생기지 않는다")
    @Test
    fun anonymousMutationRejected() {
        // given
        val slotId = firstSlotId(product())

        // when
        val result = graphql("mutation { toggleSlotWish(slotId: \"$slotId\") { wished } }", null)

        // then
        result.andExpect(jsonPath("$.errors").exists()).andExpect(jsonPath("$.data.toggleSlotWish").doesNotExist())
        assertEquals(0, slotWishRows(slotId))
    }

    @DisplayName("Q1 비로그인이 갤러리와 상태를 조회하면 오류이고 데이터를 주지 않는다")
    @Test
    fun anonymousQueriesRejected() {
        // given
        val productId = product().id

        // when
        val gallery = graphql("{ wishGallery { totalElements } }", null)
        val status = graphql("{ wishStatus(productId: \"$productId\") { productWished } }", null)

        // then
        gallery.andExpect(jsonPath("$.errors").exists()).andExpect(jsonPath("$.data.wishGallery").doesNotExist())
        status.andExpect(jsonPath("$.errors").exists()).andExpect(jsonPath("$.data.wishStatus").doesNotExist())
    }

    @DisplayName("Q1 회원이 시간 칸을 찜하면 갤러리·상태 결과가 REST 와 같다")
    @Test
    fun memberResultsMatchRest() {
        // given
        val user = fixture.persistUser()
        val product = product()
        val slotId = firstSlotId(product)

        // when
        val toggled = graphql("mutation { toggleSlotWish(slotId: \"$slotId\") { wished } }", user)
        val gallery = graphql("{ wishGallery(page: 0, size: 12) { totalElements items { kind slotId ended } } }", user)
        val status = graphql("{ wishStatus(productId: \"${product.id}\") { wishedSlotIds productEnded } }", user)
        val rest = mockMvc.perform(get("/wishes/page").header(HttpHeaders.AUTHORIZATION, bearer(user)))

        // then
        toggled.andExpect(jsonPath("$.data.toggleSlotWish.wished").value(true))
        gallery
            .andExpect(jsonPath("$.data.wishGallery.totalElements").value(1))
            .andExpect(jsonPath("$.data.wishGallery.items[0].kind").value("SLOT"))
            .andExpect(jsonPath("$.data.wishGallery.items[0].slotId").value(slotId.toString()))
            .andExpect(jsonPath("$.data.wishGallery.items[0].ended").value(false))
        status
            .andExpect(jsonPath("$.data.wishStatus.wishedSlotIds[0]").value(slotId.toString()))
            .andExpect(jsonPath("$.data.wishStatus.productEnded").value(false))
        rest
            .andExpect(jsonPath("$.totalElements").value(1))
            .andExpect(jsonPath("$.items[0].slotId").value(slotId.toInt()))
    }

    @DisplayName("W3 끝난 시간 칸 찜은 GraphQL 에서도 오류이고 찜이 생기지 않는다")
    @Test
    fun endedSlotRejected() {
        // given
        val user = fixture.persistUser()
        val slotId = firstSlotId(product(LocalDate.now().minusDays(1)))

        // when
        val result = graphql("mutation { toggleSlotWish(slotId: \"$slotId\") { wished } }", user)

        // then
        result.andExpect(jsonPath("$.errors").exists()).andExpect(jsonPath("$.data.toggleSlotWish").doesNotExist())
        assertEquals(0, slotWishRows(slotId))
    }

    private fun graphql(
        query: String,
        user: User?,
    ): ResultActions {
        val request =
            post("/graphql")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(mapOf("query" to query)))
        user?.let { request.header(HttpHeaders.AUTHORIZATION, bearer(it)) }
        val result = mockMvc.perform(request)
        val mvcResult = result.andReturn()
        return if (mvcResult.request.isAsyncStarted) mockMvc.perform(asyncDispatch(mvcResult)) else result
    }

    private fun bearer(user: User): String = "Bearer ${jwtProvider.generateToken(user.id, UserRole.USER).accessToken}"

    private fun product(slotDate: LocalDate = LocalDate.now().plusDays(3)): Product =
        productCommandRepository.save(
            Product.createWithTimeSlots(
                name = "그래프${UUID.randomUUID().toString().take(8)}",
                description = "설명",
                basePrice = BigDecimal("10000"),
                options = emptyList(),
                tagNames = emptyList(),
                slotStartDate = slotDate,
                slotEndDate = slotDate,
                slotEndTime = LocalTime.of(11, 0),
            ),
        )

    private fun firstSlotId(product: Product): Long =
        slotRepository.findAllByProductIdOrderByReservationDateAscStartTimeAsc(product.id).first().id

    private fun slotWishRows(slotId: Long): Int =
        jdbcTemplate.queryForObject(
            "select count(*) from slot_wishes where reservation_slot_id = ?",
            Int::class.java,
            slotId,
        ) ?: 0
}
