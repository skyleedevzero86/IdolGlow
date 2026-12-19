package com.sleekydz86.idolglow.translation.infrastructure

import com.sleekydz86.idolglow.archive.domain.ArchiveContentStatus
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlace
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlaceInput
import com.sleekydz86.idolglow.archive.infrastructure.ArchiveGuidePlaceJpaRepository
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.translation.application.port.out.TranslationSourcePort
import com.sleekydz86.idolglow.translation.domain.TranslationContentType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.math.BigDecimal

@DisplayName("안내 장소 번역 원문 PostgreSQL")
class GuidePlaceTranslationSourcePostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var sourcePort: TranslationSourcePort

    @Autowired private lateinit var placeRepository: ArchiveGuidePlaceJpaRepository

    private fun save(
        code: String,
        name: String,
        status: ArchiveContentStatus,
    ): ArchiveGuidePlace {
        val draft =
            ArchiveGuidePlaceInput(
                kind = "FOOD",
                code = code,
                parentCode = null,
                category = "spicy",
                name = name,
                price = 1000L,
                rating = BigDecimal.ZERO,
                reviewCount = 0,
                latitude = null,
                longitude = null,
                imageUrls = emptyList(),
                tags = emptyList(),
                displayOrder = 1,
            ).toDraft()
        return placeRepository.saveAndFlush(ArchiveGuidePlace.create(draft, status))
    }

    @Test
    @DisplayName("공개된 장소는 이름이 원문이고 공개로 읽힌다")
    fun publishedPlaceIsVisibleSource() {
        // given
        val place = save("trPublished", "김치찜 정식", ArchiveContentStatus.PUBLISHED)

        // when
        val source = sourcePort.load(TranslationContentType.GUIDE_PLACE, place.id.toString())

        // then
        assertEquals(mapOf("name" to "김치찜 정식"), source?.fields)
        assertTrue(source?.publicVisible == true)
    }

    @Test
    @DisplayName("숨김 장소는 공개가 아닌 원문으로 읽히고 이름을 바꾸면 지문이 바뀐다")
    fun hiddenPlaceIsNotVisibleAndNameChangesHash() {
        // given
        val place = save("trHidden", "비빔밥 정식", ArchiveContentStatus.HIDDEN)
        val key = place.id.toString()
        val before = sourcePort.load(TranslationContentType.GUIDE_PLACE, key)

        // when
        placeRepository.saveAndFlush(place.also { it.name = "비빔밥 한 상" })
        val after = sourcePort.load(TranslationContentType.GUIDE_PLACE, key)

        // then
        assertFalse(before?.publicVisible == true)
        assertNotEquals(before?.hash(), after?.hash())
    }

    @Test
    @DisplayName("없는 장소 번호와 숫자가 아닌 번호는 원문이 없다")
    fun unknownKeyHasNoSource() {
        // when
        val missing = sourcePort.load(TranslationContentType.GUIDE_PLACE, "999999999")
        val malformed = sourcePort.load(TranslationContentType.GUIDE_PLACE, "kimchiTable")

        // then
        assertNull(missing)
        assertNull(malformed)
    }

    @Test
    @DisplayName("미리 번역 목록에는 공개 장소만 들어간다")
    fun pageListsOnlyPublished() {
        // given
        val published = save("trPagePub", "도넛 한 상자", ArchiveContentStatus.PUBLISHED)
        val hidden = save("trPageHid", "숨긴 식당", ArchiveContentStatus.HIDDEN)

        // when
        val keys = sourcePort.page(TranslationContentType.GUIDE_PLACE, 0, PAGE_SIZE).items.map { it.key }

        // then
        assertTrue(published.id.toString() in keys)
        assertFalse(hidden.id.toString() in keys)
    }

    companion object {
        private const val PAGE_SIZE = 500
    }
}
