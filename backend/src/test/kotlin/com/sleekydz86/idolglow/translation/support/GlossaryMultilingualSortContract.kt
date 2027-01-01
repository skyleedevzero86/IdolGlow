package com.sleekydz86.idolglow.translation.support

import com.sleekydz86.idolglow.translation.application.port.out.GlossaryQuery
import com.sleekydz86.idolglow.translation.application.port.out.GlossarySort
import com.sleekydz86.idolglow.translation.application.port.out.TranslationGlossaryPort
import com.sleekydz86.idolglow.translation.domain.TranslationGlossaryTerm
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.context.ApplicationContext
import org.springframework.jdbc.core.JdbcTemplate

interface GlossaryMultilingualSortContract {
    val context: ApplicationContext

    private val port: TranslationGlossaryPort get() = context.getBean(TranslationGlossaryPort::class.java)

    @BeforeEach
    fun seedTerms() {
        removeTerms()
        ORDERED.reversed().forEach { port.save(TranslationGlossaryTerm.fixed(it, "en", MARK)) }
    }

    @AfterEach
    fun removeTerms() {
        val jdbc = context.getBean(JdbcTemplate::class.java)
        jdbc.update("delete from translation_glossary_term where target_term = ?", MARK)
    }

    @DisplayName("숫자와 영문과 한글과 일본어와 중국어가 섞여도 두 DB 가 같은 순서로 준다")
    @Test
    fun mixedLanguagesFollowOneOrder() {
        // when
        val terms = port.search(query(GlossarySort.TERM), 0, 50).terms.map { it.sourceTerm }

        // then
        assertEquals(ORDERED, terms)
    }

    @DisplayName("이름순으로 쪽을 넘겨도 겹치거나 빠지지 않고 전체 건수가 맞는다")
    @Test
    fun pagesFollowTheSameOrder() {
        // when
        val pages = (0..5).map { port.search(query(GlossarySort.TERM), it, 3) }

        // then
        assertEquals(ORDERED, pages.flatMap { page -> page.terms.map { it.sourceTerm } })
        assertEquals(List(6) { ORDERED.size.toLong() }, pages.map { it.total })
    }

    @DisplayName("최신순과 오래된순과 언어순은 등록 순서를 그대로 따른다")
    @Test
    fun otherSortsStayTheSame() {
        // when
        val sorted =
            listOf(GlossarySort.NEWEST, GlossarySort.OLDEST, GlossarySort.LOCALE).map { sort ->
                port.search(query(sort), 0, 50).terms.map { it.sourceTerm }
            }

        // then
        assertEquals(listOf(ORDERED, ORDERED.reversed(), ORDERED.reversed()), sorted)
    }

    private fun query(sort: GlossarySort): GlossaryQuery = GlossaryQuery(MARK, "", "", sort)

    companion object {
        private const val MARK = "collation-check"
        private val ORDERED =
            listOf(
                "1",
                "10호선",
                "2호선",
                "A1",
                "apple",
                "Banana",
                "éclair",
                "zebra",
                "가",
                "강남",
                "서울 역",
                "서울역",
                "성수",
                "홍대",
                "かき",
                "さくら",
                "上海",
                "東京",
            )
    }
}
