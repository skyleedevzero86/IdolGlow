package com.sleekydz86.idolglow.ops.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.ops.ContentModerationExceptionType
import com.sleekydz86.idolglow.ops.application.port.OpsChangeRequestPort
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper
import java.time.LocalDateTime

@Component
class ContentModerationRules(
    private val opsChangeRequestPort: OpsChangeRequestPort,
    private val objectMapper: ObjectMapper,
) {
    fun payloadOf(
        action: ModerationAction,
        rawReason: String?,
    ): String = objectMapper.writeValueAsString(ModerationPayload(action.name, normalizeReason(rawReason)))

    fun validateProposal(
        type: String,
        target: String,
        payload: String,
        currentBlinded: Boolean,
    ) {
        val order = readOrder(payload)
        requireDifferentState(order, currentBlinded)
        if (opsChangeRequestPort.findOpenForUpdate(type, target).isNotEmpty()) {
            throw CustomException(ContentModerationExceptionType.PENDING_EXISTS)
        }
    }

    fun applicableOrder(
        payload: String,
        currentBlinded: Boolean,
    ): ModerationOrder = readOrder(payload).also { requireDifferentState(it, currentBlinded) }

    fun snapshotOf(
        blinded: Boolean,
        blindReason: String?,
        blindedAt: LocalDateTime?,
    ): String = objectMapper.writeValueAsString(ModerationSnapshot(blinded, blindReason, blindedAt))

    fun revertibleSnapshot(
        beforeSnapshot: String,
        currentBlinded: Boolean?,
    ): ModerationSnapshot {
        val snapshot = readSnapshot(beforeSnapshot)
        if (currentBlinded == null || currentBlinded == snapshot.blinded) {
            throw CustomException(ContentModerationExceptionType.REVERT_CONFLICT)
        }
        return snapshot
    }

    fun targetId(target: String): Long =
        target.trim().toLongOrNull()
            ?: throw IllegalArgumentException("처리 대상은 숫자 ID 입니다. target=$target")

    fun auditNoteOf(payload: String): String = readOrder(payload).let { "action=${it.action} reason=${it.reason}" }

    private fun readOrder(payload: String): ModerationOrder {
        val node =
            runCatching { objectMapper.readTree(payload) }.getOrElse {
                throw IllegalArgumentException("처리 요청 내용을 읽을 수 없습니다.")
            }
        return ModerationOrder(
            action = ModerationAction.parse(node.path("action").asText("")),
            reason = normalizeReason(node.path("reason").asText("")),
        )
    }

    private fun readSnapshot(beforeSnapshot: String): ModerationSnapshot =
        runCatching { objectMapper.readValue(beforeSnapshot, ModerationSnapshot::class.java) }.getOrElse {
            throw IllegalArgumentException("적용 전 상태를 읽을 수 없습니다.")
        }

    private fun requireDifferentState(
        order: ModerationOrder,
        currentBlinded: Boolean,
    ) {
        if (order.action.blindedAfter() == currentBlinded) {
            throw CustomException(ContentModerationExceptionType.ALREADY_IN_STATE)
        }
    }

    companion object {
        const val REASON_MAX_CODE_POINTS: Int = 500

        fun normalizeReason(raw: String?): String {
            val reason = raw.orEmpty().trim()
            val length = reason.codePointCount(0, reason.length)
            if (length < 1 || length > REASON_MAX_CODE_POINTS) {
                throw CustomException(ContentModerationExceptionType.REASON_INVALID)
            }
            return reason
        }
    }
}
