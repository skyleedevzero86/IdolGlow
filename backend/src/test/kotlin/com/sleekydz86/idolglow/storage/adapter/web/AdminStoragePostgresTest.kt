package com.sleekydz86.idolglow.storage.adapter.web

import com.ninjasquad.springmockk.MockkBean
import com.sleekydz86.idolglow.global.config.MinioStorageProperties
import com.sleekydz86.idolglow.global.infrastructure.storage.StorageMetrics
import com.sleekydz86.idolglow.glowfeed.GlowFeedFixture
import com.sleekydz86.idolglow.storage.application.port.out.StorageObjectPort
import com.sleekydz86.idolglow.storage.domain.StorageObject
import com.sleekydz86.idolglow.storage.infrastructure.StorageReferenceSeed
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import io.micrometer.core.instrument.MeterRegistry
import io.mockk.every
import io.mockk.verify
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.ApplicationContext
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

@DisplayName("관리자 파일 저장소 대조 (Postgres, 가짜 저장소)")
class AdminStoragePostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var applicationContext: ApplicationContext

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var objectMapper: ObjectMapper

    @Autowired private lateinit var properties: MinioStorageProperties

    @Autowired private lateinit var meterRegistry: MeterRegistry

    @MockkBean private lateinit var storageObjectPort: StorageObjectPort

    private lateinit var mockMvc: MockMvc

    private lateinit var fixture: GlowFeedFixture

    private lateinit var seed: StorageReferenceSeed

    private lateinit var bucket: String

    private var memberId: Long = 0

    private var savedEnabled = false

    private var savedBucket = ""

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply<DefaultMockMvcBuilder>(springSecurity()).build()
        fixture = GlowFeedFixture(applicationContext)
        memberId = fixture.member().id
        seed = StorageReferenceSeed(jdbcTemplate, uuidAsText = false)
        bucket = "bucket-${seed.token}"
        savedEnabled = properties.enabled
        savedBucket = properties.bucket
        properties.enabled = true
        properties.bucket = bucket
        seed.profile(memberId, "http://localhost:9000/$bucket/profiles/$memberId/a.jpg")
        seed.editorAsset(bucket, "mbrd-editor-images/2026/12/22/gone.jpg")
    }

    @AfterEach
    fun tearDown() {
        properties.enabled = savedEnabled
        properties.bucket = savedBucket
        seed.clean()
        fixture.cleanup()
    }

    @DisplayName("관리자는 파일 없는 참조와 참조 없는 객체의 수와 키를 받고 접두사별 지표가 갱신된다")
    @Test
    fun adminSeesDrift() {
        // given
        every { storageObjectPort.list(bucket) } returns
            listOf(StorageObject("profiles/$memberId/a.jpg", 100), StorageObject("uploads/stray.pdf", 7))

        // when
        val (status, body) = rest(Actor.ADMIN)

        // then
        assertEquals(200, status)
        assertEquals(2, body.path("objectCount").asInt())
        assertEquals(2, body.path("referenceCount").asInt())
        assertEquals(listOf("mbrd-editor-images/2026/12/22/gone.jpg"), keys(body, "/samples/missing"))
        assertEquals(listOf("uploads/stray.pdf"), keys(body, "/samples/unreferenced"))
        assertEquals(1.0, gauge(StorageMetrics.MISMATCH, "kind", "missing"))
        assertEquals(7.0, gauge(StorageMetrics.BYTES, "prefix", "uploads"))
        assertEquals(1.0, meterRegistry.get(StorageMetrics.UP).gauge().value())
    }

    @DisplayName("저장소 목록을 못 읽으면 503 STORAGE_RECONCILE_FAILED 이고 연결 지표가 0 이 된다")
    @Test
    fun listingFailureIs503() {
        // given
        every { storageObjectPort.list(bucket) } throws IllegalStateException("MinIO 연결이 끊겼습니다.")

        // when
        val (status, body) = rest(Actor.ADMIN)

        // then
        assertEquals(503, status)
        assertEquals("STORAGE_RECONCILE_FAILED", body.path("errorCode").asString())
        assertEquals(0.0, meterRegistry.get(StorageMetrics.UP).gauge().value())
    }

    @DisplayName("저장소가 꺼져 있으면 503 STORAGE_DISABLED 이고 저장소를 부르지 않는다")
    @Test
    fun disabledStorageIs503() {
        // given
        properties.enabled = false

        // when
        val (status, body) = rest(Actor.ADMIN)

        // then
        assertEquals(503, status)
        assertEquals("STORAGE_DISABLED", body.path("errorCode").asString())
        verify(exactly = 0) { storageObjectPort.list(any()) }
    }

    @DisplayName("REST 는 로그인이 없으면 401 일반 회원이면 403 이고 GraphQL 은 UNAUTHORIZED 와 FORBIDDEN 이며 저장소를 부르지 않는다")
    @Test
    fun authorization() {
        // given
        val actors = listOf(Actor.ANONYMOUS, Actor.MEMBER)

        // when
        val rest = actors.map { rest(it).first }
        val graphql = actors.map { graphql(it).at("/errors/0/extensions/classification").asString() }

        // then
        assertEquals(listOf(401, 403), rest)
        assertEquals(listOf("UNAUTHORIZED", "FORBIDDEN"), graphql)
        verify(exactly = 0) { storageObjectPort.list(any()) }
    }

    @DisplayName("GraphQL 관리자 조회는 유형별 키 목록을 돌려준다")
    @Test
    fun graphqlAdmin() {
        // given
        every { storageObjectPort.list(bucket) } returns listOf(StorageObject("uploads/stray.pdf", 7))

        // when
        val result = graphql(Actor.ADMIN).at("/data/adminStorageReconcile")

        // then
        assertEquals(bucket, result.path("bucket").asString())
        assertEquals(2, result.path("missing").asInt())
        val samples =
            result.path("samples").values().associate { sample ->
                sample.path("kind").asString() to sample.path("keys").values().map { it.asString() }
            }
        assertEquals(listOf("uploads/stray.pdf"), samples["unreferenced"])
    }

    private fun keys(
        body: JsonNode,
        pointer: String,
    ): List<String> = body.at(pointer).values().map { it.asString() }

    private fun gauge(
        name: String,
        tag: String,
        value: String,
    ): Double =
        meterRegistry
            .get(name)
            .tag(tag, value)
            .gauge()
            .value()

    private fun rest(actor: Actor): Pair<Int, JsonNode> {
        val request = get(RECONCILE)
        authenticationOf(actor)?.let { request.with(authentication(it)) }
        val response = mockMvc.perform(request).andReturn().response
        return response.status to objectMapper.readTree(response.contentAsString.ifBlank { "{}" })
    }

    private fun graphql(actor: Actor): JsonNode {
        val content = objectMapper.writeValueAsString(mapOf("query" to GRAPHQL_RECONCILE))
        val request = post("/graphql").contentType(MediaType.APPLICATION_JSON).content(content)
        authenticationOf(actor)?.let { request.with(authentication(it)) }
        val result = mockMvc.perform(request).andReturn()
        val finished = if (result.request.isAsyncStarted) mockMvc.perform(asyncDispatch(result)).andReturn() else result
        return objectMapper.readTree(finished.response.contentAsString)
    }

    private fun authenticationOf(actor: Actor): UsernamePasswordAuthenticationToken? =
        when (actor) {
            Actor.ANONYMOUS -> null
            Actor.ADMIN -> token("ROLE_ADMIN")
            Actor.MEMBER -> token("ROLE_USER")
        }

    private fun token(role: String): UsernamePasswordAuthenticationToken =
        UsernamePasswordAuthenticationToken("$memberId", "", listOf(SimpleGrantedAuthority(role)))

    private enum class Actor { ANONYMOUS, MEMBER, ADMIN }

    companion object {
        private const val RECONCILE = "/admin/storage/reconcile"
        private const val GRAPHQL_RECONCILE =
            "{ adminStorageReconcile { bucket missing unreferenced samples { kind keys } } }"
    }
}
