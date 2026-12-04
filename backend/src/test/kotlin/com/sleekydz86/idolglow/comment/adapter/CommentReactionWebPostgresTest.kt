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
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActions
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.ObjectMapper
import java.util.UUID

@DisplayName("댓글 평가·신고 REST·GraphQL 권한")
class CommentReactionWebPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var jwtProvider: JwtProvider

    @Autowired private lateinit var commentUseCase: ContentCommentUseCase

    @Autowired private lateinit var userJpaRepository: UserJpaRepository

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    private val objectMapper = ObjectMapper()

    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply<DefaultMockMvcBuilder>(springSecurity()).build()
    }

    @DisplayName("비로그인 평가 요청은 401 이고 평가가 남지 않는다")
    @Test
    fun anonymousReactionUnauthorized() {
        // given
        val commentId = comment(member())

        // when
        val result = mockMvc.perform(json(put("/api/comments/$commentId/reaction"), mapOf("reaction" to "LIKE"), null))

        // then
        result.andExpect(status().isUnauthorized)
        assertEquals(0, reactionRows(commentId))
    }

    @DisplayName("회원은 REST 로 평가하고 수를 돌려받는다")
    @Test
    fun memberReactsOverRest() {
        // given
        val commentId = comment(member())

        // when
        val request = json(put("/api/comments/$commentId/reaction"), mapOf("reaction" to "DISLIKE"), member())
        val result = mockMvc.perform(request)

        // then
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.reaction").value("DISLIKE"))
            .andExpect(jsonPath("$.likeCount").value(0))
            .andExpect(jsonPath("$.dislikeCount").value(1))
        assertEquals(1, reactionRows(commentId))
    }

    @DisplayName("허용 목록 밖 평가 값은 400 이고 평가가 남지 않는다")
    @Test
    fun unknownReactionRejected() {
        // given
        val commentId = comment(member())

        // when
        val request = json(put("/api/comments/$commentId/reaction"), mapOf("reaction" to "LOVE"), member())
        val result = mockMvc.perform(request)

        // then
        result.andExpect(status().isBadRequest)
        assertEquals(0, reactionRows(commentId))
    }

    @DisplayName("비로그인 GraphQL 신고는 오류이고 신고가 남지 않는다")
    @Test
    fun anonymousGraphQlReportRejected() {
        // given
        val commentId = comment(member())

        // when
        val result = graphql("mutation { reportComment(commentId: \"$commentId\") { reportCount } }", null)

        // then
        result.andExpect(jsonPath("$.errors").exists()).andExpect(jsonPath("$.data.reportComment").doesNotExist())
        assertEquals(0, reportRows(commentId))
    }

    @DisplayName("회원은 GraphQL 가림 풀기를 부를 수 없고 가림이 그대로다")
    @Test
    fun memberCannotUnblindOverGraphQl() {
        // given
        val commentId = comment(member())
        graphql("mutation { adminBlindComment(commentId: \"$commentId\") { blinded } }", member(UserRole.ADMIN))

        // when
        val result = graphql("mutation { adminUnblindComment(commentId: \"$commentId\") { blinded } }", member())

        // then
        result.andExpect(jsonPath("$.errors").exists()).andExpect(jsonPath("$.data.adminUnblindComment").doesNotExist())
        assertEquals(true, blinded(commentId))
    }

    @DisplayName("내 댓글 신고는 400 과 COMMENT_SELF_REPORT 를 돌려준다")
    @Test
    fun selfReportReturnsErrorCode() {
        // given
        val writer = member()
        val commentId = comment(writer)

        // when
        val result = mockMvc.perform(json(post("/api/comments/$commentId/reports"), mapOf("reason" to "내 글"), writer))

        // then
        result.andExpect(status().isBadRequest).andExpect(jsonPath("$.errorCode").value("COMMENT_SELF_REPORT"))
        assertEquals(0, reportRows(commentId))
    }

    @DisplayName("관리자 신고 목록은 비로그인 401, 회원 403, 관리자 200 이다")
    @Test
    fun adminReportListRequiresAdmin() {
        // given
        val request = { get("/api/admin/comments/reports") }

        // when
        val anonymous = mockMvc.perform(request())
        val memberResult = mockMvc.perform(request().header(HttpHeaders.AUTHORIZATION, bearer(member())))
        val adminResult = mockMvc.perform(request().header(HttpHeaders.AUTHORIZATION, bearer(member(UserRole.ADMIN))))

        // then
        anonymous.andExpect(status().isUnauthorized)
        memberResult.andExpect(status().isForbidden)
        adminResult.andExpect(status().isOk).andExpect(jsonPath("$.items").isArray)
    }

    @DisplayName("회원은 관리자 가리기를 부를 수 없고 댓글은 그대로다")
    @Test
    fun memberCannotBlind() {
        // given
        val commentId = comment(member())

        // when
        val request = post("/api/admin/comments/$commentId/blind").header(HttpHeaders.AUTHORIZATION, bearer(member()))
        val result = mockMvc.perform(request)

        // then
        result.andExpect(status().isForbidden)
        assertEquals(false, blinded(commentId))
    }

    @DisplayName("비로그인 GraphQL 평가는 오류이고 평가가 남지 않는다")
    @Test
    fun anonymousGraphQlReactionRejected() {
        // given
        val commentId = comment(member())

        // when
        val mutation = "mutation { setCommentReaction(commentId: \"$commentId\", reaction: \"LIKE\") { reaction } }"
        val result = graphql(mutation, null)

        // then
        result.andExpect(jsonPath("$.errors").exists()).andExpect(jsonPath("$.data.setCommentReaction").doesNotExist())
        assertEquals(0, reactionRows(commentId))
    }

    @DisplayName("회원은 GraphQL 로 평가하고 신고한다")
    @Test
    fun memberReactsAndReportsOverGraphQl() {
        // given
        val commentId = comment(member())
        val voter = member()

        // when
        val reaction =
            graphql(
                "mutation { setCommentReaction(commentId: \"$commentId\", reaction: \"LIKE\") { reaction likeCount } }",
                voter,
            )
        val report =
            graphql(
                "mutation { reportComment(commentId: \"$commentId\", reason: \"광고\") { reportCount blinded } }",
                voter,
            )

        // then
        reaction
            .andExpect(jsonPath("$.data.setCommentReaction.reaction").value("LIKE"))
            .andExpect(jsonPath("$.data.setCommentReaction.likeCount").value(1))
        report
            .andExpect(jsonPath("$.data.reportComment.reportCount").value(1))
            .andExpect(jsonPath("$.data.reportComment.blinded").value(false))
        assertEquals(1, reactionRows(commentId))
        assertEquals(1, reportRows(commentId))
    }

    @DisplayName("회원은 GraphQL 관리자 조회와 가리기를 부를 수 없고 관리자는 부를 수 있다")
    @Test
    fun graphQlAdminOperationsRequireAdmin() {
        // given
        val commentId = comment(member())
        val blindMutation = "mutation { adminBlindComment(commentId: \"$commentId\") { blinded } }"

        // when
        val memberQuery = graphql("{ adminCommentReports { totalElements } }", member())
        val memberBlind = graphql(blindMutation, member())
        val blindedByMember = blinded(commentId)
        val adminBlind = graphql(blindMutation, member(UserRole.ADMIN))

        // then
        memberQuery
            .andExpect(jsonPath("$.errors").exists())
            .andExpect(jsonPath("$.data.adminCommentReports").doesNotExist())
        memberBlind.andExpect(jsonPath("$.errors").exists())
        assertEquals(false, blindedByMember)
        adminBlind.andExpect(jsonPath("$.data.adminBlindComment.blinded").value(true))
        assertEquals(true, blinded(commentId))
    }

    private fun json(
        builder: MockHttpServletRequestBuilder,
        body: Map<String, String>,
        user: User?,
    ): MockHttpServletRequestBuilder {
        val request = builder.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body))
        user?.let { request.header(HttpHeaders.AUTHORIZATION, bearer(it)) }
        return request
    }

    private fun graphql(
        query: String,
        user: User?,
    ): ResultActions {
        val request = json(post("/graphql"), mapOf("query" to query), user)
        val result = mockMvc.perform(request)
        val mvcResult = result.andReturn()
        return if (mvcResult.request.isAsyncStarted) mockMvc.perform(asyncDispatch(mvcResult)) else result
    }

    private fun comment(writer: User): Long {
        val key = UUID.randomUUID().toString().take(12)
        return commentUseCase
            .create(
                CreateContentCommentCommand(
                    userId = writer.id,
                    targetType = ContentTargetType.ARTICLE,
                    targetKey = key,
                    targetTitle = "제목 $key",
                    targetPath = "/contents/$key",
                    contentMarkdown = "권한 확인 댓글",
                    parentId = null,
                ),
            ).id
    }

    private fun reactionRows(commentId: Long): Int =
        jdbcTemplate.queryForObject(
            "select (select count(*) from content_likes where target_type = 'CONTENT_COMMENT' and target_key = ?) " +
                "+ (select count(*) from comment_dislikes where comment_id = ?)",
            Int::class.java,
            commentId.toString(),
            commentId,
        )!!

    private fun reportRows(commentId: Long): Int =
        jdbcTemplate.queryForObject(
            "select count(*) from comment_reports where comment_id = ?",
            Int::class.java,
            commentId,
        )!!

    private fun blinded(commentId: Long): Boolean =
        jdbcTemplate.queryForObject(
            "select blinded from content_comments where id = ?",
            Boolean::class.java,
            commentId,
        )!!

    private fun bearer(user: User): String = "Bearer ${jwtProvider.generateToken(user.id, user.role).accessToken}"

    private fun member(role: UserRole = UserRole.USER): User {
        val suffix =
            UUID
                .randomUUID()
                .toString()
                .replace("-", "")
                .take(8)
        val user = User(email = "cw$suffix@test.com", nickname = Nickname.of("w$suffix"), role = role)
        return userJpaRepository.save(user)
    }
}
