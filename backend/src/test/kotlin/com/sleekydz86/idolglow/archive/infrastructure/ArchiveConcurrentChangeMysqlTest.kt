package com.sleekydz86.idolglow.archive.infrastructure

import com.sleekydz86.idolglow.archive.application.ArchiveSchoolAdminService
import com.sleekydz86.idolglow.archive.domain.ArchiveSchoolFixtures
import com.sleekydz86.idolglow.global.support.IdolGlowDateTimes
import com.sleekydz86.idolglow.glowfeed.GlowFeedFixture
import com.sleekydz86.idolglow.idolglowissue.application.IdolGlowArchiveClassificationService
import com.sleekydz86.idolglow.idolglowissue.application.dto.ArchiveClassificationCommand
import com.sleekydz86.idolglow.support.MysqlIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.ApplicationContext
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
import java.time.LocalDate
import java.util.concurrent.Callable
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@DisplayName("같은 학교와 글을 동시에 바꿀 때의 버전 (MySQL)")
class ArchiveConcurrentChangeMysqlTest : MysqlIntegrationTest() {
    @Autowired private lateinit var archiveSchoolAdminService: ArchiveSchoolAdminService

    @Autowired private lateinit var classificationService: IdolGlowArchiveClassificationService

    @Autowired private lateinit var applicationContext: ApplicationContext

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    private lateinit var fixture: GlowFeedFixture

    private var adminId: Long = 0

    @BeforeEach
    fun setUp() {
        fixture = GlowFeedFixture(applicationContext)
        adminId = fixture.member().id
    }

    @AfterEach
    fun clean() {
        jdbcTemplate.update("delete from archive_outbox")
        jdbcTemplate.update("delete from archive_school_terms")
        jdbcTemplate.update("delete from archive_schools")
        jdbcTemplate.update("delete from admin_audit_logs where admin_user_id = ?", adminId)
        fixture.cleanup()
    }

    @DisplayName("동시에 들어온 학교 수정 두 건은 서로 다른 버전을 받는다")
    @Test
    fun concurrentSchoolUpdatesGetDistinctVersions() {
        // given
        val input = ArchiveSchoolFixtures.input()
        val id = asAdmin { archiveSchoolAdminService.createSchool(input).id }

        // when
        (1..ROUNDS).forEach { round ->
            together(
                listOf("가", "나").map { side ->
                    { archiveSchoolAdminService.updateSchool(id, input.copy(name = "학교 $round$side")) }
                },
            )
        }

        // then
        val expected = (1L..(1 + ROUNDS * 2)).toList()
        assertEquals(expected, outboxVersions("SCHOOL", id))
        assertEquals(expected.last(), stored("select version from archive_schools where id = ?", id))
    }

    @DisplayName("동시에 들어온 글 분류 변경 두 건은 서로 다른 버전을 받는다")
    @Test
    fun concurrentClassificationsGetDistinctVersions() {
        // given
        val article = fixture.article(LocalDate.now(IdolGlowDateTimes.ZONE), "${fixture.token} 동시 변경 글")

        // when
        (1..ROUNDS).forEach { round ->
            val pair = if (round % 2 == 1) TRAVEL_PAIR else GLOW_PAIR
            together(
                pair.map { command ->
                    { classificationService.classify(article.issueSlug, article.articleSlug, command) }
                },
            )
        }

        // then
        val expected = (1L..(ROUNDS * 2)).toList()
        assertEquals(expected, outboxVersions("ARTICLE", article.id))
        assertEquals(expected.last(), stored("select archive_version from idolglow_articles where id = ?", article.id))
    }

    private fun together(calls: List<() -> Any>) {
        val pool = Executors.newFixedThreadPool(calls.size)
        val barrier = CyclicBarrier(calls.size)
        val tasks =
            calls.map { call ->
                Callable {
                    barrier.await(10, TimeUnit.SECONDS)
                    asAdmin(call)
                }
            }
        pool.invokeAll(tasks).forEach { it.get(30, TimeUnit.SECONDS) }
        pool.shutdown()
    }

    private fun <T> asAdmin(call: () -> T): T {
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken("$adminId", "", listOf(SimpleGrantedAuthority("ROLE_ADMIN")))
        try {
            return call()
        } finally {
            SecurityContextHolder.clearContext()
        }
    }

    private fun outboxVersions(
        targetType: String,
        id: Long,
    ): List<Long> =
        jdbcTemplate.queryForList(
            "select version from archive_outbox where target_type = ? and target_id = ? order by version, id",
            Long::class.java,
            targetType,
            id,
        )

    private fun stored(
        sql: String,
        id: Long,
    ): Long = jdbcTemplate.queryForObject(sql, Long::class.java, id)!!

    companion object {
        private const val ROUNDS = 10
        private val TRAVEL_PAIR =
            listOf(
                ArchiveClassificationCommand("travel", "mustEat", false),
                ArchiveClassificationCommand("travel", "travelExperience", false),
            )
        private val GLOW_PAIR =
            listOf(
                ArchiveClassificationCommand("glow", "academy", false),
                ArchiveClassificationCommand("glow", "schoolExperience", false),
            )
    }
}
