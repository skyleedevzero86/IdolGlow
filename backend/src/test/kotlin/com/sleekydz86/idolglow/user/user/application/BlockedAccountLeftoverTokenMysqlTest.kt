package com.sleekydz86.idolglow.user.user.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.auth.AuthExceptionType
import com.sleekydz86.idolglow.productpackage.product.domain.Product
import com.sleekydz86.idolglow.productpackage.product.infrastructure.ProductJpaRepository
import com.sleekydz86.idolglow.review.application.ProductReviewCommandService
import com.sleekydz86.idolglow.review.domain.ProductReview
import com.sleekydz86.idolglow.review.infrastructure.ProductReviewJpaRepository
import com.sleekydz86.idolglow.support.MysqlIntegrationTest
import com.sleekydz86.idolglow.support.PostgresReservationFixture
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate

@DisplayName("막힌 계정이 남은 로그인 토큰으로 하는 요청 막기 MySQL")
class BlockedAccountLeftoverTokenMysqlTest : MysqlIntegrationTest() {
    @Autowired private lateinit var fixture: PostgresReservationFixture

    @Autowired private lateinit var reviewCommandService: ProductReviewCommandService

    @Autowired private lateinit var userWithdrawalService: UserWithdrawalService

    @Autowired private lateinit var productJpaRepository: ProductJpaRepository

    @Autowired private lateinit var reviewJpaRepository: ProductReviewJpaRepository

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @DisplayName("T1 탈퇴한 계정의 예약 생성은 ACCOUNT_WITHDRAWN 으로 거절되고 예약이 생기지 않는다")
    @Test
    fun withdrawnAccountCannotReserve() {
        // given
        val slot = fixture.persistOpenSlot()
        val user = fixture.persistUser()
        userWithdrawalService.withdraw(user.id)

        // when
        val thrown = assertThrows(CustomException::class.java) { fixture.createReservation(user.id, slot) }

        // then
        assertEquals(AuthExceptionType.ACCOUNT_WITHDRAWN, thrown.getExceptionType())
        assertEquals(0, count("select count(*) from reservations where reservation_slot_id = ?", slot.slotId))
    }

    @DisplayName("T4 탈퇴한 뒤 자기 리뷰를 지우려 하면 거절되고 리뷰 수와 별점 합계가 한 번 더 줄지 않는다")
    @Test
    fun withdrawnAuthorCannotDeleteReview() {
        // given
        val leaver = fixture.persistUser()
        val stayer = fixture.persistUser()
        val product = productJpaRepository.saveAndFlush(Product(name = "남은 토큰 ${leaver.id}", description = "설명"))
        val review = reviewJpaRepository.save(ProductReview.of(product, leaver.id, LEAVER_RATING, "첫 리뷰 본문입니다"))
        reviewJpaRepository.save(ProductReview.of(product, stayer.id, STAYER_RATING, "둘째 리뷰 본문입니다"))
        jdbcTemplate.update(
            "update products set review_count = 2, rating_sum = ? where id = ?",
            LEAVER_RATING + STAYER_RATING,
            product.id,
        )
        userWithdrawalService.withdraw(leaver.id)

        // when
        val thrown =
            assertThrows(CustomException::class.java) {
                reviewCommandService.deleteReview(product.id, review.id, leaver.id)
            }

        // then
        assertEquals(AuthExceptionType.ACCOUNT_WITHDRAWN, thrown.getExceptionType())
        assertEquals(1, count("select review_count from products where id = ?", product.id))
        assertEquals(STAYER_RATING, count("select rating_sum from products where id = ?", product.id))
        assertEquals(1, count("select count(*) from product_reviews where id = ?", review.id))
    }

    private fun count(
        sql: String,
        id: Long,
    ): Int = jdbcTemplate.queryForObject(sql, Int::class.java, id)!!

    companion object {
        private const val LEAVER_RATING = 5
        private const val STAYER_RATING = 4
    }
}
