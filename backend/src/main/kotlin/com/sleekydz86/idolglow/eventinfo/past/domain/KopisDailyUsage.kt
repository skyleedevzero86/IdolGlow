package com.sleekydz86.idolglow.eventinfo.past.domain

object KopisDailyUsage {
    const val MAX_CALLS: Int = 300

    fun requireLimit(dailyLimit: Int): Int {
        require(dailyLimit in 1..MAX_CALLS) { "하루 호출 상한은 1 이상 $MAX_CALLS 이하여야 합니다. dailyLimit=$dailyLimit" }
        return dailyLimit
    }
}
