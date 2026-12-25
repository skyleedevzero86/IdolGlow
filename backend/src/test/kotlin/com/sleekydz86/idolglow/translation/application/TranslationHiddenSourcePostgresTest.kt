package com.sleekydz86.idolglow.translation.application

import com.sleekydz86.idolglow.comment.domain.ContentComment
import com.sleekydz86.idolglow.comment.infrastructure.ContentCommentJpaRepository
import com.sleekydz86.idolglow.global.support.ContentTargetType
import com.sleekydz86.idolglow.glowcommunity.domain.GlowCommunityPost
import com.sleekydz86.idolglow.glowcommunity.domain.GlowCommunityTag
import com.sleekydz86.idolglow.glowcommunity.infrastructure.GlowCommunityPostJpaRepository
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.translation.application.dto.LookupStatus
import com.sleekydz86.idolglow.translation.application.dto.TranslationLookupResult
import com.sleekydz86.idolglow.translation.application.dto.TranslationTarget
import com.sleekydz86.idolglow.translation.domain.ContentTranslation
import com.sleekydz86.idolglow.translation.domain.TranslationContentType
import com.sleekydz86.idolglow.translation.domain.TranslationStatus
import com.sleekydz86.idolglow.translation.infrastructure.ContentTranslationJpaRepository
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import com.sleekydz86.idolglow.user.user.infrastructure.UserJpaRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import java.time.LocalDateTime
import java.util.UUID

