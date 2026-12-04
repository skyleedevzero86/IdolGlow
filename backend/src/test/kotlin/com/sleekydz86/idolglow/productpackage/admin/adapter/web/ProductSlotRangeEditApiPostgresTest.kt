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
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActions
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.ObjectMapper
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

@DisplayName("상품 수정 체험 칸 범위 맞추기 API PostgreSQL")
class ProductSlotRangeEditApiPostgresTest : PostgresIntegrationTest() {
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
    @DisplayName("S5·S8 범위를 바꾸면 범위 밖 빈 칸은 지우고 없는 칸은 만든다")
    fun realignCreatesMissingAndRemovesFreeOutside() {
        // given
        val admin = user(UserRole.ADMIN)
        val productId = createProduct(admin, day, day, "09:00", "11:00")

        // when
        val result = update(admin, productId, day, day.plusDays(1), "10:00", "12:00")

        // then
        result.andExpect(status().isNoContent)
        assertThat(slots(productId)).containsExactly(
            "$day 10:00-11:00",
            "$day 11:00-12:00",
            "${day.plusDays(1)} 10:00-11:00",
            "${day.plusDays(1)} 11:00-12:00",
        )
        assertThat(auditDetail(productId)).isEqualTo("created=3 removed=1 kept=0")
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = ["booked", "held", "autoPick"])
    @DisplayName("S6 범위 밖이라도 예약됨·잡아 둠·자동 추천 후보 칸은 남긴다")
    fun occupiedSlotOutsideRangeIsKept(kind: String) {
        // given
        val admin = user(UserRole.ADMIN)
        val productId = createProduct(admin, day, day, "09:00", "11:00")
        val nineId = slotId(productId, "09:00")
        occupy(kind, productId, nineId, admin)

        // when
        val result = update(admin, productId, day, day, "10:00", "11:00")

        // then
        result.andExpect(status().isNoContent)
        assertThat(slots(productId)).containsExactly("$day 09:00-10:00", "$day 10:00-11:00")
        assertThat(auditDetail(productId)).isEqualTo("created=0 removed=0 kept=1")
    }

    @Test
    @DisplayName("S2 범위가 지금과 같으면 비워 둔 칸을 채우지 않는다")
    fun sameRangeDoesNotFillGap() {
        // given
        val admin = user(UserRole.ADMIN)
        val productId = createProduct(admin, day, day, "09:00", "12:00")
        jdbcTemplate.update("delete from reservation_slots where id = ?", slotId(productId, "10:00"))

        // when
        val result = update(admin, productId, day, day, "09:00", "12:00")

        // then
        result.andExpect(status().isNoContent)
        assertThat(slots(productId)).containsExactly("$day 09:00-10:00", "$day 11:00-12:00")
        assertThat(auditDetail(productId)).isNull()
    }

    @Test
    @DisplayName("S1 체험 날짜를 비워 보내면 체험 칸을 바꾸지 않는다")
    fun missingDatesKeepSlots() {
        // given
        val admin = user(UserRole.ADMIN)
        val productId = createProduct(admin, day, day, "09:00", "11:00")

        // when
        val result = update(admin, productId, null, null, "13:00", "14:00")

        // then
        result.andExpect(status().isNoContent)
        assertThat(slots(productId)).containsExactly("$day 09:00-10:00", "$day 10:00-11:00")
    }

    @ParameterizedTest(name = "끝날짜 더하기={0} 시작={1} 끝={2}")
    @CsvSource(
        "-1, 09:00, 11:00",
        "0, 11:00, 11:00",
        "0, 12:00, 11:00",
    )
    @DisplayName("S3 범위가 거꾸로면 400 이고 상품 이름도 저장되지 않는다")
    fun invalidRangeIsRejected(
        endOffset: Long,
        start: String,
        end: String,
    ) {
        // given
        val admin = user(UserRole.ADMIN)
        val productId = createProduct(admin, day, day, "09:00", "11:00")
        val before = productName(productId)

        // when
        val result = update(admin, productId, day, day.plusDays(endOffset), start, end, rename = true)

        // then
        result.andExpect(status().isBadRequest)
        assertThat(productName(productId)).isEqualTo(before)
        assertThat(slots(productId)).containsExactly("$day 09:00-10:00", "$day 10:00-11:00")
    }

