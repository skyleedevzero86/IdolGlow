package com.sleekydz86.idolglow.eventinfo.past.infrastructure

import com.sleekydz86.idolglow.eventinfo.past.application.port.out.KopisPastReadException
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastErrorAnalysis
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastErrorDetail
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastRow
import org.w3c.dom.Element
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler
import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory

class KopisPastResponseParser(
    private val mask: (String) -> String,
) {
    fun rowsOf(xml: String): List<KopisPastRow> {
        val rows = runCatching { rowElementsOf(xml) }.getOrNull() ?: throw KopisPastReadException(unreadable(HTTP_OK))
        val error = rows.firstOrNull { it.text(CODE_TAG) != null } ?: return rows.map { it.toRow() }
        if (error.text(CODE_TAG) == NO_DATA_CODE) return emptyList()
        throw KopisPastReadException(detailOf(HTTP_OK, error) ?: unreadable(HTTP_OK))
    }

    fun errorOf(
        status: Int,
        body: String,
    ): KopisPastErrorDetail =
        runCatching { rootOf(body).children("db").firstNotNullOfOrNull { detailOf(status, it) } }
            .getOrNull() ?: unreadable(status)

    fun unreadable(status: Int): KopisPastErrorDetail =
        KopisPastErrorDetail(KopisPastErrorAnalysis.UNREADABLE, "KOPIS 응답 내용을 분석하지 못했습니다.", status)

    private fun detailOf(
        status: Int,
        error: Element,
    ): KopisPastErrorDetail? {
        val code = error.text(CODE_TAG)?.takeIf(CODE_PATTERN::matches) ?: return null
        val message = KopisPastErrorText.safe(error.text(MESSAGE_TAG).orEmpty(), mask)
        return KopisPastErrorDetail(KopisPastErrorAnalysis.EXTRACTED, message, status, code)
    }

    private fun rowElementsOf(xml: String): List<Element> {
        val root = rootOf(xml)
        val rows = root.children("db")
        val isEmptyList = root.textContent.isBlank() && root.children().isEmpty()
        check(rows.isNotEmpty() || isEmptyList) { "KOPIS 목록에 공연 줄이 없습니다." }
        return rows
    }

    private fun rootOf(xml: String): Element {
        val factory = DocumentBuilderFactory.newInstance()
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        val builder = factory.newDocumentBuilder().apply { setErrorHandler(DefaultHandler()) }
        val root = builder.parse(InputSource(StringReader(xml.trim()))).documentElement
        check(root.tagName == LIST_TAG) { "KOPIS 목록 응답이 아닙니다." }
        return root
    }

    private fun Element.children(tag: String? = null): List<Element> =
        (0 until childNodes.length)
            .mapNotNull { childNodes.item(it) as? Element }
            .filter { tag == null || it.tagName == tag }

    private fun Element.text(tag: String): String? =
        children(tag).firstOrNull()?.textContent?.trim()?.takeIf { it.isNotEmpty() }

    private fun Element.toRow(): KopisPastRow =
        KopisPastRow(
            kopisId = text("mt20id"),
            title = text("prfnm"),
            venue = text("fcltynm"),
            startDate = text("prfpdfrom"),
            endDate = text("prfpdto"),
            genre = text("genrenm"),
            area = text("area"),
        )

    companion object {
        private const val HTTP_OK: Int = 200
        private const val LIST_TAG: String = "dbs"
        private const val CODE_TAG: String = "returncode"
        private const val MESSAGE_TAG: String = "errmsg"
        private const val NO_DATA_CODE: String = "04"
        private val CODE_PATTERN = Regex("\\d{1,4}")
    }
}
