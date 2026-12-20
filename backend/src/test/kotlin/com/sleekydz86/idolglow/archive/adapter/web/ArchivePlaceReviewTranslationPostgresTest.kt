package com.sleekydz86.idolglow.archive.adapter.web

import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.translation.application.TranslationQueryService
import com.sleekydz86.idolglow.translation.application.dto.LookupStatus
import com.sleekydz86.idolglow.translation.application.dto.TranslationLookupResult
import com.sleekydz86.idolglow.translation.application.dto.TranslationTarget
import com.sleekydz86.idolglow.translation.domain.ContentTranslation
import com.sleekydz86.idolglow.translation.domain.TranslationContentType
import com.sleekydz86.idolglow.translation.domain.TranslationStatus
import com.sleekydz86.idolglow.translation.infrastructure.ContentTranslationJpaRepository
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate

@DisplayName("상품 후기 번역 보기")
class ArchivePlaceReviewTranslationPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var queryService: TranslationQueryService

    @Autowired private lateinit var translationRepository: ContentTranslationJpaRepository

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    private lateinit var seed: ArchivePlaceSeed

    @BeforeEach
    fun setUp() {
        seed = ArchivePlaceSeed(jdbcTemplate)
        clean()
    }

    @AfterEach
    fun clean() {
        jdbcTemplate.update("delete from content_translation where content_type = 'PRODUCT_REVIEW'")
        seed.clean()
    }

    @DisplayName("처음 번역 보기를 누르면 후기 번역을 대기로 등록하고 원문 해시를 남긴다")
    @Test
    fun firstLookupQueuesReview() {
        // given
        val review = reviewOf("국물이 진하고 맛있어요")

        // when
        val result = lookup(review)

        // then
        assertEquals(LookupStatus.PENDING, result.status)
        val rows = rowsOf(review)
        assertTrue(rows.isNotEmpty())
        assertTrue(rows.all { it.status == TranslationStatus.PENDING })
        assertTrue(rows.none { it.locale == "ko" })
    }

    @DisplayName("번역이 끝난 후기는 번역을 내준다")
    @Test
    fun translatedReviewIsServed() {
        // given
        val review = reviewOf("직원이 친절해요")
        translated(review, """{"content":"The staff were kind"}""")

        // when
        val result = lookup(review)

        // then
        assertEquals(LookupStatus.TRANSLATED, result.status)
        assertEquals("The staff were kind", result.fields["content"])
    }

    @DisplayName("가려진 후기와 탈퇴 회원 후기는 번역을 내주지 않고 새로 등록하지도 않는다")
    @Test
    fun hiddenOrWithdrawnReviewIsNotServed() {
        // given
        val hidden = reviewOf("가린 후기", hidden = true)
        val withdrawn = reviewOf("떠난 회원 후기", withdrawn = true)
        val fresh = reviewOf("가린 새 후기", hidden = true)
        translated(hidden, """{"content":"hidden"}""")
        translated(withdrawn, """{"content":"withdrawn"}""")

        // when
        val results = listOf(hidden, withdrawn, fresh).map(::lookup)

        // then
        assertTrue(results.all { it.status == LookupStatus.ORIGINAL && it.fields.isEmpty() })
        assertTrue(rowsOf(fresh).isEmpty())
    }

    @DisplayName("후기 번역은 개인 글로 다뤄 외부 모델에 보내지 않는다")
    @Test
    fun reviewIsPrivateInput() {
        // given
        val types = TranslationContentType.entries

        // when
        val privateTypes = types.filter { it.privateInput }

        // then
        assertEquals(listOf(TranslationContentType.PRODUCT_REVIEW), privateTypes)
        assertFalse(TranslationContentType.PRODUCT_REVIEW.official)
    }

    private fun reviewOf(
        content: String,
        hidden: Boolean = false,
        withdrawn: Boolean = false,
    ): Long {
        val product = seed.product("후기 번역 $content")
        val user = seed.user("후기작성", withdrawn = withdrawn)
        seed.review(product, user, 5, content, 1, hidden = hidden)
        return jdbcTemplate.queryForObject(
            "select id from product_reviews where product_id = ?",
            Long::class.java,
            product,
        )!!
    }

    private fun translated(
        review: Long,
        fieldsJson: String,
    ) {
        translationRepository.saveAndFlush(
            ContentTranslation(
                contentType = TranslationContentType.PRODUCT_REVIEW,
                contentKey = review.toString(),
                locale = "en",
                sourceHash = "hash-$review",
                status = TranslationStatus.VISIBLE,
                fieldsJson = fieldsJson,
            ),
        )
    }

    private fun rowsOf(review: Long): List<ContentTranslation> =
        translationRepository.findAll().filter {
            it.contentType == TranslationContentType.PRODUCT_REVIEW && it.contentKey == review.toString()
        }

    private fun lookup(review: Long): TranslationLookupResult =
        queryService
            .lookup("en", listOf(TranslationTarget(TranslationContentType.PRODUCT_REVIEW, review.toString())))
            .single()
}
