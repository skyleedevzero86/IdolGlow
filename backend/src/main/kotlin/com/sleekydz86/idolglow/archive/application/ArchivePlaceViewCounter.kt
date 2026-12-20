package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.domain.ArchivePlaceVisitor
import com.sleekydz86.idolglow.visit.application.SiteVisitQueryService
import com.sleekydz86.idolglow.global.support.IdolGlowDateTimes
import io.micrometer.core.instrument.Gauge
import io.micrometer.core.instrument.MeterRegistry
import org.springframework.stereotype.Component
import java.time.LocalDate

@Component
class ArchivePlaceViewCounter(
    private val hasher: ArchivePlaceViewHasher,
    private val rateLimiter: ArchivePlaceViewRateLimiter,
    private val txService: ArchivePlaceViewTxService,
    private val siteVisitQueryService: SiteVisitQueryService,
    private val meterRegistry: MeterRegistry,
) {
    init {
        Gauge
            .builder(KEY_READY_METRIC, hasher) { if (it.isReady(LocalDate.now(IdolGlowDateTimes.ZONE))) 1.0 else 0.0 }
            .description("장소 열람 기록 HMAC 키가 있어 열람을 세는 상태면 1, 키가 없어 세지 않으면 0")
            .strongReference(true)
            .register(meterRegistry)
    }

    fun count(
        date: LocalDate,
        placeId: Long,
        locale: String,
        visitor: ArchivePlaceVisitor,
    ): Boolean {
        val outcome = decide(date, placeId, locale, visitor)
        meterRegistry.counter(METRIC, "result", outcome).increment()
        return outcome == COUNTED
    }

    private fun decide(
        date: LocalDate,
        placeId: Long,
        locale: String,
        visitor: ArchivePlaceVisitor,
    ): String {
        val addressToken = hasher.addressToken(date, visitor.address) ?: return KEY_MISSING
        return if (rateLimiter.tryAcquire(addressToken)) recordOnce(date, placeId, locale, visitor) else RATE_LIMITED
    }

    private fun recordOnce(
        date: LocalDate,
        placeId: Long,
        locale: String,
        visitor: ArchivePlaceVisitor,
    ): String {
        val visitorHash = hasher.visitorHash(date, materialOf(visitor), placeId, locale) ?: return KEY_MISSING
        return if (txService.recordOnce(date, visitorHash, placeId, locale)) COUNTED else DUPLICATE
    }

    private fun materialOf(visitor: ArchivePlaceVisitor): String {
        val cookie = visitor.issuedCookieCandidate
        if (cookie != null && siteVisitQueryService.isIssued(cookie)) return "vid:$cookie"
        return "ip:${visitor.address}"
    }

    companion object {
        const val METRIC = "idolglow.archive.place.view"
        const val KEY_READY_METRIC = "idolglow.archive.place.view.key.ready"
        const val COUNTED = "counted"
        const val DUPLICATE = "duplicate"
        const val RATE_LIMITED = "rate_limited"
        const val KEY_MISSING = "key_missing"
    }
}
