package com.sleekydz86.idolglow.archive.infrastructure

import com.sleekydz86.idolglow.archive.application.ArchiveOutboxRecorder
import com.sleekydz86.idolglow.archive.domain.ArchiveChangeMessage
import com.sleekydz86.idolglow.archive.domain.ArchiveChangeSnapshot
import com.sleekydz86.idolglow.archive.domain.ArchiveChangeType
import com.sleekydz86.idolglow.archive.domain.ArchiveSchool
import com.sleekydz86.idolglow.archive.domain.ArchiveSchoolFixtures
import com.sleekydz86.idolglow.archive.domain.ArchiveSchoolRepository
import com.sleekydz86.idolglow.archive.domain.ArchiveSchoolTexts
import com.sleekydz86.idolglow.support.MysqlIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.support.TransactionTemplate
import tools.jackson.databind.ObjectMapper

@DisplayName("아카이브 학교 저장 (MySQL)")
class ArchiveSchoolMysqlTest : MysqlIntegrationTest() {
    @Autowired private lateinit var archiveSchoolRepository: ArchiveSchoolRepository

    @Autowired private lateinit var transactionTemplate: TransactionTemplate

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var archiveOutboxRecorder: ArchiveOutboxRecorder

    @Autowired private lateinit var objectMapper: ObjectMapper

    @AfterEach
    fun clean() {
        jdbcTemplate.update("delete from archive_outbox")
        jdbcTemplate.update("delete from archive_schools")
    }

    @DisplayName("마크다운 글과 목록 값을 저장한 그대로 읽는다")
    @Test
    fun keepsMarkdownAndLists() {
        // given
        val input = ArchiveSchoolFixtures.input().copy(name = "한빛 😀 日本語 中文 İ")

        // when
        val id = save(input.toDraft().let(ArchiveSchool::create))
        val loaded = transactionTemplate.execute { archiveSchoolRepository.findById(id)!!.also { it.terms.size } }!!

        // then
        assertEquals("한빛 😀 日本語 中文 İ", loaded.name)
        assertEquals(ArchiveSchoolFixtures.MARKDOWN, loaded.intro)
        assertEquals(listOf("housing"), loaded.perks)
        assertEquals(listOf("https://example.com/school.jpg"), loaded.imageUrls)
        assertEquals(1, loaded.terms.size)
    }

    @DisplayName("이름 120자와 마크다운 20,000자를 자르지 않고 저장한다")
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = ["가", "😀", "あ", "中"])
    fun storesValuesAtLimits(unit: String) {
        // given
        val name = unit.repeat(120)
        val intro = unit.repeat(20_000)
        val input = ArchiveSchoolFixtures.input().copy(name = name, texts = ArchiveSchoolTexts(intro, "", "", ""))

        // when
        val id = save(ArchiveSchool.create(input.toDraft()))

        // then
        assertEquals(name, stored("name", id))
        assertEquals(intro, stored("intro", id))
    }

    @DisplayName("T11 이름 열에 121자를 넣으면 DB 가 막고 이름이 그대로다")
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = ["가", "😀", "あ", "中"])
    fun rejectsNameOverLimit(unit: String) {
        // given
        val input = ArchiveSchoolFixtures.input()
        val id = save(ArchiveSchool.create(input.toDraft()))

        // when
        assertThrows<DataIntegrityViolationException> {
            jdbcTemplate.update("update archive_schools set name = ? where id = ?", unit.repeat(121), id)
        }

        // then
        assertEquals(input.name, stored("name", id))
    }

    @DisplayName("학교를 지우면 학기도 함께 지워진다")
    @Test
    fun deleteRemovesTerms() {
        // given
        val id = save(ArchiveSchool.create(ArchiveSchoolFixtures.input().toDraft()))

        // when
        transactionTemplate.executeWithoutResult {
            archiveSchoolRepository.delete(archiveSchoolRepository.findById(id)!!)
        }

        // then
        assertEquals(0, jdbcTemplate.queryForObject("select count(*) from archive_school_terms", Int::class.java))
    }

    @DisplayName("변경 기록의 내용을 자르지 않고 저장한다")
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = ["가", "😀", "あ", "中"])
    fun storesOutboxPayload(unit: String) {
        // given
        val snapshot = ArchiveChangeSnapshot(unit.repeat(200), unit.repeat(20_000), listOf(unit), "news", null, true)

        // when
        val id =
            transactionTemplate.execute {
                archiveOutboxRecorder.recordSchool(7, ArchiveChangeType.CREATED, 1, snapshot).id
            }!!

        // then
        val payload =
            jdbcTemplate.queryForObject("select payload from archive_outbox where id = ?", String::class.java, id)!!
        assertEquals(snapshot, objectMapper.readValue(payload, ArchiveChangeMessage::class.java).snapshot)
    }

    private fun save(school: ArchiveSchool): Long =
        transactionTemplate.execute { archiveSchoolRepository.save(school).id }!!

    private fun stored(
        column: String,
        id: Long,
    ): String =
        jdbcTemplate.queryForObject(
            "select $column from archive_schools where id = ?",
            String::class.java,
            id,
        )!!
}
