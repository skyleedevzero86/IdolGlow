package com.sleekydz86.idolglow.productpackage.wishcategory.adapter.web

import com.sleekydz86.idolglow.global.adapter.security.JwtProvider
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.vo.Nickname
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import com.sleekydz86.idolglow.user.user.infrastructure.UserJpaRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActions
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.ObjectMapper
import java.util.UUID

@DisplayName("WISH 분류 API 권한·오류 (REST·GraphQL)")
class WishCategoryApiPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var jwtProvider: JwtProvider

    @Autowired private lateinit var userJpaRepository: UserJpaRepository

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    private val objectMapper = ObjectMapper()

    private lateinit var mockMvc: MockMvc

    private lateinit var token: String

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply<DefaultMockMvcBuilder>(springSecurity()).build()
        token = UUID.randomUUID().toString().replace("-", "").take(8)
    }

    @DisplayName("K-11 로그인 안 한 분류 추가는 401, USER 는 403 이고 분류가 생기지 않는다")
    @Test
    fun restWriteRejectedForAnonymousAndUser() {
        // given
        val name = "거절$token"

        // when
        val anonymous = send(post(ADMIN_PATH), body(name), null)
        val user = send(post(ADMIN_PATH), body(name), member(UserRole.USER))
        val userList = read(ADMIN_PATH, member(UserRole.USER))

        // then
        anonymous.andExpect(status().isUnauthorized)
        user.andExpect(status().isForbidden)
        userList.andExpect(status().isForbidden)
        assertEquals(0, countByName(name))
    }

    @DisplayName("K-11 OPERATOR·ADMIN 은 추가하고 숨기며 K-10 공개 조회는 로그인 없이 숨긴 분류를 빼고 준다")
    @Test
    fun operatorAndAdminManageCategories() {
        // given
        val shownName = "보임$token"
        val hiddenName = "숨김$token"

        // when
        create(shownName, member(UserRole.OPERATOR))
        val hiddenId = create(hiddenName, member(UserRole.ADMIN))
        hide(hiddenId, member(UserRole.OPERATOR)).andExpect(status().isOk).andExpect(jsonPath("$.visible").value(false))
        val publicNames = names(mockMvc.perform(get("/wish-categories")).andExpect(status().isOk))
        val adminNames = names(read(ADMIN_PATH, member(UserRole.ADMIN)))

        // then
        assertEquals(true, shownName in publicNames)
        assertEquals(false, hiddenName in publicNames)
        assertEquals(true, hiddenName in adminNames)
        assertEquals(false, visible(hiddenId))
    }

    @DisplayName("K-13 같은 묶음 이름 겹침은 공백·대소문자가 달라도 409 이고 다른 묶음은 받는다")
    @Test
    fun duplicateNameConflict() {
        // given
        val operator = member(UserRole.OPERATOR)
        create("Color Lab$token", operator)

        // when
        val same = send(post(ADMIN_PATH), body("  color\u00A0 LAB$token "), operator)
        val otherGroup = send(post(ADMIN_PATH), body("Color Lab$token", "BEAUTY"), operator)

        // then
        same
            .andExpect(status().isConflict)
            .andExpect(jsonPath("$.errorCode").value("WISH_CATEGORY_NAME_DUPLICATED"))
            .andExpect(jsonPath("$.message").value("같은 묶음에 같은 이름의 분류가 이미 있습니다."))
        otherGroup.andExpect(status().isOk)
        assertEquals(2, countByName("Color Lab$token"))
    }

    @DisplayName("K-13 없는 분류 수정은 404 WISH_CATEGORY_NOT_FOUND, 규칙 위반은 400 이다")
    @Test
    fun notFoundAndBadRequest() {
        // given
        val operator = member(UserRole.OPERATOR)

        // when
        val missing = send(put("$ADMIN_PATH/999999999"), body("없음$token"), operator)
        val noTags =
            send(post(ADMIN_PATH), body("태그없음$token") + ("tags" to emptyList<String>()), operator)

        // then
        missing
            .andExpect(status().isNotFound)
            .andExpect(jsonPath("$.errorCode").value("WISH_CATEGORY_NOT_FOUND"))
        noTags.andExpect(status().isBadRequest)
        assertEquals(0, countByName("태그없음$token"))
    }

    @DisplayName("K-14 상품 목록은 숨긴 분류 ID 에 404 WISH_CATEGORY_NOT_FOUND 를 준다")
    @Test
    fun productsWithHiddenCategory() {
        // given
        val operator = member(UserRole.OPERATOR)
        val id = create("상품숨김$token", operator)
        hide(id, operator)

        // when
        val result = mockMvc.perform(get("/products").param("wishCategoryId", id.toString()))

        // then
        result
            .andExpect(status().isNotFound)
            .andExpect(jsonPath("$.errorCode").value("WISH_CATEGORY_NOT_FOUND"))
    }

    @DisplayName("K-12 GraphQL 분류 변경은 로그인 안 함·USER 면 오류이고 분류가 생기지 않으며 ADMIN 은 만든다")
    @Test
    fun graphQlMutationAuthorization() {
        // given
        val denied = "그래프거절$token"
        val allowed = "그래프허용$token"

        // when
        val anonymous = graphql(createMutation(denied), null)
        val user = graphql(createMutation(denied), member(UserRole.USER))
        val userQuery = graphql("{ adminWishCategories { id } }", member(UserRole.USER))
        val admin = graphql(createMutation(allowed), member(UserRole.ADMIN))
        val publicQuery = graphql("{ wishCategories { nameKo } }", null)

        // then
        listOf(anonymous, user).forEach {
            it.andExpect(jsonPath("$.errors").exists()).andExpect(jsonPath("$.data.createWishCategory").doesNotExist())
        }
        userQuery.andExpect(jsonPath("$.errors").exists())
        admin
            .andExpect(jsonPath("$.errors").doesNotExist())
            .andExpect(jsonPath("$.data.createWishCategory.nameKo").value(allowed))
        publicQuery.andExpect(jsonPath("$.errors").doesNotExist())
        assertEquals(0, countByName(denied))
        assertEquals(1, countByName(allowed))
    }

    @DisplayName("K-12 GraphQL 숨기기는 USER 면 오류이고 공개 여부가 바뀌지 않는다")
    @Test
    fun graphQlVisibilityAuthorization() {
        // given
        val id = create("그래프숨김$token", member(UserRole.OPERATOR))

        // when
        val mutation = "mutation { setWishCategoryVisible(id: \"$id\", visible: false) { visible } }"
        val user = graphql(mutation, member(UserRole.USER))

        // then
        user.andExpect(jsonPath("$.errors").exists())
        assertEquals(true, visible(id))
    }

    private fun createMutation(name: String): String =
        "mutation { createWishCategory(input: { group: \"TRAVEL\", filterType: \"TAG\", " +
            "nameKo: \"$name\", tags: [\"스파\"] }) { id nameKo } }"

    private fun body(
        name: String,
        group: String = "TRAVEL",
    ): Map<String, Any> = mapOf("group" to group, "filterType" to "TAG", "nameKo" to name, "tags" to listOf("스파"))

    private fun json(
        builder: MockHttpServletRequestBuilder,
        body: Map<String, Any>,
        user: User?,
    ): MockHttpServletRequestBuilder {
        builder.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body))
        user?.let { builder.header(HttpHeaders.AUTHORIZATION, bearer(it)) }
        return builder
    }

    private fun graphql(
        query: String,
        user: User?,
    ): ResultActions {
        val result = mockMvc.perform(json(post("/graphql"), mapOf("query" to query), user))
        val mvcResult = result.andReturn()
        return if (mvcResult.request.isAsyncStarted) mockMvc.perform(asyncDispatch(mvcResult)) else result
    }

    private fun send(
        builder: MockHttpServletRequestBuilder,
        body: Map<String, Any>,
        user: User?,
    ): ResultActions = mockMvc.perform(json(builder, body, user))

    private fun read(
        path: String,
        user: User,
    ): ResultActions = mockMvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, bearer(user)))

    private fun hide(
        id: Long,
        user: User,
    ): ResultActions = send(patch("$ADMIN_PATH/$id/visibility"), mapOf("visible" to false), user)

    private fun create(
        name: String,
        user: User,
    ): Long {
        val response = send(post(ADMIN_PATH), body(name), user).andExpect(status().isOk).andReturn().response
        return objectMapper.readTree(response.contentAsString).get("id").asLong()
    }

    private fun visible(id: Long): Boolean? =
        jdbcTemplate.queryForObject("SELECT visible FROM wish_categories WHERE id = ?", Boolean::class.java, id)

    private fun names(result: ResultActions): List<String> {
        val array = objectMapper.readTree(result.andReturn().response.contentAsString)
        return (0 until array.size()).map { array.get(it).get("nameKo").asString() }
    }

    private fun countByName(name: String): Int =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM wish_categories WHERE name_ko = ?",
            Int::class.java,
            name,
        ) ?: 0

    private fun member(role: UserRole): User {
        val suffix = UUID.randomUUID().toString().replace("-", "").take(8)
        val user = User(email = "wc$suffix@test.com", nickname = Nickname.of("c$suffix"), role = role)
        return userJpaRepository.save(user)
    }

    private fun bearer(user: User): String = "Bearer ${jwtProvider.generateToken(user.id, user.role).accessToken}"

    companion object {
        private const val ADMIN_PATH = "/admin/wish-categories"
    }
}
