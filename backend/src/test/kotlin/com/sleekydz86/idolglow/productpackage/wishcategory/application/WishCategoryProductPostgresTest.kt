package com.sleekydz86.idolglow.productpackage.wishcategory.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.productpackage.product.application.ProductQueryService
import com.sleekydz86.idolglow.productpackage.product.domain.ProductAggregateCounter
import com.sleekydz86.idolglow.productpackage.product.infrastructure.ProductJpaRepository
import com.sleekydz86.idolglow.productpackage.product.infrastructure.ProductSearchQueryRepository
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.user.user.infrastructure.UserJpaRepository
import com.sleekydz86.idolglow.wish.infrastructure.WishJpaRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.support.TransactionTemplate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

@DisplayName("WISH 분류로 상품 거르기 (PostgreSQL)")
class WishCategoryProductPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var productJpaRepository: ProductJpaRepository

    @Autowired private lateinit var userJpaRepository: UserJpaRepository

    @Autowired private lateinit var wishJpaRepository: WishJpaRepository

    @Autowired private lateinit var productAggregateCounter: ProductAggregateCounter

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var transactionTemplate: TransactionTemplate

    @Autowired private lateinit var commandService: WishCategoryCommandService

    @Autowired private lateinit var productQueryService: ProductQueryService

    @Autowired private lateinit var productSearchQueryRepository: ProductSearchQueryRepository

    private lateinit var scenario: WishCategoryProductScenario

    @BeforeEach
    fun setUp() {
        scenario =
            WishCategoryProductScenario(
                productJpaRepository,
                userJpaRepository,
                wishJpaRepository,
                productAggregateCounter,
                jdbcTemplate,
            )
    }

    @DisplayName("K-2 태그 분류는 이은 태그 중 하나라도 가진 상품만 주고 총 건수도 그 수다")
    @Test
    fun tagCategoryMatchesAnyTag() {
        // given
        val ids = seed()
        val tags = listOf(scenario.firstTag, scenario.secondTag)
        val category = commandService.create(scenario.tagRequest("TRAVEL", scenario.name("태그"), tags))

        // when
        val result = productQueryService.browseProducts(scenario.params(wishCategoryId = category.id))

        // then
        assertEquals(setOf(ids.getValue("first"), ids.getValue("second")), result.items.map { it.id }.toSet())
        assertEquals(2L, result.totalCount)
    }

    @DisplayName("K-2-1 뜨거워는 최근 30일 찜 수가 많은 순이고 30일 안 찜이 없는 상품은 뺀다")
    @Test
    fun hotCategoryOrdersByRecentWishes() {
        // given
        val ids = seed()
        val category = commandService.create(scenario.hotRequest(scenario.name("뜨거워")))

        // when
        val hot = productQueryService.browseProducts(scenario.params(wishCategoryId = category.id, sort = "NEWEST"))
        val popular = productQueryService.browseProducts(scenario.params(sort = "POPULARITY"))

        // then
        assertEquals(listOf(ids.getValue("first"), ids.getValue("second")), hot.items.map { it.id })
        assertEquals(2L, hot.totalCount)
        assertEquals(ids.getValue("second"), popular.items.first().id)
    }

    @DisplayName("G-2 묶음 전체는 그 묶음의 공개 태그 분류 태그만 쓰고 숨긴 분류와 다른 묶음 태그는 쓰지 않는다")
    @Test
    fun groupUsesVisibleTagsOfThatGroup() {
        // given
        val ids = seed()
        commandService.create(scenario.tagRequest("TRAVEL", scenario.name("첫"), listOf(scenario.firstTag)))
        commandService.create(scenario.tagRequest("TRAVEL", scenario.name("둘"), listOf(scenario.secondTag)))
        val hidden =
            commandService.create(scenario.tagRequest("TRAVEL", scenario.name("숨김"), listOf(scenario.hiddenTag)))
        commandService.changeVisibility(hidden.id, false)
        commandService.create(scenario.tagRequest("BEAUTY", scenario.name("뷰티"), listOf(scenario.hiddenTag)))

        // when
        val travel = productQueryService.browseProducts(scenario.params(wishGroup = "TRAVEL"))
        val beauty = productQueryService.browseProducts(scenario.params(wishGroup = "beauty"))

        // then
        assertEquals(setOf(ids.getValue("first"), ids.getValue("second")), travel.items.map { it.id }.toSet())
        assertEquals(2L, travel.totalCount)
        assertEquals(listOf(ids.getValue("hiddenOnly")), beauty.items.map { it.id })
    }

    @DisplayName("K-14 숨긴 분류 ID 로 거르면 WISH_CATEGORY_NOT_FOUND 다")
    @Test
    fun hiddenCategoryIsNotFound() {
        // given
        seed()
        val category =
            commandService.create(scenario.tagRequest("TRAVEL", scenario.name("숨김"), listOf(scenario.firstTag)))
        commandService.changeVisibility(category.id, false)

        // when
        val error =
            assertThrows(CustomException::class.java) {
                productQueryService.browseProducts(scenario.params(wishCategoryId = category.id))
            }

        // then
        assertEquals("WISH_CATEGORY_NOT_FOUND", error.getExceptionType().errorCode)
    }

    @DisplayName("K-2-1 뜨거워 기준 시각과 같은 찜은 넣고 1초 앞선 찜은 뺀다")
    @Test
    fun hotBoundaryIsInclusive() {
        // given
        val since = LocalDateTime.now().minusDays(30).truncatedTo(ChronoUnit.SECONDS)
        val ids = checkNotNull(transactionTemplate.execute { scenario.seedHotBoundary(since) })

        // when
        val found = productSearchQueryRepository.findOrderedProductIds(scenario.criteria(hotSince = since))
        val count = productSearchQueryRepository.countProducts(scenario.criteria(hotSince = since))

        // then
        assertEquals(listOf(ids.getValue("atBoundary")), found)
        assertEquals(1L, count)
    }

    @DisplayName("G-3 이은 태그가 하나도 없는 묶음 전체는 0건이다")
    @Test
    fun emptyTagListMatchesNothing() {
        // given
        seed()

        // when
        val found = productSearchQueryRepository.findOrderedProductIds(scenario.criteria(anyTags = emptyList()))
        val count = productSearchQueryRepository.countProducts(scenario.criteria(anyTags = emptyList()))

        // then
        assertEquals(emptyList<Long>(), found)
        assertEquals(0L, count)
    }

    @DisplayName("G-4 모르는 묶음 값은 거절한다")
    @Test
    fun unknownGroupRejected() {
        // when
        val error = assertThrows(IllegalArgumentException::class.java) { scenario.params(wishGroup = "ASIA") }

        // then
        assertEquals("묶음은 TRAVEL, BEAUTY 중 하나여야 합니다. group=ASIA", error.message)
    }

    private fun seed(): Map<String, Long> = checkNotNull(transactionTemplate.execute { scenario.seedProducts() })
}