    @Test
    @DisplayName("S9 시작 시각이 지난 칸은 새로 만들지 않는다")
    fun pastSlotsAreNotCreated() {
        // given
        val admin = user(UserRole.ADMIN)
        val productId = createProduct(admin, day, day, "09:00", "10:00")
        val yesterday = LocalDate.now().minusDays(1)

        // when
        val result = update(admin, productId, yesterday, day, "09:00", "10:00")

        // then
        result.andExpect(status().isNoContent)
        assertThat(slots(productId)).noneMatch { it.startsWith(yesterday.toString()) }
        assertThat(slots(productId)).contains("$day 09:00-10:00", "${day.minusDays(1)} 09:00-10:00")
    }

    private fun occupy(
        kind: String,
        productId: Long,
        slotId: Long,
        owner: User,
    ) {
        when (kind) {
            "booked" -> jdbcTemplate.update("update reservation_slots set is_booked = true where id = ?", slotId)
            "held" ->
                jdbcTemplate.update(
                    "update reservation_slots set hold_reservation_id = 999999, hold_expires_at = ? where id = ?",
                    LocalDateTime.now().plusMinutes(10),
                    slotId,
                )
            else ->
                jdbcTemplate.update(
                    "insert into survey_auto_pick_candidates (user_id, product_id, reservation_slot_id, status, " +
                        "member_open_at, scheduled_charge_at, created_at, updated_at) " +
                        "values (?, ?, ?, 'SCHEDULED', now(), now() + interval '1 day', now(), now())",
                    owner.id,
                    productId,
                    slotId,
                )
        }
    }

    private fun createProduct(
        admin: User,
        startDate: LocalDate,
        endDate: LocalDate,
        startTime: String,
        endTime: String,
    ): Long {
        val name = "칸범위${UUID.randomUUID().toString().take(8)}"
        mockMvc
            .perform(
                post("/products")
                    .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(body(name, startDate, endDate, startTime, endTime))),
            ).andExpect(status().isCreated)
        return jdbcTemplate.queryForObject("select id from products where name = ?", Long::class.java, name)!!
    }

    private fun update(
        admin: User,
        productId: Long,
        startDate: LocalDate?,
        endDate: LocalDate?,
        startTime: String,
        endTime: String,
        rename: Boolean = false,
    ): ResultActions {
        val name = if (rename) "바뀐이름${UUID.randomUUID().toString().take(6)}" else productName(productId)
        return mockMvc.perform(
            put("/admin/products/$productId")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body(name, startDate, endDate, startTime, endTime))),
        )
    }

    private fun body(
        name: String,
        startDate: LocalDate?,
        endDate: LocalDate?,
        startTime: String,
        endTime: String,
    ): Map<String, Any?> =
        mapOf(
            "name" to name,
            "description" to "설명",
            "basePrice" to 10000,
            "slotStartDate" to startDate?.toString(),
            "slotEndDate" to endDate?.toString(),
            "slotStartHour" to startTime.take(2).toInt(),
            "slotEndHour" to endTime.take(2).toInt(),
            "slotStartTime" to startTime,
            "slotEndTime" to endTime,
            "optionIds" to emptyList<Long>(),
            "tagNames" to emptyList<String>(),
            "tourAttractionPicks" to emptyList<Any>(),
        )

    private fun slots(productId: Long): List<String> =
        jdbcTemplate.queryForList(
            "select reservation_date || ' ' || to_char(start_time, 'HH24:MI') || '-' || to_char(end_time, 'HH24:MI') " +
                "from reservation_slots where product_id = ? order by reservation_date, start_time",
            String::class.java,
            productId,
        )

    private fun slotId(
        productId: Long,
        startTime: String,
    ): Long =
        jdbcTemplate.queryForObject(
            "select id from reservation_slots where product_id = ? and reservation_date = ? " +
                "and start_time = cast(? as time)",
            Long::class.java,
            productId,
            day,
            startTime,
        )!!

    private fun auditDetail(productId: Long): String? =
        jdbcTemplate
            .queryForList(
                "select detail from admin_audit_logs where action_code = 'PRODUCT_SLOT_REALIGN' and target_id = ?",
                String::class.java,
                productId,
            ).singleOrNull()

    private fun productName(productId: Long): String =
        jdbcTemplate.queryForObject("select name from products where id = ?", String::class.java, productId)!!

    private fun user(role: UserRole): User {
        val suffix =
            UUID
                .randomUUID()
                .toString()
                .replace("-", "")
                .take(8)
        val user = User(email = "sr$suffix@test.com", nickname = Nickname.of("r$suffix"), role = role)
        return userJpaRepository.save(user)
    }

    private fun bearer(user: User): String = "Bearer ${jwtProvider.generateToken(user.id, user.role).accessToken}"
}
