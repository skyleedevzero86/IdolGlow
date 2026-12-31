package com.sleekydz86.idolglow.archive.support

import com.sleekydz86.idolglow.archive.application.ArchiveMetaProjectionService
import com.sleekydz86.idolglow.archive.application.ArchivePlaceReadMetrics
import com.sleekydz86.idolglow.archive.application.ArchiveStreamProperties
import com.sleekydz86.idolglow.archive.domain.ArchiveChangeMessage
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlaceKind
import com.zaxxer.hikari.HikariDataSource
import io.micrometer.core.instrument.MeterRegistry
import org.junit.jupiter.api.Assertions.assertEquals
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Primary
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActions
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.request.RequestPostProcessor
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import javax.sql.DataSource

@TestConfiguration
class ArchiveStreamEnabledConfig {
    @Bean
    @Primary
    fun enabledArchiveStreamProperties(): ArchiveStreamProperties = ArchiveStreamProperties(enabled = true)
}

class ArchivePlaceSwitchFixture(
    val context: WebApplicationContext,
) {
    val jdbc: JdbcTemplate = context.getBean(JdbcTemplate::class.java)
    val mapper: ObjectMapper = context.getBean(ObjectMapper::class.java)
    val projections: ArchiveMetaProjectionService = context.getBean(ArchiveMetaProjectionService::class.java)
    private val meters: MeterRegistry = context.getBean(MeterRegistry::class.java)
    private val mockMvc: MockMvc =
        MockMvcBuilders.webAppContextSetup(context).apply<DefaultMockMvcBuilder>(springSecurity()).build()

    var adminId: Long = 0
        private set

    val admin: RequestPostProcessor
        get() = user("$adminId").roles("ADMIN")

    fun prepare() {
        clean()
        jdbc.update(INSERT_ADMIN, ADMIN_EMAIL)
        adminId = jdbc.queryForObject("select id from users where email = ?", Long::class.java, ADMIN_EMAIL)!!
    }

    fun clean() {
        jdbc.update("delete from archive_read_route")
        jdbc.update("delete from archive_meta_projection")
        jdbc.update("delete from archive_dead_letter")
        jdbc.update("delete from archive_outbox")
        jdbc.update("delete from archive_guide_places")
        jdbc.update("delete from consumed_event where consumer_name = ?", ArchiveMetaProjectionService.CONSUMER)
        jdbc.update("delete from admin_audit_logs where target_type = 'ARCHIVE_READ_ROUTE'")
        jdbc.update("delete from admin_audit_logs where admin_user_id in ($ADMIN_IDS)", ADMIN_EMAIL)
        jdbc.update("delete from users where email = ?", ADMIN_EMAIL)
    }

    fun perform(
        request: MockHttpServletRequestBuilder,
        actor: RequestPostProcessor? = admin,
    ): ResultActions = mockMvc.perform(if (actor == null) request else request.with(actor))

    fun body(result: ResultActions): JsonNode =
        mapper.readTree(result.andReturn().response.getContentAsString(Charsets.UTF_8))

    fun create(
        code: String,
        kind: String = "FOOD",
        changes: Map<String, Any?> = emptyMap(),
    ): Long {
        val result = perform(post(PLACES).contentType(MediaType.APPLICATION_JSON).content(json(code, kind, changes)))
        assertEquals(CREATED, result.andReturn().response.status, result.andReturn().response.contentAsString)
        return body(result).path("id").asLong()
    }

    fun update(
        id: Long,
        code: String,
        kind: String = "FOOD",
        changes: Map<String, Any?>,
    ) {
        val request = put("$PLACES/$id").contentType(MediaType.APPLICATION_JSON).content(json(code, kind, changes))
        assertEquals(OK, statusOf(perform(request)))
    }

    fun changeStatus(
        id: Long,
        status: String,
    ) {
        val request =
            patch("$PLACES/$id/status").contentType(MediaType.APPLICATION_JSON).content("""{"status":"$status"}""")
        assertEquals(OK, statusOf(perform(request)))
    }

    fun remove(id: Long) = assertEquals(NO_CONTENT, statusOf(perform(delete("$PLACES/$id"))))

    fun statusOf(result: ResultActions): Int = result.andReturn().response.status

    fun publicList(kind: String = "FOOD"): List<JsonNode> {
        val result = perform(get("/api/idolglow/archive/guide-places").param("kind", kind), null)
        assertEquals(OK, statusOf(result))
        return body(result).toList()
    }

    fun publicCodes(kind: String = "FOOD"): List<String> = publicList(kind).map { it.path("code").asString() }

    fun changeRoute(
        source: String?,
        reason: String? = "로컬 시험",
        kind: String = "FOOD",
        actor: RequestPostProcessor? = admin,
    ): ResultActions {
        val request =
            put("$ROUTES/$kind")
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(mapOf("source" to source, "reason" to reason)))
        return perform(request, actor)
    }

    fun switchOn(kind: String = "FOOD") {
        backfill(kind)
        assertEquals(OK, statusOf(changeRoute("PROJECTION", kind = kind)))
    }

    fun backfill(kind: String = "FOOD"): JsonNode = body(perform(post("$ROUTES/$kind/backfill")))

    fun reconcile(kind: String = "FOOD"): JsonNode = body(perform(get("$ROUTES/$kind/reconciliation")))

    fun reasons(kind: String = "FOOD"): Map<Long, String> =
        reconcile(kind).path("differences").associate { it.path("placeId").asLong() to it.path("reason").asString() }

    fun history(): List<JsonNode> = body(perform(get("$ROUTES/history"))).toList()

    fun routeRow(kind: String = "FOOD"): Pair<String, Long>? =
        jdbc
            .query("select source, version from archive_read_route where kind = ?", { rs, _ ->
                rs.getString(1) to rs.getLong(2)
            }, kind)
            .firstOrNull()

    fun auditCount(): Int =
        jdbc.queryForObject(
            "select count(*) from admin_audit_logs where target_type = 'ARCHIVE_READ_ROUTE'",
            Int::class.java,
        )!!

    fun <T> withSingleConnection(action: () -> T): T {
        val pool = context.getBean(DataSource::class.java).unwrap(HikariDataSource::class.java)
        val timeout = pool.hikariConfigMXBean.connectionTimeout
        pool.hikariConfigMXBean.connectionTimeout = SHORT_TIMEOUT_MS
        val held = (1 until pool.maximumPoolSize).map { pool.connection }
        return try {
            action()
        } finally {
            held.forEach { it.close() }
            pool.hikariConfigMXBean.connectionTimeout = timeout
        }
    }

    fun pendingMessages(): List<ArchiveChangeMessage> =
        jdbc
            .queryForList("select payload from archive_outbox order by id", String::class.java)
            .map { mapper.readValue(it, ArchiveChangeMessage::class.java) }

    fun deliverAll(messages: List<ArchiveChangeMessage> = pendingMessages()) = messages.forEach(projections::handle)

    fun readCount(
        source: String,
        reason: String = "none",
        kind: String = "FOOD",
    ): Double =
        meters
            .find(ArchivePlaceReadMetrics.READ)
            .tags("kind", kind, "source", source, "reason", reason)
            .counter()
            ?.count() ?: 0.0

    fun gauge(
        name: String,
        kind: ArchiveGuidePlaceKind = ArchiveGuidePlaceKind.FOOD,
    ): Double = meters.get(name).tag("kind", kind.name).gauge().value()

    fun graphql(
        query: String,
        actor: RequestPostProcessor?,
    ): JsonNode {
        val request =
            post("/graphql").contentType(MediaType.APPLICATION_JSON).content(
                mapper.writeValueAsString(mapOf("query" to query)),
            )
        val started = perform(request, actor).andReturn()
        val finished =
            if (started.request.isAsyncStarted) mockMvc.perform(asyncDispatch(started)).andReturn() else started
        return mapper.readTree(finished.response.getContentAsString(Charsets.UTF_8))
    }

    private fun json(
        code: String,
        kind: String,
        changes: Map<String, Any?>,
    ): String =
        mapper.writeValueAsString(
            mapOf(
                "kind" to kind,
                "code" to code,
                "parentCode" to null,
                "category" to CATEGORIES[kind],
                "name" to "한옥 밥상 日本語 中文 😀",
                "price" to if (kind == "FOOD") 12_000 else 0,
                "latitude" to 37.5796,
                "longitude" to 126.977,
                "imageUrls" to listOf("https://example.com/a.jpg", "https://example.com/나.jpg"),
                "tags" to listOf("jongno", "hansik"),
                "displayOrder" to 1,
            ) + changes,
        )

    companion object {
        const val PLACES: String = "/admin/archive/guide-places"
        const val ROUTES: String = "/admin/archive/read-routes"
        private const val SHORT_TIMEOUT_MS = 3_000L
        const val OK: Int = 200
        const val CREATED: Int = 201
        const val NO_CONTENT: Int = 204
        val MEMBER: RequestPostProcessor = user("2").roles("USER")
        private const val ADMIN_EMAIL = "read-switch-admin@example.com"
        private const val INSERT_ADMIN =
            "insert into users (email, nickname, role, account_status, login_fail_count, " +
                "password_change_daily_count, temporary_password_required) values (?, '전환 시험 관리자', 'ADMIN', 'APPROVED', 0, 0, false)"
        private const val ADMIN_IDS = "select id from users where email = ?"
        private val CATEGORIES = mapOf("FOOD" to "korean")
    }
}
