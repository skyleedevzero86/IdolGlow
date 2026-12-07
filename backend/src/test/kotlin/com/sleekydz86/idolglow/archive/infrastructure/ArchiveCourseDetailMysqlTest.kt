package com.sleekydz86.idolglow.archive.infrastructure

import com.sleekydz86.idolglow.archive.domain.ArchiveCourseDetail
import com.sleekydz86.idolglow.archive.domain.ArchiveCourseDetailRepository
import com.sleekydz86.idolglow.archive.domain.ArchiveCourseDraft
import com.sleekydz86.idolglow.archive.domain.ArchiveCourseFaq
import com.sleekydz86.idolglow.archive.domain.ArchiveCoursePlace
import com.sleekydz86.idolglow.global.support.IdolGlowDateTimes
import com.sleekydz86.idolglow.glowfeed.GlowFeedFixture
import com.sleekydz86.idolglow.support.MysqlIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.ApplicationContext
import org.springframework.dao.DataAccessException
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.support.TransactionTemplate
import java.time.LocalDate

@DisplayName("아카이브 추천 강좌 상세 저장 (MySQL)")
class ArchiveCourseDetailMysqlTest : MysqlIntegrationTest() {
    @Autowired private lateinit var archiveCourseDetailRepository: ArchiveCourseDetailRepository

    @Autowired private lateinit var applicationContext: ApplicationContext

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var transactionTemplate: TransactionTemplate

    private lateinit var fixture: GlowFeedFixture

    private lateinit var article: GlowFeedFixture.FeedArticle

    @BeforeEach
    fun setUp() {
        fixture = GlowFeedFixture(applicationContext)
        article = fixture.article(LocalDate.now(IdolGlowDateTimes.ZONE), "${fixture.token} 추천 강좌 글")
    }

    @AfterEach
    fun tearDown() {
        jdbcTemplate.update("delete from archive_course_details")
        fixture.cleanup()
    }

    @DisplayName("K3 K4 K5 K6 한계 값을 자르지 않고 저장한 그대로 읽는다")
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = ["가", "😀", "あ", "中", "İ"])
    fun storesCourseAtLimits(unit: String) {
        // given
        val draft = draftAtLimits(unit)

        // when
        archiveCourseDetailRepository.save(ArchiveCourseDetail.create(article.id, draft))
        val loaded = archiveCourseDetailRepository.findByArticleId(article.id)

        // then
        assertEquals(draft, loaded?.toDraft())
    }

    @DisplayName("K2 같은 글에 강좌 상세를 하나 더 넣으면 DB 가 막는다")
    @Test
    fun rejectsSecondRowForSameArticle() {
        // given
        archiveCourseDetailRepository.save(ArchiveCourseDetail.create(article.id, draft()))

        // when
        val second = { archiveCourseDetailRepository.save(ArchiveCourseDetail.create(article.id, draft())) }

        // then
        assertThrows<DataIntegrityViolationException> { second() }
        assertEquals(1, rowCount())
    }

    @DisplayName("K3 범위를 벗어난 수강료는 DB 가 막는다")
    @ParameterizedTest(name = "fee={0}")
    @ValueSource(longs = [-1L, 2_000_000_001L])
    fun rejectsFeeOutOfRange(fee: Long) {
        // given
        archiveCourseDetailRepository.save(ArchiveCourseDetail.create(article.id, draft()))

        // when
        val update = {
            jdbcTemplate.update("update archive_course_details set fee = ? where article_id = ?", fee, article.id)
        }

        // then
        assertThrows<DataAccessException> { update() }
        assertEquals(60_000L, archiveCourseDetailRepository.findByArticleId(article.id)?.fee)
    }

    @DisplayName("K7 글을 지우면 강좌 상세도 지워지고 글 번호로 지우면 그 글의 것만 지워진다")
    @Test
    fun removesCourseWithArticle() {
        // given
        val other = fixture.article(LocalDate.now(IdolGlowDateTimes.ZONE).minusDays(1), "${fixture.token} 다른 글")
        archiveCourseDetailRepository.save(ArchiveCourseDetail.create(article.id, draft()))
        archiveCourseDetailRepository.save(ArchiveCourseDetail.create(other.id, draft()))

        // when
        val deleted = transactionTemplate.execute { archiveCourseDetailRepository.deleteByArticleId(article.id) }
        val afterDelete = rowCount()
        jdbcTemplate.update("delete from idolglow_articles where id = ?", other.id)

        // then
        assertEquals(1, deleted)
        assertEquals(1, afterDelete)
        assertNull(archiveCourseDetailRepository.findByArticleId(other.id))
        assertEquals(0, rowCount())
    }

    private fun draftAtLimits(unit: String): ArchiveCourseDraft {
        val line = unit.repeat(LINE_MAX)
        return ArchiveCourseDraft(
            fee = FEE_MAX,
            place = ArchiveCoursePlace(line, line, line, line),
            intro = unit.repeat(INTRO_MAX),
            weeks = List(WEEK_MAX) { line },
            cautions = List(LIST_MAX) { line },
            tips = List(LIST_MAX) { line },
            faqs = List(LIST_MAX) { ArchiveCourseFaq(line, unit.repeat(ANSWER_MAX)) },
        )
    }

    private fun draft(): ArchiveCourseDraft =
        ArchiveCourseDraft(
            fee = 60_000L,
            place = ArchiveCoursePlace("12명", "매주 토요일 14:00~16:00", "서울 성수동 스튜디오", "편한 옷과 운동화"),
            intro = "기본기부터 배우는 4주 과정입니다.",
            weeks = listOf("1주차 기본기"),
            cautions = emptyList(),
            tips = emptyList(),
            faqs = listOf(ArchiveCourseFaq("초보도 되나요?", "네, 기본기부터 합니다.")),
        )

    private fun rowCount(): Int =
        jdbcTemplate.queryForObject("select count(*) from archive_course_details", Int::class.java)!!

    companion object {
        private const val LINE_MAX = 200
        private const val ANSWER_MAX = 1_000
        private const val INTRO_MAX = 20_000
        private const val WEEK_MAX = 24
        private const val LIST_MAX = 20
        private const val FEE_MAX = 2_000_000_000L
    }
}
