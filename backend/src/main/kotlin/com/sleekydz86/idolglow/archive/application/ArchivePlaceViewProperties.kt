package com.sleekydz86.idolglow.archive.application

import org.springframework.boot.context.properties.ConfigurationProperties
import java.time.LocalDate

@ConfigurationProperties(prefix = "app.archive.place-view")
class ArchivePlaceViewProperties {
    var hmacKey: String = ""
    var nextHmacKey: String = ""
    var nextHmacKeyFrom: LocalDate? = null
    var rateLimitPerMinute: Int = DEFAULT_RATE_LIMIT_PER_MINUTE

    companion object {
        const val DEFAULT_RATE_LIMIT_PER_MINUTE: Int = 60
    }
}