@DisplayName("가려진 글의 번역 조회")
class TranslationHiddenSourcePostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var queryService: TranslationQueryService

    @Autowired private lateinit var enqueueService: TranslationEnqueueService

    @Autowired private lateinit var translationRepository: ContentTranslationJpaRepository

    @Autowired private lateinit var postRepository: GlowCommunityPostJpaRepository

    @Autowired private lateinit var commentRepository: ContentCommentJpaRepository

    @Autowired private lateinit var userRepository: UserJpaRepository

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @DisplayName("작성자가 탈퇴하면 그 글의 번역은 내주지 않고 다른 회원 글의 번역은 그대로 내준다")
    @Test
    fun withdrawnAuthorsPostTranslationIsNotServed() {
        // given
        val leaver = member()
        val leaverPost = translatedPost(leaver)
        val stayerPost = translatedPost(member())
        val before = lookup(TranslationContentType.GLOW_COMMUNITY_POST, leaverPost.id)

        // when
        jdbcTemplate.update("update users set account_status = 'WITHDRAWN' where id = ?", leaver.id)
        val after = lookup(TranslationContentType.GLOW_COMMUNITY_POST, leaverPost.id)
        val others = lookup(TranslationContentType.GLOW_COMMUNITY_POST, stayerPost.id)

        // then
        assertEquals(LookupStatus.TRANSLATED, before.status)
        assertEquals(LookupStatus.ORIGINAL, after.status)
        assertTrue(after.fields.isEmpty())
        assertEquals(LookupStatus.TRANSLATED, others.status)
        assertEquals(TRANSLATED_TITLE, others.fields["title"])
    }

    @DisplayName("블라인드된 글의 번역은 정리 작업이 돌기 전에도 내주지 않는다")
    @Test
    fun blindedPostTranslationIsNotServedBeforeScan() {
        // given
        val post = translatedPost(member())

        // when
        post.blind(LocalDateTime.now(), "시험 블라인드")
        postRepository.saveAndFlush(post)
        val shown = lookup(TranslationContentType.GLOW_COMMUNITY_POST, post.id)

        // then
        assertEquals(LookupStatus.ORIGINAL, shown.status)
        assertTrue(shown.fields.isEmpty())
    }

    @DisplayName("지워진 글의 번역은 정리 작업이 돌기 전에도 내주지 않는다")
    @Test
    fun deletedPostTranslationIsNotServedBeforeScan() {
        // given
        val post = translatedPost(member())

        // when
        post.delete(LocalDateTime.now())
        postRepository.saveAndFlush(post)
        val shown = lookup(TranslationContentType.GLOW_COMMUNITY_POST, post.id)

        // then
        assertEquals(LookupStatus.ORIGINAL, shown.status)
        assertTrue(shown.fields.isEmpty())
    }

    @DisplayName("작성자가 탈퇴하면 그 댓글의 번역은 내주지 않는다")
    @Test
    fun withdrawnAuthorsCommentTranslationIsNotServed() {
        // given
        val leaver = member()
        val comment =
            commentRepository.saveAndFlush(
                ContentComment.create(leaver.id, ContentTargetType.GLOW, "glow-1", "글 제목", null, "남산타워가 좋았어요"),
            )
        translate(TranslationContentType.CONTENT_COMMENT, comment.id, """{"content":"Namsan Tower was great"}""")
        val before = lookup(TranslationContentType.CONTENT_COMMENT, comment.id)

        // when
        jdbcTemplate.update("update users set account_status = 'WITHDRAWN' where id = ?", leaver.id)
        val after = lookup(TranslationContentType.CONTENT_COMMENT, comment.id)

        // then
        assertEquals(LookupStatus.TRANSLATED, before.status)
        assertEquals(LookupStatus.ORIGINAL, after.status)
        assertTrue(after.fields.isEmpty())
    }

    @DisplayName("탈퇴 중 정리 작업이 번역을 물린 뒤 회원을 되돌리면 그 글은 번역 대기로 다시 등록된다")
    @Test
    fun restoredAuthorsPostIsQueuedAgainAfterRetire() {
        // given
        val leaver = member()
        val post = translatedPost(leaver)
        jdbcTemplate.update("update users set account_status = 'WITHDRAWN' where id = ?", leaver.id)
        enqueueService.retire(TranslationContentType.GLOW_COMMUNITY_POST, post.id.toString())
        val whileWithdrawn = lookup(TranslationContentType.GLOW_COMMUNITY_POST, post.id)

        // when
        jdbcTemplate.update("update users set account_status = 'APPROVED' where id = ?", leaver.id)
        val restored = lookup(TranslationContentType.GLOW_COMMUNITY_POST, post.id)

        // then
        val row = translationRepository.findAll().single {
            it.contentType == TranslationContentType.GLOW_COMMUNITY_POST &&
                it.contentKey == post.id.toString() &&
                it.locale == "en"
        }
        assertEquals(LookupStatus.ORIGINAL, whileWithdrawn.status)
        assertEquals(LookupStatus.PENDING, restored.status)
        assertEquals(TranslationStatus.PENDING, row.status)
    }

    private fun translatedPost(author: User): GlowCommunityPost {
        val post =
            postRepository.saveAndFlush(
                GlowCommunityPost.create(author.id, GlowCommunityTag.TALK, "서울 야경 명소 추천", "남산타워 전망대가 좋았어요"),
            )
        val fields = """{"title":"$TRANSLATED_TITLE","content":"The Namsan Tower observatory was the best"}"""
        translate(TranslationContentType.GLOW_COMMUNITY_POST, post.id, fields)
        return post
    }

    private fun translate(
        type: TranslationContentType,
        id: Long,
        fieldsJson: String,
    ) {
        translationRepository.saveAndFlush(
            ContentTranslation(
                contentType = type,
                contentKey = id.toString(),
                locale = "en",
                sourceHash = "hash-$id",
                status = TranslationStatus.VISIBLE,
                fieldsJson = fieldsJson,
            ),
        )
    }

    private fun lookup(
        type: TranslationContentType,
        id: Long,
    ): TranslationLookupResult = queryService.lookup("en", listOf(TranslationTarget(type, id.toString()))).single()

    private fun member(): User {
        val token =
            UUID
                .randomUUID()
                .toString()
                .replace("-", "")
                .take(TOKEN_LENGTH)
        return userRepository.save(User.of("th$token@test.com", "h$token", UserRole.USER))
    }

    companion object {
        private const val TRANSLATED_TITLE = "Seoul night view picks"
        private const val TOKEN_LENGTH = 8
    }
}
