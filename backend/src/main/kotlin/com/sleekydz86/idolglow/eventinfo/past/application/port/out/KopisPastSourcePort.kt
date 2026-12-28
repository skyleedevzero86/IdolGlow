package com.sleekydz86.idolglow.eventinfo.past.application.port.out

import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastRow
import java.time.YearMonth

interface KopisPastSourcePort {
    fun read(
        month: YearMonth,
        page: Int,
    ): List<KopisPastRow>
}
