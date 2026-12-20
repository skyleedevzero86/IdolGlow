package com.sleekydz86.idolglow.archive.adapter.web

import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActions
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.request.RequestPostProcessor
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

@DisplayName("안내 장소 연결 상품 관리 REST·GraphQL")
class ArchivePlaceProductApiPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var objectMapper: ObjectMapper

    private lateinit var mockMvc: MockMvc
    private val asAdmin = user("1").roles("ADMIN")
    private val asMember = user("2").roles("USER")
    private lateinit var seed: ArchivePlaceSeed

    @BeforeEach
    fun setUp() {
        mockMvc =
            MockMvcBuilders
                .webAppContextSetup(context)
                .apply<DefaultMockMvcBuilder>(springSecurity())
                .build()
        seed = ArchivePlaceSeed(jdbcTemplate)
        seed.clean()
    }

    @AfterEach
    fun clean() {
        seed.clean()
    }

    @DisplayName("관리자는 순서대로 연결을 바꾸고 장소 version 이 1 오르며 감사 기록이 남는다")
    @Test
    fun adminReplacesLinks() {
        // given
        val place = seed.place("food")
        val first = seed.product("첫 상품")
        val second = seed.product("둘째 상품")
        seed.link(place, first)

        // when
        val result = replace(place, listOf(second, first), asAdmin)

        // then
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$[0].productId").value(second))
            .andExpect(jsonPath("$[0].saleStatus").value("ON_SALE"))
            .andExpect(jsonPath("$[1].productId").value(first))
        assertEquals(listOf(second, first), linkedIds(place))
        assertEquals(2L, version(place))
        assertEquals(1, auditCount(place))
    }

    @DisplayName("로그인 없거나 회원이면 401·403 이고 연결은 그대로다")
    @Test
    fun onlyAdminCanReplace() {
        // given
        val place = seed.place("food")
        val product = seed.product("상품")

        // when
        val anonymous = replace(place, listOf(product), null)
        val member = replace(place, listOf(product), asMember)

        // then
        anonymous.andExpect(status().isUnauthorized)
        member.andExpect(status().isForbidden)
        assertEquals(emptyList<Long>(), linkedIds(place))
    }

    @DisplayName("FOOD 가 아닌 장소는 400 ARCHIVE_PLACE_LINK_KIND_NOT_ALLOWED 이다")
    @Test
    fun onlyFoodPlacesAreLinkable() {
        // given
        val place = seed.place("station", kind = "METRO")
        val product = seed.product("상품")

        // when
        val result = replace(place, listOf(product), asAdmin)

        // then
        result.andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.errorCode").value("ARCHIVE_PLACE_LINK_KIND_NOT_ALLOWED"))
        assertEquals(emptyList<Long>(), linkedIds(place))
    }

    @DisplayName("6개나 겹친 목록은 400, 없는 상품은 404 이고 기존 연결은 그대로다")
    @Test
    fun rejectsInvalidLists() {
        // given
        val place = seed.place("food")
        val kept = seed.product("기존")
        seed.link(place, kept)
        val five = (1..5).map { seed.product("상품 $it") }
        val six = five + seed.product("여섯째")

        // when
        val tooMany = replace(place, six, asAdmin)
        val duplicated = replace(place, listOf(kept, kept), asAdmin)
        val missing = replace(place, listOf(kept, Long.MAX_VALUE), asAdmin)
        val fiveIsFine = linkedAfter(place, five)

        // then
        tooMany.andExpect(status().isBadRequest).andExpect(jsonPath("$.errorCode").value("ARCHIVE_GUIDE_PLACE_INVALID"))
        duplicated.andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.errorCode").value("ARCHIVE_GUIDE_PLACE_INVALID"))
        missing.andExpect(status().isNotFound)
            .andExpect(jsonPath("$.errorCode").value("ARCHIVE_PLACE_PRODUCT_NOT_FOUND"))
        assertEquals(five, fiveIsFine)
    }

    @DisplayName("상품을 지우면 연결도 지워지고 장소는 남는다")
    @Test
    fun deletingProductRemovesLink() {
        // given
        val place = seed.place("food")
        val product = seed.product("지울 상품")
        seed.link(place, product)

        // when
        jdbcTemplate.update("delete from products where id = ?", product)

        // then
        assertEquals(emptyList<Long>(), linkedIds(place))
        val placeCount =
            jdbcTemplate.queryForObject(
                "select count(*) from archive_guide_places where id = ?",
                Int::class.java,
                place,
            )
        assertEquals(1, placeCount)
    }

    @DisplayName("GraphQL 연결 변경은 관리자만 되고 회원 요청은 오류이며 저장하지 않는다")
    @Test
    fun graphQlReplaceIsAdminOnly() {
        // given
        val place = seed.place("food")
        val product = seed.product("상품")
        val mutation = "mutation { replaceArchiveGuidePlaceProducts(id: $place, productIds: [$product]) { productId } }"

        // when
        val member = graphql(mutation, asMember)
        val afterMember = linkedIds(place)
        val admin = graphql(mutation, asAdmin)
        val listed = graphql("{ archiveGuidePlaceProducts(id: $place) { productId name } }", asAdmin)

        // then
        assertTrue(member.path("errors").isArray && member.path("errors").size() > 0)
        assertEquals(emptyList<Long>(), afterMember)
        val linked = admin.path("data").path("replaceArchiveGuidePlaceProducts").path(0)
        assertEquals(product, linked.path("productId").asLong())
        assertEquals("상품", listed.path("data").path("archiveGuidePlaceProducts").path(0).path("name").asString())
    }

    private fun linkedAfter(
        place: Long,
        ids: List<Long>,
    ): List<Long> {
        replace(place, ids, asAdmin).andExpect(status().isOk)
        return linkedIds(place)
    }

    private fun replace(
        place: Long,
        ids: List<Long>,
        actor: RequestPostProcessor?,
    ): ResultActions {
        val request =
            put("/admin/archive/guide-places/$place/products")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(mapOf("productIds" to ids)))
        actor?.let { request.with(it) }
        return mockMvc.perform(request)
    }

    private fun linkedIds(place: Long): List<Long> =
        jdbcTemplate.queryForList(
            "select product_id from archive_place_products where place_id = ? order by display_order",
            Long::class.java,
            place,
        )

    private fun version(place: Long): Long =
        jdbcTemplate.queryForObject("select version from archive_guide_places where id = ?", Long::class.java, place)!!

    private fun auditCount(place: Long): Int =
        jdbcTemplate.queryForObject(
            "select count(*) from admin_audit_logs where action_code = " +
            "'ARCHIVE_GUIDE_PLACE_PRODUCTS' and target_id = ?",
            Int::class.java,
            place,
        )!!

    private fun graphql(
        query: String,
        actor: RequestPostProcessor,
    ): JsonNode {
        val content = objectMapper.writeValueAsString(mapOf("query" to query))
        val request = post("/graphql").contentType(MediaType.APPLICATION_JSON).content(content).with(actor)
        val result = mockMvc.perform(request).andReturn()
        val finished = if (result.request.isAsyncStarted) mockMvc.perform(asyncDispatch(result)).andReturn() else result
        return objectMapper.readTree(finished.response.contentAsString)
    }
}
