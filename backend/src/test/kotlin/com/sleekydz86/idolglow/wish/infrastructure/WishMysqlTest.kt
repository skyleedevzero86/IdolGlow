package com.sleekydz86.idolglow.wish.infrastructure

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.wish.WishExceptionType
import com.sleekydz86.idolglow.productpackage.product.domain.Product
import com.sleekydz86.idolglow.productpackage.product.infrastructure.ProductCommandRepository
import com.sleekydz86.idolglow.productpackage.reservation.infrastructure.ReservationSlotJpaRepository
import com.sleekydz86.idolglow.support.MysqlIntegrationTest
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.infrastructure.UserJpaRepository
import com.sleekydz86.idolglow.wish.application.WishGalleryService
import com.sleekydz86.idolglow.wish.application.WishToggleService
import com.sleekydz86.idolglow.wish.application.dto.WishKind
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import java.math.BigDecimal
import java.sql.Timestamp
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@DisplayName("찜 갤러리·동시 켜기 (MySQL)")
class WishMysqlTest : MysqlIntegrationTest() {
    @Autowired private lateinit var galleryService: WishGalleryService

    @Autowired private lateinit var toggleService: WishToggleService

    @Autowired private lateinit var productCommandRepository: ProductCommandRepository

    @Autowired private lateinit var slotRepository: ReservationSlotJpaRepository

    @Autowired private lateinit var userJpaRepository: UserJpaRepository

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var transactionManager: PlatformTransactionManager

    @DisplayName("G1·R16 MySQL 에서도 상품 찜과 시간 칸 찜을 섞어 최신순, 같은 시각이면 시간 칸 찜 먼저 주고 쪽을 나눈다")
    @Test
    fun galleryMixesKindsOnMysql() {
        // given
        val user = user()
        val first = product()
        val second = product()
        val slotId = slotRepository.findAllByProductIdOrderByReservationDateAscStartTimeAsc(second.id).first().id
        insertWish(user.id, first.id, AT)
        insertSlotWish(user.id, slotId, AT.plusMinutes(1))
        insertWish(user.id, second.id, AT.plusMinutes(1))

        // when
        val page = galleryService.page(user.id, page = 0, size = 2)
        val next = galleryService.page(user.id, page = 1, size = 2)

        // then
        assertEquals(3L, page.totalElements)
        assertEquals(listOf(WishKind.SLOT, WishKind.PRODUCT), page.items.map { it.kind })
        assertEquals(slotId, page.items.first().slotId)
        assertEquals(listOf(first.id), next.items.map { it.productId })
    }

    @DisplayName("W5 MySQL 에서도 같은 상품 찜이 겹치면 WISH_CONFLICT 이고 찜은 한 줄, 찜 수는 그대로다")
    @Test
    fun concurrentWishConflictOnMysql() {
        // given
        val user = user()
        val product = product()
        val held = CountDownLatch(1)
        val release = CountDownLatch(1)
        val holder =
            Thread {
                TransactionTemplate(transactionManager).executeWithoutResult {
                    insertWish(user.id, product.id, AT)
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
        val error = runCatching { toggleService.toggleProduct(user.id, product.id) }.exceptionOrNull()
        holder.join(10_000)
        releaser.join(10_000)

        // then
        assertEquals(
            WishExceptionType.CONFLICT_REQUEST,
            (error as? CustomException)?.getExceptionType(),
            "error=$error",
        )
        assertEquals(1, count("select count(*) from wishes where user_id = ? and product_id = ?", user.id, product.id))
        assertEquals(0, count("select wish_count from products where id = ?", product.id))
    }

    private fun user(): User {
        val token =
            UUID
                .randomUUID()
                .toString()
                .replace("-", "")
                .take(8)
        return userJpaRepository.save(User.of(email = "wish$token@idolglow.test", nickname = "w$token"))
    }

    private fun product(): Product =
        productCommandRepository.save(
            Product.createWithTimeSlots(
                name = "찜MySQL${UUID.randomUUID().toString().take(6)}",
                description = "설명",
                basePrice = BigDecimal("10000"),
                options = emptyList(),
                tagNames = emptyList(),
                slotStartDate = LocalDate.now().plusDays(3),
                slotEndDate = LocalDate.now().plusDays(3),
                slotEndTime = LocalTime.of(11, 0),
            ),
        )

    private fun insertWish(
        userId: Long,
        productId: Long,
        at: LocalDateTime,
    ) {
        jdbcTemplate.update(
            "insert into wishes (user_id, product_id, created_at, updated_at) values (?, ?, ?, ?)",
            userId,
            productId,
            Timestamp.valueOf(at),
            Timestamp.valueOf(at),
        )
    }

    private fun insertSlotWish(
        userId: Long,
        slotId: Long,
        at: LocalDateTime,
    ) {
        jdbcTemplate.update(
            "insert into slot_wishes (user_id, reservation_slot_id, created_at, updated_at) values (?, ?, ?, ?)",
            userId,
            slotId,
            Timestamp.valueOf(at),
            Timestamp.valueOf(at),
        )
    }

    private fun count(
        sql: String,
        vararg args: Any,
    ): Int = jdbcTemplate.queryForObject(sql, Int::class.java, *args) ?: 0

    private companion object {
        const val HOLD_MILLIS = 1_000L
        val AT: LocalDateTime = LocalDateTime.of(2026, 11, 20, 10, 0)
    }
}
