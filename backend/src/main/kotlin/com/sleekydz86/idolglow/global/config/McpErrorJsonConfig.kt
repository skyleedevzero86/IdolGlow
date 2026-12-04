package com.sleekydz86.idolglow.global.config

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import io.modelcontextprotocol.spec.McpError
import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@JsonIgnoreProperties("stackTrace", "cause", "suppressed", "localizedMessage")
private abstract class McpErrorResponseMixin

@Configuration
class McpErrorJsonConfig {
    @Bean
    fun mcpErrorResponseCustomizer(): JsonMapperBuilderCustomizer =
        JsonMapperBuilderCustomizer { builder ->
            builder.addMixIn(McpError::class.java, McpErrorResponseMixin::class.java)
        }
}
