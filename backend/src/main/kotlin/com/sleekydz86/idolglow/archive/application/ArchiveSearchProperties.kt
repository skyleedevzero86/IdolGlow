package com.sleekydz86.idolglow.archive.application

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties(prefix = "app.archive.search")
data class ArchiveSearchProperties(
    val enabled: Boolean = false,
    val baseUrl: String = "http://localhost:9200",
    val index: String = "idolglow-archive",
    val timeoutSeconds: Long = 5,
    val defaultSize: Int = 20,
    val maxSize: Int = 50,
)
