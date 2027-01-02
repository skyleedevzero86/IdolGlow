package com.sleekydz86.idolglow.eventinfo.support

import com.sleekydz86.idolglow.eventinfo.application.EventMetaProjectionService
import com.sleekydz86.idolglow.eventinfo.application.EventMetaStreamProperties
import com.sleekydz86.idolglow.eventinfo.domain.EventMaster
import com.sleekydz86.idolglow.eventinfo.domain.EventMasterStatus
import com.sleekydz86.idolglow.eventinfo.domain.EventMetaMessage
import com.sleekydz86.idolglow.eventinfo.domain.EventMetaSnapshot
import com.sleekydz86.idolglow.eventinfo.infrastructure.EventMasterJpaRepository
import com.sleekydz86.idolglow.partner.application.PartnerAdminService
import com.sleekydz86.idolglow.partner.application.PartnerEventFeedService
import com.sleekydz86.idolglow.partner.application.dto.PartnerEventPage
import com.sleekydz86.idolglow.partner.application.dto.PartnerFeedQuery
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Primary
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.sql.Timestamp
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.util.UUID

@TestConfiguration
class EventMetaStreamEnabledConfig {
    @Bean
    @Primary
    fun enabledEventMetaStreamProperties(): EventMetaStreamProperties = EventMetaStreamProperties(enabled = true)
}

