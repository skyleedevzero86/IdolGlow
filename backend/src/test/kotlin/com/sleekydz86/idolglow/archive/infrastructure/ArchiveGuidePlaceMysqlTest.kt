package com.sleekydz86.idolglow.archive.infrastructure

import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlace
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlaceInput
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlaceRepository
import com.sleekydz86.idolglow.support.MysqlIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.dao.DataAccessException
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.support.TransactionTemplate
import java.math.BigDecimal

@DisplayName("아카이브 안내 장소 저장 (MySQL)")
class ArchiveGuidePlaceMysqlTest : MysqlIntegrationTest() {
    @Autowired private lateinit var archiveGuidePlaceRepository: ArchiveGuidePlaceRepository

    @Autowired private lateinit var transactionTemplate: TransactionTemplate

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @AfterEach
    fun clean() {
        jdbcTemplate.update("delete from archive_guide_places")
    }

    @DisplayName("M1 이름 120자와 평점·좌표·목록을 저장한 그대로 읽는다")
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = ["가", "😀", "あ", "中", "İ"])
    fun keepsValuesAtLimits(unit: String) {
        // given
        val name = unit.repeat(120)

        // when
        val id = save(input(name = name))
        val loaded = transactionTemplate.execute { archiveGuidePlaceRepository.findById(id)!! }!!

        // then
        assertEquals(name, loaded.name)
        assertEquals(BigDecimal("4.8"), loaded.rating)
        assertEquals(BigDecimal("37.579600"), loaded.latitude)
        assertEquals(BigDecimal("126.977000"), loaded.longitude)
        assertEquals(listOf("https://example.com/food.jpg"), loaded.imageUrls)
        assertEquals(listOf("jongno"), loaded.tags)
    }

    @DisplayName("M2 이름 열에 121자를 넣으면 DB 가 막고 이름이 그대로다")
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = ["가", "😀", "あ", "中"])
    fun rejectsNameOverLimit(unit: String) {
        // given
        val id = save(input())

        // when
        assertThrows<DataIntegrityViolationException> {
            jdbcTemplate.update("update archive_guide_places set name = ? where id = ?", unit.repeat(121), id)
        }

        // then
        assertEquals("한옥 밥상", stored("name", id))
    }

    @DisplayName("M3 같은 종류에 같은 고유 이름을 넣으면 DB 가 막는다")
    @Test
    fun rejectsDuplicateKindAndCode() {
        // given
        save(input())

        // when
        assertThrows<DataIntegrityViolationException> { save(input(name = "다른 이름")) }

        // then
        assertEquals(1, jdbcTemplate.queryForObject("select count(*) from archive_guide_places", Int::class.java))
    }

    @DisplayName("M4 평점 열에 5 를 넘는 값을 넣으면 DB 가 막는다")
    @Test
    fun rejectsRatingOverLimit() {
        // given
        val id = save(input())

        // when
        assertThrows<DataAccessException> {
            jdbcTemplate.update("update archive_guide_places set rating = 5.1 where id = ?", id)
        }

        // then
        assertEquals("4.8", stored("rating", id))
    }

    @DisplayName("M5 대소문자만 다른 고유 이름은 서로 다른 안내 장소로 저장된다")
    @Test
    fun keepsCodesThatDifferOnlyInCase() {
        // given
        save(input())

        // when
        val id = save(input().copy(code = "HanokTable"))

        // then
        assertEquals("HanokTable", stored("code", id))
        assertEquals(1, jdbcTemplate.queryForObject(COUNT_BY_CODE, Int::class.java, "HanokTable"))
    }

    @DisplayName("M6 ACADEMY 종류를 저장하고 그대로 읽는다")
    @Test
    fun keepsAcademyKind() {
        // given
        val academy = input().copy(kind = "ACADEMY", code = "hairStyling")

        // when
        val id = save(academy)

        // then
        assertEquals("ACADEMY", stored("kind", id))
        assertEquals("hairStyling", stored("code", id))
    }

    private fun save(input: ArchiveGuidePlaceInput): Long =
        transactionTemplate.execute { archiveGuidePlaceRepository.save(ArchiveGuidePlace.create(input.toDraft())).id }!!

    private fun stored(
        column: String,
        id: Long,
    ): String =
        jdbcTemplate.queryForObject("select $column from archive_guide_places where id = ?", String::class.java, id)!!

    private companion object {
        const val COUNT_BY_CODE = "select count(*) from archive_guide_places where code = ?"
    }

    private fun input(name: String = "한옥 밥상"): ArchiveGuidePlaceInput =
        ArchiveGuidePlaceInput(
            kind = "FOOD",
            code = "hanokTable",
            parentCode = null,
            category = "korean",
            name = name,
            price = 18_000,
            rating = BigDecimal("4.8"),
            reviewCount = 120,
            latitude = BigDecimal("37.5796"),
            longitude = BigDecimal("126.977"),
            imageUrls = listOf("https://example.com/food.jpg"),
            tags = listOf("jongno"),
            displayOrder = 1,
        )
}
