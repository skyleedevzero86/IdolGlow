package com.sleekydz86.idolglow.eventinfo.infrastructure

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import com.sleekydz86.idolglow.eventinfo.application.port.out.FestivalEventExternalQueryPort
import com.sleekydz86.idolglow.eventinfo.application.port.out.TourLocaleCallFailedException
import com.sleekydz86.idolglow.eventinfo.domain.CodeEntry
import com.sleekydz86.idolglow.eventinfo.domain.EventLocale
import com.sleekydz86.idolglow.eventinfo.domain.FestivalCommonDetail
import com.sleekydz86.idolglow.eventinfo.domain.FestivalEvent
import com.sleekydz86.idolglow.eventinfo.domain.FestivalImage
import com.sleekydz86.idolglow.eventinfo.domain.TourNearbyPlace
import com.sleekydz86.idolglow.global.config.TourApiProperties
import com.sleekydz86.idolglow.global.config.TourKorApiProperties
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatusCode
import org.springframework.stereotype.Component
import org.springframework.web.reactive.function.client.WebClient
import org.springframework.web.util.UriUtils
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.net.URI
import java.nio.charset.StandardCharsets

@Component
class TourFestivalApiClient(
    private val webClient: WebClient,
    private val objectMapper: ObjectMapper,
    private val tourKorApiProperties: TourKorApiProperties,
    private val tourApiProperties: TourApiProperties,
) : FestivalEventExternalQueryPort {
    private val log = LoggerFactory.getLogger(this::class.java)
    private val requestedServiceLocale = ThreadLocal<String>()
    private val failedCallsOnThread = ThreadLocal<Int>()

    override fun searchFestival(
        eventStartDate: String,
        eventEndDate: String,
        pageNo: Int,
        numOfRows: Int,
    ): List<FestivalEvent> {
        val encodedKey = resolveEncodedServiceKey(serviceKeyForRequest())
        if (encodedKey.isEmpty()) {
            log.warn("한국관광공사(TourKor) API 서비스키가 비어 있습니다.")
            markFailedCall()
            return emptyList()
        }
        return fetchList<FestivalItem>(
            endpoint = "searchFestival2",
            encodedServiceKey = encodedKey,
            params =
                mapOf(
                    "arrange" to "Q",
                    "eventStartDate" to eventStartDate,
                    "eventEndDate" to eventEndDate,
                    "pageNo" to pageNo.toString(),
                    "numOfRows" to numOfRows.toString(),
                ),
        ).mapNotNull { it.toDomain() }
    }

    fun searchFestivalInLocale(
        locale: String,
        eventStartDate: String,
        eventEndDate: String,
        pageNo: Int,
        numOfRows: Int,
    ): List<FestivalEvent> {
        val previous = requestedServiceLocale.get()
        val previousFailures = failedCallsOnThread.get()
        requestedServiceLocale.set(EventLocale.normalize(locale))
        failedCallsOnThread.set(0)
        try {
            val events = searchFestival(eventStartDate, eventEndDate, pageNo, numOfRows)
            if (failedCallsOnThread.get() != 0) {
                throw TourLocaleCallFailedException("관광 다국어 API 호출이 실패했습니다. locale=$locale pageNo=$pageNo")
            }
            return events
        } finally {
            if (previous == null) requestedServiceLocale.remove() else requestedServiceLocale.set(previous)
            if (previousFailures == null) failedCallsOnThread.remove() else failedCallsOnThread.set(previousFailures)
        }
    }

    private fun markFailedCall() {
        failedCallsOnThread.get()?.let { failedCallsOnThread.set(it + 1) }
    }

    override fun detailCommon(contentId: String): FestivalCommonDetail? {
        val encodedKey = resolveEncodedServiceKey(serviceKeyForRequest())
        if (encodedKey.isEmpty()) return null
        return fetchList<DetailCommonItem>(
            endpoint = "detailCommon2",
            encodedServiceKey = encodedKey,
            params =
                mapOf(
                    "contentId" to contentId,
                    "pageNo" to "1",
                    "numOfRows" to "10",
                ),
        ).firstOrNull()?.toDomain()
    }

    override fun detailImage(
        contentId: String,
        imageYn: String,
    ): List<FestivalImage> {
        val encodedKey = resolveEncodedServiceKey(serviceKeyForRequest())
        if (encodedKey.isEmpty()) return emptyList()
        return fetchList<DetailImageItem>(
            endpoint = "detailImage2",
            encodedServiceKey = encodedKey,
            params =
                mapOf(
                    "contentId" to contentId,
                    "imageYN" to imageYn,
                    "pageNo" to "1",
                    "numOfRows" to "30",
                ),
        ).mapNotNull { it.toDomain() }
    }

    override fun searchKeyword(
        keyword: String,
        pageNo: Int,
        numOfRows: Int,
        lDongRegnCd: String?,
        lDongSignguCd: String?,
        lclsSystm1: String?,
        lclsSystm2: String?,
        lclsSystm3: String?,
    ): List<FestivalEvent> {
        val encodedKey = resolveEncodedServiceKey(serviceKeyForRequest())
        if (encodedKey.isEmpty()) return emptyList()
        return fetchList<FestivalItem>(
            endpoint = "searchKeyword2",
            encodedServiceKey = encodedKey,
            params =
                buildMap {
                    put("arrange", "Q")
                    put("keyword", keyword)
                    put("pageNo", pageNo.toString())
                    put("numOfRows", numOfRows.toString())
                    lDongRegnCd?.let { put("lDongRegnCd", it) }
                    lDongSignguCd?.let { put("lDongSignguCd", it) }
                    lclsSystm1?.let { put("lclsSystm1", it) }
                    lclsSystm2?.let { put("lclsSystm2", it) }
                    lclsSystm3?.let { put("lclsSystm3", it) }
                },
        ).mapNotNull { it.toDomain() }
    }

    override fun areaBasedList(
        pageNo: Int,
        numOfRows: Int,
        lDongRegnCd: String?,
        lDongSignguCd: String?,
        lclsSystm1: String?,
        lclsSystm2: String?,
        lclsSystm3: String?,
    ): List<FestivalEvent> {
        val encodedKey = resolveEncodedServiceKey(serviceKeyForRequest())
        if (encodedKey.isEmpty()) return emptyList()
        return fetchList<FestivalItem>(
            endpoint = "areaBasedList2",
            encodedServiceKey = encodedKey,
            params =
                buildMap {
                    put("arrange", "Q")
                    put("pageNo", pageNo.toString())
                    put("numOfRows", numOfRows.toString())
                    lDongRegnCd?.let { put("lDongRegnCd", it) }
                    lDongSignguCd?.let { put("lDongSignguCd", it) }
                    lclsSystm1?.let { put("lclsSystm1", it) }
                    lclsSystm2?.let { put("lclsSystm2", it) }
                    lclsSystm3?.let { put("lclsSystm3", it) }
                },
        ).mapNotNull { it.toDomain() }
    }

    fun locationBasedList(
        mapX: Double,
        mapY: Double,
        radiusMeters: Int,
        numOfRows: Int,
    ): List<TourNearbyPlace> {
        val encodedKey = resolveEncodedServiceKey(serviceKeyForRequest())
        if (encodedKey.isEmpty()) return emptyList()
        return fetchList<NearbyItem>(
            endpoint = "locationBasedList2",
            encodedServiceKey = encodedKey,
            params =
                mapOf(
                    "mapX" to mapX.toString(),
                    "mapY" to mapY.toString(),
                    "radius" to radiusMeters.toString(),
                    "arrange" to "E",
                    "pageNo" to "1",
                    "numOfRows" to numOfRows.toString(),
                ),
        ).mapNotNull { it.toDomain() }
    }

    override fun lDongCodes(
        lDongRegnCd: String?,
        lDongListYn: String,
    ): List<CodeEntry> {
        val encodedKey = resolveEncodedServiceKey(serviceKeyForRequest())
        if (encodedKey.isEmpty()) return emptyList()
        val parentRegnCd = lDongRegnCd?.trim()?.takeIf { it.isNotEmpty() }
        return fetchList<CodeItem>(
            endpoint = "ldongCode2",
            encodedServiceKey = encodedKey,
            params =
                buildMap {
                    put("lDongListYn", lDongListYn)
                    put("pageNo", "1")
                    put("numOfRows", "1000")
                    parentRegnCd?.let { put("lDongRegnCd", it) }
                },
        ).map { it.toDomain(parentRegnCd = parentRegnCd) }
    }

    override fun lclsCodes(
        lclsSystm1: String?,
        lclsSystm2: String?,
        lclsSystm3: String?,
        lclsSystmListYn: String,
    ): List<CodeEntry> {
        val encodedKey = resolveEncodedServiceKey(serviceKeyForRequest())
        if (encodedKey.isEmpty()) return emptyList()
        return fetchList<CodeItem>(
            endpoint = "lclsSystmCode2",
            encodedServiceKey = encodedKey,
            params =
                buildMap {
                    put("lclsSystmListYn", lclsSystmListYn)
                    put("pageNo", "1")
                    put("numOfRows", "1000")
                    lclsSystm1?.let { put("lclsSystm1", it) }
                    lclsSystm2?.let { put("lclsSystm2", it) }
                    lclsSystm3?.let { put("lclsSystm3", it) }
                },
        ).map { it.toDomain() }
    }

    private inline fun <reified T> fetchList(
        endpoint: String,
        encodedServiceKey: String,
        params: Map<String, String>,
    ): List<T> {
        val response = requestRaw(endpoint, encodedServiceKey, params)
        if (!response.statusCode.is2xxSuccessful) {
            log.warn(
                "관광(축제) API HTTP 오류. endpoint={}, status={}, body={}",
                endpoint,
                response.statusCode.value(),
                response.body.take(300),
            )
            markFailedCall()
            return emptyList()
        }
        if (response.body.contains("<OpenAPI_ServiceResponse>", ignoreCase = true)) {
            log.warn("관광(축제) API XML 오류 응답. endpoint={}, body={}", endpoint, response.body.take(300))
            markFailedCall()
            return emptyList()
        }
        val root =
            runCatching {
                objectMapper.readTree(response.body)
            }.getOrElse { e ->
                log.warn("관광(축제) API 파싱 실패. endpoint={}, message={}", endpoint, e.message)
                markFailedCall()
                return emptyList()
            }
        val responseNode = root.path("response")
        val headerNode = responseNode.path("header")
        val resultCode = headerNode.path("resultCode").asText("")
        if (resultCode != "0000") {
            log.warn(
                "관광(축제) API 제공기관 오류. endpoint={}, resultCode={}, resultMsg={}",
                endpoint,
                resultCode,
                headerNode.path("resultMsg").asText(""),
            )
            markFailedCall()
            return emptyList()
        }
        return extractItemNodes(responseNode.path("body").path("items")).mapNotNull {
            runCatching { objectMapper.convertValue(it, T::class.java) }.getOrNull()
        }
    }

    private fun extractItemNodes(itemsNode: JsonNode): List<JsonNode> {
        if (itemsNode.isMissingNode || itemsNode.isNull || itemsNode.isTextual) return emptyList()
        val itemNode = itemsNode.path("item")
        if (itemNode.isMissingNode || itemNode.isNull || itemNode.isTextual) return emptyList()
        return if (itemNode.isArray) itemNode.toList() else listOf(itemNode)
    }

    private fun requestRaw(
        endpoint: String,
        encodedServiceKey: String,
        params: Map<String, String>,
    ): RawFestivalResponse {
        val requestUri =
            URI.create(
                buildUri(endpoint, encodedServiceKey, params),
            )
        return runCatching {
            webClient
                .get()
                .uri(requestUri)
                .exchangeToMono { clientResponse ->
                    clientResponse
                        .bodyToMono(String::class.java)
                        .defaultIfEmpty("")
                        .map { body -> RawFestivalResponse(clientResponse.statusCode(), body) }
                }.block()
                ?: RawFestivalResponse(HttpStatusCode.valueOf(502), "")
        }.getOrElse { e ->
            log.warn("관광 축제 API 호출 실패. endpoint={}, error={}", endpoint, e.javaClass.simpleName)
            RawFestivalResponse(HttpStatusCode.valueOf(502), "")
        }
    }

    private fun buildUri(
        endpoint: String,
        encodedServiceKey: String,
        params: Map<String, String>,
    ): String {
        val encodedMobileOs = UriUtils.encodeQueryParam(tourKorApiProperties.mobileOs, StandardCharsets.UTF_8)
        val encodedMobileApp = UriUtils.encodeQueryParam(tourKorApiProperties.mobileApp, StandardCharsets.UTF_8)
        val query =
            params.entries.joinToString("&") { (k, v) ->
                "$k=${UriUtils.encodeQueryParam(v, StandardCharsets.UTF_8)}"
            }
        val baseUrl = requestedServiceLocale.get()?.let(::localizedServiceBaseUrl) ?: koreanServiceBaseUrl()
        return "$baseUrl/$endpoint" +
            "?serviceKey=$encodedServiceKey" +
            "&MobileOS=$encodedMobileOs" +
            "&MobileApp=$encodedMobileApp" +
            "&_type=json" +
            if (query.isBlank()) "" else "&$query"
    }

    private fun localizedServiceBaseUrl(locale: String): String {
        val service =
            when (locale) {
                "en" -> "EngService2"
                "ja" -> "JpnService2"
                "zh" -> "ChsService2"
                else -> KOREAN_SERVICE
            }
        val korean = koreanServiceBaseUrl()
        val localized = SERVICE_SUFFIX.replace(korean, "/$service")
        if (localized == korean && service != KOREAN_SERVICE) {
            log.warn("관광 다국어 주소로 바꾸지 못했습니다. locale={}", locale)
        }
        return localized
    }

    private fun koreanServiceBaseUrl(): String =
        tourKorApiProperties.baseUrl
            .trimEnd('/')
            .replace("/EngService2", "/KorService2")

    companion object {
        private const val KOREAN_SERVICE = "KorService2"
        private val LANGUAGE_KEY_LOCALES = setOf("ja", "zh")
        private val SERVICE_SUFFIX = Regex("/(?:Kor|Eng|Jpn|Chs|Cht)Service2$")
    }

    private fun serviceKeyForRequest(): String {
        val usesLanguageKey = requestedServiceLocale.get() in LANGUAGE_KEY_LOCALES
        val languageKey = tourApiProperties.serviceKey
        return if (usesLanguageKey && languageKey.isNotBlank()) languageKey else tourKorApiProperties.serviceKey
    }

    private fun resolveEncodedServiceKey(rawServiceKey: String): String {
        val trimmed = rawServiceKey.trim().removePrefix("TOUR_API_SERVICE_KEY=").removePrefix("serviceKey=")
        if (trimmed.isEmpty()) return ""
        return if (trimmed.contains('%')) trimmed else UriUtils.encodeQueryParam(trimmed, StandardCharsets.UTF_8)
    }
}

