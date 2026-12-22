package com.sleekydz86.idolglow.ops.application.recovery

import com.sleekydz86.idolglow.archive.application.port.out.ArchiveDeadLetterPort
import com.sleekydz86.idolglow.ops.application.incident.OpsProposalParser
import com.sleekydz86.idolglow.ops.application.port.OpsIncidentPort
import com.sleekydz86.idolglow.ops.application.port.OpsRecoveryJobPort
import com.sleekydz86.idolglow.ops.domain.OpsNoProposalReason
import org.springframework.stereotype.Component
import tools.jackson.core.JacksonException
import tools.jackson.databind.ObjectMapper

data class DeadLetterReprocessPayload(
    val deadLetterIds: List<Long> = emptyList(),
)

@Component
class DeadLetterProposalRules(
    private val archiveDeadLetterPort: ArchiveDeadLetterPort,
    private val opsIncidentPort: OpsIncidentPort,
    private val opsRecoveryJobPort: OpsRecoveryJobPort,
    private val parser: OpsProposalParser,
    private val objectMapper: ObjectMapper,
) {
    fun incidentIdOf(target: String): Long =
        target
            .trim()
            .removePrefix(TARGET_PREFIX)
            .toLongOrNull()
            ?.takeIf { target.trim().startsWith(TARGET_PREFIX) && it > 0 }
            ?: throw IllegalArgumentException("복구 대상은 incident:번호 형식이어야 합니다. target=$target")

    fun targetOf(incidentId: Long): String = "$TARGET_PREFIX$incidentId"

    fun payloadOf(deadLetterIds: List<Long>): String =
        objectMapper.writeValueAsString(DeadLetterReprocessPayload(deadLetterIds))

    fun idsOf(payload: String): List<Long> =
        try {
            objectMapper.readValue(payload, DeadLetterReprocessPayload::class.java).deadLetterIds
        } catch (e: JacksonException) {
            throw IllegalArgumentException("복구 요청 내용이 올바르지 않습니다.", e)
        }

    fun problemOf(
        incidentId: Long,
        ids: List<Long>,
    ): OpsNoProposalReason? = parser.idsProblem(ids, pendingAmong(ids), activeIdsExcept(incidentId))

    fun activeIdsExcept(incidentId: Long): Set<Long> =
        opsIncidentPort
            .findActive()
            .filter { it.id != incidentId }
            .flatMap { it.proposedIds() }
            .toSet() + opsRecoveryJobPort.activeDeadLetterIds()

    private fun pendingAmong(ids: List<Long>): Set<Long> =
        ids.mapNotNull { archiveDeadLetterPort.findById(it) }.filter { !it.isReprocessed() }.map { it.id }.toSet()

    companion object {
        const val TYPE: String = "ARCHIVE_DEAD_LETTER_REPROCESS"
        private const val TARGET_PREFIX = "incident:"
    }
}
