package com.sleekydz86.idolglow.ops.domain

enum class OpsChangeStatus {
    REQUESTED,
    APPROVED,
    REJECTED,
    APPLIED,
    REVERTED,
    ;

    companion object {
        val OPEN: Set<OpsChangeStatus> = setOf(REQUESTED, APPROVED)
    }
}
