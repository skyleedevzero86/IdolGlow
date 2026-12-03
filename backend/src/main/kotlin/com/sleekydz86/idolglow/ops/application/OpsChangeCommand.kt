package com.sleekydz86.idolglow.ops.application

import com.sleekydz86.idolglow.ops.domain.OpsActorKind

data class OpsChangeCommand(
    val type: String,
    val target: String,
    val payload: String,
    val kind: OpsActorKind,
    val agentName: String?,
) {
    fun requestedBy(actorId: Long): String =
        if (kind == OpsActorKind.USER) {
            actorId.toString()
        } else {
            agentName?.trim().orEmpty().also { name ->
                require(name.isNotEmpty()) { "에이전트 이름은 비울 수 없습니다. type=$type" }
            }
        }
}
