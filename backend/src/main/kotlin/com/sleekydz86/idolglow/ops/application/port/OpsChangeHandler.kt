package com.sleekydz86.idolglow.ops.application.port

interface OpsChangeHandler {
    val type: String

    fun canonicalTarget(target: String): String = target.trim()

    fun lockTarget(target: String) = Unit

    fun auditNote(payload: String): String = ""

    fun validate(
        target: String,
        payload: String,
    )

    fun onRequested(
        target: String,
        payload: String,
        requestId: Long,
    ) = Unit

    fun snapshot(target: String): String

    fun apply(
        target: String,
        payload: String,
    )

    fun revert(
        target: String,
        beforeSnapshot: String,
    )
}