private data class RawFestivalResponse(
    val statusCode: HttpStatusCode,
    val body: String,
)

private val HREF_ATTR_REGEX = Regex("""href\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
private val HTML_TAG_REGEX = Regex("<[^>]+>")

private fun cleanTourHomepage(raw: String?): String? {
    val source = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val href = HREF_ATTR_REGEX.find(source)?.groupValues?.getOrNull(1)
    val candidate = href ?: cleanTourHtmlText(source)
    return decodeBasicHtmlEntities(candidate)
        ?.trim()
        ?.takeIf { it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true) }
}

private fun cleanTourHtmlText(raw: String?): String? {
    val source = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return decodeBasicHtmlEntities(source.replace(HTML_TAG_REGEX, " "))
        ?.replace(Regex("\\s+"), " ")
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
}

private fun decodeBasicHtmlEntities(raw: String?): String? =
    raw
        ?.replace("&amp;", "&")
        ?.replace("&lt;", "<")
        ?.replace("&gt;", ">")
        ?.replace("&quot;", "\"")
        ?.replace("&#39;", "'")

@JsonIgnoreProperties(ignoreUnknown = true)
private data class NearbyItem(
    val contenttypeid: String? = null,
    val title: String? = null,
    val dist: String? = null,
) {
    fun toDomain(): TourNearbyPlace? {
        val type = contenttypeid?.trim()?.takeIf { it.isNotEmpty() }
        val name = title?.trim()?.takeIf { it.isNotEmpty() }
        val meters = dist?.toDoubleOrNull()?.toInt()
        if (type == null || name == null || meters == null) return null
        return TourNearbyPlace(contentTypeId = type, title = name, distanceMeters = meters)
    }
}

@JsonIgnoreProperties(ignoreUnknown = true)
private data class FestivalItem(
    val contentid: String? = null,
    val title: String? = null,
    val addr1: String? = null,
    val eventstartdate: String? = null,
    val eventenddate: String? = null,
    val firstimage2: String? = null,
    val firstimage: String? = null,
    val mapx: String? = null,
    val mapy: String? = null,
    val tel: String? = null,
) {
    fun toDomain(): FestivalEvent? {
        val id = contentid?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val t = title?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return FestivalEvent(
            contentId = id,
            title = t,
            address = addr1?.trim()?.takeIf { it.isNotEmpty() },
            eventStartDate = eventstartdate?.trim()?.takeIf { it.isNotEmpty() },
            eventEndDate = eventenddate?.trim()?.takeIf { it.isNotEmpty() },
            thumbnailImageUrl = firstimage2?.trim()?.takeIf { it.isNotEmpty() },
            imageUrl = firstimage?.trim()?.takeIf { it.isNotEmpty() },
            mapX = mapx?.toDoubleOrNull(),
            mapY = mapy?.toDoubleOrNull(),
            phone = tel?.trim()?.takeIf { it.isNotEmpty() },
        )
    }
}

@JsonIgnoreProperties(ignoreUnknown = true)
private data class DetailCommonItem(
    val contentid: String? = null,
    val contenttypeid: String? = null,
    val title: String? = null,
    val homepage: String? = null,
    val overview: String? = null,
    val addr1: String? = null,
    val addr2: String? = null,
    val mapx: String? = null,
    val mapy: String? = null,
    val tel: String? = null,
    val firstimage: String? = null,
    val firstimage2: String? = null,
) {
    fun toDomain(): FestivalCommonDetail? {
        val id = contentid?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return FestivalCommonDetail(
            contentId = id,
            contentTypeId = contenttypeid?.trim()?.takeIf { it.isNotEmpty() },
            title = title?.trim()?.takeIf { it.isNotEmpty() },
            homepage = cleanTourHomepage(homepage),
            overview = cleanTourHtmlText(overview),
            address = addr1?.trim()?.takeIf { it.isNotEmpty() },
            addressDetail = addr2?.trim()?.takeIf { it.isNotEmpty() },
            mapX = mapx?.toDoubleOrNull(),
            mapY = mapy?.toDoubleOrNull(),
            tel = tel?.trim()?.takeIf { it.isNotEmpty() },
            firstImage = firstimage?.trim()?.takeIf { it.isNotEmpty() },
            firstImage2 = firstimage2?.trim()?.takeIf { it.isNotEmpty() },
        )
    }
}

@JsonIgnoreProperties(ignoreUnknown = true)
private data class DetailImageItem(
    val contentid: String? = null,
    val imgname: String? = null,
    val originimgurl: String? = null,
    val smallimageurl: String? = null,
    val cpyrhtDivCd: String? = null,
    val serialnum: String? = null,
) {
    fun toDomain(): FestivalImage? {
        val id = contentid?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return FestivalImage(
            contentId = id,
            imageName = imgname?.trim()?.takeIf { it.isNotEmpty() },
            originImageUrl = originimgurl?.trim()?.takeIf { it.isNotEmpty() },
            smallImageUrl = smallimageurl?.trim()?.takeIf { it.isNotEmpty() },
            copyrightType = cpyrhtDivCd?.trim()?.takeIf { it.isNotEmpty() },
            serialNum = serialnum?.trim()?.takeIf { it.isNotEmpty() },
        )
    }
}

@JsonIgnoreProperties(ignoreUnknown = true)
private data class CodeItem(
    val code: String? = null,
    val name: String? = null,
    val rnum: Int? = null,
    val lDongRegnCd: String? = null,
    val lDongRegnNm: String? = null,
    val lDongSignguCd: String? = null,
    val lDongSignguNm: String? = null,
    val lclsSystm1Cd: String? = null,
    val lclsSystm1Nm: String? = null,
    val lclsSystm2Cd: String? = null,
    val lclsSystm2Nm: String? = null,
    val lclsSystm3Cd: String? = null,
    val lclsSystm3Nm: String? = null,
) {
    fun toDomain(parentRegnCd: String? = null): CodeEntry {
        val noLcls =
            lclsSystm1Cd.isNullOrBlank() &&
                lclsSystm2Cd.isNullOrBlank() &&
                lclsSystm3Cd.isNullOrBlank()
        val rawRegn = lDongRegnCd?.trim()?.takeIf { it.isNotEmpty() }
        val rawSigngu = lDongSignguCd?.trim()?.takeIf { it.isNotEmpty() }
        val trimmedCode = code?.trim()?.takeIf { it.isNotEmpty() }
        val regnFromCode =
            parentRegnCd == null &&
                rawRegn == null &&
                rawSigngu == null &&
                noLcls &&
                trimmedCode != null
        val effectiveRegnCd = rawRegn ?: parentRegnCd ?: if (regnFromCode) trimmedCode else null
        val effectiveRegnNm =
            lDongRegnNm?.trim()?.takeIf { it.isNotEmpty() }
                ?: if (regnFromCode) name?.trim()?.takeIf { it.isNotEmpty() } else null
        val effectiveSignguCd =
            rawSigngu
                ?: if (
                    noLcls &&
                    effectiveRegnCd != null &&
                    trimmedCode != null &&
                    trimmedCode != effectiveRegnCd
                ) {
                    trimmedCode
                } else {
                    null
                }
        val effectiveSignguNm =
            lDongSignguNm?.trim()?.takeIf { it.isNotEmpty() }
                ?: if (effectiveSignguCd != null &&
                    rawSigngu == null
                ) {
                    name?.trim()?.takeIf { it.isNotEmpty() }
                } else {
                    null
                }
        return CodeEntry(
            code = code,
            name = name,
            rnum = rnum,
            lDongRegnCd = effectiveRegnCd,
            lDongRegnNm = effectiveRegnNm,
            lDongSignguCd = effectiveSignguCd,
            lDongSignguNm = effectiveSignguNm,
            lclsSystm1Cd = lclsSystm1Cd,
            lclsSystm1Nm = lclsSystm1Nm,
            lclsSystm2Cd = lclsSystm2Cd,
            lclsSystm2Nm = lclsSystm2Nm,
            lclsSystm3Cd = lclsSystm3Cd,
            lclsSystm3Nm = lclsSystm3Nm,
        )
    }
}
