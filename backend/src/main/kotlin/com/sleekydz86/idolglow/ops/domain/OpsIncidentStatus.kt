package com.sleekydz86.idolglow.ops.domain

enum class OpsIncidentStatus {
    OPEN,
    PROPOSED,
    EXECUTING,
    RESOLVED,
}

enum class OpsNoProposalReason {
    LLM_UNAVAILABLE,
    LLM_TIMEOUT,
    INVALID_JSON,
    UNKNOWN_FIELD,
    CAUSE_EMPTY,
    IDS_SIZE,
    IDS_DUPLICATE,
    IDS_NOT_PENDING,
    IDS_IN_PROGRESS,
    NO_PENDING,
}

enum class OpsVerifyResult {
    VERIFIED,
    VERIFY_FAILED,
}
