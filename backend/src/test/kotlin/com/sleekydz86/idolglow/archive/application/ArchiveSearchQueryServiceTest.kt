package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.application.port.out.ArchiveSearchIndexPort
import com.sleekydz86.idolglow.archive.domain.ArchiveSchoolRepository
import com.sleekydz86.idolglow.archive.domain.ArchiveTargetType
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.archive.ArchiveExceptionType
import com.sleekydz86.idolglow.idolglowissue.domain.ArchiveArticleFilter
import com.sleekydz86.idolglow.idolglowissue.domain.IdolGlowArticleRepository
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource

@DisplayName("아카이브 검색 조회의 검색어와 건수 규칙")
class ArchiveSearchQueryServiceTest {
    private val port = mockk<ArchiveSearchIndexPort>()

    private val articles = mockk<IdolGlowArticleRepository>()

    private val schools = mockk<ArchiveSchoolRepository>()

    private val service = ArchiveSearchQueryService(port, articles, schools, ArchiveSearchProperties(enabled = true))

    @BeforeEach
    fun setUp() {
        every { port.search(any(), any()) } returns emptyList()
        every { articles.findArchivedLinksByIdIn(any()) } returns emptyList()
        every { schools.findExistingIds(any()) } returns emptySet()
    }

    @DisplayName("S1 한 글자 검색어는 받는다")
    @ParameterizedTest(name = "[{0}]")
    @ValueSource(strings = ["가", "😀", "あ", "中", "İ", "a"])
    fun acceptsOneCharacter(unit: String) {
        // given
        val query = "  $unit\u00A0"

        // when
        val response = service.searchForAdmins(query, null)

        // then
        assertEquals(unit, response.query)
        verify(exactly = 1) { port.search(unit, DEFAULT_SIZE) }
    }

    @DisplayName("S1 코드 포인트 100자는 받고 101자는 ARCHIVE_SEARCH_QUERY_INVALID 로 거절한다")
    @ParameterizedTest(name = "[{0}]")
    @ValueSource(strings = ["가", "😀", "あ", "中", "İ"])
    fun acceptsHundredRejectsHundredOne(unit: String) {
        // given
        val hundred = unit.repeat(MAX_LENGTH)
        val hundredOne = unit.repeat(MAX_LENGTH + 1)

        // when
        val accepted = service.searchForVisitors(hundred, null)
        val rejected = assertThrows<CustomException> { service.searchForVisitors(hundredOne, null) }

        // then
        assertEquals(hundred, accepted.query)
        assertEquals(ArchiveExceptionType.SEARCH_QUERY_INVALID, rejected.getExceptionType())
        verify(exactly = 0) { port.search(hundredOne, any()) }
    }

    @DisplayName("S1 없는 검색어와 공백뿐인 검색어는 ARCHIVE_SEARCH_QUERY_INVALID 로 거절하고 검색 엔진을 부르지 않는다")
    @ParameterizedTest(name = "[{0}]")
    @ValueSource(strings = ["", "   ", "\u00A0", "\t\n", "\u3000"])
    fun rejectsBlankQuery(query: String) {
        // given
        val missing: String? = null

        // when
        val blank = assertThrows<CustomException> { service.searchForVisitors(query, null) }
        val absent = assertThrows<CustomException> { service.searchForAdmins(missing, null) }

        // then
        assertEquals(ArchiveExceptionType.SEARCH_QUERY_INVALID, blank.getExceptionType())
        assertEquals(ArchiveExceptionType.SEARCH_QUERY_INVALID, absent.getExceptionType())
        verify(exactly = 0) { port.search(any(), any()) }
    }

    @DisplayName("S2 관리자 검색의 건수는 없으면 20 이고 1 보다 작으면 1, 50 보다 크면 50 으로 맞춘다")
    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(", 20", "0, 1", "-3, 1", "1, 1", "50, 50", "51, 50")
    fun coercesSize(
        requested: Int?,
        expected: Int,
    ) {
        // given
        val query = "강좌"

        // when
        service.searchForAdmins(query, requested)

        // then
        verify(exactly = 1) { port.search(query, expected) }
    }

    @DisplayName("S16 방문자와 관리자 검색은 받은 묶음과 하위 메뉴를 검색 엔진에 그대로 넘긴다")
    @Test
    fun passesClassificationToEngine() {
        // given
        val filter = ArchiveArticleFilter.of("travel", "mustEat")
        every { port.search(any(), any(), filter) } returns emptyList()

        // when
        service.searchForVisitors("강좌", 10, filter)
        service.searchForAdmins("강좌", 10, filter)

        // then
        verify(exactly = 1) { port.search("강좌", 20, filter) }
        verify(exactly = 1) { port.search("강좌", 10, filter) }
    }

    @DisplayName("S18 방문자와 관리자 검색은 받은 대상 종류를 검색 엔진에 그대로 넘긴다")
    @Test
    fun passesTargetTypeToEngine() {
        // given
        val glow = ArchiveArticleFilter.of("glow", null)
        every { port.search(any(), any(), glow, ArchiveTargetType.SCHOOL) } returns emptyList()

        // when
        service.searchForVisitors("강좌", 10, glow, ArchiveTargetType.SCHOOL)
        service.searchForAdmins("강좌", 10, glow, ArchiveTargetType.SCHOOL)

        // then
        verify(exactly = 1) { port.search("강좌", 20, glow, ArchiveTargetType.SCHOOL) }
        verify(exactly = 1) { port.search("강좌", 10, glow, ArchiveTargetType.SCHOOL) }
    }

    @DisplayName("방문자 검색은 발행 전 글을 걸러낼 몫으로 건수의 두 배를 읽되 100건을 넘기지 않는다")
    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(", 40", "1, 2", "50, 100", "51, 100")
    fun visitorFetchesTwice(
        requested: Int?,
        expected: Int,
    ) {
        // given
        val query = "강좌"

        // when
        service.searchForVisitors(query, requested)

        // then
        verify(exactly = 1) { port.search(query, expected) }
    }

    @DisplayName("S4 검색 엔진에 닿지 못하면 ARCHIVE_SEARCH_FAILED 이다")
    @Test
    fun reportsEngineFailure() {
        // given
        every { port.search(any(), any()) } throws IllegalStateException("연결 실패")

        // when
        val thrown = assertThrows<CustomException> { service.searchForVisitors("강좌", null) }

        // then
        assertEquals(ArchiveExceptionType.SEARCH_FAILED, thrown.getExceptionType())
    }

    @DisplayName("S3 검색 설정이 꺼져 있으면 검색어를 보기 전에 ARCHIVE_SEARCH_DISABLED 이다")
    @Test
    fun reportsDisabled() {
        // given
        val disabled = ArchiveSearchQueryService(port, articles, schools, ArchiveSearchProperties())

        // when
        val thrown = assertThrows<CustomException> { disabled.searchForVisitors("", null) }

        // then
        assertEquals(ArchiveExceptionType.SEARCH_DISABLED, thrown.getExceptionType())
        verify(exactly = 0) { port.search(any(), any()) }
    }

    companion object {
        private const val DEFAULT_SIZE = 20
        private const val MAX_LENGTH = 100
    }
}
