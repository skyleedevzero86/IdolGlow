package com.sleekydz86.idolglow.wish.infrastructure

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.wish.WishExceptionType
import com.sleekydz86.idolglow.glowfeed.application.port.`in`.MyLikesQueryUseCase
import com.sleekydz86.idolglow.luckydraw.domain.LuckyDraw
import com.sleekydz86.idolglow.luckydraw.domain.LuckyDrawDraft
import com.sleekydz86.idolglow.luckydraw.infrastructure.LuckyDrawJpaRepository
import com.sleekydz86.idolglow.support.MysqlIntegrationTest
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.infrastructure.UserJpaRepository
import com.sleekydz86.idolglow.wish.application.WishGalleryService
import com.sleekydz86.idolglow.wish.application.WishToggleService
import com.sleekydz86.idolglow.wish.application.dto.EventInfoWishCommand
import com.sleekydz86.idolglow.wish.application.dto.WishKind
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@DisplayName("공연·응모 행사 찜과 내 좋아요 (MySQL)")
class WishEverywhereMysqlTest : MysqlIntegrationTest() {
    @Autowired private lateinit var toggleService: WishToggleService

    @Autowired private lateinit var galleryService: WishGalleryService

    @Autowired private lateinit var myLikesQueryUseCase: MyLikesQueryUseCase

    @Autowired private lateinit var luckyDrawRepository: LuckyDrawJpaRepository

    @Autowired private lateinit var userJpaRepository: UserJpaRepository

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var transactionManager: PlatformTransactionManager

    @DisplayName("R6 MySQL 에서도 이모지·한중일 200자 공연 제목을 그대로 저장하고 갤러리에서 읽는다")
    @Test
    fun eventTitleRoundTripOnMysql() {
        // given
        val user = user()
        val title = "가😀あ中".repeat(50)
        val contentId = token()

        // when
        toggleService.toggleEventInfo(
            user.id,
            EventInfoWishCommand("KOPIS_PBLPRFR", contentId, title, null, null, LocalDate.now().plusDays(1).toString()),
        )

        // then
        val stored =
            jdbcTemplate.queryForObject(
                "select title from event_info_wishes where user_id = ? and event_key = ?",
                String::class.java,
                user.id,
                "KOPIS_PBLPRFR:$contentId",
            )
        assertEquals(title, stored)
        val items = galleryService.page(user.id, 0, 12).items
        assertEquals(title, items.single().title)
    }

    @DisplayName("R14·R16 MySQL 에서도 네 갈래 갤러리가 공연·응모 행사를 섞고, 행사를 지우면 찜도 지워진다")
    @Test
    fun galleryAndCascadeOnMysql() {
        // given
        val user = user()
        val draw = draw()
        toggleService.toggleLuckyDraw(user.id, draw.id)
        toggleService.toggleEventInfo(
            user.id,
            EventInfoWishCommand("KOPIS_PBLPRFR", token(), "공연", null, null, null),
        )

        // when
        val before = galleryService.page(user.id, 0, 12)
        jdbcTemplate.update("delete from lucky_draws where id = ?", draw.id)
        val after = galleryService.page(user.id, 0, 12)

        // then
        assertEquals(setOf(WishKind.EVENT_INFO, WishKind.LUCKY_DRAW), before.items.map { it.kind }.toSet())
        assertEquals(2L, before.totalElements)
        assertEquals(listOf(WishKind.EVENT_INFO), after.items.map { it.kind })
        assertEquals(1L, after.totalElements)
    }

    @DisplayName("W5 MySQL 에서도 같은 공연 찜이 겹치면 WISH_CONFLICT 이고 찜은 한 줄이다")
    @Test
    fun concurrentEventWishConflictOnMysql() {
        // given
        val user = user()
        val contentId = token()
        val held = CountDownLatch(1)
        val release = CountDownLatch(1)
        val holder =
            Thread {
                TransactionTemplate(transactionManager).executeWithoutResult {
                    val now = LocalDateTime.now()
                    jdbcTemplate.update(
                        "insert into event_info_wishes (user_id, event_key, title, created_at, updated_at) " +
                            "values (?, ?, ?, ?, ?)",
                        user.id,
                        "KOPIS_PBLPRFR:$contentId",
                        "겹친 공연",
                        now,
                        now,
                    )
                    held.countDown()
                    release.await(10, TimeUnit.SECONDS)
                }
            }
        holder.start()
        assertTrue(held.await(10, TimeUnit.SECONDS))
        val releaser =
            Thread {
                Thread.sleep(HOLD_MILLIS)
                release.countDown()
            }
        releaser.start()

        // when
        val command = EventInfoWishCommand("KOPIS_PBLPRFR", contentId, "겹친 공연", null, null, null)
        val error = runCatching { toggleService.toggleEventInfo(user.id, command) }.exceptionOrNull()
        holder.join(10_000)
        releaser.join(10_000)

        // then
        assertEquals(
            WishExceptionType.CONFLICT_REQUEST,
            (error as? CustomException)?.getExceptionType(),
            "error=$error",
        )
        val rows =
            jdbcTemplate.queryForObject(
                "select count(*) from event_info_wishes where user_id = ? and event_key = ?",
                Int::class.java,
                user.id,
                "KOPIS_PBLPRFR:$contentId",
            )
        assertEquals(1, rows)
    }

    @DisplayName("R18 MySQL 에서도 내 좋아요 SQL 이 돌고 남의 좋아요는 섞이지 않는다")
    @Test
    fun myLikesOnMysql() {
        // given
        val user = user()
        val other = user()
        val now = LocalDateTime.now()
        jdbcTemplate.update(
            "insert into content_likes (user_id, target_type, target_key, created_at, updated_at) " +
                "values (?, ?, ?, ?, ?)",
            other.id,
            "ARTICLE",
            "none/none",
            now,
            now,
        )

        // when
        val likes = myLikesQueryUseCase.findMyLikes(user.id)

        // then
        assertEquals(emptyList<Any>(), likes)
    }

    private fun draw(): LuckyDraw {
        val endsAt = LocalDateTime.now().plusDays(2)
        return luckyDrawRepository.save(
            LuckyDraw.create(LuckyDrawDraft("응모 ${token()}", "경품", "설명", 1, endsAt.minusDays(3), endsAt, endsAt)),
        )
    }

    private fun user(): User {
        val raw = UUID.randomUUID().toString()
        val token = raw.replace("-", "").take(8)
        return userJpaRepository.save(User.of(email = "we$token@idolglow.test", nickname = "e$token"))
    }

    private fun token(): String {
        val raw = UUID.randomUUID().toString()
        return "PF" + raw.replace("-", "").take(10)
    }

    private companion object {
        const val HOLD_MILLIS = 1_000L
    }
}
