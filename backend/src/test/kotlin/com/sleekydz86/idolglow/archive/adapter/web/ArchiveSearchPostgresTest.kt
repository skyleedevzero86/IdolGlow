package com.sleekydz86.idolglow.archive.adapter.web

import com.ninjasquad.springmockk.MockkBean
import com.sleekydz86.idolglow.archive.application.ArchiveDeadLetterService
import com.sleekydz86.idolglow.archive.application.ArchiveSchoolAdminService
import com.sleekydz86.idolglow.archive.application.ArchiveSearchIndexService
import com.sleekydz86.idolglow.archive.application.FailedArchiveChange
import com.sleekydz86.idolglow.archive.application.port.out.ArchiveSearchIndexPort
import com.sleekydz86.idolglow.archive.domain.ArchiveContentStatus
import com.sleekydz86.idolglow.archive.domain.ArchiveChangeMessage
import com.sleekydz86.idolglow.archive.domain.ArchiveChangeSnapshot
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlace
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlaceInput
import com.sleekydz86.idolglow.archive.domain.ArchiveSchoolFixtures
import com.sleekydz86.idolglow.archive.domain.ArchiveSearchDocument
import com.sleekydz86.idolglow.archive.domain.ArchiveSearchHit
import com.sleekydz86.idolglow.archive.domain.ArchiveSearchIndexOutcome
import com.sleekydz86.idolglow.archive.domain.ArchiveTargetType
import com.sleekydz86.idolglow.archive.infrastructure.ArchiveGuidePlaceJpaRepository
import com.sleekydz86.idolglow.global.support.IdolGlowDateTimes
import com.sleekydz86.idolglow.glowfeed.GlowFeedFixture
import com.sleekydz86.idolglow.idolglowissue.application.IdolGlowArchiveClassificationService
import com.sleekydz86.idolglow.idolglowissue.application.dto.ArchiveClassificationCommand
import com.sleekydz86.idolglow.idolglowissue.domain.ArchiveArticleFilter
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import io.mockk.every
import io.mockk.verify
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
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.test.context.TestSecurityContextHolder
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.transaction.support.TransactionSynchronizationManager
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