class EventReadSwitchFixture(
    private val context: WebApplicationContext,
) {
    val jdbc: JdbcTemplate = context.getBean(JdbcTemplate::class.java)
    private val mapper = context.getBean(ObjectMapper::class.java)
    private val masters = context.getBean(EventMasterJpaRepository::class.java)
    private val projections = context.getBean(EventMetaProjectionService::class.java)
    private val feeds = context.getBean(PartnerEventFeedService::class.java)
    private val mockMvc: MockMvc =
        MockMvcBuilders.webAppContextSetup(context).apply<DefaultMockMvcBuilder>(springSecurity()).build()
    private var adminId: Long = 0
    private var partnerKey: String = ""

    fun prepare() {
        clean()
        jdbc.update(INSERT_ADMIN, ADMIN_EMAIL)
        adminId = jdbc.queryForObject("select id from users where email = ?", Long::class.java, ADMIN_EMAIL)!!
        partnerKey = context.getBean(PartnerAdminService::class.java).issue("전환 시험", listOf("en"), 1000).apiKey
    }

    fun clean() {
        TABLES.forEach { jdbc.update("delete from $it") }
        jdbc.update("delete from admin_audit_logs where target_type = 'EVENT_READ_ROUTE'")
        jdbc.update("delete from admin_audit_logs where admin_user_id in ($ADMIN_IDS)", ADMIN_EMAIL)
        jdbc.update("delete from users where email = ?", ADMIN_EMAIL)
    }

    fun saveMaster(
        globalId: String,
        order: Int,
        version: Long = 1,
    ) {
        masters.save(
            EventMaster(
                globalId = globalId,
                title = "공연 $globalId",
                normalizedTitle = "공연$globalId",
                startDate = LocalDate.of(2027, 2, 1),
                endDate = LocalDate.of(2027, 2, 3),
                venue = "세종문화회관",
                normalizedVenue = "세종문화회관",
                status = EventMasterStatus.ACTIVE,
                metaVersion = version,
            ),
        )
        touch(globalId, order)
    }

    fun editMaster(
        globalId: String,
        title: String,
        version: Long,
        order: Int,
    ) {
        jdbc.update("update event_master set title = ?, meta_version = ? where global_id = ?", title, version, globalId)
        touch(globalId, order)
    }

    private fun touch(
        globalId: String,
        order: Int,
    ) {
        val updatedAt = Timestamp.valueOf(BASE.plusMinutes(order.toLong()))
        jdbc.update("update event_master set updated_at = ? where global_id = ?", updatedAt, globalId)
    }

    fun deliver(
        globalId: String,
        title: String,
        version: Long,
    ) {
        projections.apply(
            EventMetaMessage(
                eventId = UUID.randomUUID().toString(),
                eventType = "UPDATED",
                globalId = globalId,
                metaVersion = version,
                occurredAt = OffsetDateTime.now().toString(),
                changedFields = listOf("title"),
                snapshot =
                    EventMetaSnapshot(
                        title = title,
                        startDate = LocalDate.of(2027, 2, 1),
                        endDate = LocalDate.of(2027, 2, 3),
                        venue = "세종문화회관",
                        status = "ACTIVE",
                    ),
            ),
        )
    }

    fun feed(
        cursor: String? = null,
        size: Int = 50,
    ): PartnerEventPage = feeds.feed(partnerKey, PartnerFeedQuery(SINCE, cursor, size, "en"))

    fun projected(globalId: String): Pair<Long, String>? =
        jdbc
            .query(
                "select meta_version, title from event_meta_projection where global_id = ?",
                { rs, _ -> rs.getLong(1) to rs.getString(2) },
                globalId,
            ).firstOrNull()

    fun storedRoute(): Pair<String, Long>? =
        jdbc
            .query("select source, version from event_read_route", { rs, _ -> rs.getString(1) to rs.getLong(2) })
            .firstOrNull()

    fun auditActions(): List<String> =
        jdbc.queryForList(
            "select action_code from admin_audit_logs where target_type = 'EVENT_READ_ROUTE' order by id",
            String::class.java,
        )

    fun change(
        source: String,
        role: String? = "ADMIN",
        reason: String = "전환 시험",
    ): Pair<Int, JsonNode> =
        rest(put(ROUTE).contentType(MediaType.APPLICATION_JSON).content(body(source, reason)), role)

    fun reconcile(role: String? = "ADMIN"): Pair<Int, JsonNode> = rest(get("$ROUTE/reconciliation"), role)

    fun backfill(role: String? = "ADMIN"): Pair<Int, JsonNode> = rest(post("$ROUTE/backfill"), role)

    fun route(role: String? = "ADMIN"): Pair<Int, JsonNode> = rest(get(ROUTE), role)

    fun graphql(
        query: String,
        role: String?,
    ): JsonNode {
        val content = mapper.writeValueAsString(mapOf("query" to query))
        val request = post("/graphql").contentType(MediaType.APPLICATION_JSON).content(content)
        role?.let { request.with(user("$adminId").roles(it)) }
        val result = mockMvc.perform(request).andReturn()
        val waiting = result.request.isAsyncStarted
        val finished = if (waiting) mockMvc.perform(asyncDispatch(result)).andReturn() else result
        return mapper.readTree(finished.response.contentAsString)
    }

    private fun rest(
        request: MockHttpServletRequestBuilder,
        role: String?,
    ): Pair<Int, JsonNode> {
        role?.let { request.with(user("$adminId").roles(it)) }
        val response = mockMvc.perform(request).andReturn().response
        return response.status to mapper.readTree(response.contentAsString.ifBlank { "{}" })
    }

    private fun body(
        source: String,
        reason: String,
    ): String = mapper.writeValueAsString(mapOf("source" to source, "reason" to reason))

    companion object {
        private const val ROUTE = "/api/admin/event-read-route"
        private const val SINCE = "2020-01-01T00:00:00"
        private const val ADMIN_EMAIL = "event-switch-admin@idolglow.test"
        private const val ADMIN_IDS = "select id from users where email = ?"
        private const val INSERT_ADMIN =
            "insert into users (email, nickname, role, account_status, login_fail_count, " +
                "password_change_daily_count, temporary_password_required) " +
                "values (?, '공연 전환 관리자', 'ADMIN', 'APPROVED', 0, 0, false)"
        private val BASE: LocalDateTime = LocalDateTime.of(2020, 1, 2, 0, 0)
        private val TABLES =
            listOf(
                "event_read_route",
                "event_meta_projection",
                "consumed_event",
                "event_outbox",
                "event_translation",
                "event_external_id",
                "event_master",
            )
    }
}
