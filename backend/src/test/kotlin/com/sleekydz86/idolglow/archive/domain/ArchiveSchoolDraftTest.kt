package com.sleekydz86.idolglow.archive.domain

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.archive.ArchiveExceptionType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import java.time.LocalDate

@DisplayName("아카이브 학교 규칙")
class ArchiveSchoolDraftTest {
    private val base = ArchiveSchoolFixtures.input()

    @DisplayName("S1 이름은 코드 포인트 1자와 120자를 받는다")
    @ParameterizedTest(name = "{0} x {1}")
    @CsvSource("가, 1", "가, 120", "あ, 120", "中, 120", "😀, 120", "İ, 120", "a, 120")
    fun acceptsNameAtBoundaries(
        unit: String,
        count: Int,
    ) {
        // given
        val name = unit.repeat(count)

        // when
        val draft = base.copy(name = name).toDraft()

        // then
        assertEquals(count, draft.name.codePointCount(0, draft.name.length))
    }

    @DisplayName("S1 이름이 121자이면 거절한다")
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = ["가", "あ", "中", "😀", "İ", "a"])
    fun rejectsNameOverLimit(unit: String) {
        // given
        val name = unit.repeat(121)

        // when
        val thrown = assertThrows<CustomException> { base.copy(name = name).toDraft() }

        // then
        assertEquals(ArchiveExceptionType.SCHOOL_INVALID, thrown.getExceptionType())
    }

    @DisplayName("S1 이름이 공백뿐이면 거절한다")
    @ParameterizedTest(name = "[{0}]")
    @ValueSource(strings = ["", " ", " ", "  \t\n"])
    fun rejectsBlankName(name: String) {
        // given
        val input = base.copy(name = name)

        // when
        val thrown = assertThrows<CustomException> { input.toDraft() }

        // then
        assertEquals(ArchiveExceptionType.SCHOOL_INVALID, thrown.getExceptionType())
    }

    @DisplayName("S1 이름의 앞뒤 공백은 빼고 세고 뺀 값을 저장한다")
    @Test
    fun trimsNameBeforeCounting() {
        // given
        val name = "  " + "가".repeat(120) + "  "

        // when
        val draft = base.copy(name = name).toDraft()

        // then
        assertEquals("가".repeat(120), draft.name)
    }

    @DisplayName("S2 등록금은 0 과 2,000,000,000 을 받는다")
    @ParameterizedTest(name = "{0}")
    @ValueSource(longs = [0, 2_000_000_000])
    fun acceptsTuitionAtBoundaries(tuition: Long) {
        // given
        val input = base.copy(tuition = tuition)

        // when
        val draft = input.toDraft()

        // then
        assertEquals(tuition, draft.tuition)
    }

    @DisplayName("S2 등록금이 범위 밖이면 거절한다")
    @ParameterizedTest(name = "{0}")
    @ValueSource(longs = [-1, 2_000_000_001])
    fun rejectsTuitionOutOfRange(tuition: Long) {
        // given
        val input = base.copy(tuition = tuition)

        // when
        val thrown = assertThrows<CustomException> { input.toDraft() }

        // then
        assertEquals(ArchiveExceptionType.SCHOOL_INVALID, thrown.getExceptionType())
    }

    @DisplayName("S2 신청 수수료는 0 과 2,000,000,000 을 받는다")
    @ParameterizedTest(name = "{0}")
    @ValueSource(longs = [0, 2_000_000_000])
    fun acceptsFeeAtBoundaries(fee: Long) {
        // given
        val input = base.copy(applicationFee = fee)

        // when
        val draft = input.toDraft()

        // then
        assertEquals(fee, draft.applicationFee)
    }

    @DisplayName("S2 신청 수수료가 범위 밖이면 거절한다")
    @ParameterizedTest(name = "{0}")
    @ValueSource(longs = [-1, 2_000_000_001])
    fun rejectsFeeOutOfRange(fee: Long) {
        // given
        val input = base.copy(applicationFee = fee)

        // when
        val thrown = assertThrows<CustomException> { input.toDraft() }

        // then
        assertEquals(ArchiveExceptionType.SCHOOL_INVALID, thrown.getExceptionType())
    }

    @DisplayName("S3 신청 마감일이 시작일과 같으면 받고 하루 앞이면 거절한다")
    @Test
    fun checksApplyPeriodOrder() {
        // given
        val sameDay = base.copy(applyEndsAt = base.applyStartsAt)
        val dayBefore = base.copy(applyEndsAt = base.applyStartsAt.minusDays(1))

        // when
        val accepted = sameDay.toDraft()
        val thrown = assertThrows<CustomException> { dayBefore.toDraft() }

        // then
        assertEquals(accepted.applyStartsAt, accepted.applyEndsAt)
        assertEquals(ArchiveExceptionType.SCHOOL_INVALID, thrown.getExceptionType())
    }

    @DisplayName("S4 학기는 1개와 12개를 받는다")
    @ParameterizedTest(name = "{0}개")
    @ValueSource(ints = [1, 12])
    fun acceptsTermCountAtBoundaries(count: Int) {
        // given
        val input = base.copy(terms = terms(count))

        // when
        val draft = input.toDraft()

        // then
        assertEquals(count, draft.terms.size)
    }

    @DisplayName("S4 학기가 0개이거나 13개이면 거절한다")
    @ParameterizedTest(name = "{0}개")
    @ValueSource(ints = [0, 13])
    fun rejectsTermCountOutOfRange(count: Int) {
        // given
        val input = base.copy(terms = terms(count))

        // when
        val thrown = assertThrows<CustomException> { input.toDraft() }

        // then
        assertEquals(ArchiveExceptionType.SCHOOL_INVALID, thrown.getExceptionType())
    }

    @DisplayName("S5 학기 종료일이 시작일과 같으면 받고 하루 앞이면 거절한다")
    @Test
    fun checksTermPeriodOrder() {
        // given
        val day = LocalDate.of(2027, 3, 2)
        val sameDay = base.copy(terms = listOf(ArchiveSchoolFixtures.term(startsAt = day, endsAt = day)))
        val dayBefore = base.copy(terms = listOf(ArchiveSchoolFixtures.term(startsAt = day, endsAt = day.minusDays(1))))

        // when
        val accepted = sameDay.toDraft()
        val thrown = assertThrows<CustomException> { dayBefore.toDraft() }

        // then
        assertEquals(day, accepted.terms.single().endsAt)
        assertEquals(ArchiveExceptionType.SCHOOL_INVALID, thrown.getExceptionType())
    }

    @DisplayName("S6 연도와 계절이 같은 학기가 둘이면 거절하고 계절만 다르면 받는다")
    @Test
    fun rejectsDuplicateTerm() {
        // given
        val duplicated = base.copy(terms = listOf(ArchiveSchoolFixtures.term(), ArchiveSchoolFixtures.term()))
        val different =
            base.copy(terms = listOf(ArchiveSchoolFixtures.term(), ArchiveSchoolFixtures.term(season = "summer")))

        // when
        val thrown = assertThrows<CustomException> { duplicated.toDraft() }
        val accepted = different.toDraft()

        // then
        assertEquals(ArchiveExceptionType.SCHOOL_INVALID, thrown.getExceptionType())
        assertEquals(2, accepted.terms.size)
    }

    @DisplayName("S7 목록에 없는 지역·과정·시간대·계절은 거절한다")
    @ParameterizedTest(name = "{0}={1}")
    @CsvSource("region, jeju", "region, SEOUL", "course, long", "classTime, night", "season, autumn")
    fun rejectsUnknownCode(
        field: String,
        value: String,
    ) {
        // given
        val input =
            when (field) {
                "region" -> base.copy(region = value)
                "course" -> base.copy(course = value)
                "classTime" -> base.copy(classTime = value)
                else -> base.copy(terms = listOf(ArchiveSchoolFixtures.term(season = value)))
            }

        // when
        val thrown = assertThrows<CustomException> { input.toDraft() }

        // then
        assertEquals(ArchiveExceptionType.SCHOOL_INVALID, thrown.getExceptionType())
    }

    @DisplayName("S7 목록에 없는 혜택·특징·수수료 혜택은 거절한다")
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = ["perks", "features", "benefits"])
    fun rejectsUnknownOption(field: String) {
        // given
        val unknown = listOf("unknown")

        // when
        val thrown =
            assertThrows<CustomException> {
                when (field) {
                    "perks" -> ArchiveSchoolOptions(unknown, emptyList(), emptyList())
                    "features" -> ArchiveSchoolOptions(emptyList(), unknown, emptyList())
                    else -> ArchiveSchoolOptions(emptyList(), emptyList(), unknown)
                }
            }

        // then
        assertEquals(ArchiveExceptionType.SCHOOL_INVALID, thrown.getExceptionType())
    }

    @DisplayName("S8 신청 상태는 시작 전날 upcoming, 시작일과 마감일 open, 마감 다음 날 closed 다")
    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(
        "2027-01-09, UPCOMING",
        "2027-01-10, OPEN",
        "2027-02-10, OPEN",
        "2027-02-11, CLOSED",
    )
    fun computesStatusFromDate(
        today: LocalDate,
        expected: ArchiveSchoolStatus,
    ) {
        // given
        val school = ArchiveSchool.create(base.toDraft())

        // when
        val status = school.statusOn(today)

        // then
        assertEquals(expected, status)
    }

    @DisplayName("이미지는 1개와 10개를 받고 0개와 11개는 거절한다")
    @Test
    fun checksImageCount() {
        // given
        val url = "https://example.com/a.jpg"

        // when
        val one = base.copy(imageUrls = List(1) { url }).toDraft()
        val ten = base.copy(imageUrls = List(10) { url }).toDraft()
        val none = assertThrows<CustomException> { base.copy(imageUrls = emptyList()).toDraft() }
        val eleven = assertThrows<CustomException> { base.copy(imageUrls = List(11) { url }).toDraft() }

        // then
        assertEquals(1, one.imageUrls.size)
        assertEquals(10, ten.imageUrls.size)
        assertEquals(ArchiveExceptionType.SCHOOL_INVALID, none.getExceptionType())
        assertEquals(ArchiveExceptionType.SCHOOL_INVALID, eleven.getExceptionType())
    }

    @DisplayName("B7 마크다운 글은 20,000자를 받고 20,001자는 거절한다")
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = ["가", "😀"])
    fun checksMarkdownLength(unit: String) {
        // given
        val atLimit = unit.repeat(20_000)

        // when
        val accepted = ArchiveSchoolTexts(atLimit, "", "", "")
        val thrown = assertThrows<CustomException> { ArchiveSchoolTexts(atLimit + unit, "", "", "") }

        // then
        assertEquals(20_000, accepted.intro.codePointCount(0, accepted.intro.length))
        assertEquals(ArchiveExceptionType.SCHOOL_INVALID, thrown.getExceptionType())
    }

    @DisplayName("내용이 같은 수정은 버전을 올리지 않고 다른 수정은 1 올린다")
    @Test
    fun bumpsVersionOnlyWhenChanged() {
        // given
        val school = ArchiveSchool.create(base.toDraft())

        // when
        val same = school.update(base.toDraft())
        val changed = school.update(base.copy(tuition = 1_900_000).toDraft())

        // then
        assertEquals(false, same)
        assertEquals(true, changed)
        assertEquals(2, school.version)
        assertEquals(1_900_000, school.tuition)
    }

    private fun terms(count: Int): List<ArchiveSchoolTermInput> =
        (0 until count).map { index ->
            ArchiveSchoolFixtures.term(year = 2027 + index / SEASONS.size, season = SEASONS[index % SEASONS.size])
        }

    companion object {
        private val SEASONS = listOf("spring", "summer", "fall", "winter")
    }
}
