package com.sleekydz86.idolglow.eventinfo.infrastructure

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import com.fasterxml.jackson.annotation.JsonProperty
import com.sleekydz86.idolglow.eventinfo.domain.FestivalEvent
import com.sleekydz86.idolglow.global.config.SeoulSjwApiProperties
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import org.springframework.web.reactive.function.client.WebClient
import org.w3c.dom.Element
import org.xml.sax.InputSource
import tools.jackson.databind.ObjectMapper
import java.io.StringReader
import java.time.Duration
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.xml.parsers.DocumentBuilderFactory

@Component
class SeoulSjwPerformApiClient(
    private val webClient: WebClient,
    private val seoulSjwApiProperties: SeoulSjwApiProperties,
    private val objectMapper: ObjectMapper,
) {
    private val log = LoggerFactory.getLogger(this::class.java)
    private val sjwWebClient: WebClient =
        webClient
            .mutate()
            .codecs { it.defaultCodecs().maxInMemorySize(MAX_RESPONSE_BYTES) }
            .build()

    fun list(
        pageNo: Int,
        numOfRows: Int,
    ): List<FestivalEvent> {
        if (!seoulSjwApiProperties.enabled) return emptyList()
        val key = seoulSjwApiProperties.apiKey.trim()
        if (key.isEmpty()) return emptyList()
        val response = fetchSjwEnvelope(listPath(key, pageNo, numOfRows)) ?: return emptyList()
        val result = response.resultOrNull()
        if (result?.code != null && result.code !in LIST_OK_CODES) {
            log.warn("SJWPerform 제공기관 오류. code={}, message={}", result.code, result.message)
            return emptyList()
        }
        return response.toEvents()
    }

    fun listForBatch(
        pageNo: Int,
        numOfRows: Int,
    ): List<FestivalEvent> {
        if (!seoulSjwApiProperties.enabled) return emptyList()
        val key = seoulSjwApiProperties.apiKey.trim()
        check(key.isNotEmpty()) { "세종문화회관 API 인증키가 비어 있습니다." }
        val response = parseEnvelope(requestBody(listPath(key, pageNo, numOfRows)))
        val result = response.resultOrNull()
        check(result?.code == null || result.code in LIST_OK_CODES) {
            "세종문화회관 API 오류 응답. code=${result?.code}, message=${result?.message}"
        }
        return response.toEvents()
    }

    private fun listPath(
        key: String,
        pageNo: Int,
        numOfRows: Int,
    ): String {
        val size = numOfRows.coerceIn(1, 1000)
        val start = ((pageNo.coerceAtLeast(1) - 1) * size) + 1
        return "/$key/json/SJWPerform/$start/${start + size - 1}"
    }

    fun detail(performIdx: String): FestivalEvent? {
        if (!seoulSjwApiProperties.enabled) return null
        val key = seoulSjwApiProperties.apiKey.trim()
        if (key.isEmpty()) return null
        val path = "/$key/json/SJWPerform/1/1/$performIdx"
        val response = fetchSjwEnvelope(path) ?: return null
        val resultCode = response.resultOrNull()?.code
        if (resultCode != null && resultCode != "INFO-000") {
            return null
        }
        return response.sjwPerform
            ?.rows
            .orEmpty()
            .firstOrNull()
            ?.toDomain()
    }

    fun isEventActiveOnDate(
        event: FestivalEvent,
        yyyymmdd: String,
    ): Boolean {
        val date = parseDate(yyyymmdd) ?: return true
        val start = event.eventStartDate?.let(::parseDate)
        val end = event.eventEndDate?.let(::parseDate)
        return when {
            start != null && end != null -> !date.isBefore(start) && !date.isAfter(end)
            start != null -> !date.isBefore(start)
            end != null -> !date.isAfter(end)
            else -> true
        }
    }

    private fun parseDate(value: String): LocalDate? =
        runCatching {
            LocalDate.parse(value, DateTimeFormatter.BASIC_ISO_DATE)
        }.getOrNull()

    private fun fetchSjwEnvelope(path: String): SjwEnvelope? {
        val raw =
            runCatching { requestBody(path) }.getOrElse {
                val failure = failureMessage(it)
                if (isTimeoutFailure(it)) {
                    log.info("SJWPerform 호출 시간 초과. timeout={}s, cause={}", requestTimeout().seconds, failure)
                } else {
                    log.warn("SJWPerform 호출 실패: {}", failure)
                }
                return null
            }
        return runCatching { parseEnvelope(raw) }.getOrElse {
            log.warn("SJWPerform 응답 파싱 실패: {}", it.message)
            null
        }
    }

    private fun requestBody(path: String): String {
        val uri = seoulSjwApiProperties.baseUrl.trimEnd('/') + path
        val timeout = requestTimeout()
        return sjwWebClient
            .get()
            .uri(uri)
            .retrieve()
            .bodyToMono(String::class.java)
            .timeout(timeout)
            .block(timeout.plusSeconds(1))
            ?: error("세종문화회관 API 응답 본문이 비어 있습니다.")
    }

    private fun requestTimeout(): Duration = Duration.ofSeconds(seoulSjwApiProperties.timeoutSeconds.coerceIn(1, 30))

    private fun parseEnvelope(raw: String): SjwEnvelope {
        val trimmed = raw.trim()
        if (trimmed.startsWith("<")) return parseSjwXmlEnvelope(trimmed)
        return objectMapper.readValue(trimmed, SjwEnvelope::class.java)
    }

    companion object {
        private const val MAX_RESPONSE_BYTES: Int = 4 * 1024 * 1024
        private val LIST_OK_CODES: Set<String> = setOf("INFO-000", "INFO-200")
    }
}

