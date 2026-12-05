package com.sleekydz86.idolglow.review.application

import com.sleekydz86.idolglow.productpackage.discovery.infrastructure.ProductDiscoveryQueryRepository
import com.sleekydz86.idolglow.productpackage.product.domain.Product
import com.sleekydz86.idolglow.productpackage.product.domain.ProductAggregateCounter
import com.sleekydz86.idolglow.productpackage.product.infrastructure.ProductJpaRepository
import com.sleekydz86.idolglow.review.domain.ProductReview
import com.sleekydz86.idolglow.review.infrastructure.ProductReviewJpaRepository
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.user.user.application.UserWithdrawalService
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.vo.Nickname
import com.sleekydz86.idolglow.user.user.infrastructure.UserJpaRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.support.TransactionTemplate
import java.time.LocalDateTime
import java.util.UUID

@DisplayName("탈퇴 회원의 상품 리뷰 가리기")
class ProductReviewWithdrawnAuthorPostgresTest : PostgresIntegrationTest() {
    @Autowired
    private lateinit var queryService: ProductReviewQueryService

    @Autowired
    private lateinit var userWithdrawalService: UserWithdrawalService

    @Autowired
    private lateinit var productAggregateCounter: ProductAggregateCounter

    @Autowired
    private lateinit var discoveryQueryRepository: ProductDiscoveryQueryRepository

    @Autowired
    private lateinit var productJpaRepository: ProductJpaRepository

    @Autowired
    private lateinit var reviewJpaRepository: ProductReviewJpaRepository

    @Autowired
    private lateinit var userJpaRepository: UserJpaRepository

    @Autowired
    private lateinit var transactionTemplate: TransactionTemplate

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    @DisplayName("H1 탈퇴 회원의 리뷰는 상품 리뷰 목록에서 빠지고 다른 회원의 리뷰는 남는다")
    @Test
    fun withdrawnAuthorsReviewIsHiddenFromList() {
        // given
        val leaver = member()
        val stayer = member()
        val product = productWithReviews(leaver to LEAVER_RATING, stayer to STAYER_RATING)

        // when
        userWithdrawalService.withdraw(leaver.id)
        val reviews = queryService.findReviewsByProduct(product.id)

        // then
        assertEquals(listOf(stayer.id), reviews.map { it.userId })
    }

    @DisplayName("H3 탈퇴하면 그 회원이 리뷰를 쓴 상품의 리뷰 수와 별점 합계, 평균 별점에서 그 리뷰가 빠진다")
    @Test
    fun withdrawalRemovesReviewFromAggregates() {
        // given
        val leaver = member()
        val stayer = member()
        val product = productWithReviews(leaver to LEAVER_RATING, stayer to STAYER_RATING)

        // when
        userWithdrawalService.withdraw(leaver.id)
        val metric = discoveryQueryRepository.findReviewMetrics(listOf(product.id)).getValue(product.id)

        // then
        assertEquals(1L to STAYER_RATING.toLong(), stored(product.id))
        assertEquals(1L, metric.reviewCount)
        assertEquals(STAYER_RATING.toDouble(), metric.averageRating)
    }

    @DisplayName("H3 탈퇴 회원의 비공개 리뷰는 원래 세지 않았으므로 리뷰 수를 한 번 더 줄이지 않는다")
    @Test
    fun hiddenReviewIsNotSubtractedTwice() {
        // given
        val leaver = member()
        val stayer = member()
        val product = productWithReviews(leaver to LEAVER_RATING, stayer to STAYER_RATING, hideFirst = true)

        // when
        userWithdrawalService.withdraw(leaver.id)

        // then
        assertEquals(1L to STAYER_RATING.toLong(), stored(product.id))
    }

    @DisplayName("H7 탈퇴 회원을 사용으로 되돌리고 다시 세면 리뷰 목록과 리뷰 수, 별점 합계가 돌아온다")
    @Test
    fun restoreBringsReviewBack() {
        // given
        val leaver = member()
        val stayer = member()
        val product = productWithReviews(leaver to LEAVER_RATING, stayer to STAYER_RATING)
        userWithdrawalService.withdraw(leaver.id)

        // when
        jdbcTemplate.update("update users set account_status = 'APPROVED' where id = ?", leaver.id)
        transactionTemplate.executeWithoutResult { productAggregateCounter.recountReviewsOfAuthor(leaver.id) }
        val reviews = queryService.findReviewsByProduct(product.id)

        // then
        assertEquals(setOf(leaver.id, stayer.id), reviews.map { it.userId }.toSet())
        assertEquals(2L to (LEAVER_RATING + STAYER_RATING).toLong(), stored(product.id))
    }

    @DisplayName("H8 정지 회원의 리뷰는 목록과 리뷰 수에 그대로 남는다")
    @Test
    fun suspendedAuthorsReviewStays() {
        // given
        val suspended = member()
        val stayer = member()
        val product = productWithReviews(suspended to LEAVER_RATING, stayer to STAYER_RATING)

        // when
        jdbcTemplate.update("update users set account_status = 'SUSPENDED' where id = ?", suspended.id)
        transactionTemplate.executeWithoutResult { productAggregateCounter.recountReviewsOfAuthor(suspended.id) }
        val reviews = queryService.findReviewsByProduct(product.id)

        // then
        assertEquals(2, reviews.size)
        assertEquals(2L to (LEAVER_RATING + STAYER_RATING).toLong(), stored(product.id))
    }

    private fun productWithReviews(
        first: Pair<User, Int>,
        second: Pair<User, Int>,
        hideFirst: Boolean = false,
    ): Product {
        val product = productJpaRepository.saveAndFlush(Product(name = "리뷰 가리기 ${token()}", description = "설명"))
        val firstReview = ProductReview.of(product, first.first.id, first.second, "첫 리뷰 본문입니다")
        if (hideFirst) firstReview.hide(LocalDateTime.now(), "신고")
        reviewJpaRepository.save(firstReview)
        reviewJpaRepository.save(ProductReview.of(product, second.first.id, second.second, "둘째 리뷰 본문입니다"))
        val count = if (hideFirst) 1L else 2L
        val sum = if (hideFirst) second.second else first.second + second.second
        jdbcTemplate.update("update products set review_count = ?, rating_sum = ? where id = ?", count, sum, product.id)
        return product
    }

    private fun stored(productId: Long): Pair<Long, Long> =
        jdbcTemplate.queryForObject(
            "select review_count, rating_sum from products where id = ?",
            { row, _ -> row.getLong(1) to row.getLong(2) },
            productId,
        )!!

    private fun member(): User {
        val suffix = token()
        return userJpaRepository.save(User(email = "rv$suffix@test.com", nickname = Nickname.of("r$suffix")))
    }

    private fun token(): String =
        UUID
            .randomUUID()
            .toString()
            .replace("-", "")
            .take(TOKEN_LENGTH)

    companion object {
        private const val TOKEN_LENGTH = 9
        private const val LEAVER_RATING = 5
        private const val STAYER_RATING = 4
    }
}
