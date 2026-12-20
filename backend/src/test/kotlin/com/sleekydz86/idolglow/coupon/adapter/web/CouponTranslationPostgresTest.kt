package com.sleekydz86.idolglow.coupon.adapter.web

import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.translation.application.TranslationQueryService
import com.sleekydz86.idolglow.translation.application.dto.LookupStatus
import com.sleekydz86.idolglow.translation.application.dto.TranslationTarget
import com.sleekydz86.idolglow.translation.application.port.out.TranslationSourcePort
import com.sleekydz86.idolglow.translation.domain.TranslationContentType
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate

@DisplayName("쿠폰 이름·안내 문구 번역")
class CouponTranslationPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var sourcePort: TranslationSourcePort

    @Autowired private lateinit var translationQueryService: TranslationQueryService

    private lateinit var seed: CouponSeed

    @BeforeEach
    fun setUp() {
        seed = CouponSeed(jdbcTemplate)
        clean()
    }

    @AfterEach
    fun clean() {
        jdbcTemplate.update("delete from content_translation where content_type = 'COUPON'")
        seed.clean()
    }

    @DisplayName("번역 원문은 쿠폰 이름과 안내 문구이고 DRAFT 쿠폰은 공개 원문이 아니며 미리 번역 목록에서도 빠진다")
    @Test
    fun sourceExcludesDraft() {
        // given
        val active = seed.coupon(name = "첫 예약 할인")
        val draft = seed.coupon(status = "DRAFT", name = "준비 중")
        jdbcTemplate.update("update coupons set guide_text = '1만원 이상 예약에 쓸 수 있습니다' where id = ?", active)

        // when
        val activeSource = sourcePort.load(TranslationContentType.COUPON, active.toString())!!
        val draftSource = sourcePort.load(TranslationContentType.COUPON, draft.toString())!!
        val page = sourcePort.page(TranslationContentType.COUPON, 0, PAGE)

        // then
        assertTrue(activeSource.publicVisible)
        assertEquals(
            mapOf("name" to "첫 예약 할인", "guideText" to "1만원 이상 예약에 쓸 수 있습니다"),
            activeSource.fields.filterValues { it.isNotEmpty() },
        )
        assertFalse(draftSource.publicVisible)
        assertEquals(listOf(active.toString()), page.items.map { it.key })
    }

    @DisplayName("승인된 영어 번역은 보이고 쿠폰 이름을 고치면 옛 번역은 더 보이지 않는다")
    @Test
    fun staleTranslationHidden() {
        // given
        val coupon = seed.coupon(name = "첫 예약 할인")
        val source = sourcePort.load(TranslationContentType.COUPON, coupon.toString())!!
        jdbcTemplate.update(
            "insert into content_translation (content_type, content_key, locale, source_hash, status, priority, " +
                "fields_json, origin, attempts, report_count, translated_at, created_at, updated_at) " +
                "values ('COUPON', ?, 'en', ?, 'VISIBLE', 0, ?, 'MACHINE', 0, 0, now(), now(), now())",
            coupon.toString(),
            source.hash(),
            """{"name":"First booking discount"}""",
        )
        val target = TranslationTarget(TranslationContentType.COUPON, coupon.toString())
        val before = translationQueryService.lookup("en", listOf(target)).single()

        // when
        jdbcTemplate.update("update coupons set name = '첫 예약 3천원 할인' where id = ?", coupon)
        val after = translationQueryService.lookup("en", listOf(target)).single()

        // then
        assertEquals(LookupStatus.TRANSLATED, before.status)
        assertEquals("First booking discount", before.fields["name"])
        assertTrue(after.status != LookupStatus.TRANSLATED)
        assertTrue(after.fields.isEmpty())
    }

    @DisplayName("승인 전 REVIEW 번역은 회원 조회에 나오지 않는다")
    @Test
    fun reviewTranslationNotServed() {
        // given
        val coupon = seed.coupon(name = "첫 예약 할인")
        val source = sourcePort.load(TranslationContentType.COUPON, coupon.toString())!!
        jdbcTemplate.update(
            "insert into content_translation (content_type, content_key, locale, source_hash, status, priority, " +
                "fields_json, origin, attempts, report_count, translated_at, created_at, updated_at) " +
                "values ('COUPON', ?, 'ja', ?, 'REVIEW', 0, ?, 'MACHINE', 0, 0, now(), now(), now())",
            coupon.toString(),
            source.hash(),
            """{"name":"初回予約割引"}""",
        )

        // when
        val result =
            translationQueryService
                .lookup("ja", listOf(TranslationTarget(TranslationContentType.COUPON, coupon.toString())))
                .single()

        // then
        assertTrue(result.status != LookupStatus.TRANSLATED)
        assertTrue(result.fields.isEmpty())
    }

    companion object {
        private const val PAGE = 100
    }
}
