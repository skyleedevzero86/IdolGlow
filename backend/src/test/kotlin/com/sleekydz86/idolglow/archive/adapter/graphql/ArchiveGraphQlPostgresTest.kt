package com.sleekydz86.idolglow.archive.adapter.graphql

import com.sleekydz86.idolglow.archive.application.ArchiveDeadLetterService
import com.sleekydz86.idolglow.archive.application.ArchiveMetaProjectionService
import com.sleekydz86.idolglow.archive.application.FailedArchiveChange
import com.sleekydz86.idolglow.archive.domain.ArchiveChangeMessage
import com.sleekydz86.idolglow.archive.domain.ArchiveChangeSnapshot
import com.sleekydz86.idolglow.global.support.IdolGlowDateTimes
import com.sleekydz86.idolglow.glowfeed.GlowFeedFixture
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.ApplicationContext
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.time.LocalDate
import java.util.UUID

@DisplayName("아카이브 GraphQL 조회와 변경 (Postgres)")
class ArchiveGraphQlPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var applicationContext: ApplicationContext

    @Autowired private lateinit var archiveDeadLetterService: ArchiveDeadLetterService

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var objectMapper: ObjectMapper

    private lateinit var mockMvc: MockMvc

    private lateinit var fixture: GlowFeedFixture

    private lateinit var article: GlowFeedFixture.FeedArticle

    private var adminId: Long = 0

    @BeforeEach
    fun setUp() {
        mockMvc =
            MockMvcBuilders
                .webAppContextSetup(context)
                .apply<DefaultMockMvcBuilder>(springSecurity())
                .build()
        clean()
        fixture = GlowFeedFixture(applicationContext)
        adminId = fixture.member().id
        article = fixture.article(LocalDate.now(IdolGlowDateTimes.ZONE), "${fixture.token} 강좌 글 😀 日本語 中文")
    }

    @AfterEach
    fun tearDown() {
        jdbcTemplate.update("delete from admin_audit_logs where admin_user_id = ?", adminId)
        jdbcTemplate.update("delete from archive_course_details where article_id = ?", article.id)
        fixture.cleanup()
        clean()
    }

    @DisplayName("관리자는 GraphQL 로 학교를 등록하고 고치고 지운다")
    @Test
    fun adminManagesSchool() {
        // given
        val input = schoolInput("한빛예술학교 😀 日本語 中文")

        // when
        val created = graphql(CREATE_SCHOOL, mapOf("input" to input), ADMIN)
        val id = created.at("/data/createArchiveSchool/id").asString()
        val updated = graphql(UPDATE_SCHOOL, mapOf("id" to id, "input" to schoolInput("새빛예술학교")), ADMIN)
        val nameAfterUpdate = storedSchoolNames()
        val deleted = graphql(DELETE_SCHOOL, mapOf("id" to id), ADMIN)

        // then
        assertEquals("한빛예술학교 😀 日本語 中文", created.at("/data/createArchiveSchool/name").asString())
        assertEquals("2027-03-02", created.at("/data/createArchiveSchool/terms/0/startsAt").asString())
        assertEquals(1, created.at("/data/createArchiveSchool/version").asInt())
        assertEquals(2, updated.at("/data/updateArchiveSchool/version").asInt())
        assertEquals(listOf("새빛예술학교"), nameAfterUpdate)
        assertEquals(true, deleted.at("/data/deleteArchiveSchool").asBoolean())
        assertEquals(emptyList<String>(), storedSchoolNames())
    }

    @DisplayName("날짜 모양이 틀린 학교 등록은 BAD_REQUEST 오류이고 아무것도 저장하지 않는다")
    @Test
    fun rejectsMalformedSchoolDate() {
        // given
        val input = schoolInput("한빛예술학교") + mapOf("applyEndsAt" to "2027/02/10")

        // when
        val result = graphql(CREATE_SCHOOL, mapOf("input" to input), ADMIN)

        // then
        assertEquals("BAD_REQUEST", result.at("/errors/0/extensions/errorCode").asString())
        assertEquals(400, result.at("/errors/0/extensions/status").asInt())
        assertEquals(emptyList<String>(), storedSchoolNames())
    }

    @DisplayName("이름이 공백뿐인 학교 등록은 ARCHIVE_SCHOOL_INVALID 이고 저장하지 않는다")
    @Test
    fun rejectsBlankSchoolName() {
        // given
        val input = schoolInput("   ")

        // when
        val result = graphql(CREATE_SCHOOL, mapOf("input" to input), ADMIN)

        // then
        assertEquals("ARCHIVE_SCHOOL_INVALID", result.at("/errors/0/extensions/errorCode").asString())
        assertEquals(emptyList<String>(), storedSchoolNames())
    }

    @DisplayName("묶음이 빈 글 분류는 ARCHIVE_CLASSIFICATION_INVALID 이고 글의 분류가 그대로다")
    @Test
    fun rejectsEmptyGroup() {
        // given
        val variables = articleVariables() + mapOf("input" to mapOf("group" to ""))

        // when
        val result = graphql(CLASSIFY, variables, ADMIN)

        // then
        assertEquals("ARCHIVE_CLASSIFICATION_INVALID", result.at("/errors/0/extensions/errorCode").asString())
        assertEquals(0, count("select archive_version from idolglow_articles where id = ${article.id}"))
    }

    @DisplayName("수강료가 없는 강좌 상세는 ARCHIVE_COURSE_INVALID 이고 저장하지 않는다")
    @Test
    fun rejectsCourseWithoutFee() {
        // given
        classifyAsCourse()
        val variables = articleVariables() + mapOf("input" to courseInput() - "fee")

        // when
        val result = graphql(PUT_COURSE, variables, ADMIN)

        // then
        assertEquals("ARCHIVE_COURSE_INVALID", result.at("/errors/0/extensions/errorCode").asString())
        assertEquals(0, count("select count(*) from archive_course_details where article_id = ${article.id}"))
    }

    @DisplayName("모르는 정렬 값으로 탭 목록을 읽으면 BAD_REQUEST 오류다")
    @Test
    fun rejectsUnknownSort() {
        // given
        val query = "{ archiveArticles(sort: \"newest\") { totalElements } }"

        // when
        val result = graphql(query, emptyMap(), ANONYMOUS)

        // then
        assertEquals("BAD_REQUEST", result.at("/errors/0/extensions/errorCode").asString())
        assertEquals(400, result.at("/errors/0/extensions/status").asInt())
    }

    @DisplayName("기본값이 있는 인자에 null 을 넣으면 기본값으로 읽는다")
    @Test
    fun explicitNullUsesDefaults() {
        // given
        classifyAsCourse()
        recordDeadLetter()
        val articles = "{ archiveArticles(sort: null, page: null, size: null) { page size items { articleSlug } } }"
        val deadLetters = "{ adminArchiveDeadLetters(pendingOnly: null) { id } }"

        // when
        val listed = graphql(articles, emptyMap(), ANONYMOUS)
        val pending = graphql(deadLetters, emptyMap(), ADMIN)

        // then
        assertEquals(true, listed.path("errors").isMissingNode)
        assertEquals(listOf(0, 12), listOf("page", "size").map { listed.at("/data/archiveArticles/$it").asInt() })
        assertEquals(true, pending.path("errors").isMissingNode)
        assertEquals(1, pending.at("/data/adminArchiveDeadLetters").size())
    }

    @DisplayName("로그인하지 않으면 관리자용 조회와 변경 11개가 모두 UNAUTHORIZED 이고 저장된 것이 그대로다")
    @Test
    fun anonymousCannotUseAdminOperations() {
        // given
        val operations = seededAdminOperations()
        val before = storedState()

        // when
        val results = operations.map { (name, call) -> name to classification(call(ANONYMOUS)) }

        // then
        assertEquals(operations.map { it.first to "UNAUTHORIZED" }, results)
        assertEquals(before, storedState())
    }

    @DisplayName("관리자가 아닌 회원은 관리자용 조회와 변경 11개가 모두 FORBIDDEN 이고 저장된 것이 그대로다")
    @Test
    fun memberCannotUseAdminOperations() {
        // given
        val operations = seededAdminOperations()
        val before = storedState()

        // when
        val results = operations.map { (name, call) -> name to classification(call(MEMBER)) }

        // then
        assertEquals(operations.map { it.first to "FORBIDDEN" }, results)
        assertEquals(before, storedState())
    }

    @DisplayName("관리자가 분류한 글은 로그인하지 않아도 탭 목록에 나오고 분류를 빼면 사라진다")
    @Test
    fun classifiedArticleAppearsInTabList() {
        // given
        val slugs = articleVariables()
        val classify = slugs + mapOf("input" to mapOf("group" to "glow", "subMenu" to COURSE_SUB_MENU))

        // when
        val classified = graphql(CLASSIFY, classify, ADMIN)
        val found = graphql(CLASSIFICATION, slugs, ADMIN)
        graphql(PUT_COURSE, slugs + mapOf("input" to courseInput()), ADMIN)
        val listed = listedSlugs()
        val removed = graphql(REMOVE_CLASSIFICATION, slugs, ADMIN)
        val listedAfter = listedSlugs()
        val foundAfter = graphql(CLASSIFICATION, slugs, ADMIN)

        // then
        assertEquals(COURSE_SUB_MENU, classified.at("/data/classifyArchiveArticle/subMenu").asString())
        assertEquals("glow", found.at("/data/adminArchiveClassification/group").asString())
        assertEquals(1, found.at("/data/adminArchiveClassification/version").asInt())
        assertEquals(listOf(article.articleSlug), listed)
        assertEquals(true, removed.at("/data/removeArchiveClassification").asBoolean())
        assertEquals(emptyList<String>(), listedAfter)
        assertEquals(true, foundAfter.at("/data/adminArchiveClassification/group").isNull)
    }

    @DisplayName("관리자가 넣은 강좌 상세는 로그인하지 않아도 읽히고 목록에 오르며 지우면 ARCHIVE_COURSE_NOT_FOUND 이고 목록에서 빠진다")
    @Test
    fun courseIsReadableUntilRemoved() {
        // given
        val slugs = articleVariables()
        classifyAsCourse()
        val listedWithoutCourse = listedSlugs()
        val everythingWithoutCourse = listedSlugs(emptyMap())

        // when
        val put = graphql(PUT_COURSE, slugs + mapOf("input" to courseInput()), ADMIN)
        val publicRead = graphql(COURSE, slugs, ANONYMOUS)
        val adminRead = graphql(ADMIN_COURSE, slugs, ADMIN)
        val listedWithCourse = listedSlugs()
        val everythingWithCourse = listedSlugs(emptyMap())
        val removed = graphql(REMOVE_COURSE, slugs, ADMIN)
        val readAfter = graphql(COURSE, slugs, ANONYMOUS)
        val listedAfterRemove = listedSlugs()

        // then
        assertEquals(60_000, put.at("/data/putArchiveCourse/fee").asInt())
        assertEquals("서울 성수동 😀 日本語 中文", publicRead.at("/data/archiveCourse/place").asString())
        assertEquals("1주차 기초", publicRead.at("/data/archiveCourse/weeks/0").asString())
        assertEquals("답", publicRead.at("/data/archiveCourse/faqs/0/answer").asString())
        assertEquals(article.id.toString(), adminRead.at("/data/adminArchiveCourse/articleId").asString())
        assertEquals(true, removed.at("/data/removeArchiveCourse").asBoolean())
        assertEquals("ARCHIVE_COURSE_NOT_FOUND", readAfter.at("/errors/0/extensions/errorCode").asString())
        assertEquals(0, count("select count(*) from archive_course_details where article_id = ${article.id}"))
        assertEquals(emptyList<String>(), listedWithoutCourse)
        assertEquals(emptyList<String>(), everythingWithoutCourse)
        assertEquals(listOf(article.articleSlug), listedWithCourse)
        assertEquals(listOf(article.articleSlug), everythingWithCourse)
        assertEquals(emptyList<String>(), listedAfterRemove)
    }

    @DisplayName("추천 강좌가 아닌 글에 강좌 상세를 넣으면 ARCHIVE_COURSE_NOT_ALLOWED 이고 저장하지 않는다")
    @Test
    fun rejectsCourseOnOtherSubMenu() {
        // given
        val slugs = articleVariables()
        graphql(CLASSIFY, slugs + mapOf("input" to mapOf("group" to "news")), ADMIN)

        // when
        val put = graphql(PUT_COURSE, slugs + mapOf("input" to courseInput()), ADMIN)

        // then
        assertEquals("ARCHIVE_COURSE_NOT_ALLOWED", put.at("/errors/0/extensions/errorCode").asString())
        assertEquals(0, count("select count(*) from archive_course_details where article_id = ${article.id}"))
    }

    @DisplayName("관리자는 실패 목록을 읽고 다시 처리하며 두 번째 다시 처리는 ARCHIVE_DEAD_LETTER_ALREADY_REPROCESSED 다")
    @Test
    fun adminReprocessesDeadLetterOnce() {
        // given
        val eventId = recordDeadLetter()

        // when
        val listed = graphql(DEAD_LETTERS, emptyMap(), ADMIN)
        val id = listed.at("/data/adminArchiveDeadLetters/0/id").asString()
        val reprocessed = graphql(REPROCESS, mapOf("id" to id), ADMIN)
        val again = graphql(REPROCESS, mapOf("id" to id), ADMIN)
        val pendingAfter = graphql(DEAD_LETTERS, emptyMap(), ADMIN)

        // then
        assertEquals(eventId, listed.at("/data/adminArchiveDeadLetters/0/eventId").asString())
        assertEquals("APPLIED", reprocessed.at("/data/reprocessArchiveDeadLetter/result").asString())
        assertEquals(id, reprocessed.at("/data/reprocessArchiveDeadLetter/deadLetter/id").asString())
        assertEquals(true, TIMESTAMP.matches(listed.at("/data/adminArchiveDeadLetters/0/failedAt").asString()))
        assertEquals(
            true,
            TIMESTAMP.matches(reprocessed.at("/data/reprocessArchiveDeadLetter/deadLetter/reprocessedAt").asString()),
        )
        assertEquals("ARCHIVE_DEAD_LETTER_ALREADY_REPROCESSED", again.at("/errors/0/extensions/errorCode").asString())
        assertEquals(0, pendingAfter.at("/data/adminArchiveDeadLetters").size())
        assertEquals(1, count("select count(*) from archive_meta_projection where target_id = $META_TARGET"))
    }

    private fun seededAdminOperations(): List<Pair<String, (Actor) -> JsonNode>> {
        val schoolId = graphql(CREATE_SCHOOL, mapOf("input" to schoolInput("한빛예술학교")), ADMIN)
        val id = schoolId.at("/data/createArchiveSchool/id").asString()
        classifyAsCourse()
        val slugs = articleVariables()
        graphql(PUT_COURSE, slugs + mapOf("input" to courseInput()), ADMIN)
        recordDeadLetter()
        val deadLetterId = "${jdbcTemplate.queryForObject("select id from archive_dead_letter", Long::class.java)}"
        val news = slugs + mapOf("input" to mapOf("group" to "news"))
        val calls: List<Pair<String, Pair<String, Map<String, Any>>>> =
            listOf(
                "createArchiveSchool" to (CREATE_SCHOOL to mapOf("input" to schoolInput("다른 학교"))),
                "updateArchiveSchool" to (UPDATE_SCHOOL to mapOf("id" to id, "input" to schoolInput("바뀐 학교"))),
                "deleteArchiveSchool" to (DELETE_SCHOOL to mapOf("id" to id)),
                "classifyArchiveArticle" to (CLASSIFY to news),
                "removeArchiveClassification" to (REMOVE_CLASSIFICATION to slugs),
                "putArchiveCourse" to (PUT_COURSE to slugs + mapOf("input" to courseInput() + mapOf("fee" to 1))),
                "removeArchiveCourse" to (REMOVE_COURSE to slugs),
                "reprocessArchiveDeadLetter" to (REPROCESS to mapOf("id" to deadLetterId)),
                "adminArchiveCourse" to (ADMIN_COURSE to slugs),
                "adminArchiveClassification" to (CLASSIFICATION to slugs),
                "adminArchiveDeadLetters" to (DEAD_LETTERS to emptyMap()),
            )
        return calls.map { (name, call) -> name to { actor: Actor -> graphql(call.first, call.second, actor) } }
    }

    private fun classification(result: JsonNode): String {
        val data = result.path("data")
        val hasData = data.isObject && data.values().any { !it.isNull }
        return if (hasData) "DATA" else result.at("/errors/0/extensions/classification").asString()
    }

    private fun storedState(): List<String> =
        listOf(
            "select string_agg(name || ':' || version, ',' order by id) from archive_schools",
            "select archive_group || ':' || archive_sub_menu || ':' || archive_version " +
                "from idolglow_articles where id = ${article.id}",
            "select fee::text from archive_course_details where article_id = ${article.id}",
            "select count(*)::text from archive_dead_letter where reprocessed_at is null",
            "select count(*)::text from archive_outbox",
            "select count(*)::text from archive_meta_projection",
        ).map { jdbcTemplate.queryForObject(it, String::class.java).orEmpty() }

    private fun classifyAsCourse() {
        val input = mapOf("group" to "glow", "subMenu" to COURSE_SUB_MENU)
        graphql(CLASSIFY, articleVariables() + mapOf("input" to input), ADMIN)
    }

    private fun listedSlugs(
        variables: Map<String, Any> = mapOf("group" to "glow", "sub" to COURSE_SUB_MENU),
    ): List<String> {
        val items = graphql(ARTICLES, variables, ANONYMOUS).at("/data/archiveArticles/items")
        return items.values().map { it.path("articleSlug").asString() }.filter { it == article.articleSlug }
    }

    private fun recordDeadLetter(): String {
        val message =
            ArchiveChangeMessage(
                eventId = UUID.randomUUID().toString(),
                changeType = "CREATED",
                targetType = "ARTICLE",
                targetId = META_TARGET,
                version = 1,
                occurredAt = "2026-12-08T10:00:00+09:00",
                snapshot = ArchiveChangeSnapshot("실패했던 글", "요약", listOf("여행"), "travel", "mustEat", false),
            )
        val payload = objectMapper.writeValueAsString(message)
        archiveDeadLetterService.record(
            FailedArchiveChange(ArchiveMetaProjectionService.CONSUMER, payload, ERROR_TYPE, message.eventId),
        )
        return message.eventId
    }

    private fun graphql(
        query: String,
        variables: Map<String, Any>,
        actor: Actor,
    ): JsonNode {
        val content = objectMapper.writeValueAsString(mapOf("query" to query, "variables" to variables))
        val request = post("/graphql").contentType(MediaType.APPLICATION_JSON).content(content)
        authenticationOf(actor)?.let { request.with(authentication(it)) }
        val result = mockMvc.perform(request).andReturn()
        val finished = if (result.request.isAsyncStarted) mockMvc.perform(asyncDispatch(result)).andReturn() else result
        return objectMapper.readTree(finished.response.contentAsString)
    }

    private fun authenticationOf(actor: Actor): UsernamePasswordAuthenticationToken? =
        when (actor) {
            Actor.ANONYMOUS -> null
            Actor.ADMIN -> token("ROLE_ADMIN")
            Actor.MEMBER -> token("ROLE_USER")
        }

    private fun token(role: String): UsernamePasswordAuthenticationToken =
        UsernamePasswordAuthenticationToken("$adminId", "", listOf(SimpleGrantedAuthority(role)))

    private fun articleVariables(): Map<String, Any> =
        mapOf("issueSlug" to article.issueSlug, "articleSlug" to article.articleSlug)

    private fun schoolInput(name: String): Map<String, Any> =
        mapOf(
            "name" to name,
            "region" to "seoul",
            "course" to "regular",
            "classTime" to "morning",
            "tuition" to 1_800_000,
            "applicationFee" to 60_000,
            "applyStartsAt" to "2027-01-10",
            "applyEndsAt" to "2027-02-10",
            "terms" to listOf(TERM),
            "perks" to listOf("housing"),
            "imageUrls" to listOf("https://example.com/school.jpg"),
            "partner" to true,
            "intro" to "소개",
        )

    private fun courseInput(): Map<String, Any> =
        mapOf(
            "fee" to 60_000,
            "capacity" to "12명",
            "classTime" to "매주 토요일 14:00~16:00",
            "place" to "서울 성수동 😀 日本語 中文",
            "supplies" to "편한 옷",
            "intro" to "소개",
            "weeks" to listOf("1주차 기초"),
            "faqs" to listOf(mapOf("question" to "질문", "answer" to "답")),
        )

    private fun storedSchoolNames(): List<String> =
        jdbcTemplate.queryForList("select name from archive_schools order by id", String::class.java)

    private fun count(sql: String): Int = jdbcTemplate.queryForObject(sql, Int::class.java)!!

    private fun clean() {
        jdbcTemplate.update("delete from archive_dead_letter")
        jdbcTemplate.update("delete from archive_meta_projection")
        jdbcTemplate.update("delete from consumed_event where consumer_name like 'archive-%'")
        jdbcTemplate.update("delete from archive_outbox")
        jdbcTemplate.update("delete from archive_school_terms")
        jdbcTemplate.update("delete from archive_schools")
    }

    private enum class Actor { ANONYMOUS, MEMBER, ADMIN }

    companion object {
        private val ANONYMOUS = Actor.ANONYMOUS
        private val MEMBER = Actor.MEMBER
        private val ADMIN = Actor.ADMIN
        private val TERM =
            mapOf("year" to 2027, "season" to "spring", "startsAt" to "2027-03-02", "endsAt" to "2027-05-20")
        private val TIMESTAMP = Regex("""\d{4}-\d{2}-\d{2}T\d{2}:\d{2}.*""")
        private const val META_TARGET = 9_700_001L
        private const val COURSE_SUB_MENU = "glowRecommendedCourse"
        private const val ERROR_TYPE = "org.springframework.dao.CannotAcquireLockException"
        private const val SLUGS = "(\$issueSlug: String!, \$articleSlug: String!"
        private const val SLUG_ARGS = "(issueSlug: \$issueSlug, articleSlug: \$articleSlug"
        private const val SCHOOL_FIELDS = "{ id name version terms { startsAt } }"
        private const val COURSE_FIELDS = "{ articleId fee place weeks faqs { question answer } }"
        private const val CLASSIFICATION_FIELDS = "{ articleId group subMenu membersOnly version }"
        private const val CREATE_SCHOOL =
            "mutation(\$input: ArchiveSchoolInput!) { createArchiveSchool(input: \$input) $SCHOOL_FIELDS }"
        private const val UPDATE_SCHOOL =
            "mutation(\$id: ID!, \$input: ArchiveSchoolInput!) " +
                "{ updateArchiveSchool(id: \$id, input: \$input) $SCHOOL_FIELDS }"
        private const val DELETE_SCHOOL = "mutation(\$id: ID!) { deleteArchiveSchool(id: \$id) }"
        private const val CLASSIFY =
            "mutation$SLUGS, \$input: ArchiveClassificationInput!) " +
                "{ classifyArchiveArticle$SLUG_ARGS, input: \$input) $CLASSIFICATION_FIELDS }"
        private const val REMOVE_CLASSIFICATION = "mutation$SLUGS) { removeArchiveClassification$SLUG_ARGS) }"
        private const val CLASSIFICATION =
            "query$SLUGS) { adminArchiveClassification$SLUG_ARGS) $CLASSIFICATION_FIELDS }"
        private const val PUT_COURSE =
            "mutation$SLUGS, \$input: ArchiveCourseInput!) " +
                "{ putArchiveCourse$SLUG_ARGS, input: \$input) $COURSE_FIELDS }"
        private const val REMOVE_COURSE = "mutation$SLUGS) { removeArchiveCourse$SLUG_ARGS) }"
        private const val COURSE = "query$SLUGS) { archiveCourse$SLUG_ARGS) $COURSE_FIELDS }"
        private const val ADMIN_COURSE = "query$SLUGS) { adminArchiveCourse$SLUG_ARGS) $COURSE_FIELDS }"
        private const val DEAD_LETTERS = "{ adminArchiveDeadLetters { id consumerName eventId errorType failedAt } }"
        private const val REPROCESS =
            "mutation(\$id: ID!) { reprocessArchiveDeadLetter(id: \$id) { result deadLetter { id reprocessedAt } } }"
        private const val ARTICLES =
            "query(\$group: String, \$sub: String) { archiveArticles(size: 50, archiveGroup: \$group, " +
                "archiveSubMenu: \$sub) { totalElements hasNext items { articleSlug title archiveSubMenu likeCount } } }"
    }
}
