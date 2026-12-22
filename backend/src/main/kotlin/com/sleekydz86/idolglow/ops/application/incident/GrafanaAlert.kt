package com.sleekydz86.idolglow.ops.application.incident

import org.springframework.stereotype.Component
import tools.jackson.core.JacksonException
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeParseException

data class GrafanaAlert(
    val firing: Boolean,
    val ruleUid: String?,
    val project: String?,
    val alertName: String,
    val fingerprint: String,
    val startsAt: LocalDateTime,
    val endsAt: LocalDateTime?,
)

data class GrafanaAlertReceipt(
    val accepted: Int,
    val ignored: Int,
    val failed: Int,
)

@Component
class GrafanaAlertParser(
    private val objectMapper: ObjectMapper,
) {
    fun parse(body: ByteArray): List<GrafanaAlert> {
        val root =
            try {
                objectMapper.readTree(body)
            } catch (e: JacksonException) {
                throw IllegalArgumentException("경보 본문이 JSON 이 아닙니다.", e)
            }
        val alerts = root.path("alerts")
        require(alerts.isArray) { "경보 본문에 alerts 목록이 없습니다." }
        return alerts.values().map(::alertOf)
    }

    private fun alertOf(node: JsonNode): GrafanaAlert {
        val labels = node.path("labels")
        val fingerprint = text(node, "fingerprint").trim()
        require(fingerprint.isNotEmpty() && fingerprint.length <= FINGERPRINT_MAX) { "경보 지문이 올바르지 않습니다." }
        return GrafanaAlert(
            firing = text(node, "status") == "firing",
            ruleUid = text(labels, "rule_uid").ifBlank { null } ?: ruleUidOf(text(node, "generatorURL")),
            project = text(labels, "project").ifBlank { null },
            alertName = text(labels, "alertname").ifBlank { "unknown" }.take(ALERT_NAME_MAX),
            fingerprint = fingerprint,
            startsAt = timeOf(text(node, "startsAt")) ?: throw IllegalArgumentException("경보 시작 시각이 없습니다."),
            endsAt = timeOf(text(node, "endsAt"))?.takeIf { it.year > 1 },
        )
    }

    private fun text(
        node: JsonNode,
        name: String,
    ): String = node.path(name).takeIf { it.isString }?.asString().orEmpty()

    private fun ruleUidOf(generatorUrl: String): String? = RULE_UID_IN_URL.find(generatorUrl)?.groupValues?.get(1)

    private fun timeOf(raw: String): LocalDateTime? =
        try {
            raw.takeIf { it.isNotBlank() }?.let { OffsetDateTime.parse(it).atZoneSameInstant(SEOUL).toLocalDateTime() }
        } catch (e: DateTimeParseException) {
            throw IllegalArgumentException("경보 시각 형식이 올바르지 않습니다.", e)
        }

    companion object {
        private const val FINGERPRINT_MAX = 64
        private const val ALERT_NAME_MAX = 200
        private val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")
        private val RULE_UID_IN_URL = Regex("/alerting/grafana/([A-Za-z0-9_-]+)/view")
    }
}
