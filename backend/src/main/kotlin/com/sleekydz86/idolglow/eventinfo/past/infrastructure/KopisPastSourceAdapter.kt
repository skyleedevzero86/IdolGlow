package com.sleekydz86.idolglow.eventinfo.past.infrastructure

import com.sleekydz86.idolglow.eventinfo.infrastructure.KopisPerformanceApiClient
import com.sleekydz86.idolglow.eventinfo.past.application.port.out.KopisPastReadException
import com.sleekydz86.idolglow.eventinfo.past.application.port.out.KopisPastSourcePort
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastErrorAnalysis
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastErrorDetail
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastRow
import com.sleekydz86.idolglow.global.config.KopisApiProperties
import java.time.Duration
import java.time.YearMonth
import java.time.format.DateTimeFormatter

class KopisPastSourceAdapter(
    private val kopisPerformanceApiClient: KopisPerformanceApiClient,
    private val parser: KopisPastResponseParser,
    private val mask: (String) -> String,
) : KopisPastSourcePort {
    override fun read(
        month: YearMonth,
        page: Int,
    ): List<KopisPastRow> =
        runCatching { parser.rowsOf(load(month, page)) }
            .getOrElse { error -> throw error as? KopisPastReadException ?: KopisPastReadException(noResponse(error)) }

    private fun load(
        month: YearMonth,
        page: Int,
    ): String =
        kopisPerformanceApiClient.pastPerformanceXml(
            stDate = month.atDay(1).format(DateTimeFormatter.BASIC_ISO_DATE),
            edDate = month.atEndOfMonth().format(DateTimeFormatter.BASIC_ISO_DATE),
            page = page,
        )

    private fun noResponse(error: Throwable): KopisPastErrorDetail {
        val safeMessage = KopisPastErrorText.safe("${error.message}", mask)
        return KopisPastErrorDetail(
            analysis = KopisPastErrorAnalysis.NO_RESPONSE,
            message = KopisPastErrorDetail.cut("${error::class.simpleName} $safeMessage"),
        )
    }

    companion object {
        fun create(
            properties: KopisApiProperties,
            responseTimeout: Duration = KopisPastWebClient.RESPONSE_TIMEOUT,
            mask: (String) -> String,
        ): KopisPastSourceAdapter {
            val parser = KopisPastResponseParser(mask)
            val webClient = KopisPastWebClient.create(parser, responseTimeout)
            return KopisPastSourceAdapter(KopisPerformanceApiClient(webClient, properties), parser, mask)
        }
    }
}
