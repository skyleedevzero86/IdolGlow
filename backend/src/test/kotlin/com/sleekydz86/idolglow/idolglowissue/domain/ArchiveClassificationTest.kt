package com.sleekydz86.idolglow.idolglowissue.domain

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.archive.ArchiveExceptionType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

@DisplayName("아카이브 분류")
class ArchiveClassificationTest {
    @DisplayName("묶음에 속한 하위 메뉴는 받는다")
    @ParameterizedTest(name = "{0} / {1}")
    @CsvSource(
        "travel, mustEat",
        "travel, travelExperience",
        "travel, travelLodging",
        "travel, travelTransport",
        "glow, schoolExperience",
        "glow, academy",
        "glow, glowRecommendedCourse",
        "guide, seoulMetro",
        "guide, kFood",
        "guide, stay",
        "guide, transport",
        "guide, exchange",
        "guide, visa",
        "guide, hotAreas",
        "guide, foodDelivery",
        "guide, culture",
        "guide, taxRefund",
        "guide, entryExit",
    )
    fun acceptsSubMenuOfItsGroup(
        group: String,
        subMenu: String,
    ) {
        // given
        val membersOnly = true

        // when
        val classification = ArchiveClassification.of(group, subMenu, membersOnly)

        // then
        assertEquals(group, classification.group.code)
        assertEquals(subMenu, classification.subMenu?.code)
        assertEquals(true, classification.membersOnly)
    }

    @DisplayName("하위 메뉴가 없는 묶음은 하위 메뉴 없이 받는다")
    @ParameterizedTest(name = "{0}")
    @CsvSource("news")
    fun acceptsGroupWithoutSubMenu(group: String) {
        // given
        val subMenu: String? = null

        // when
        val classification = ArchiveClassification.of(group, subMenu, false)

        // then
        assertEquals(group, classification.group.code)
        assertNull(classification.subMenu)
    }

    @DisplayName("다른 묶음의 하위 메뉴는 ARCHIVE_CLASSIFICATION_INVALID 로 거절한다")
    @ParameterizedTest(name = "{0} / {1}")
    @CsvSource(
        "travel, schoolExperience",
        "travel, academy",
        "travel, glowRecommendedCourse",
        "glow, mustEat",
        "glow, travelExperience",
        "glow, travelLodging",
        "glow, travelTransport",
        "guide, mustEat",
        "guide, travelLodging",
        "guide, travelTransport",
        "guide, academy",
        "travel, stay",
        "travel, transport",
        "glow, visa",
    )
    fun rejectsSubMenuOfAnotherGroup(
        group: String,
        subMenu: String,
    ) {
        // given
        val membersOnly = false

        // when
        val thrown = assertThrows<CustomException> { ArchiveClassification.of(group, subMenu, membersOnly) }

        // then
        assertEquals(ArchiveExceptionType.CLASSIFICATION_INVALID, thrown.getExceptionType())
    }

    @DisplayName("하위 메뉴를 가질 수 없는 묶음에 하위 메뉴를 주면 거절한다")
    @ParameterizedTest(name = "{0} / {1}")
    @CsvSource("news, mustEat", "news, academy", "news, visa")
    fun rejectsSubMenuOnGroupWithoutSubMenus(
        group: String,
        subMenu: String,
    ) {
        // given
        val membersOnly = false

        // when
        val thrown = assertThrows<CustomException> { ArchiveClassification.of(group, subMenu, membersOnly) }

        // then
        assertEquals(ArchiveExceptionType.CLASSIFICATION_INVALID, thrown.getExceptionType())
    }

    @DisplayName("하위 메뉴가 꼭 있어야 하는 묶음에 하위 메뉴가 없으면 거절한다")
    @ParameterizedTest(name = "{0}")
    @CsvSource("travel", "glow", "guide")
    fun rejectsMissingSubMenu(group: String) {
        // given
        val subMenu: String? = null

        // when
        val thrown = assertThrows<CustomException> { ArchiveClassification.of(group, subMenu, false) }

        // then
        assertEquals(ArchiveExceptionType.CLASSIFICATION_INVALID, thrown.getExceptionType())
    }

    @DisplayName("목록에 없는 묶음과 하위 메뉴는 거절한다")
    @ParameterizedTest(name = "{0} / {1}")
    @CsvSource("archive, ", "TRAVEL, mustEat", "travel, MustEat", "travel, schoolList", "travel, ''")
    fun rejectsUnknownCodes(
        group: String,
        subMenu: String?,
    ) {
        // given
        val membersOnly = false

        // when
        val thrown = assertThrows<CustomException> { ArchiveClassification.of(group, subMenu, membersOnly) }

        // then
        assertEquals(ArchiveExceptionType.CLASSIFICATION_INVALID, thrown.getExceptionType())
    }

    @DisplayName("회원 전용을 주지 않은 분류는 회원 전용이 아니다")
    @Test
    fun membersOnlyFollowsInput() {
        // given
        val group = "news"

        // when
        val classification = ArchiveClassification.of(group, null, false)

        // then
        assertEquals(false, classification.membersOnly)
    }
}