private fun isTimeoutFailure(error: Throwable): Boolean =
    generateSequence(error) { it.cause }
        .any { cause ->
            cause is java.util.concurrent.TimeoutException ||
                cause::class.simpleName?.contains("Timeout", ignoreCase = true) == true
        }

private fun failureMessage(error: Throwable): String {
    val root = generateSequence(error) { it.cause }.last()
    val type = root::class.simpleName ?: root.javaClass.simpleName
    val message = root.message?.trim()?.takeIf { it.isNotEmpty() }
    return if (message == null) type else "$type: $message"
}

private fun parseSjwXmlEnvelope(xml: String): SjwEnvelope {
    val factory = DocumentBuilderFactory.newInstance()
    factory.isNamespaceAware = false
    val doc = factory.newDocumentBuilder().parse(InputSource(StringReader(xml)))
    val root = doc.documentElement
    val performEl = doc.getElementsByTagName("SJWPerform").item(0) as? Element ?: root
    val resultEl =
        firstChildElement(performEl, "RESULT")
            ?: root.takeIf { it.tagName.equals("RESULT", ignoreCase = true) }
    val result =
        resultEl?.let { el ->
            SjwResult(
                code = childText(el, "CODE"),
                message = childText(el, "MESSAGE"),
            )
        }
    val rows = mutableListOf<SjwRow>()
    val rowNodes = performEl.getElementsByTagName("row")
    for (i in 0 until rowNodes.length) {
        val rowEl = rowNodes.item(i) as? Element ?: continue
        rows.add(sjwRowFromXmlElement(rowEl))
    }
    return SjwEnvelope(SjwBody(result = result, rows = rows))
}

private fun firstChildElement(
    parent: Element,
    tag: String,
): Element? {
    for (i in 0 until parent.childNodes.length) {
        val n = parent.childNodes.item(i)
        if (n is Element && n.tagName.equals(tag, ignoreCase = true)) return n
    }
    return null
}

private fun childText(
    parent: Element,
    tag: String,
): String? {
    val el = firstChildElement(parent, tag) ?: return null
    return el.textContent?.trim()?.takeIf { it.isNotEmpty() }
}