@DisplayName("아카이브 검색의 발행 경계와 권한 (Postgres, 가짜 색인)")
@TestPropertySource(properties = ["app.archive.search.enabled=true"])
class ArchiveSearchPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var applicationContext: ApplicationContext

    @Autowired private lateinit var classificationService: IdolGlowArchiveClassificationService

    @Autowired private lateinit var archiveSchoolAdminService: ArchiveSchoolAdminService

    @Autowired private lateinit var archiveDeadLetterService: ArchiveDeadLetterService

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var placeRepository: ArchiveGuidePlaceJpaRepository

    @Autowired private lateinit var objectMapper: ObjectMapper

    @MockkBean private lateinit var archiveSearchIndexPort: ArchiveSearchIndexPort

    private lateinit var mockMvc: MockMvc

    private lateinit var fixture: GlowFeedFixture

    private lateinit var today: GlowFeedFixture.FeedArticle

    private lateinit var tomorrow: GlowFeedFixture.FeedArticle

    private lateinit var plain: GlowFeedFixture.FeedArticle

    private var adminId: Long = 0

    private var schoolId: Long = 0

    @BeforeEach
    fun setUp() {
        mockMvc =
            MockMvcBuilders
                .webAppContextSetup(context)
                .apply<DefaultMockMvcBuilder>(springSecurity())
                .build()
        fixture = GlowFeedFixture(applicationContext)
        adminId = fixture.member().id
        clean()
        val date = LocalDate.now(IdolGlowDateTimes.ZONE)
        today = fixture.article(date, "${fixture.token} 오늘 글")
        tomorrow = fixture.article(date.plusDays(1), "${fixture.token} 내일 글")
        plain = fixture.article(date, "${fixture.token} 일반 글")
        SecurityContextHolder.getContext().authentication = token("ROLE_ADMIN")
        classificationService.classify(today.issueSlug, today.articleSlug, MEMBERS_ONLY_NEWS)
        classificationService.classify(tomorrow.issueSlug, tomorrow.articleSlug, OPEN_NEWS)
        schoolId = archiveSchoolAdminService.createSchool(ArchiveSchoolFixtures.input()).id
        SecurityContextHolder.clearContext()
        TestSecurityContextHolder.clearContext()
    }

    @AfterEach
    fun tearDown() {
        SecurityContextHolder.clearContext()
        TestSecurityContextHolder.clearContext()
        clean()
        fixture.cleanup()
    }

    @DisplayName("발행일이 오늘인 호의 글은 방문자 검색에 나오고 내일인 호의 글은 나오지 않으며 관리자 검색에는 발행 전으로 나온다")
    @Test
    fun visitorSeesOnlyPublishedArticles() {
        // given
        engineFinds(article(tomorrow.id), article(today.id))

        // when
        val visitor = rest(get(VISITOR).param("q", "글"), Actor.ANONYMOUS)
        val admin = rest(get(ADMIN).param("q", "글"), Actor.ADMIN)

        // then
        assertEquals(OK to listOf("ARTICLE-${today.id}:true"), visitor.first to found(visitor.second))
        assertEquals(listOf("ARTICLE-${tomorrow.id}:false", "ARTICLE-${today.id}:true"), found(admin.second))
    }

    @DisplayName("호의 발행일을 내일로 고치면 색인을 건드리지 않아도 방문자 검색에서 바로 빠진다")
    @Test
    fun postponedIssueDisappearsAtOnce() {
        // given
        engineFinds(article(today.id))
        val before = found(rest(get(VISITOR).param("q", "글"), Actor.ANONYMOUS).second)
        val nextDay = LocalDate.now(IdolGlowDateTimes.ZONE).plusDays(1)

        // when
        jdbcTemplate.update("update idolglow_issues set issue_date = ? where slug = ?", nextDay, today.issueSlug)
        val after = found(rest(get(VISITOR).param("q", "글"), Actor.ANONYMOUS).second)

        // then
        assertEquals(listOf("ARTICLE-${today.id}:true"), before)
        assertEquals(emptyList<String>(), after)
    }

    @DisplayName("색인에 남았어도 없는 글과 없는 학교와 아카이브에 넣지 않은 글은 두 검색 모두에 나오지 않는다")
    @Test
    fun dropsHitsMissingFromDatabase() {
        // given
        engineFinds(article(MISSING_ID), article(plain.id), school(MISSING_ID), school(schoolId), article(today.id))
        val expected = listOf("SCHOOL-$schoolId:true", "ARTICLE-${today.id}:true")

        // when
        val visitor = found(rest(get(VISITOR).param("q", "글"), Actor.ANONYMOUS).second)
        val admin = found(rest(get(ADMIN).param("q", "글"), Actor.ADMIN).second)

        // then
        assertEquals(listOf(expected, expected), listOf(visitor, admin))
    }

    @DisplayName("결과에는 정해진 항목만 있고 회원 전용 글은 표시와 함께 나오며 글은 주소를 학교는 번호를 담는다")
    @Test
    fun itemCarriesLinkAndMembersOnly() {
        // given
        engineFinds(article(today.id, membersOnly = true), school(schoolId))

        // when
        val items = rest(get(VISITOR).param("q", " 글 "), Actor.ANONYMOUS).second
        val first = items.at("/items/0")
        val second = items.at("/items/1")

        // then
        assertEquals("글", items.path("query").asString())
        assertEquals(ITEM_KEYS, first.propertyNames().toSet())
        assertEquals(true, first.path("membersOnly").asBoolean())
        assertEquals(today.issueSlug to today.articleSlug, first.text("issueSlug") to first.text("articleSlug"))
        assertEquals("SCHOOL" to schoolId, second.path("targetType").asString() to second.path("targetId").asLong())
        assertEquals(true, second.path("issueSlug").isNull && second.path("articleSlug").isNull)
    }

    @DisplayName("색인에 남았어도 숨겼거나 없는 안내 장소는 나오지 않고 공개 장소는 현재 이름과 고유 이름을 담는다")
    @Test
    fun placeHitsFollowDatabaseState() {
        // given
        val shown = savePlace("searchShown", "검색 공개 식당", ArchiveContentStatus.PUBLISHED)
        val hidden = savePlace("searchHidden", "검색 숨김 식당", ArchiveContentStatus.HIDDEN)
        engineFinds(placeHit(shown.id), placeHit(hidden.id), placeHit(MISSING_ID))

        // when
        val visitor = rest(get(VISITOR).param("q", "식당"), Actor.ANONYMOUS).second
        val graphql = graphql(GRAPHQL_PLACES, Actor.ANONYMOUS)
        placeRepository.deleteAllById(listOf(shown.id, hidden.id))

        // then
        val item = visitor.at("/items/0")
        assertEquals(1, visitor.path("items").size())
        assertEquals("GUIDE_PLACE-${shown.id}:true", found(visitor).single())
        assertEquals("searchShown" to "검색 공개 식당", item.text("placeCode") to item.text("title"))
        assertEquals("FOOD", item.text("subMenu"))
        assertEquals("searchShown", graphql.at("/data/archiveSearch/items/0/placeCode").asString())
    }

    @DisplayName("글 주소를 고친 뒤에는 색인을 건드리지 않아도 결과가 새 주소를 담는다")
    @Test
    fun itemFollowsRenamedSlug() {
        // given
        engineFinds(article(today.id))
        val renamed = "${today.articleSlug}-new"

        // when
        jdbcTemplate.update("update idolglow_articles set slug = ? where id = ?", renamed, today.id)
        val item = rest(get(VISITOR).param("q", "글"), Actor.ANONYMOUS).second.at("/items/0")

        // then
        assertEquals(renamed, item.text("articleSlug"))
    }

    @DisplayName("방문자 검색은 발행 전 글이 앞에 있어도 건수만큼 발행된 글을 채운다")
    @Test
    fun visitorFillsSizeAfterDroppingUnpublished() {
        // given
        every { archiveSearchIndexPort.search("글", 2) } returns listOf(article(tomorrow.id), article(today.id))

        // when
        val visitor = found(rest(get(VISITOR).param("q", "글").param("size", "1"), Actor.ANONYMOUS).second)

        // then
        assertEquals(listOf("ARTICLE-${today.id}:true"), visitor)
    }

    @DisplayName("공백뿐인 검색어와 없는 검색어는 400 ARCHIVE_SEARCH_QUERY_INVALID 이다")
    @Test
    fun rejectsBlankQueryOverHttp() {
        // given
        val blank = get(VISITOR).param("q", "  \u00A0 ")
        val absent = get(ADMIN)

        // when
        val answers = listOf(rest(blank, Actor.ANONYMOUS), rest(absent, Actor.ADMIN))

        // then
        assertEquals(listOf(BAD_REQUEST, BAD_REQUEST), answers.map { it.first })
        assertEquals(listOf(QUERY_INVALID, QUERY_INVALID), answers.map { it.second.path("errorCode").asString() })
        verify(exactly = 0) { archiveSearchIndexPort.search(any(), any()) }
    }

    @DisplayName("REST 와 GraphQL 검색은 group 과 subMenu 를 검색 엔진에 넘긴다")
    @Test
    fun passesClassificationOverHttp() {
        // given
        every { archiveSearchIndexPort.search(any(), any(), TRAVEL_MUST_EAT) } returns listOf(article(today.id))
        val visitorRequest = get(VISITOR).param("q", "글").param("group", "travel").param("subMenu", "mustEat")
        val adminRequest = get(ADMIN).param("q", "글").param("group", "travel").param("subMenu", "mustEat")

        // when
        val visitor = found(rest(visitorRequest, Actor.ANONYMOUS).second)
        val admin = found(rest(adminRequest, Actor.ADMIN).second)
        val graphqlVisitor = graphql(GRAPHQL_VISITOR_FILTERED, Actor.ANONYMOUS)
        val graphqlAdmin = graphql(GRAPHQL_ADMIN_FILTERED, Actor.ADMIN)

        // then
        assertEquals(listOf("ARTICLE-${today.id}:true"), visitor)
        assertEquals(listOf("ARTICLE-${today.id}:true"), admin)
        assertEquals(today.id, graphqlVisitor.at("/data/archiveSearch/items/0/targetId").asLong())
        assertEquals(today.id, graphqlAdmin.at("/data/adminArchiveSearch/items/0/targetId").asLong())
        verify(exactly = 4) { archiveSearchIndexPort.search(any(), any(), TRAVEL_MUST_EAT) }
    }

    @DisplayName("모르는 묶음과 묶음 없는 하위 메뉴와 다른 묶음의 하위 메뉴는 400 ARCHIVE_CLASSIFICATION_INVALID 이다")
    @Test
    fun rejectsUnknownClassification() {
        // given
        val pairs = listOf("unknown" to null, null to "mustEat", "glow" to "mustEat", "travel" to "unknown")
        val requests =
            pairs.flatMap { (group, subMenu) ->
                listOf(VISITOR to Actor.ANONYMOUS, ADMIN to Actor.ADMIN).map { (path, actor) ->
                    val request = get(path).param("q", "글")
                    group?.let { request.param("group", it) }
                    subMenu?.let { request.param("subMenu", it) }
                    request to actor
                }
            }

        // when
        val answers = requests.map { (request, actor) -> rest(request, actor) }
        val graphqlVisitor = graphql(GRAPHQL_VISITOR_UNKNOWN, Actor.ANONYMOUS)
        val graphqlAdmin = graphql(GRAPHQL_ADMIN_UNKNOWN, Actor.ADMIN)

        // then
        assertEquals(List(8) { BAD_REQUEST }, answers.map { it.first })
        assertEquals(List(8) { CLASSIFICATION_INVALID }, answers.map { it.second.path("errorCode").asString() })
        assertEquals(CLASSIFICATION_INVALID, graphqlVisitor.at("/errors/0/extensions/errorCode").asString())
        assertEquals(CLASSIFICATION_INVALID, graphqlAdmin.at("/errors/0/extensions/errorCode").asString())
        verify(exactly = 0) { archiveSearchIndexPort.search(any(), any(), any()) }
    }

    @DisplayName("REST 와 GraphQL 검색은 targetType 을 검색 엔진에 넘긴다")
    @Test
    fun passesTargetTypeOverHttp() {
        // given
        val glow = ArchiveArticleFilter.of("glow", null)
        every { archiveSearchIndexPort.search(any(), any(), glow, ArchiveTargetType.SCHOOL) } returns emptyList()
        val visitorRequest = get(VISITOR).param("q", "글").param("group", "glow").param("targetType", "SCHOOL")
        val adminRequest = get(ADMIN).param("q", "글").param("group", "glow").param("targetType", "SCHOOL")

        // when
        val statuses = listOf(rest(visitorRequest, Actor.ANONYMOUS), rest(adminRequest, Actor.ADMIN)).map { it.first }
        val graphqlVisitor = graphql(GRAPHQL_VISITOR_SCHOOLS, Actor.ANONYMOUS)
        val graphqlAdmin = graphql(GRAPHQL_ADMIN_SCHOOLS, Actor.ADMIN)

        // then
        assertEquals(listOf(OK, OK), statuses)
        assertEquals(0, graphqlVisitor.at("/data/archiveSearch/items").size())
        assertEquals(0, graphqlAdmin.at("/data/adminArchiveSearch/items").size())
        verify(exactly = 4) { archiveSearchIndexPort.search(any(), any(), glow, ArchiveTargetType.SCHOOL) }
    }

    @DisplayName("ARTICLE 과 SCHOOL 이 아닌 targetType 은 400 ARCHIVE_SEARCH_TARGET_TYPE_INVALID 이다")
    @Test
    fun rejectsUnknownTargetType() {
        // given
        val codes = listOf("", "school", " SCHOOL ", "COURSE")
        val requests =
            codes.flatMap { code ->
                listOf(VISITOR to Actor.ANONYMOUS, ADMIN to Actor.ADMIN).map { (path, actor) ->
                    get(path).param("q", "글").param("targetType", code) to actor
                }
            }

        // when
        val answers = requests.map { (request, actor) -> rest(request, actor) }
        val graphqlVisitor = graphql(GRAPHQL_VISITOR_COURSE, Actor.ANONYMOUS)
        val graphqlAdmin = graphql(GRAPHQL_ADMIN_COURSE, Actor.ADMIN)

        // then
        assertEquals(List(8) { BAD_REQUEST }, answers.map { it.first })
        assertEquals(List(8) { TARGET_TYPE_INVALID }, answers.map { it.second.path("errorCode").asString() })
        assertEquals(TARGET_TYPE_INVALID, graphqlVisitor.at("/errors/0/extensions/errorCode").asString())
        assertEquals(TARGET_TYPE_INVALID, graphqlAdmin.at("/errors/0/extensions/errorCode").asString())
        verify(exactly = 0) { archiveSearchIndexPort.search(any(), any(), any(), any()) }
    }

    @DisplayName("빈 값과 앞뒤 공백과 대문자와 학교 목록 하위 메뉴는 400 ARCHIVE_CLASSIFICATION_INVALID 이다")
    @Test
    fun rejectsInexactClassification() {
        // given
        val pairs =
            listOf(
                "" to null,
                " travel " to null,
                "TRAVEL" to null,
                "travel" to "",
                "travel" to "MustEat",
                "glow" to "schoolList",
            )
        val requests =
            pairs.flatMap { (group, subMenu) ->
                listOf(VISITOR to Actor.ANONYMOUS, ADMIN to Actor.ADMIN).map { (path, actor) ->
                    val request = get(path).param("q", "글").param("group", group)
                    subMenu?.let { request.param("subMenu", it) }
                    request to actor
                }
            }

        // when
        val answers = requests.map { (request, actor) -> rest(request, actor) }

        // then
        assertEquals(List(12) { BAD_REQUEST }, answers.map { it.first })
        assertEquals(List(12) { CLASSIFICATION_INVALID }, answers.map { it.second.path("errorCode").asString() })
        verify(exactly = 0) { archiveSearchIndexPort.search(any(), any(), any()) }
    }

    @DisplayName("검색 엔진에 닿지 못하면 503 ARCHIVE_SEARCH_FAILED 이다")
    @Test
    fun reportsEngineFailureOverHttp() {
        // given
        every { archiveSearchIndexPort.search(any(), any()) } throws IllegalStateException("연결 실패")

        // when
        val answer = rest(get(VISITOR).param("q", "글"), Actor.ANONYMOUS)

        // then
        assertEquals(UNAVAILABLE to "ARCHIVE_SEARCH_FAILED", answer.first to answer.second.path("errorCode").asString())
    }

    @DisplayName("방문자 검색은 로그인 없이 되고 관리자 검색과 다시 만들기는 로그인이 없으면 401 일반 회원이면 403 이다")
    @Test
    fun restAuthorization() {
        // given
        engineFinds(article(today.id))
        val actors = listOf(Actor.ANONYMOUS, Actor.MEMBER)

        // when
        val visitor = actors.map { rest(get(VISITOR).param("q", "글"), it).first }
        val admin = actors.map { rest(get(ADMIN).param("q", "글"), it).first }
        val reindex = actors.map { rest(post(REINDEX), it).first }

        // then
        assertEquals(listOf(OK, OK), visitor)
        assertEquals(listOf(UNAUTHORIZED, FORBIDDEN), admin)
        assertEquals(listOf(UNAUTHORIZED, FORBIDDEN), reindex)
        verify(exactly = 0) { archiveSearchIndexPort.index(any(), any()) }
    }

    @DisplayName("GraphQL 방문자 검색은 로그인 없이 되고 관리자 검색과 다시 만들기는 UNAUTHORIZED 와 FORBIDDEN 이다")
    @Test
    fun graphqlAuthorization() {
        // given
        engineFinds(article(today.id))
        val actors = listOf(Actor.ANONYMOUS, Actor.MEMBER)

        // when
        val visitor = graphql(GRAPHQL_VISITOR, Actor.ANONYMOUS).at("/data/archiveSearch/items/0")
        val admin = actors.map { graphql(GRAPHQL_ADMIN, it).at("/errors/0/extensions/classification").asString() }
        val reindex = actors.map { graphql(GRAPHQL_REINDEX, it).at("/errors/0/extensions/classification").asString() }
        val asAdmin = graphql(GRAPHQL_ADMIN, Actor.ADMIN).at("/data/adminArchiveSearch/items/0/targetId").asLong()

        // then
        assertEquals("${today.id}" to today.articleSlug, visitor.text("targetId") to visitor.text("articleSlug"))
        assertEquals(listOf("UNAUTHORIZED", "FORBIDDEN"), admin)
        assertEquals(listOf("UNAUTHORIZED", "FORBIDDEN"), reindex)
        assertEquals(today.id, asAdmin)
        verify(exactly = 0) { archiveSearchIndexPort.index(any(), any()) }
    }

    @DisplayName("관리자의 다시 만들기는 아카이브 글과 학교를 지금 버전으로 색인하고 일반 글은 넣지 않으며 감사 기록을 남긴다")
    @Test
    fun adminReindexesEverything() {
        // given
        val documents = mutableListOf<ArchiveSearchDocument>()
        every { archiveSearchIndexPort.index(capture(documents), true) } answers {
            if (firstArg<ArchiveSearchDocument>().targetId == tomorrow.id) STALE else INDEXED
        }

        // when
        val answer = rest(post(REINDEX), Actor.ADMIN)
        val mine = documents.filter { it.targetId in setOf(today.id, tomorrow.id, plain.id, schoolId) }

        // then
        assertEquals(OK, answer.first)
        assertEquals(documents.size - 1, answer.second.path("indexed").asInt())
        assertEquals(1, answer.second.path("stale").asInt())
        assertEquals(
            listOf("ARTICLE-${today.id}:1:true", "ARTICLE-${tomorrow.id}:1:false", "SCHOOL-$schoolId:1:false"),
            mine.map { "${it.documentId}:${it.version}:${it.snapshot?.membersOnly}" },
        )
        assertEquals("${fixture.token} 오늘 글", mine.first().snapshot?.title)
        assertEquals(1, jdbcTemplate.queryForObject(AUDIT_COUNT, Int::class.java, adminId))
    }

    @DisplayName("색인 처리기의 실패한 변경을 다시 처리하면 DB 트랜잭션 밖에서 색인하고 다시 처리한 시각을 남긴다")
    @Test
    fun reprocessIndexesOutsideTransaction() {
        // given
        val deadLetterId = recordFailedIndexChange()
        val inTransaction = mutableListOf<Boolean>()
        every { archiveSearchIndexPort.index(any(), false) } answers {
            inTransaction += TransactionSynchronizationManager.isActualTransactionActive()
            INDEXED
        }

        // when
        val answer = rest(post("$DEAD_LETTERS/$deadLetterId/reprocess"), Actor.ADMIN)

        // then
        assertEquals(OK to "APPLIED", answer.first to answer.second.path("result").asString())
        assertEquals(listOf(false), inTransaction)
        assertEquals(1, jdbcTemplate.queryForObject(REPROCESSED_COUNT, Int::class.java, deadLetterId))
    }

    @DisplayName("다시 처리 중 검색 엔진이 실패하면 409 ARCHIVE_DEAD_LETTER_REPROCESS_FAILED 이고 안 됨으로 남는다")
    @Test
    fun reprocessKeepsPendingWhenEngineFails() {
        // given
        val deadLetterId = recordFailedIndexChange()
        every { archiveSearchIndexPort.index(any(), false) } throws IllegalStateException("연결 실패")

        // when
        val answer = rest(post("$DEAD_LETTERS/$deadLetterId/reprocess"), Actor.ADMIN)

        // then
        assertEquals(CONFLICT, answer.first)
        assertEquals("ARCHIVE_DEAD_LETTER_REPROCESS_FAILED", answer.second.path("errorCode").asString())
        assertEquals(0, jdbcTemplate.queryForObject(REPROCESSED_COUNT, Int::class.java, deadLetterId))
    }

    @DisplayName("이미 다시 처리한 색인 실패 건을 또 다시 처리하면 409 이고 색인을 다시 부르지 않는다")
    @Test
    fun reprocessTwiceIndexesOnce() {
        // given
        val deadLetterId = recordFailedIndexChange()
        every { archiveSearchIndexPort.index(any(), false) } returns INDEXED
        val request = "$DEAD_LETTERS/$deadLetterId/reprocess"

        // when
        val first = rest(post(request), Actor.ADMIN)
        val second = rest(post(request), Actor.ADMIN)

        // then
        assertEquals(listOf(OK, CONFLICT), listOf(first.first, second.first))
        assertEquals("ARCHIVE_DEAD_LETTER_ALREADY_REPROCESSED", second.second.path("errorCode").asString())
        verify(exactly = 1) { archiveSearchIndexPort.index(any(), false) }
    }

    private fun recordFailedIndexChange(): Long {
        val message =
            ArchiveChangeMessage(
                eventId = UUID.randomUUID().toString(),
                changeType = "UPDATED",
                targetType = "ARTICLE",
                targetId = today.id,
                version = 2,
                occurredAt = "2026-12-09T03:00:00+09:00",
                snapshot = SNAPSHOT,
            )
        val failed =
            FailedArchiveChange(
                consumerName = ArchiveSearchIndexService.CONSUMER,
                payload = objectMapper.writeValueAsString(message),
                errorType = "IllegalStateException",
                fallbackEventId = message.eventId,
            )
        archiveDeadLetterService.record(failed)
        return jdbcTemplate.queryForObject(DEAD_LETTER_ID, Long::class.java, message.eventId)!!
    }

    private fun engineFinds(vararg hits: ArchiveSearchHit) {
        every { archiveSearchIndexPort.search(any(), any()) } returns hits.toList()
    }

    private fun article(
        id: Long,
        membersOnly: Boolean = false,
    ): ArchiveSearchHit = ArchiveSearchHit(ArchiveTargetType.ARTICLE, id, SNAPSHOT.copy(membersOnly = membersOnly))

    private fun placeHit(id: Long): ArchiveSearchHit = ArchiveSearchHit(ArchiveTargetType.GUIDE_PLACE, id, SNAPSHOT)

    private fun savePlace(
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

    private fun school(id: Long): ArchiveSearchHit = ArchiveSearchHit(ArchiveTargetType.SCHOOL, id, SNAPSHOT)

    private fun found(body: JsonNode): List<String> =
        body.path("items").values().map {
            "${it.path("targetType").asString()}-${it.path("targetId").asLong()}:${it.path("published").asBoolean()}"
        }

    private fun JsonNode.text(name: String): String = path(name).asString()

    private fun clean() {
        jdbcTemplate.update("delete from archive_dead_letter")
        jdbcTemplate.update("delete from archive_outbox")
        jdbcTemplate.update("delete from archive_school_terms")
        jdbcTemplate.update("delete from archive_schools")
        jdbcTemplate.update("delete from admin_audit_logs where admin_user_id = ?", adminId)
    }

    private fun rest(
        request: MockHttpServletRequestBuilder,
        actor: Actor,
    ): Pair<Int, JsonNode> {
        authenticationOf(actor)?.let { request.with(authentication(it)) }
        val response = mockMvc.perform(request).andReturn().response
        val body = response.contentAsString.ifBlank { "{}" }
        return response.status to objectMapper.readTree(body)
    }

    private fun graphql(
        query: String,
        actor: Actor,
    ): JsonNode {
        val content = objectMapper.writeValueAsString(mapOf("query" to query))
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

    private enum class Actor { ANONYMOUS, MEMBER, ADMIN }

    companion object {
        private val INDEXED = ArchiveSearchIndexOutcome.INDEXED
        private val STALE = ArchiveSearchIndexOutcome.STALE
        private val SNAPSHOT = ArchiveChangeSnapshot("색인에 있던 제목 글", "요약", listOf("태그"), "news", null, false)
        private val MEMBERS_ONLY_NEWS = ArchiveClassificationCommand("news", null, true)
        private val OPEN_NEWS = ArchiveClassificationCommand("news", null, false)
        private val ITEM_KEYS =
            setOf(
                "targetType",
                "targetId",
                "title",
                "summary",
                "tags",
                "group",
                "subMenu",
                "membersOnly",
                "issueSlug",
                "articleSlug",
                "published",
                "placeCode",
                "placeParentCode",
            )
        private const val VISITOR = "/api/idolglow/archive/search"
        private const val ADMIN = "/admin/archive/search"
        private const val REINDEX = "/admin/archive/search/reindex"
        private const val DEAD_LETTERS = "/admin/archive/dead-letters"
        private const val DEAD_LETTER_ID = "select id from archive_dead_letter where event_id = ?"
        private const val REPROCESSED_COUNT =
            "select count(*) from archive_dead_letter where id = ? and reprocessed_at is not null"
        private const val CONFLICT = 409
        private const val GRAPHQL_VISITOR = "query { archiveSearch(q: \"글\") { items { targetId articleSlug } } }"
        private const val GRAPHQL_ADMIN = "query { adminArchiveSearch(q: \"글\") { items { targetId published } } }"
        private const val GRAPHQL_PLACES = "query { archiveSearch(q: \"식당\") { items { targetType placeCode title } } }"
        private const val GRAPHQL_REINDEX = "mutation { reindexArchiveSearch { indexed stale } }"
        private const val QUERY_INVALID = "ARCHIVE_SEARCH_QUERY_INVALID"
        private const val CLASSIFICATION_INVALID = "ARCHIVE_CLASSIFICATION_INVALID"
        private const val TARGET_TYPE_INVALID = "ARCHIVE_SEARCH_TARGET_TYPE_INVALID"
        private const val SCHOOLS = "q: \"글\", group: \"glow\", targetType: \"SCHOOL\""
        private const val GRAPHQL_VISITOR_SCHOOLS = "query { archiveSearch($SCHOOLS) { items { targetId } } }"
        private const val GRAPHQL_ADMIN_SCHOOLS = "query { adminArchiveSearch($SCHOOLS) { items { targetId } } }"
        private const val COURSE = "q: \"글\", targetType: \"COURSE\""
        private const val GRAPHQL_VISITOR_COURSE = "query { archiveSearch($COURSE) { items { targetId } } }"
        private const val GRAPHQL_ADMIN_COURSE = "query { adminArchiveSearch($COURSE) { items { targetId } } }"
        private val TRAVEL_MUST_EAT = ArchiveArticleFilter.of("travel", "mustEat")
        private const val FILTERED = "q: \"글\", group: \"travel\", subMenu: \"mustEat\""
        private const val GRAPHQL_VISITOR_FILTERED = "query { archiveSearch($FILTERED) { items { targetId } } }"
        private const val GRAPHQL_ADMIN_FILTERED = "query { adminArchiveSearch($FILTERED) { items { targetId } } }"
        private const val UNKNOWN = "q: \"글\", group: \"unknown\""
        private const val GRAPHQL_VISITOR_UNKNOWN = "query { archiveSearch($UNKNOWN) { items { targetId } } }"
        private const val GRAPHQL_ADMIN_UNKNOWN = "query { adminArchiveSearch($UNKNOWN) { items { targetId } } }"
        private const val AUDIT_COUNT =
            "select count(*) from admin_audit_logs where admin_user_id = ? and action_code = 'ARCHIVE_SEARCH_REINDEX'"
        private const val MISSING_ID = 987_654_321L
        private const val OK = 200
        private const val BAD_REQUEST = 400
        private const val UNAUTHORIZED = 401
        private const val FORBIDDEN = 403
        private const val UNAVAILABLE = 503
    }
}
