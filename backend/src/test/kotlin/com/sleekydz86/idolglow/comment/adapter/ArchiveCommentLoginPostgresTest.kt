package com.sleekydz86.idolglow.comment.adapter

import com.sleekydz86.idolglow.comment.application.dto.CreateContentCommentCommand
import com.sleekydz86.idolglow.comment.application.port.`in`.ContentCommentUseCase
import com.sleekydz86.idolglow.global.adapter.security.JwtProvider
import com.sleekydz86.idolglow.global.support.ContentTargetType
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.vo.Nickname
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import com.sleekydz86.idolglow.user.user.infrastructure.UserJpaRepository
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpHeaders
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import java.util.UUID

@DisplayName("아카이브 댓글 조회 로그인 필수")
class ArchiveCommentLoginPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var jwtProvider: JwtProvider

    @Autowired private lateinit var commentUseCase: ContentCommentUseCase

    @Autowired private lateinit var userJpaRepository: UserJpaRepository

    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply<DefaultMockMvcBuilder>(springSecurity()).build()
    }

    @DisplayName("R1·R2 비로그인 아카이브 댓글 조회는 401 UNAUTHENTICATED 이고 댓글을 주지 않는다")
    @Test
    fun anonymousArchiveCommentsUnauthorized() {
        // given
        val key = commentOn(ContentTargetType.ARCHIVE)

        // when
        val result = mockMvc.perform(comments("ARCHIVE", key))

        // then
        result
            .andExpect(status().isUnauthorized)
            .andExpect(jsonPath("$.errorCode").value("UNAUTHENTICATED"))
            .andExpect(jsonPath("$.items").doesNotExist())
            .andExpect(jsonPath("$.totalElements").doesNotExist())
    }

    @DisplayName("R4 대소문자·공백이 다른 아카이브 대상 종류도 비로그인이면 401 이다")
    @ParameterizedTest
    @ValueSource(strings = ["archive", "Archive", " ARCHIVE "])
    fun anonymousArchiveVariantsUnauthorized(targetType: String) {
        // given
        val key = commentOn(ContentTargetType.ARCHIVE)

        // when
        val result = mockMvc.perform(comments(targetType, key))

        // then
        result.andExpect(status().isUnauthorized).andExpect(jsonPath("$.errorCode").value("UNAUTHENTICATED"))
    }

    @DisplayName("R6 서명이 틀린 토큰의 아카이브 댓글 조회는 401 이고 댓글을 주지 않는다")
    @Test
    fun tamperedTokenArchiveCommentsUnauthorized() {
        // given
        val key = commentOn(ContentTargetType.ARCHIVE)
        val tampered = bearer(member()) + "x"

        // when
        val result = mockMvc.perform(comments("ARCHIVE", key).header(HttpHeaders.AUTHORIZATION, tampered))

        // then
        result.andExpect(status().isUnauthorized).andExpect(jsonPath("$.items").doesNotExist())
    }

    @DisplayName("R3 로그인한 회원의 아카이브 댓글 조회는 200 이고 댓글을 준다")
    @Test
    fun memberReadsArchiveComments() {
        // given
        val key = commentOn(ContentTargetType.ARCHIVE)

        // when
        val result = mockMvc.perform(comments("ARCHIVE", key).header(HttpHeaders.AUTHORIZATION, bearer(member())))

        // then
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.totalElements").value(1))
            .andExpect(jsonPath("$.items[0].contentMarkdown").value(COMMENT_TEXT))
    }

    @DisplayName("R5 아카이브가 아닌 대상의 댓글은 비로그인도 200 으로 조회한다")
    @Test
    fun anonymousReadsArticleComments() {
        // given
        val key = commentOn(ContentTargetType.ARTICLE)

        // when
        val result = mockMvc.perform(comments("ARTICLE", key))

        // then
        result.andExpect(status().isOk).andExpect(jsonPath("$.totalElements").value(1))
    }

    private fun comments(
        targetType: String,
        targetKey: String,
    ): MockHttpServletRequestBuilder =
        get("/api/comments")
            .param("targetType", targetType)
            .param("targetKey", targetKey)

    private fun commentOn(targetType: ContentTargetType): String {
        val key = UUID.randomUUID().toString().take(12)
        commentUseCase.create(
            CreateContentCommentCommand(
                userId = member().id,
                targetType = targetType,
                targetKey = key,
                targetTitle = "제목 $key",
                targetPath = "/archive/$key",
                contentMarkdown = COMMENT_TEXT,
                parentId = null,
            ),
        )
        return key
    }

    private fun bearer(user: User): String = "Bearer ${jwtProvider.generateToken(user.id, user.role).accessToken}"

    private fun member(): User {
        val suffix =
            UUID
                .randomUUID()
                .toString()
                .replace("-", "")
                .take(8)
        val user = User(email = "ac$suffix@test.com", nickname = Nickname.of("a$suffix"), role = UserRole.USER)
        return userJpaRepository.save(user)
    }

    companion object {
        private const val COMMENT_TEXT = "아카이브 댓글 조회 확인"
    }
}
