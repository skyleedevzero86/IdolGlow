package com.sleekydz86.idolglow.archive.domain

import java.time.LocalDate

object ArchiveSchoolFixtures {
    const val MARKDOWN = "# 소개\n\n| 과정 | 기간 |\n| --- | --- |\n| 정규 | 10주 |\n\n    들여쓴 줄\n\n`코드` 😀 日本語の紹介 中文介绍"

    val APPLY_STARTS: LocalDate = LocalDate.of(2027, 1, 10)
    val APPLY_ENDS: LocalDate = LocalDate.of(2027, 2, 10)

    fun term(
        year: Int = 2027,
        season: String = "spring",
        startsAt: LocalDate = LocalDate.of(2027, 3, 2),
        endsAt: LocalDate = LocalDate.of(2027, 5, 20),
    ): ArchiveSchoolTermInput = ArchiveSchoolTermInput(year, season, startsAt, endsAt)

    fun input(): ArchiveSchoolInput =
        ArchiveSchoolInput(
            name = "한빛예술학교 정규 과정",
            region = "seoul",
            course = "regular",
            classTime = "morning",
            tuition = 1_800_000,
            applicationFee = 60_000,
            applyStartsAt = APPLY_STARTS,
            applyEndsAt = APPLY_ENDS,
            terms = listOf(term()),
            options = ArchiveSchoolOptions(listOf("housing"), listOf("certified"), listOf("noFee")),
            imageUrls = listOf("https://example.com/school.jpg"),
            partner = true,
            texts = ArchiveSchoolTexts(MARKDOWN, "교육 과정", "장점", "주의사항"),
        )
}
