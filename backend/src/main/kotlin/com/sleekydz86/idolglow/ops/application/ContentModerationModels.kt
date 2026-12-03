package com.sleekydz86.idolglow.ops.application

import java.time.LocalDateTime

enum class ModerationAction {
    BLIND,
    UNBLIND,
    ;

    fun blindedAfter(): Boolean = this == BLIND

    companion object {
        fun parse(raw: String): ModerationAction =
            entries.find { it.name == raw.trim().uppercase() }
                ?: throw IllegalArgumentException("처리는 BLIND 또는 UNBLIND 만 받습니다. action=$raw")
    }
}

data class ModerationOrder(
    val action: ModerationAction,
    val reason: String,
)

data class ModerationPayload(
    val action: String = "",
    val reason: String = "",
)

data class ModerationSnapshot(
    val blinded: Boolean = false,
    val blindReason: String? = null,
    val blindedAt: LocalDateTime? = null,
)
