package com.sleekydz86.idolglow.archive.adapter.web

import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActions
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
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

@DisplayName("아카이브 안내 장소 REST·GraphQL API")
class ArchiveGuidePlaceApiPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var objectMapper: ObjectMapper

    private lateinit var mockMvc: MockMvc
    private val asAdmin = user("1").roles("ADMIN")
    private val asMember = user("2").roles("USER")

    @BeforeEach
    fun setUp() {
        mockMvc =
            MockMvcBuilders
                .webAppContextSetup(context)
                .apply<DefaultMockMvcBuilder>(springSecurity())
                .build()
        clean()
    }

    @AfterEach
    fun clean() {
        jdbcTemplate.update("delete from archive_guide_places")
    }

    @DisplayName("G1 등록은 관리자만 할 수 있고 거절된 요청은 아무것도 저장하지 않는다")
    @Test
    fun createIsAdminOnly() {
        // given
        val body = body()

        // when
        val anonymous = mockMvc.perform(post(ADMIN_PATH).contentType(MediaType.APPLICATION_JSON).content(body))
        val memberRequest = post(ADMIN_PATH).contentType(MediaType.APPLICATION_JSON).content(body).with(asMember)
        val member = mockMvc.perform(memberRequest)
        val afterRejected = placeCount()
        val admin = create(body)

        // then
        anonymous.andExpect(status().isUnauthorized)
        member.andExpect(status().isForbidden)
        assertEquals(0, afterRejected)
        admin
            .andExpect(status().isCreated)
            .andExpect(jsonPath("$.kind").value("FOOD"))
            .andExpect(jsonPath("$.code").value("hanokTable"))
            .andExpect(jsonPath("$.name").value("한옥 밥상"))
            .andExpect(jsonPath("$.price").value(18_000))
            .andExpect(jsonPath("$.rating").value(4.8))
            .andExpect(jsonPath("$.latitude").value(37.5796))
            .andExpect(jsonPath("$.imageUrls[0]").value("https://example.com/food.jpg"))
            .andExpect(jsonPath("$.tags[0]").value("jongno"))
            .andExpect(jsonPath("$.version").value(1))
        assertEquals(1, placeCount())
    }

    @DisplayName("G1·G2 수정과 삭제는 관리자만 할 수 있고 거절된 요청은 값을 바꾸지 않는다")
    @Test
    fun updateDeleteAreAdminOnly() {
        // given
        val id = createdId()

        // when
        val memberUpdate = mockMvc.perform(update(id, body(price = "1")).with(asMember))
        val anonymousUpdate = mockMvc.perform(update(id, body(price = "1")))
        val memberDelete = mockMvc.perform(delete("$ADMIN_PATH/$id").with(asMember))
        val anonymousDelete = mockMvc.perform(delete("$ADMIN_PATH/$id"))
        val memberList = mockMvc.perform(get(ADMIN_PATH).param("kind", "FOOD").with(asMember))

        // then
        memberUpdate.andExpect(status().isForbidden)
        anonymousUpdate.andExpect(status().isUnauthorized)
        memberDelete.andExpect(status().isForbidden)
        anonymousDelete.andExpect(status().isUnauthorized)
        memberList.andExpect(status().isForbidden)
        assertEquals(18_000L, storedPrice(id))
        assertEquals(1, placeCount())
    }

    @DisplayName("G5 규칙을 어긴 값 하나는 400 ARCHIVE_GUIDE_PLACE_INVALID 이고 저장하지 않는다")
    @ParameterizedTest(name = "{0}")
    @CsvSource(
        delimiter = '|',
        value = [
            "종류가 목록에 없음|kind|\"HOTEL\"",
            "고유 이름이 한글|code|\"한옥\"",
            "고유 이름이 숫자로 시작|code|\"1table\"",
            "이름이 공백뿐|name|\"   \"",
            "값이 음수|price|-1",
            "값이 20억 초과|price|2000000001",
            "평점이 5.0 초과|rating|5.1",
            "평점이 소수 둘째 자리|rating|4.55",
            "후기 수가 음수|reviewCount|-1",
            "위도가 90 초과|latitude|90.000001",
            "경도가 180 초과|longitude|180.000001",
            "위도만 있고 경도가 없음|longitude|null",
            "꼬리표가 겹침|tags|[\"jongno\",\"jongno\"]",
            "이미지 주소가 빈 글|imageUrls|[\" \"]",
            "순서가 음수|displayOrder|-1",
            "이름이 없음|name|null",
        ],
    )
    fun rejectsOneInvalidField(
        case: String,
        field: String,
        rawValue: String,
    ) {
        // given
        val body = bodyWith(field, rawValue)

        // when
        val result = create(body)

        // then
        result.andExpect(status().isBadRequest).andExpect(jsonPath("$.errorCode").value("ARCHIVE_GUIDE_PLACE_INVALID"))
        assertEquals(0, placeCount(), case)
    }

    @DisplayName("G5 이름 120자는 저장하고 121자는 400 으로 막는다")
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = ["가", "😀", "あ", "中", "İ"])
    fun nameBoundary(unit: String) {
        // given
        val atLimit = unit.repeat(120)
        val overLimit = unit.repeat(121)

        // when
        val accepted = create(bodyWith("name", quoted(" $atLimit ")))
        val rejected = create(bodyWith("name", quoted(overLimit), code = "second"))

        // then
        accepted.andExpect(status().isCreated)
        rejected.andExpect(status().isBadRequest).andExpect(errorCode("ARCHIVE_GUIDE_PLACE_INVALID"))
        assertEquals(1, placeCount())
        assertEquals(120, storedName("hanokTable").let { it.codePointCount(0, it.length) })
    }

    @DisplayName("G6 같은 종류에 같은 고유 이름은 409 ARCHIVE_GUIDE_PLACE_DUPLICATE 이고 종류가 다르면 등록된다")
    @Test
    fun duplicateCodeConflicts() {
        // given
        createdId()

        // when
        val duplicate = create(body(name = "다른 이름"))
        val otherKind = create(body(kind = "METRO"))

        // then
        duplicate.andExpect(status().isConflict).andExpect(errorCode("ARCHIVE_GUIDE_PLACE_DUPLICATE"))
        otherKind.andExpect(status().isCreated)
        assertEquals(2, placeCount())
        assertEquals("한옥 밥상", storedName("hanokTable", "FOOD"))
    }

    @DisplayName("G9·P3 수정하면 값이 바뀌고 version 이 1 커지며 종류와 고유 이름은 바꿀 수 없다")
    @Test
    fun updateChangesValuesButNotIdentity() {
        // given
        val id = createdId()

        // when
        val updated = mockMvc.perform(update(id, body(price = "21000", name = "한옥 밥상 본점")).with(asAdmin))
        val renamed = mockMvc.perform(update(id, body(code = "otherCode")).with(asAdmin))
        val missing = mockMvc.perform(update(id + 9_999, body()).with(asAdmin))

        // then
        updated
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.price").value(21_000))
            .andExpect(jsonPath("$.name").value("한옥 밥상 본점"))
            .andExpect(jsonPath("$.version").value(2))
        renamed.andExpect(status().isBadRequest).andExpect(jsonPath("$.errorCode").value("ARCHIVE_GUIDE_PLACE_INVALID"))
        missing.andExpect(status().isNotFound).andExpect(jsonPath("$.errorCode").value("ARCHIVE_GUIDE_PLACE_NOT_FOUND"))
        assertEquals(21_000L, storedPrice(id))
        assertEquals("hanokTable", storedCode(id))
    }

    @DisplayName("P4·P5·G8 동네는 있는 지역에만 속할 수 있고 동네가 남은 지역은 409 로 지울 수 없다")
    @Test
    fun spotNeedsRegionAndRegionWithSpotsStays() {
        // given
        val orphan = create(area("AREA_SPOT", "myeongdong", "seoul"))
        val withoutParent = create(area("AREA_SPOT", "myeongdong", null))
        val regionId = idOf(create(area("AREA_REGION", "seoul", null)))
        val spotId = idOf(create(area("AREA_SPOT", "myeongdong", "seoul")))

        // when
        val regionDelete = mockMvc.perform(delete("$ADMIN_PATH/$regionId").with(asAdmin))
        val countAfterConflict = placeCount()
        val spotDelete = mockMvc.perform(delete("$ADMIN_PATH/$spotId").with(asAdmin))
        val regionDeleteAgain = mockMvc.perform(delete("$ADMIN_PATH/$regionId").with(asAdmin))

        // then
        orphan.andExpect(status().isBadRequest).andExpect(jsonPath("$.errorCode").value("ARCHIVE_GUIDE_PLACE_INVALID"))
        withoutParent.andExpect(status().isBadRequest)
        regionDelete.andExpect(status().isConflict).andExpect(errorCode("ARCHIVE_GUIDE_PLACE_IN_USE"))
        assertEquals(2, countAfterConflict)
        spotDelete.andExpect(status().isNoContent)
        regionDeleteAgain.andExpect(status().isNoContent)
        assertEquals(0, placeCount())
    }

    @DisplayName("G3·G4 공개 목록은 로그인 없이 종류별로 순서대로 주고 모르는 종류는 400 이다")
    @Test
    fun publicListByKind() {
        // given
        create(body(code = "second", displayOrder = "2", name = "둘째"))
        create(body(code = "first", displayOrder = "1", name = "첫째"))
        create(body(kind = "METRO", code = "metroPlace"))

        // when
        val food = mockMvc.perform(get(PUBLIC_PATH).param("kind", "food"))
        val unknown = mockMvc.perform(get(PUBLIC_PATH).param("kind", "HOTEL"))
        val publicPost = mockMvc.perform(post(PUBLIC_PATH).contentType(MediaType.APPLICATION_JSON).content(body()))

        // then
        food
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.length()").value(2))
            .andExpect(jsonPath("$[0].code").value("first"))
            .andExpect(jsonPath("$[1].code").value("second"))
        unknown.andExpect(status().isBadRequest).andExpect(jsonPath("$.errorCode").value("ARCHIVE_GUIDE_PLACE_INVALID"))
        publicPost.andExpect(status().isUnauthorized)
        assertEquals(3, placeCount())
    }

    @DisplayName("G11 GraphQL 등록은 관리자만 할 수 있고 조회는 로그인 없이 된다")
    @Test
    fun graphQlMutationIsAdminOnly() {
        // given
        val mutation =
            "mutation(\$input: ArchiveGuidePlaceInput!) { createArchiveGuidePlace(input: \$input) { code rating version } }"
        val variables = mapOf("input" to objectMapper.readValue(body(), Map::class.java))

        // when
        val anonymous = graphql(mutation, variables, null)
        val member = graphql(mutation, variables, asMember)
        val afterRejected = placeCount()
        val admin = graphql(mutation, variables, asAdmin)
        val listed = graphql("{ archiveGuidePlaces(kind: \"FOOD\") { code name price } }", emptyMap(), null)

        // then
        assertEquals(true, rejected(anonymous))
        assertEquals(true, rejected(member))
        assertEquals(0, afterRejected)
        assertEquals("hanokTable", admin.path("data").path("createArchiveGuidePlace").path("code").asString())
        assertEquals(1, admin.path("data").path("createArchiveGuidePlace").path("version").asInt())
        assertEquals("한옥 밥상", listed.path("data").path("archiveGuidePlaces").path(0).path("name").asString())
        assertEquals(1, placeCount())
    }

    @DisplayName("G11·G2 GraphQL 수정과 삭제를 회원이 부르면 오류이고 값이 그대로다")
    @Test
    fun graphQlUpdateDeleteRejectMember() {
        // given
        val id = createdId()
        val update =
            "mutation(\$input: ArchiveGuidePlaceInput!) { updateArchiveGuidePlace(id: \"$id\", input: \$input) { price } }"
        val variables = mapOf("input" to objectMapper.readValue(body(price = "1"), Map::class.java))

        // when
        val memberUpdate = graphql(update, variables, asMember)
        val deletion = "mutation { deleteArchiveGuidePlace(id: \"$id\") }"
        val memberDelete = graphql(deletion, emptyMap(), asMember)
        val adminDelete = graphql(deletion, emptyMap(), asAdmin)

        // then
        assertEquals(true, memberUpdate.path("errors").isArray)
        assertEquals(true, memberDelete.path("errors").isArray)
        assertEquals(true, adminDelete.path("data").path("deleteArchiveGuidePlace").asBoolean())
        assertEquals(0, placeCount())
    }

    @DisplayName("G16 ACADEMY 종류를 등록하면 그 종류로만 조회된다")
    @Test
    fun academyKindIsStoredAndListedByKind() {
        // given
        val body = body(kind = "ACADEMY", code = "hairStyling", name = "헤어 스타일링 아카데미")

        // when
        val created = create(body)
        val academies = mockMvc.perform(get(PUBLIC_PATH).param("kind", "ACADEMY"))
        val foods = mockMvc.perform(get(PUBLIC_PATH).param("kind", "FOOD"))

        // then
        created
            .andExpect(status().isCreated)
            .andExpect(jsonPath("$.kind").value("ACADEMY"))
            .andExpect(jsonPath("$.code").value("hairStyling"))
        academies
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].code").value("hairStyling"))
        foods
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.length()").value(0))
        assertEquals("헤어 스타일링 아카데미", storedName("hairStyling", "ACADEMY"))
    }

    private fun create(body: String): ResultActions =
        mockMvc.perform(post(ADMIN_PATH).contentType(MediaType.APPLICATION_JSON).content(body).with(asAdmin))

    private fun update(
        id: Long,
        body: String,
    ) = put("$ADMIN_PATH/$id").contentType(MediaType.APPLICATION_JSON).content(body)

    private fun createdId(body: String = body()): Long = idOf(create(body))

    private fun idOf(result: ResultActions): Long {
        val response = result.andExpect(status().isCreated).andReturn().response.contentAsString
        return objectMapper.readTree(response).path("id").asLong()
    }

    private fun graphql(
        query: String,
        variables: Map<String, Any?>,
        actor: RequestPostProcessor?,
    ): JsonNode {
        val content = objectMapper.writeValueAsString(mapOf("query" to query, "variables" to variables))
        val request = post("/graphql").contentType(MediaType.APPLICATION_JSON).content(content)
        actor?.let { request.with(it) }
        val result = mockMvc.perform(request).andReturn()
        val finished = if (result.request.isAsyncStarted) mockMvc.perform(asyncDispatch(result)).andReturn() else result
        return objectMapper.readTree(finished.response.contentAsString)
    }

    private fun errorCode(expected: String) = jsonPath("$.errorCode").value(expected)

    private fun rejected(response: JsonNode): Boolean =
        response.path("errors").isArray && response.path("data").path("createArchiveGuidePlace").isMissingNode

    private fun placeCount(): Int =
        jdbcTemplate.queryForObject("select count(*) from archive_guide_places", Int::class.java)!!

    private fun storedPrice(id: Long): Long =
        jdbcTemplate.queryForObject("select price from archive_guide_places where id = ?", Long::class.java, id)!!

    private fun storedCode(id: Long): String =
        jdbcTemplate.queryForObject("select code from archive_guide_places where id = ?", String::class.java, id)!!

    private fun storedName(
        code: String,
        kind: String = "FOOD",
    ): String =
        jdbcTemplate.queryForObject(
            "select name from archive_guide_places where kind = ? and code = ?",
            String::class.java,
            kind,
            code,
        )!!

    private fun quoted(value: String): String = objectMapper.writeValueAsString(value)

    private fun area(
        kind: String,
        code: String,
        parentCode: String?,
    ): String =
        fields(kind = kind, code = code)
            .plus("parentCode" to (parentCode?.let(::quoted) ?: "null"))
            .let(::json)

    private fun bodyWith(
        field: String,
        rawValue: String,
        code: String = "hanokTable",
    ): String = json(fields(code = code).plus(field to rawValue))

    private fun body(
        kind: String = "FOOD",
        code: String = "hanokTable",
        name: String = "한옥 밥상",
        price: String = "18000",
        displayOrder: String = "1",
    ): String = json(fields(kind, code, name, price, displayOrder))

    private fun fields(
        kind: String = "FOOD",
        code: String = "hanokTable",
        name: String = "한옥 밥상",
        price: String = "18000",
        displayOrder: String = "1",
    ): Map<String, String> =
        mapOf(
            "kind" to quoted(kind),
            "code" to quoted(code),
            "parentCode" to "null",
            "category" to quoted("korean"),
            "name" to quoted(name),
            "price" to price,
            "rating" to "4.8",
            "reviewCount" to "120",
            "latitude" to "37.5796",
            "longitude" to "126.977",
            "imageUrls" to "[\"https://example.com/food.jpg\"]",
            "tags" to "[\"jongno\"]",
            "displayOrder" to displayOrder,
        )

    private fun json(fields: Map<String, String>): String =
        fields.entries.joinToString(prefix = "{", postfix = "}") { "\"${it.key}\":${it.value}" }

    companion object {
        private const val ADMIN_PATH = "/admin/archive/guide-places"
        private const val PUBLIC_PATH = "/api/idolglow/archive/guide-places"
    }
}
