package com.sleekydz86.idolglow.productpackage.product.application

import com.sleekydz86.idolglow.image.application.AggregateImageQueryService
import com.sleekydz86.idolglow.productpackage.product.adapter.web.ProductBrowseRequestParser
import com.sleekydz86.idolglow.productpackage.product.domain.ProductRepository
import com.sleekydz86.idolglow.productpackage.product.domain.dto.ProductBrowseResult
import com.sleekydz86.idolglow.productpackage.product.domain.dto.ProductSearchCriteria
import com.sleekydz86.idolglow.productpackage.wishcategory.application.WishCategoryQueryService
import com.sleekydz86.idolglow.productpackage.wishcategory.application.dto.WishCategoryProductFilter
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

@DisplayName("상품 목록 총 건수와 할인 중만 전달")
class ProductQueryServiceBrowseCountTest {
    private val productRepository = mockk<ProductRepository>()
    private val images = mockk<AggregateImageQueryService>()
    private val wishCategories =
        mockk<WishCategoryQueryService> {
            every { productFilter(any(), any()) } returns WishCategoryProductFilter.NONE
        }
    private val service = ProductQueryService(productRepository, images, wishCategories)

    @DisplayName("목록 응답의 totalCount 는 같은 검색 조건으로 센 값이고 eventOnly 가 조건에 실린다")
    @Test
    fun totalCountUsesSameCriteria() {
        // given
        val listed = slot<ProductSearchCriteria>()
        val counted = slot<ProductSearchCriteria>()
        every { productRepository.browseProducts(capture(listed)) } returns ProductBrowseResult(emptyList(), null, null)
        every { productRepository.countProducts(capture(counted)) } returns 7L
        every { images.firstProductImageUrlByProductIds(any()) } returns emptyMap()

        // when
        val result = service.browseProducts(params(eventOnly = true))

        // then
        assertEquals(7L, result.totalCount)
        assertEquals(true, listed.captured.eventOnly)
        assertEquals(listed.captured, counted.captured)
    }

    @DisplayName("요청의 eventOnly 는 true 일 때만 켜고 false·없음은 끈다")
    @ParameterizedTest
    @CsvSource("true,true", "false,false", "null,false")
    fun parsesEventOnly(
        raw: String,
        expected: Boolean,
    ) {
        // when
        val parsed = params(eventOnly = raw.toBooleanStrictOrNull())

        // then
        assertEquals(expected, parsed.eventOnly)
    }

    private fun params(eventOnly: Boolean?) =
        ProductBrowseRequestParser.parse(
            lastId = null,
            offset = null,
            size = 10,
            tag = null,
            tags = null,
            keyword = null,
            minPrice = null,
            maxPrice = null,
            visitDate = null,
            reservableOnly = null,
            sort = null,
            nearLatitude = null,
            nearLongitude = null,
            radiusMeters = null,
            eventOnly = eventOnly,
        )
}
