package com.sleekydz86.idolglow.archive.adapter.web

import com.sleekydz86.idolglow.archive.application.ArchiveGuidePlaceService
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlaceInput
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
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
import org.springframework.transaction.support.TransactionTemplate
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.math.BigDecimal
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@DisplayName("아카이브 안내 장소 입력 경계와 동시 요청")
class ArchiveGuidePlaceEdgePostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var objectMapper: ObjectMapper

    @Autowired private lateinit var archiveGuidePlaceService: ArchiveGuidePlaceService

    @Autowired private lateinit var transactionTemplate: TransactionTemplate

    private lateinit var mockMvc: MockMvc
    private val asAdmin = user("1").roles("ADMIN")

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
        jdbcTemplate.update("delete from admin_audit_logs where target_type = 'ARCHIVE_GUIDE_PLACE'")
    }

    @DisplayName("G3 종류 없이 조회하면 공개와 관리자 주소 모두 400 ARCHIVE_GUIDE_PLACE_INVALID 이다")
    @Test
    fun listWithoutKindIsBadRequest() {
        // given
        create(body())

        // when
        val public = mockMvc.perform(get(PUBLIC_PATH))
        val admin = mockMvc.perform(get(ADMIN_PATH).with(asAdmin))

        // then
        public.andExpect(status().isBadRequest).andExpect(errorCode(INVALID))
        admin.andExpect(status().isBadRequest).andExpect(errorCode(INVALID))
    }

    @DisplayName("G4 보이는 순서가 같으면 먼저 등록한 것이 먼저 온다")
    @Test
    fun sameOrderKeepsCreationOrder() {
        // given
        create(body("code" to "later", "displayOrder" to 7)).andExpect(status().isCreated)
        create(body("code" to "afterThat", "displayOrder" to 7)).andExpect(status().isCreated)
        create(body("code" to "front", "displayOrder" to 6)).andExpect(status().isCreated)

        // when
        val listed = mockMvc.perform(get(PUBLIC_PATH).param("kind", "FOOD"))

        // then
        listed
            .andExpect(status().isOk)
            .andExpect(jsonPath("$[0].code").value("front"))
            .andExpect(jsonPath("$[1].code").value("later"))
            .andExpect(jsonPath("$[2].code").value("afterThat"))
    }

    @DisplayName("G5 범위의 끝 값은 등록된다")
    @ParameterizedTest(name = "{0}")
    @CsvSource(
        delimiter = '|',
        value = [
            "고유 이름 60자|code|CODE60",
            "분류 40자|category|CATEGORY40",
            "이미지 10개|imageUrls|IMAGES10",
            "이미지 주소 500자|imageUrls|IMAGE500",
            "꼬리표 20개|tags|TAGS20",
            "순서 100000|displayOrder|100000",
            "값 20억|price|2000000000",
            "평점 5.0|rating|5.0",
            "평점 0|rating|0",
            "후기 수 20억|reviewCount|2000000000",
            "위도 -90|latitude|-90",
            "경도 -180|longitude|-180",
            "종류 소문자|kind|\"food\"",
        ],
    )
    fun acceptsBoundaryValue(
        case: String,
        field: String,
        rawValue: String,
    ) {
        // given
        val body = body(field to valueOf(rawValue))

        // when
        val result = create(body)

        // then
        result.andExpect(status().isCreated)
        assertEquals(1, placeCount(), case)
    }

    @DisplayName("G5 범위를 한 칸 벗어난 값은 400 ARCHIVE_GUIDE_PLACE_INVALID 이고 저장하지 않는다")
    @ParameterizedTest(name = "{0}")
    @CsvSource(
        delimiter = '|',
        value = [
            "고유 이름 61자|code|CODE61",
            "분류 41자|category|CATEGORY41",
            "이미지 11개|imageUrls|IMAGES11",
            "이미지 주소 501자|imageUrls|IMAGE501",
            "꼬리표 21개|tags|TAGS21",
            "꼬리표가 한글|tags|[\"종로\"]",
            "순서 100001|displayOrder|100001",
            "순서가 소수|displayOrder|2.5",
            "값이 소수|price|18000.9",
            "후기 수 20억 초과|reviewCount|2000000001",
            "후기 수 30억|reviewCount|3000000000",
            "후기 수가 소수|reviewCount|1.5",
            "평점이 음수|rating|-0.1",
            "위도 -90 미만|latitude|-90.000001",
            "경도 -180 미만|longitude|-180.000001",
            "경도만 있고 위도가 없음|latitude|null",
            "이름에 널 문자|name|NUL_NAME",
            "분류에 널 문자|category|NUL_CATEGORY",
        ],
    )
    fun rejectsValueJustOutside(
        case: String,
        field: String,
        rawValue: String,
    ) {
        // given
        val body = body(field to valueOf(rawValue))

        // when
        val result = create(body)

        // then
        result.andExpect(status().isBadRequest).andExpect(errorCode(INVALID))
        assertEquals(0, placeCount(), case)
    }

    @DisplayName("P4 지역이 있어도 가게는 속한 지역을 가질 수 없고 동네를 없는 지역으로 옮길 수 없다")
    @Test
    fun parentCodeOnlyForSpotAndMustExist() {
        // given
        create(area("AREA_REGION", "seoul", null)).andExpect(status().isCreated)
        val spotId = idOf(create(area("AREA_SPOT", "myeongdong", "seoul")))

        // when
        val foodWithParent = create(body("parentCode" to "seoul"))
        val moved = update(spotId, area("AREA_SPOT", "myeongdong", "busan"))

        // then
        foodWithParent.andExpect(status().isBadRequest).andExpect(errorCode(INVALID))
        moved.andExpect(status().isBadRequest).andExpect(errorCode(INVALID))
        assertEquals("seoul", stored("parent_code", spotId))
        assertEquals(2, placeCount())
    }

    @DisplayName("P4 지역이 있어도 아카데미는 속한 지역을 가질 수 없고 아무것도 저장하지 않는다")
    @Test
    fun academyCannotHaveParentCode() {
        // given
        create(area("AREA_REGION", "seoul", null)).andExpect(status().isCreated)

        // when
        val academyWithParent = create(body("kind" to "ACADEMY", "code" to "hairStyling", "parentCode" to "seoul"))

        // then
        academyWithParent.andExpect(status().isBadRequest).andExpect(errorCode(INVALID))
        assertEquals(1, placeCount())
    }

    @DisplayName("G7 없는 안내 장소를 지우면 404 ARCHIVE_GUIDE_PLACE_NOT_FOUND 이다")
    @Test
    fun deleteMissingIsNotFound() {
        // given
        val id = idOf(create(body()))

        // when
        val result = mockMvc.perform(delete("$ADMIN_PATH/${id + 9_999}").with(asAdmin))

        // then
        result.andExpect(status().isNotFound).andExpect(errorCode("ARCHIVE_GUIDE_PLACE_NOT_FOUND"))
        assertEquals(1, placeCount())
    }

    @DisplayName("G10 등록과 수정과 삭제가 관리자 감사 기록에 하나씩 남는다")
    @Test
    fun writesAuditLogs() {
        // given
        val id = idOf(create(body()))

        // when
        update(id, body("price" to 21_000)).andExpect(status().isOk)
        mockMvc.perform(delete("$ADMIN_PATH/$id").with(asAdmin)).andExpect(status().isNoContent)

        // then
        val expected =
            listOf("ARCHIVE_GUIDE_PLACE_CREATE", "ARCHIVE_GUIDE_PLACE_UPDATE", "ARCHIVE_GUIDE_PLACE_DELETE")
        assertEquals(expected, auditActions(id))
    }

    @DisplayName("G11 GraphQL 수정과 삭제는 로그인하지 않으면 오류이고 관리자의 수정은 version 을 올린다")
    @Test
    fun graphQlUpdateDeleteNeedAdmin() {
        // given
        val id = idOf(create(body()))
        val update =
            "mutation(\$input: ArchiveGuidePlaceInput!) { updateArchiveGuidePlace(id: \"$id\", input: \$input) { price version } }"
        val variables = mapOf("input" to objectMapper.readValue(body("price" to 21_000), Map::class.java))
        val deletion = "mutation { deleteArchiveGuidePlace(id: \"$id\") }"

        // when
        val anonymousUpdate = graphql(update, variables, null)
        val anonymousDelete = graphql(deletion, emptyMap(), null)
        val afterRejected = stored("price", id)
        val adminUpdate = graphql(update, variables, asAdmin)

        // then
        assertEquals(true, anonymousUpdate.path("errors").isArray)
        assertEquals(true, anonymousDelete.path("errors").isArray)
        assertEquals("18000", afterRejected)
        assertEquals(21_000, adminUpdate.path("data").path("updateArchiveGuidePlace").path("price").asInt())
        assertEquals(2, adminUpdate.path("data").path("updateArchiveGuidePlace").path("version").asInt())
        assertEquals(1, placeCount())
    }

    @DisplayName("P5 동네 등록이 끝나지 않은 동안 온 지역 삭제는 기다렸다가 409 ARCHIVE_GUIDE_PLACE_IN_USE 가 된다")
    @Test
    fun regionDeleteWaitsForSpotCreate() {
        // given
        val regionId = idOf(create(area("AREA_REGION", "seoul", null)))
        val pool = Executors.newFixedThreadPool(2)
        val spotSaved = CountDownLatch(1)
        val letSpotCommit = CountDownLatch(1)

        // when
        val spotCreate = pool.submit(Callable { createSpotAndHold(spotSaved, letSpotCommit) })
        spotSaved.await(20, TimeUnit.SECONDS)
        val regionDelete = pool.submit(Callable { deleteStatus(regionId) })
        Thread.sleep(HOLD_MILLIS)
        letSpotCommit.countDown()
        spotCreate.get(30, TimeUnit.SECONDS)
        val deleteStatus = regionDelete.get(30, TimeUnit.SECONDS)
        pool.shutdown()

        // then
        assertEquals(409, deleteStatus)
        assertEquals(2, placeCount())
        assertEquals("seoul", stored("code", regionId))
    }

    private fun deleteStatus(id: Long): Int =
        mockMvc
            .perform(delete("$ADMIN_PATH/$id").with(asAdmin))
            .andReturn()
            .response.status

    private fun createSpotAndHold(
        spotSaved: CountDownLatch,
        letSpotCommit: CountDownLatch,
    ) {
        val admin = UsernamePasswordAuthenticationToken("1", null, listOf(SimpleGrantedAuthority("ROLE_ADMIN")))
        SecurityContextHolder.getContext().authentication = admin
        try {
            transactionTemplate.executeWithoutResult {
                archiveGuidePlaceService.createPlace(spotInput())
                spotSaved.countDown()
                letSpotCommit.await(20, TimeUnit.SECONDS)
            }
        } finally {
            spotSaved.countDown()
            SecurityContextHolder.clearContext()
        }
    }

    private fun spotInput(): ArchiveGuidePlaceInput =
        ArchiveGuidePlaceInput(
            kind = "AREA_SPOT",
            code = "myeongdong",
            parentCode = "seoul",
            category = null,
            name = "명동",
            price = 0,
            rating = BigDecimal("0.0"),
            reviewCount = 0,
            latitude = BigDecimal("37.5636"),
            longitude = BigDecimal("126.9869"),
            imageUrls = emptyList(),
            tags = emptyList(),
            displayOrder = 1,
        )

    private fun valueOf(raw: String): Any? =
        when (raw) {
            "CODE60" -> "a".repeat(60)
            "CODE61" -> "a".repeat(61)
            "CATEGORY40" -> "가".repeat(40)
            "CATEGORY41" -> "가".repeat(41)
            "IMAGES10" -> List(10) { "https://example.com/$it.jpg" }
            "IMAGES11" -> List(11) { "https://example.com/$it.jpg" }
            "IMAGE500" -> listOf("😀".repeat(500))
            "IMAGE501" -> listOf("😀".repeat(501))
            "TAGS20" -> List(20) { "tag$it" }
            "TAGS21" -> List(21) { "tag$it" }
            "NUL_NAME" -> "한옥\u0000밥상"
            "NUL_CATEGORY" -> "kor\u0000ean"
            else -> objectMapper.readTree(raw)
        }

    private fun create(body: String): ResultActions =
        mockMvc.perform(post(ADMIN_PATH).contentType(MediaType.APPLICATION_JSON).content(body).with(asAdmin))

    private fun update(
        id: Long,
        body: String,
    ): ResultActions =
        mockMvc.perform(put("$ADMIN_PATH/$id").contentType(MediaType.APPLICATION_JSON).content(body).with(asAdmin))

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

    private fun placeCount(): Int =
        jdbcTemplate.queryForObject("select count(*) from archive_guide_places", Int::class.java)!!

    private fun stored(
        column: String,
        id: Long,
    ): String =
        jdbcTemplate.queryForObject("select $column from archive_guide_places where id = ?", String::class.java, id)!!

    private fun auditActions(id: Long): List<String> =
        jdbcTemplate.queryForList(
            "select action_code from admin_audit_logs " +
                "where target_type = 'ARCHIVE_GUIDE_PLACE' and target_id = ? order by id",
            String::class.java,
            id,
        )

    private fun area(
        kind: String,
        code: String,
        parentCode: String?,
    ): String = body("kind" to kind, "code" to code, "parentCode" to parentCode, "category" to null)

    private fun body(vararg changes: Pair<String, Any?>): String =
        objectMapper.writeValueAsString(
            mapOf(
                "kind" to "FOOD",
                "code" to "hanokTable",
                "parentCode" to null,
                "category" to "korean",
                "name" to "한옥 밥상",
                "price" to 18_000,
                "rating" to 4.8,
                "reviewCount" to 120,
                "latitude" to 37.5796,
                "longitude" to 126.977,
                "imageUrls" to listOf("https://example.com/food.jpg"),
                "tags" to listOf("jongno"),
                "displayOrder" to 1,
            ) + changes,
        )

    companion object {
        private const val ADMIN_PATH = "/admin/archive/guide-places"
        private const val PUBLIC_PATH = "/api/idolglow/archive/guide-places"
        private const val INVALID = "ARCHIVE_GUIDE_PLACE_INVALID"
        private const val HOLD_MILLIS = 1_500L
    }
}