private fun sjwRowFromXmlElement(row: Element): SjwRow {
    val map = linkedMapOf<String, String>()
    for (i in 0 until row.childNodes.length) {
        val n = row.childNodes.item(i)
        if (n is Element) {
            val t = n.textContent?.trim().orEmpty()
            if (t.isNotEmpty()) map[n.tagName.uppercase()] = t
        }
    }

    fun t(vararg keys: String): String? {
        for (k in keys) {
            map.entries
                .firstOrNull { it.key.equals(k, ignoreCase = true) }
                ?.value
                ?.let { return it }
        }
        return null
    }
    return SjwRow(
        performIdx = t("PERFORM_IDX"),
        title = t("TITLE"),
        startDate = t("START_DATE"),
        endDate = t("END_DATE"),
        placeList = t("PLACE_LIST"),
        fileUrl = t("FILE_URL"),
        infoUrl = t("INFO_URL"),
        genreName = t("GENRE_NAME"),
        synopsis = t("SYNOPSIS"),
        inquiryPhone = t("INQUIRY_PHONE"),
    )
}

@JsonIgnoreProperties(ignoreUnknown = true)
private data class SjwEnvelope(
    @JsonProperty("SJWPerform")
    val sjwPerform: SjwBody? = null,
    @JsonProperty("RESULT")
    val result: SjwResult? = null,
) {
    fun resultOrNull(): SjwResult? = sjwPerform?.result ?: result

    fun toEvents(): List<FestivalEvent> =
        sjwPerform
            ?.rows
            .orEmpty()
            .mapNotNull { it.toDomain() }
}

@JsonIgnoreProperties(ignoreUnknown = true)
private data class SjwBody(
    @JsonProperty("RESULT")
    val result: SjwResult? = null,
    @JsonProperty("row")
    val rows: List<SjwRow> = emptyList(),
)

@JsonIgnoreProperties(ignoreUnknown = true)
private data class SjwResult(
    @JsonProperty("CODE")
    val code: String? = null,
    @JsonProperty("MESSAGE")
    val message: String? = null,
)

@JsonIgnoreProperties(ignoreUnknown = true)
private data class SjwRow(
    @JsonProperty("PERFORM_IDX")
    val performIdx: String? = null,
    @JsonProperty("TITLE")
    val title: String? = null,
    @JsonProperty("START_DATE")
    val startDate: String? = null,
    @JsonProperty("END_DATE")
    val endDate: String? = null,
    @JsonProperty("PLACE_LIST")
    val placeList: String? = null,
    @JsonProperty("FILE_URL")
    val fileUrl: String? = null,
    @JsonProperty("INFO_URL")
    val infoUrl: String? = null,
    @JsonProperty("GENRE_NAME")
    val genreName: String? = null,
    @JsonProperty("SYNOPSIS")
    val synopsis: String? = null,
    @JsonProperty("INQUIRY_PHONE")
    val inquiryPhone: String? = null,
) {
    fun toDomain(): FestivalEvent? {
        val id = performIdx?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val t = EventSourceText.decodeOrNull(title) ?: return null
        return FestivalEvent(
            contentId = id,
            title = t,
            address = EventSourceText.decodeOrNull(placeList),
            eventStartDate = startDate?.trim()?.takeIf { it.isNotEmpty() },
            eventEndDate = endDate?.trim()?.takeIf { it.isNotEmpty() },
            thumbnailImageUrl = fileUrl?.trim()?.takeIf { it.isNotEmpty() },
            imageUrl = fileUrl?.trim()?.takeIf { it.isNotEmpty() },
            mapX = null,
            mapY = null,
            phone = inquiryPhone?.trim()?.takeIf { it.isNotEmpty() },
            detailUrl = infoUrl?.trim()?.takeIf { it.isNotEmpty() },
            category = genreName?.trim()?.takeIf { it.isNotEmpty() },
            synopsis = synopsis?.trim()?.takeIf { it.isNotEmpty() },
            source = "SEOUL_SJW_PERFORM",
        )
    }
}
