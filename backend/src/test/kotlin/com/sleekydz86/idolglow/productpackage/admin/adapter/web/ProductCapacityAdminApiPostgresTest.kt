package com.sleekydz86.idolglow.productpackage.admin.adapter.web

import com.sleekydz86.idolglow.global.adapter.security.JwtProvider
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.vo.Nickname
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import com.sleekydz86.idolglow.user.user.infrastructure.UserJpaRepository
import org.assertj.core.api.Assertions.assertThat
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
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.ObjectMapper
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

@DisplayName("관리자 상품 허용 인원 API PostgreSQL")
class ProductCapacityAdminApiPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var jwtProvider: JwtProvider

    @Autowired private lateinit var userJpaRepository: UserJpaRepository

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    private val objectMapper = ObjectMapper()

    private lateinit var mockMvc: MockMvc

    private val day: LocalDate = LocalDate.now().plusDays(5)

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply<DefaultMockMvcBuilder>(springSecurity()).build()
    }

    @Test
    @DisplayName("C12 허용 인원 5 로 등록하면 칸마다 5, 1인 최대는 비워서 4 가 된다")
    fun createSetsCapacityOnSlots() {
        // given
        val admin = admin()

        // when
        val productId = createProduct(admin, mapOf("slotCapacity" to 5))

        // then
        assertThat(saleUnit(productId)).isEqualTo("PLACE|5|4")
        assertThat(slotCapacities(productId)).containsOnly(5)
    }

    @Test
    @DisplayName("C17 허용 인원을 비워 등록하면 지금처럼 허용 1·1인 최대 1 이다")
    fun createWithoutCapacityKeepsSingle() {
        // given
        val admin = admin()

        // when
        val productId = createProduct(admin, emptyMap())

        // then
        assertThat(saleUnit(productId)).isEqualTo("PLACE|1|1")
        assertThat(slotCapacities(productId)).containsOnly(1)
    }

    @Test
    @DisplayName("수정 때 허용 인원을 8 로 바꾸면 모든 칸이 8 이 되고, 비워서 보내면 그대로 둔다")
    fun updateChangesCapacityAndBlankKeeps() {
        // given
        val admin = admin()
        val productId = createProduct(admin, mapOf("slotCapacity" to 5))

        // when
        update(admin, productId, mapOf("slotCapacity" to 8)).andExpect(status().isNoContent)
        val afterChange = slotCapacities(productId)
        update(admin, productId, emptyMap()).andExpect(status().isNoContent)

        // then
        assertThat(afterChange).containsOnly(8)
        assertThat(saleUnit(productId)).isEqualTo("PLACE|8|4")
        assertThat(slotCapacities(productId)).containsOnly(8)
    }

    @Test
    @DisplayName("C12 허용 인원 5 상품의 체험 범위를 넓히면 허용 인원을 다시 보내지 않아도 새 칸이 5 다")
    fun widenedRangeSlotsInheritCapacity() {
        // given
        val admin = admin()
        val productId = createProduct(admin, mapOf("slotCapacity" to 5))

        // when
        val result = update(admin, productId, mapOf("slotEndDate" to day.plusDays(1).toString()))

        // then
        result.andExpect(status().isNoContent)
        assertThat(slotCount(productId)).isEqualTo(4)
        assertThat(slotCapacities(productId)).containsOnly(5)
    }

    @Test
    @DisplayName("C13 칸에 3명이 잡혀 있으면 허용 인원을 2 로 줄일 수 없고 아무것도 바뀌지 않는다")
    fun updateBelowOccupiedIsRejected() {
        // given
        val admin = admin()
        val productId = createProduct(admin, mapOf("slotCapacity" to 5, "perMemberLimit" to 3))
        holdOnFirstSlot(productId, admin.id, quantity = 3)

        // when
        val result = update(admin, productId, mapOf("slotCapacity" to 2, "perMemberLimit" to 2))

        // then
        result.andExpect(status().isConflict).andExpect(jsonPath("$.errorCode").value("CAPACITY_BELOW_SOLD"))
        assertThat(saleUnit(productId)).isEqualTo("PLACE|5|3")
        assertThat(slotCapacities(productId)).containsOnly(5)
    }

    @Test
    @DisplayName("C2 1인 최대가 허용 인원보다 크거나 허용 인원이 10000 을 넘으면 400 이고 상품이 생기지 않는다")
    fun invalidValuesAreRejected() {
        // given
        val admin = admin()

        // when
        val limitOver = post(admin, uniqueName(), mapOf("slotCapacity" to 3, "perMemberLimit" to 4))
        val capacityOver = post(admin, uniqueName(), mapOf("slotCapacity" to 10_001))

        // then
        limitOver.andExpect(status().isBadRequest)
        capacityOver.andExpect(status().isBadRequest)
    }

    private fun createProduct(
        admin: User,
        extra: Map<String, Any>,
    ): Long {
        val name = uniqueName()
        post(admin, name, extra).andExpect(status().isCreated)
        return jdbcTemplate.queryForObject("select id from products where name = ?", Long::class.java, name)!!
    }

    private fun post(
        admin: User,
        name: String,
        extra: Map<String, Any>,
    ): ResultActions =
        mockMvc.perform(
            post("/products")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body(name) + extra)),
        )

    private fun update(
        admin: User,
        productId: Long,
        extra: Map<String, Any>,
    ): ResultActions {
        val name =
            jdbcTemplate.queryForObject("select name from products where id = ?", String::class.java, productId)!!
        return mockMvc.perform(
            put("/admin/products/$productId")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body(name) + extra)),
        )
    }

    private fun body(name: String): Map<String, Any> =
        mapOf(
            "name" to name,
            "description" to "설명",
            "basePrice" to 10000,
            "slotStartDate" to day.toString(),
            "slotEndDate" to day.toString(),
            "slotStartHour" to 10,
            "slotEndHour" to 12,
            "slotStartTime" to "10:00",
            "slotEndTime" to "12:00",
            "optionIds" to emptyList<Long>(),
            "tagNames" to emptyList<String>(),
            "tourAttractionPicks" to emptyList<Any>(),
        )

    private fun holdOnFirstSlot(
        productId: Long,
        userId: Long,
        quantity: Int,
    ) {
        val slotId =
            jdbcTemplate.queryForObject(
                "select min(id) from reservation_slots where product_id = ?",
                Long::class.java,
                productId,
            )!!
        jdbcTemplate.update(
            "insert into reservations (reservation_slot_id, user_id, visit_date, visit_start_time, visit_end_time, " +
                "total_price, membership_discount, status, expires_at, booking_channel, quantity, " +
                "created_at, updated_at) " +
                "values (?, ?, ?, '10:00', '11:00', 30000, 0, 'PENDING', ?, 'NORMAL', ?, now(), now())",
            slotId,
            userId,
            day,
            LocalDateTime.now().plusMinutes(10),
            quantity,
        )
    }

    private fun saleUnit(productId: Long): String =
        jdbcTemplate.queryForObject(
            "select product_kind || '|' || slot_capacity || '|' || per_member_limit from products where id = ?",
            String::class.java,
            productId,
        )!!

    private fun slotCapacities(productId: Long): List<Int> =
        jdbcTemplate.queryForList(
            "select capacity from reservation_slots where product_id = ?",
            Int::class.java,
            productId,
        )

    private fun slotCount(productId: Long): Int =
        jdbcTemplate.queryForObject(
            "select count(*) from reservation_slots where product_id = ?",
            Int::class.java,
            productId,
        )!!

    private fun uniqueName(): String = "허용인원${UUID.randomUUID().toString().take(8)}"

    private fun admin(): User {
        val suffix =
            UUID
                .randomUUID()
                .toString()
                .replace("-", "")
                .take(8)
        return userJpaRepository.save(
            User(email = "cap$suffix@test.com", nickname = Nickname.of("c$suffix"), role = UserRole.ADMIN),
        )
    }

    private fun bearer(user: User): String = "Bearer ${jwtProvider.generateToken(user.id, user.role).accessToken}"
}
