package com.sleekydz86.idolglow

import com.sleekydz86.idolglow.archive.application.ArchivePlaceViewProperties
import com.sleekydz86.idolglow.archive.application.ArchiveSearchProperties
import com.sleekydz86.idolglow.archive.application.ArchiveStreamProperties
import com.sleekydz86.idolglow.eventinfo.application.EventMachineTitleProperties
import com.sleekydz86.idolglow.eventinfo.application.EventMetaStreamProperties
import com.sleekydz86.idolglow.eventinfo.application.EventSearchProperties
import com.sleekydz86.idolglow.global.config.AppCalendarProperties
import com.sleekydz86.idolglow.global.config.AppMailProperties
import com.sleekydz86.idolglow.global.config.AppPublicUrlProperties
import com.sleekydz86.idolglow.global.config.CultureInfoApiProperties
import com.sleekydz86.idolglow.global.config.ExchangeAirportHubProperties
import com.sleekydz86.idolglow.global.config.GemmaProperties
import com.sleekydz86.idolglow.global.config.IncheonAirportArrivalsCongestionProperties
import com.sleekydz86.idolglow.global.config.IncheonAirportCongestionProperties
import com.sleekydz86.idolglow.global.config.IncheonAirportParkingProperties
import com.sleekydz86.idolglow.global.config.IncheonAirportPassengerForecastProperties
import com.sleekydz86.idolglow.global.config.KmaWeatherProperties
import com.sleekydz86.idolglow.global.config.KopisApiProperties
import com.sleekydz86.idolglow.global.config.KoreaEximExchangeProperties
import com.sleekydz86.idolglow.global.config.MinioStorageProperties
import com.sleekydz86.idolglow.global.config.NaverDirectionsProperties
import com.sleekydz86.idolglow.global.config.PaymentAdminAlertProperties
import com.sleekydz86.idolglow.global.config.SeoulSjwApiProperties
import com.sleekydz86.idolglow.global.config.SpcdeInfoApiProperties
import com.sleekydz86.idolglow.global.config.SubwayProperties
import com.sleekydz86.idolglow.global.config.TossPaymentProperties
import com.sleekydz86.idolglow.global.config.TourApiProperties
import com.sleekydz86.idolglow.global.config.TourKorApiProperties
import com.sleekydz86.idolglow.global.llm.LangfuseProperties
import com.sleekydz86.idolglow.global.llm.LlmGatewayProperties
import com.sleekydz86.idolglow.global.llm.LocalLlmProperties
import com.sleekydz86.idolglow.ops.application.OpsApprovalProperties
import com.sleekydz86.idolglow.platform.auth.config.PlatformAuthProperties
import com.sleekydz86.idolglow.translation.application.TranslationProperties
import com.sleekydz86.idolglow.user.auth.application.KakaoOAuthProperties
import com.sleekydz86.idolglow.user.auth.application.NaverOAuthProperties
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.boot.runApplication
import org.springframework.cache.annotation.EnableCaching

@SpringBootApplication
@EnableCaching
@EnableConfigurationProperties(
    MinioStorageProperties::class,
    KakaoOAuthProperties::class,
    NaverOAuthProperties::class,
    AppPublicUrlProperties::class,
    AppCalendarProperties::class,
    AppMailProperties::class,
    TossPaymentProperties::class,
    PaymentAdminAlertProperties::class,
    GemmaProperties::class,
    LocalLlmProperties::class,
    LlmGatewayProperties::class,
    LangfuseProperties::class,
    TranslationProperties::class,
    PlatformAuthProperties::class,
    TourApiProperties::class,
    TourKorApiProperties::class,
    SeoulSjwApiProperties::class,
    SpcdeInfoApiProperties::class,
    CultureInfoApiProperties::class,
    KmaWeatherProperties::class,
    KoreaEximExchangeProperties::class,
    KopisApiProperties::class,
    EventMetaStreamProperties::class,
    ArchiveStreamProperties::class,
    ArchiveSearchProperties::class,
    ArchivePlaceViewProperties::class,
    EventSearchProperties::class,
    EventMachineTitleProperties::class,
    NaverDirectionsProperties::class,
    ExchangeAirportHubProperties::class,
    SubwayProperties::class,
    IncheonAirportCongestionProperties::class,
    IncheonAirportArrivalsCongestionProperties::class,
    IncheonAirportPassengerForecastProperties::class,
    IncheonAirportParkingProperties::class,
    OpsApprovalProperties::class,
)
class BackendApplication

fun main(args: Array<String>) {
    runApplication<BackendApplication>(*args)
}
