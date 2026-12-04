package com.sleekydz86.idolglow.productpackage.product.infrastructure

import com.sleekydz86.idolglow.productpackage.product.application.ProductEventCalendar
import com.sleekydz86.idolglow.productpackage.product.domain.ProductSort
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.transaction.support.TransactionTemplate

@DisplayName("상품 목록 총 건수와 할인 중만 거르기 (PostgreSQL)")
class ProductBrowseCountPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var productJpaRepository: ProductJpaRepository

    @Autowired private lateinit var productSearchQueryRepository: ProductSearchQueryRepository

    @Autowired private lateinit var productEventCalendar: ProductEventCalendar

    @Autowired private lateinit var transactionTemplate: TransactionTemplate

    private lateinit var scenario: ProductBrowseCountScenario

    private lateinit var ids: Map<String, Long>

    @BeforeEach
    fun setUp() {
        scenario = ProductBrowseCountScenario(productJpaRepository, productEventCalendar.today())
        ids = checkNotNull(transactionTemplate.execute { scenario.seed() })
    }

    @DisplayName("할인 중만은 시작일 당일·종료일 당일을 넣고 시작 전날·종료 다음 날·이벤트 없는 상품은 뺀다")
    @Test
    fun eventOnlyIncludesBoundaryDays() {
        // when
        val found = productSearchQueryRepository.findOrderedProductIds(scenario.criteria(eventOnly = true)).toSet()
        val count = productSearchQueryRepository.countProducts(scenario.criteria(eventOnly = true))

        // then
        assertEquals(ProductBrowseCountScenario.ACTIVE_LABELS.map(ids::getValue).toSet(), found)
        assertEquals(ProductBrowseCountScenario.ACTIVE_LABELS.size.toLong(), count)
    }

    @DisplayName("할인 중만을 끄면 이벤트와 상관없이 모두 센다")
    @Test
    fun withoutEventOnlyCountsAll() {
        // when
        val count = productSearchQueryRepository.countProducts(scenario.criteria())

        // then
        assertEquals(ProductBrowseCountScenario.TOTAL.toLong(), count)
    }

    @DisplayName("총 건수는 페이지 크기·오프셋과 상관없이 거르기 조건에 맞는 수다")
    @ParameterizedTest
    @EnumSource(value = ProductSort::class, names = ["POPULARITY", "RATING", "REVIEW_COUNT"])
    fun countIgnoresPaging(sort: ProductSort) {
        // given
        val criteria = scenario.criteria(sort = sort, tagged = true, size = 1, offset = 1)

        // when
        val page = productSearchQueryRepository.findOrderedProductIds(criteria)
        val count = productSearchQueryRepository.countProducts(criteria)

        // then
        assertEquals(1, page.size)
        assertEquals(ProductBrowseCountScenario.TAGGED.toLong(), count)
    }

    @DisplayName("최신순 커서가 있어도 총 건수는 커서 앞쪽 상품까지 센다")
    @Test
    fun countIgnoresNewestCursor() {
        // given
        val criteria = scenario.criteria(sort = ProductSort.NEWEST, size = 1, lastId = ids.getValue("noEvent"))

        // when
        val count = productSearchQueryRepository.countProducts(criteria)

        // then
        assertEquals(ProductBrowseCountScenario.TOTAL.toLong(), count)
    }

    @DisplayName("맞는 상품이 없으면 총 건수는 0 이다")
    @Test
    fun emptyResultCountsZero() {
        // when
        val count = productSearchQueryRepository.countProducts(scenario.criteria(keyword = "${scenario.keyword}none"))

        // then
        assertEquals(0L, count)
    }
}
