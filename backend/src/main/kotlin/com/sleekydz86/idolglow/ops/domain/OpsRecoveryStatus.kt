package com.sleekydz86.idolglow.ops.domain

enum class OpsRecoveryJobStatus {
    PENDING,
    WAITING_DEPENDENCY,
    RUNNING,
    FINISHED,
}

enum class OpsRecoveryItemStatus {
    PENDING,
    PROCESSED,
    SKIPPED,
    FAILED,
    ;

    val done: Boolean get() = this == PROCESSED || this == SKIPPED
}

enum class OpsRecoveryOutcome {
    SUCCEEDED,
    PARTIAL,
    FAILED,
    ;

    companion object {
        fun of(items: Collection<OpsRecoveryItemStatus>): OpsRecoveryOutcome {
            val done = items.count { it.done }
            return when {
                items.isNotEmpty() && done == items.size -> SUCCEEDED
                done > 0 -> PARTIAL
                else -> FAILED
            }
        }
    }
}
