package com.sleekydz86.idolglow.ops.application

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties(prefix = "app.ops")
data class OpsApprovalProperties(
    val requireSecondApprover: Boolean = true,
)
