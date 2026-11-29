package com.sleekydz86.idolglow.wish.adapter.web

import com.sleekydz86.idolglow.global.adapter.security.JwtProvider
import com.sleekydz86.idolglow.productpackage.product.domain.Product
import com.sleekydz86.idolglow.productpackage.product.domain.ProductEventPriceType
import com.sleekydz86.idolglow.productpackage.product.infrastructure.ProductCommandRepository
import com.sleekydz86.idolglow.productpackage.reservation.infrastructure.ReservationSlotJpaRepository
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.support.PostgresReservationFixture
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import com.sleekydz86.idolglow.wish.domain.SlotWish
import com.sleekydz86.idolglow.wish.domain.Wish
import com.sleekydz86.idolglow.wish.infrastructure.SlotWishJpaRepository
import com.sleekydz86.idolglow.wish.infrastructure.WishJpaRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpHeaders
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActions
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.transaction.support.TransactionTemplate
import org.springframework.web.context.WebApplicationContext
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@DisplayName("찜 켜고 끄기 API PostgreSQL")
class WishToggleApiPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var jwtProvider: JwtProvider

    @Autowired private lateinit var fixture: PostgresReservationFixture

    @Autowired private lateinit var productCommandRepository: ProductCommandRepository

    @Autowired private lateinit var slotRepository: ReservationSlotJpaRepository

    @Autowired private lateinit var wishRepository: WishJpaRepository

    @Autowired private lateinit var slotWishRepository: SlotWishJpaRepository

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var transactionTemplate: TransactionTemplate

    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply<DefaultMockMvcBuilder>(springSecurity()).build()
    }

    @DisplayName("W2 남은 칸이 없는 상품을 새로 찜하면 409 WISH_PRODUCT_ENDED 이고 찜과 찜 수가 그대로다")
    @Test
    fun endedProductCannotBeWished() {
        // given
        val user = fixture.persistUser()
        val product = product(LocalDate.now().minusDays(1))

        // when
        val result = toggleProduct(user, product.id)

        // then
        result.andExpect(status().isConflict).andExpect(jsonPath("$.errorCode").value("WISH_PRODUCT_ENDED"))
        assertEquals(0, wishRows(user.id, product.id))
        assertEquals(0L, wishCount(product.id))
    }

    @DisplayName("W2 이미 찜한 상품은 끝났어도 찜을 풀 수 있다")
    @Test
    fun endedProductCanBeUnwished() {
        // given
        val user = fixture.persistUser()
        val product = product(LocalDate.now().minusDays(1))
        wishRepository.saveAndFlush(Wish(user = user, product = product))
        jdbcTemplate.update("update products set wish_count = 1 where id = ?", product.id)

        // when
        val result = toggleProduct(user, product.id)

        // then
        result.andExpect(status().isOk).andExpect(jsonPath("$.wished").value(false))
        assertEquals(0, wishRows(user.id, product.id))
        assertEquals(0L, wishCount(product.id))
    }

    @DisplayName("W5 같은 찜 고유 제약이 아닌 데이터 제약 위반은 WISH_CONFLICT 로 바꾸지 않고 찜은 그대로다")
    @Test
    fun otherIntegrityViolationNotConflict() {
        // given
        val user = fixture.persistUser()
        val product = product(LocalDate.now().plusDays(2))
        wishRepository.saveAndFlush(Wish(user = user, product = product))

        // when
        val result = toggleProduct(user, product.id)

        // then
        result.andExpect(status().isBadRequest).andExpect(jsonPath("$.errorCode").value("BAD_REQUEST"))
        assertEquals(1, wishRows(user.id, product.id))
    }

    @DisplayName("W3 시작 시각이 지난 시간 칸을 새로 찜하면 409 WISH_SLOT_ENDED 다")
    @Test
    fun pastSlotCannotBeWished() {
        // given
        val user = fixture.persistUser()
        val slotId = firstSlotId(product(LocalDate.now().minusDays(1)))

        // when
        val result = toggleSlot(user, slotId)

        // then
        result.andExpect(status().isConflict).andExpect(jsonPath("$.errorCode").value("WISH_SLOT_ENDED"))
        assertEquals(0, slotWishRows(user.id, slotId))
    }

    @DisplayName("W3·R6 칸이 남았어도 이벤트가 끝난 상품의 시간 칸은 새로 찜할 수 없다")
    @Test
    fun slotOfEventEndedProductCannotBeWished() {
        // given
        val user = fixture.persistUser()
        val product = product(LocalDate.now().plusDays(2))
        product.changeEventSale(
            LocalDate.now().minusDays(9),
            LocalDate.now().minusDays(1),
            ProductEventPriceType.DISCOUNT_RATE,
            10,
            null,
        )
        productCommandRepository.save(product)

        // when
        val result = toggleSlot(user, firstSlotId(product))

        // then
        result.andExpect(status().isConflict).andExpect(jsonPath("$.errorCode").value("WISH_SLOT_ENDED"))
    }

    @DisplayName("W3 남은 시간 칸은 찜했다가 다시 누르면 풀리고 상품 찜 수는 바뀌지 않는다")
    @Test
    fun openSlotToggles() {
        // given
        val user = fixture.persistUser()
        val product = product(LocalDate.now().plusDays(2))
        val slotId = firstSlotId(product)

        // when
        val first = toggleSlot(user, slotId)
        val second = toggleSlot(user, slotId)

        // then
        first.andExpect(status().isOk).andExpect(jsonPath("$.wished").value(true))
        second.andExpect(status().isOk).andExpect(jsonPath("$.wished").value(false))
        assertEquals(0, slotWishRows(user.id, slotId))
        assertEquals(0L, wishCount(product.id))
    }

    @DisplayName("W1 비로그인이 시간 칸 찜을 누르면 401 이고 찜이 생기지 않는다")
    @Test
    fun anonymousSlotToggleRejected() {
        // given
        val slotId = firstSlotId(product(LocalDate.now().plusDays(2)))

        // when
        val result = mockMvc.perform(post("/wishes/slots/$slotId"))

        // then
        result.andExpect(status().isUnauthorized)
        assertEquals(0, slotWishRowsBySlot(slotId))
    }

    @DisplayName("R21 없는 시간 칸을 찜하면 404 NOT_FOUND 다")
    @Test
    fun missingSlotNotFound() {
        // when
        val result = toggleSlot(fixture.persistUser(), 987_654_321L)

        // then
        result.andExpect(status().isNotFound).andExpect(jsonPath("$.errorCode").value("NOT_FOUND"))
    }

    @DisplayName("W5 다른 거래가 같은 찜을 넣는 중에 켜기가 겹치면 409 WISH_CONFLICT 이고 찜은 한 줄, 찜 수는 바뀌지 않는다")
    @Test
    fun concurrentWishBecomesConflict() {
        // given
        val user = fixture.persistUser()
        val product = product(LocalDate.now().plusDays(2))
        val inserted = CountDownLatch(1)
        val release = CountDownLatch(1)
        val holder =
            Thread {
                transactionTemplate.executeWithoutResult {
                    jdbcTemplate.update(
                        "insert into wishes (user_id, product_id, created_at, updated_at) values (?, ?, now(), now())",
                        user.id,
                        product.id,
                    )
                    inserted.countDown()
                    release.await(10, TimeUnit.SECONDS)
                }
            }
        holder.start()
        assertTrue(inserted.await(10, TimeUnit.SECONDS))
        val releaser =
            Thread {
                Thread.sleep(HOLD_MILLIS)
                release.countDown()
            }
        releaser.start()

        // when
        val result = toggleProduct(user, product.id)
        holder.join(10_000)
        releaser.join(10_000)

        // then
        result.andExpect(status().isConflict).andExpect(jsonPath("$.errorCode").value("WISH_CONFLICT"))
        assertEquals(1, wishRows(user.id, product.id))
        assertEquals(0L, wishCount(product.id))
    }

    @DisplayName("W3 상품은 판매 중이어도 예약된 시간 칸은 새로 찜할 수 없다")
    @Test
    fun bookedSlotOfOpenProductRejected() {
        // given
        val user = fixture.persistUser()
        val product = product(LocalDate.now().plusDays(2))
        val slotId = bookFirstSlot(product)

        // when
        val result = toggleSlot(user, slotId)

        // then
        result.andExpect(status().isConflict).andExpect(jsonPath("$.errorCode").value("WISH_SLOT_ENDED"))
        assertEquals(0, slotWishRows(user.id, slotId))
    }

    @DisplayName("R23 시간 칸이 아예 없는 상품은 새로 찜할 수 없다")
    @Test
    fun productWithoutSlotsRejected() {
        // given
        val user = fixture.persistUser()
        val product =
            productCommandRepository.save(
                Product(name = "칸없음${UUID.randomUUID().toString().take(6)}", description = "설명"),
            )

        // when
        val result = toggleProduct(user, product.id)

        // then
        result.andExpect(status().isConflict).andExpect(jsonPath("$.errorCode").value("WISH_PRODUCT_ENDED"))
        assertEquals(0, wishRows(user.id, product.id))
    }

    @DisplayName("W5 다른 거래가 같은 시간 칸 찜을 넣는 중에 켜기가 겹치면 409 WISH_CONFLICT 이고 한 줄만 남는다")
    @Test
    fun concurrentSlotWishBecomesConflict() {
        // given
        val user = fixture.persistUser()
        val slotId = firstSlotId(product(LocalDate.now().plusDays(2)))

        // when
        val result =
            whileHolding(
                "insert into slot_wishes (user_id, reservation_slot_id, created_at, updated_at) " +
                    "values (?, ?, now(), now())",
                user.id,
                slotId,
            ) { toggleSlot(user, slotId) }

        // then
        result.andExpect(status().isConflict).andExpect(jsonPath("$.errorCode").value("WISH_CONFLICT"))
        assertEquals(1, slotWishRows(user.id, slotId))
    }

    @DisplayName("W5 다른 거래가 같은 상품 찜을 지우는 중에 끄기가 겹치면 409 WISH_CONFLICT 이고 찜 수는 두 번 줄지 않는다")
    @Test
    fun concurrentProductUnwishBecomesConflict() {
        // given
        val user = fixture.persistUser()
        val product = product(LocalDate.now().plusDays(2))
        wishRepository.saveAndFlush(Wish(user = user, product = product))
        jdbcTemplate.update("update products set wish_count = 1 where id = ?", product.id)

        // when
        val result =
            whileHolding("delete from wishes where user_id = ? and product_id = ?", user.id, product.id) {
                toggleProduct(user, product.id)
            }

        // then
        result.andExpect(status().isConflict).andExpect(jsonPath("$.errorCode").value("WISH_CONFLICT"))
        assertEquals(0, wishRows(user.id, product.id))
        assertEquals(1L, wishCount(product.id))
    }

    @DisplayName("W5 다른 거래가 같은 시간 칸 찜을 지우는 중에 끄기가 겹치면 409 WISH_CONFLICT 다")
    @Test
    fun concurrentSlotUnwishBecomesConflict() {
        // given
        val user = fixture.persistUser()
        val slot = slotRepository.findById(firstSlotId(product(LocalDate.now().plusDays(2)))).orElseThrow()
        slotWishRepository.saveAndFlush(SlotWish(userId = user.id, reservationSlot = slot))

        // when
        val result =
            whileHolding("delete from slot_wishes where user_id = ? and reservation_slot_id = ?", user.id, slot.id) {
                toggleSlot(user, slot.id)
            }

        // then
        result.andExpect(status().isConflict).andExpect(jsonPath("$.errorCode").value("WISH_CONFLICT"))
        assertEquals(0, slotWishRows(user.id, slot.id))
    }

    private fun whileHolding(
        sql: String,
        userId: Long,
        targetId: Long,
        action: () -> ResultActions,
    ): ResultActions {
        val held = CountDownLatch(1)
        val release = CountDownLatch(1)
        val holder =
            Thread {
                transactionTemplate.executeWithoutResult {
                    jdbcTemplate.update(sql, userId, targetId)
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
        val result = action()
        holder.join(10_000)
        releaser.join(10_000)
        return result
    }

    private fun bookFirstSlot(product: Product): Long {
        val slot = slotRepository.findAllByProductIdOrderByReservationDateAscStartTimeAsc(product.id).first()
        val now = LocalDateTime.now()
        slot.hold(reservationId = 71L, expiresAt = now.plusMinutes(10), now = now)
        slot.confirmBooking(reservationId = 71L, now = now)
        return slotRepository.saveAndFlush(slot).id
    }

    private fun toggleProduct(
        user: User,
        productId: Long,
    ): ResultActions = mockMvc.perform(post("/wishes/$productId").header(HttpHeaders.AUTHORIZATION, bearer(user)))

    private fun toggleSlot(
        user: User,
        slotId: Long,
    ): ResultActions = mockMvc.perform(post("/wishes/slots/$slotId").header(HttpHeaders.AUTHORIZATION, bearer(user)))

    private fun bearer(user: User): String = "Bearer ${jwtProvider.generateToken(user.id, UserRole.USER).accessToken}"

    private fun product(slotDate: LocalDate): Product =
        productCommandRepository.save(
            Product.createWithTimeSlots(
                name = "찜${UUID.randomUUID().toString().take(8)}",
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

    private fun wishRows(
        userId: Long,
        productId: Long,
    ): Int =
        jdbcTemplate.queryForObject(
            "select count(*) from wishes where user_id = ? and product_id = ?",
            Int::class.java,
            userId,
            productId,
        ) ?: 0

    private fun slotWishRows(
        userId: Long,
        slotId: Long,
    ): Int =
        jdbcTemplate.queryForObject(
            "select count(*) from slot_wishes where user_id = ? and reservation_slot_id = ?",
            Int::class.java,
            userId,
            slotId,
        ) ?: 0

    private fun slotWishRowsBySlot(slotId: Long): Int =
        jdbcTemplate.queryForObject(
            "select count(*) from slot_wishes where reservation_slot_id = ?",
            Int::class.java,
            slotId,
        ) ?: 0

    private fun wishCount(productId: Long): Long =
        jdbcTemplate.queryForObject("select wish_count from products where id = ?", Long::class.java, productId) ?: 0L

    private companion object {
        const val HOLD_MILLIS = 1_000L
    }
}
