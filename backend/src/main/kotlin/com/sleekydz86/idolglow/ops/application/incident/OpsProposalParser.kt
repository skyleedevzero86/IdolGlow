package com.sleekydz86.idolglow.ops.application.incident

import com.sleekydz86.idolglow.ops.domain.OpsIncident
import com.sleekydz86.idolglow.ops.domain.OpsNoProposalReason
import org.springframework.stereotype.Component
import tools.jackson.core.JacksonException
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

sealed interface ProposalDecision {
    val cause: String?

    data class Proposal(
        override val cause: String,
        val deadLetterIds: List<Long>,
    ) : ProposalDecision

    data class Rejected(
        val reason: OpsNoProposalReason,
        override val cause: String? = null,
    ) : ProposalDecision
}

@Component
class OpsProposalParser(
    private val objectMapper: ObjectMapper,
) {
    @Suppress("ReturnCount")
    fun parse(
        text: String,
        pendingIds: Set<Long>,
        activeIds: Set<Long>,
    ): ProposalDecision {
        val root = readObject(text) ?: return ProposalDecision.Rejected(OpsNoProposalReason.INVALID_JSON)
        if (root.propertyNames().toSet() != FIELDS) return ProposalDecision.Rejected(OpsNoProposalReason.UNKNOWN_FIELD)
        val cause = causeOf(root.path("cause")) ?: return ProposalDecision.Rejected(OpsNoProposalReason.CAUSE_EMPTY)
        val ids =
            idsOf(root.path("deadLetterIds"))
                ?: return ProposalDecision.Rejected(OpsNoProposalReason.INVALID_JSON, cause)
        val reason = idsProblem(ids, pendingIds, activeIds)
        return if (reason == null) ProposalDecision.Proposal(cause, ids) else ProposalDecision.Rejected(reason, cause)
    }

    fun idsProblem(
        ids: List<Long>,
        pendingIds: Set<Long>,
        activeIds: Set<Long>,
    ): OpsNoProposalReason? =
        when {
            ids.size !in 1..MAX_IDS -> OpsNoProposalReason.IDS_SIZE
            ids.toSet().size != ids.size -> OpsNoProposalReason.IDS_DUPLICATE
            !pendingIds.containsAll(ids) -> OpsNoProposalReason.IDS_NOT_PENDING
            ids.any { it in activeIds } -> OpsNoProposalReason.IDS_IN_PROGRESS
            else -> null
        }

    @Suppress("SwallowedException")
    private fun readObject(text: String): JsonNode? =
        try {
            objectMapper.readTree(text).takeIf { it.isObject }
        } catch (e: JacksonException) {
            null
        }

    @Suppress("ReturnCount")
    private fun causeOf(node: JsonNode): String? {
        val trimmed = node.takeIf { it.isString }?.asString()?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val max = OpsIncident.CAUSE_MAX
        if (trimmed.codePointCount(0, trimmed.length) <= max) return trimmed
        return trimmed.substring(0, trimmed.offsetByCodePoints(0, max))
    }

    private fun idsOf(node: JsonNode): List<Long>? {
        if (!node.isArray) return null
        val values = node.values().toList()
        return values.takeIf { all -> all.all { it.isIntegralNumber && it.canConvertToLong() } }?.map { it.longValue() }
    }

    companion object {
        const val MAX_IDS: Int = 10
        private val FIELDS: Set<String> = setOf("cause", "deadLetterIds")
    }
}
