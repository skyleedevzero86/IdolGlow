package com.sleekydz86.idolglow.productpackage.product.adapter.web

import com.sleekydz86.idolglow.productpackage.product.application.ProductEventCalendar
import com.sleekydz86.idolglow.productpackage.product.infrastructure.ProductBrowseCountScenario
import com.sleekydz86.idolglow.productpackage.product.infrastructure.ProductJpaRepository
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.graphql.ExecutionGraphQlService
import org.springframework.graphql.support.DefaultExecutionGraphQlRequest
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.transaction.support.TransactionTemplate
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.ObjectMapper

@DisplayName("상품 목록 API 할인 중만·총 건수 (REST·GraphQL)")
class ProductBrowseApiPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var objectMapper: ObjectMapper

    @Autowired private lateinit var productJpaRepository: ProductJpaRepository

    @Autowired private lateinit var productEventCalendar: ProductEventCalendar

    @Autowired private lateinit var transactionTemplate: TransactionTemplate

    @Autowired private lateinit var graphQlService: ExecutionGraphQlService

    private lateinit var mockMvc: MockMvc

    private lateinit var scenario: ProductBrowseCountScenario

    private lateinit var ids: Map<String, Long>

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).build()
        scenario = ProductBrowseCountScenario(productJpaRepository, productEventCalendar.today())
        ids = checkNotNull(transactionTemplate.execute { scenario.seed() })
    }

    @DisplayName("REST eventOnly=true 는 할인 중 상품만 주고 totalCount 는 그 수다")
    @Test
    fun restEventOnly() {
        // when
        val body =
            mockMvc
                .perform(
                    get("/products")
                        .param("keyword", scenario.keyword)
                        .param("sort", "POPULARITY")
                        .param("eventOnly", "true"),
                ).andExpect(status().isOk)
                .andExpect(jsonPath("$.totalCount").value(ProductBrowseCountScenario.ACTIVE_LABELS.size))
                .andReturn()
                .response
                .contentAsString

        // then
        val items = objectMapper.readTree(body).get("items")
        val found = (0 until items.size()).map { items.get(it).get("id").asLong() }.toSet()
        assertEquals(ProductBrowseCountScenario.ACTIVE_LABELS.map(ids::getValue).toSet(), found)
    }

    @DisplayName("REST eventOnly 가 없으면 기존처럼 모두 주고 totalCount 는 페이지 크기와 상관없다")
    @Test
    fun restWithoutEventOnlyKeepsOldBehavior() {
        // when
        val result =
            mockMvc.perform(
                get("/products")
                    .param("keyword", scenario.keyword)
                    .param("size", "1"),
            )

        // then
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.items.length()").value(1))
            .andExpect(jsonPath("$.nextCursor").exists())
            .andExpect(jsonPath("$.totalCount").value(ProductBrowseCountScenario.TOTAL))
    }

    @DisplayName("GraphQL products 의 eventOnly 인자와 totalCount 칸이 REST 와 같은 값을 준다")
    @Test
    fun graphQlEventOnlyAndTotalCount() {
        // given
        val query =
            """
            { products(keyword: "${scenario.keyword}", sort: POPULARITY, eventOnly: true) {
                totalCount items { id } } }
            """.trimIndent()

        // when
        val response =
            checkNotNull(
                graphQlService.execute(DefaultExecutionGraphQlRequest(query, null, null, null, "1", null)).block(),
            )

        // then
        assertEquals(emptyList<Any>(), response.errors)
        val products = checkNotNull(response.field("products").getValue<Map<String, Any>>())

        @Suppress("UNCHECKED_CAST")
        val found = (products.getValue("items") as List<Map<String, Any>>).map { it.getValue("id").toString().toLong() }
        assertEquals(ProductBrowseCountScenario.ACTIVE_LABELS.size, products.getValue("totalCount"))
        assertEquals(ProductBrowseCountScenario.ACTIVE_LABELS.map(ids::getValue).toSet(), found.toSet())
    }
}
