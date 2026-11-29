package com.sleekydz86.idolglow.eventinfo.adapter.graphql

import com.sleekydz86.idolglow.eventinfo.adapter.FestivalFeed
import com.sleekydz86.idolglow.eventinfo.adapter.web.dto.FestivalEventResponse
import com.sleekydz86.idolglow.eventinfo.domain.EventLocale
import org.springframework.graphql.data.method.annotation.Argument
import org.springframework.graphql.data.method.annotation.QueryMapping
import org.springframework.stereotype.Controller

@Controller
class EventInfoGraphQlController(
    private val festivalFeed: FestivalFeed,
) {
    @QueryMapping
    fun eventInfoFestivals(
        @Argument date: String?,
        @Argument pageNo: Int?,
        @Argument numOfRows: Int?,
        @Argument lang: String?,
    ): List<FestivalEventResponse> =
        festivalFeed.festivals(
            date = date,
            pageNo = (pageNo ?: DEFAULT_PAGE).coerceAtLeast(DEFAULT_PAGE),
            numOfRows = (numOfRows ?: DEFAULT_ROWS).coerceIn(1, MAX_ROWS),
            requestedLocale = lang?.takeIf { it.isNotBlank() }?.let { EventLocale.requested(it, null) },
        )

    private companion object {
        const val DEFAULT_PAGE = 1
        const val DEFAULT_ROWS = 20
        const val MAX_ROWS = 50
    }
}
