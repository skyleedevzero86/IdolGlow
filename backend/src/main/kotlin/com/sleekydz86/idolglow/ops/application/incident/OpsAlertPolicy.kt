package com.sleekydz86.idolglow.ops.application.incident

object OpsAlertPolicy {
    const val PROJECT: String = "idolglow"
    const val DEAD_LETTER_RULE_UID: String = "idolglow-dead-letter-pending"
    private val ALLOWED_RULES: Set<String> = setOf(DEAD_LETTER_RULE_UID)

    fun accepts(alert: GrafanaAlert): Boolean = alert.project == PROJECT && alert.ruleUid in ALLOWED_RULES
}
