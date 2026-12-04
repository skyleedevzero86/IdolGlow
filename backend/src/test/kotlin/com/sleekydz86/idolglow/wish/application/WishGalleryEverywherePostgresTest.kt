package com.sleekydz86.idolglow.wish.application

import com.sleekydz86.idolglow.luckydraw.domain.LuckyDraw
import com.sleekydz86.idolglow.luckydraw.domain.LuckyDrawDraft
import com.sleekydz86.idolglow.luckydraw.infrastructure.LuckyDrawJpaRepository
import com.sleekydz86.idolglow.productpackage.product.domain.Product
import com.sleekydz86.idolglow.productpackage.product.infrastructure.ProductCommandRepository
import com.sleekydz86.idolglow.productpackage.reservation.infrastructure.ReservationSlotJpaRepository
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.support.PostgresReservationFixture
import com.sleekydz86.idolglow.wish.application.dto.WishKind
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import java.math.BigDecimal
import java.sql.Timestamp
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.util.UUID

@DisplayName("나의 Glow 갤러리 네 종류 섞기 PostgreSQL")
class WishGalleryEverywherePostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var galleryService: WishGalleryService

    @Autowired private lateinit var fixture: PostgresReservationFixture

    @Autowired private lateinit var productCommandRepository: ProductCommandRepository

    @Autowired private lateinit var slotRepository: ReservationSlotJpaRepository

    @Autowired private lateinit var luckyDrawRepository: LuckyDrawJpaRepository

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @DisplayName("R14 네 종류를 찜한 시각 내림차순, 같은 시각이면 시간 칸·상품·공연·응모 행사 순서로 섞고 쪽을 나눈다")
    @Test
    fun galleryMixesFourKinds() {
        // given
        val user = fixture.persistUser()
        val product = product()
        val slotId = slotRepository.findAllByProductIdOrderByReservationDateAscStartTimeAsc(product.id).first().id
        val draw = draw(LocalDateTime.now().plusDays(2))
        val eventKey = "KOPIS_PBLPRFR:${token()}"
        insert("wishes", "product_id", user.id, product.id, AT)
        insert("lucky_draw_wishes", "lucky_draw_id", user.id, draw.id, AT.plusMinutes(1))
        insertEvent(user.id, eventKey, LocalDate.now().minusDays(1), AT.plusMinutes(1))
        insert("slot_wishes", "reservation_slot_id", user.id, slotId, AT.plusMinutes(2))

        // when
        val first = galleryService.page(user.id, page = 0, size = 3)
        val second = galleryService.page(user.id, page = 1, size = 3)

        // then
        assertEquals(4L, first.totalElements)
        assertEquals(listOf(WishKind.SLOT, WishKind.EVENT_INFO, WishKind.LUCKY_DRAW), first.items.map { it.kind })
        assertEquals(listOf(WishKind.PRODUCT), second.items.map { it.kind })
        val event = first.items[1]
        assertEquals(eventKey, event.eventKey)
        assertEquals("공연 제목", event.title)
        assertTrue(event.ended)
        assertNull(event.productId)
        val lucky = first.items[2]
        assertEquals(draw.id, lucky.luckyDrawId)
        assertEquals("경품", lucky.prizeName)
        assertEquals(draw.entryEndsAt, lucky.entryEndsAt)
        assertFalse(lucky.ended)
    }

    @DisplayName("R14 다른 회원의 공연·응모 행사 찜은 내 갤러리와 수에 들어가지 않는다")
    @Test
    fun otherMembersWishesHidden() {
        // given
        val user = fixture.persistUser()
        val other = fixture.persistUser()
        val draw = draw(LocalDateTime.now().plusDays(2))
        insertEvent(other.id, "KOPIS_PBLPRFR:${token()}", null, AT)
        insert("lucky_draw_wishes", "lucky_draw_id", other.id, draw.id, AT)
        insertEvent(user.id, "KOPIS_PBLPRFR:${token()}", null, AT)

        // when
        val page = galleryService.page(user.id, page = 0, size = 12)

        // then
        assertEquals(1L, page.totalElements)
        assertEquals(listOf(WishKind.EVENT_INFO), page.items.map { it.kind })
        assertFalse(page.items.single().ended)
    }

    @DisplayName("R10 응모 마감이 지난 행사 카드는 끝남으로 보인다")
    @Test
    fun closedLuckyDrawCardEnded() {
        // given
        val user = fixture.persistUser()
        val draw = draw(LocalDateTime.now().minusMinutes(1))
        insert("lucky_draw_wishes", "lucky_draw_id", user.id, draw.id, AT)

        // when
        val page = galleryService.page(user.id, page = 0, size = 12)

        // then
        assertTrue(page.items.single().ended)
    }

    private fun product(): Product =
        productCommandRepository.save(
            Product.createWithTimeSlots(
                name = "찜넓히기${token()}",
                description = "설명",
                basePrice = BigDecimal("10000"),
                options = emptyList(),
                tagNames = emptyList(),
                slotStartDate = LocalDate.now().plusDays(3),
                slotEndDate = LocalDate.now().plusDays(3),
                slotEndTime = LocalTime.of(11, 0),
            ),
        )

    private fun draw(entryEndsAt: LocalDateTime): LuckyDraw {
        val endsAt = entryEndsAt.truncatedTo(ChronoUnit.SECONDS)
        return luckyDrawRepository.save(
            LuckyDraw.create(LuckyDrawDraft("응모 ${token()}", "경품", "설명", 1, endsAt.minusDays(3), endsAt, endsAt)),
        )
    }

    private fun insert(
        table: String,
        targetColumn: String,
        userId: Long,
        targetId: Long,
        at: LocalDateTime,
    ) {
        jdbcTemplate.update(
            "insert into $table (user_id, $targetColumn, created_at, updated_at) values (?, ?, ?, ?)",
            userId,
            targetId,
            Timestamp.valueOf(at),
            Timestamp.valueOf(at),
        )
    }

    private fun insertEvent(
        userId: Long,
        eventKey: String,
        endsOn: LocalDate?,
        at: LocalDateTime,
    ) {
        jdbcTemplate.update(
            "insert into event_info_wishes (user_id, event_key, title, ends_on, created_at, updated_at) " +
                "values (?, ?, ?, ?, ?, ?)",
            userId,
            eventKey,
            "공연 제목",
            endsOn?.let { java.sql.Date.valueOf(it) },
            Timestamp.valueOf(at),
            Timestamp.valueOf(at),
        )
    }

    private fun token(): String {
        val raw = UUID.randomUUID().toString()
        return raw.replace("-", "").take(10)
    }

    private companion object {
        val AT: LocalDateTime = LocalDateTime.of(2026, 11, 20, 10, 0)
    }
}
