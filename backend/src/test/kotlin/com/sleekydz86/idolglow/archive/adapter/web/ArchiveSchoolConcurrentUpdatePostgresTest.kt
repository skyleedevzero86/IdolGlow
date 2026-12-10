package com.sleekydz86.idolglow.archive.adapter.web

import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.ObjectMapper
import java.util.concurrent.Callable
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@DisplayName("같은 학교를 두 관리자가 동시에 고칠 때의 버전")
class ArchiveSchoolConcurrentUpdatePostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var objectMapper: ObjectMapper

    private lateinit var mockMvc: MockMvc

    private val asAdmin = user("1").roles("ADMIN")

    @BeforeEach
    fun setUp() {
        mockMvc =
            MockMvcBuilders
                .webAppContextSetup(context)
                .apply<DefaultMockMvcBuilder>(springSecurity())
                .build()
        clean()
    }

    @AfterEach
    fun clean() {
        jdbcTemplate.update("delete from archive_outbox")
        jdbcTemplate.update("delete from archive_school_terms")
        jdbcTemplate.update("delete from archive_schools")
    }

    @DisplayName("동시에 들어온 수정 두 건은 서로 다른 버전을 받고 변경 기록의 버전이 겹치지 않는다")
    @Test
    fun concurrentUpdatesGetDistinctVersions() {
        // given
        val id = createdId()
        val pool = Executors.newFixedThreadPool(2)

        // when
        val statuses =
            (1..ROUNDS).flatMap { round ->
                val barrier = CyclicBarrier(2)
                val calls = listOf("가", "나").map { side -> Callable { updateAfter(barrier, id, "학교 $round$side") } }
                pool.invokeAll(calls).map { it.get(30, TimeUnit.SECONDS) }
            }
        pool.shutdown()

        // then
        val expected = (1L..(1 + ROUNDS * 2)).toList()
        assertEquals(List(ROUNDS * 2) { 200 }, statuses)
        assertEquals(expected, outboxVersions(id))
        assertEquals(expected.last(), storedVersion(id))
    }

    private fun updateAfter(
        barrier: CyclicBarrier,
        id: Long,
        name: String,
    ): Int {
        barrier.await(10, TimeUnit.SECONDS)
        return mockMvc
            .perform(put("$PATH/$id").contentType(MediaType.APPLICATION_JSON).content(body(name)).with(asAdmin))
            .andReturn()
            .response.status
    }

    private fun createdId(): Long {
        val response =
            mockMvc
                .perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(body("학교")).with(asAdmin))
                .andReturn()
                .response.contentAsString
        return objectMapper.readTree(response).path("id").asLong()
    }

    private fun outboxVersions(id: Long): List<Long> =
        jdbcTemplate.queryForList(
            "select version from archive_outbox where target_type = 'SCHOOL' and target_id = ? order by version, id",
            Long::class.java,
            id,
        )

    private fun storedVersion(id: Long): Long =
        jdbcTemplate.queryForObject("select version from archive_schools where id = ?", Long::class.java, id)!!

    private fun body(name: String): String =
        objectMapper.writeValueAsString(
            mapOf(
                "name" to name,
                "region" to "seoul",
                "course" to "regular",
                "classTime" to "morning",
                "tuition" to 1800000L,
                "applicationFee" to 60000L,
                "applyStartsAt" to "2027-01-10",
                "applyEndsAt" to "2027-02-10",
                "terms" to listOf(TERM),
                "perks" to listOf("housing"),
                "features" to listOf("certified"),
                "benefits" to listOf("noFee"),
                "imageUrls" to listOf("https://example.com/school.jpg"),
                "partner" to true,
                "intro" to "소개",
            ),
        )

    companion object {
        private const val PATH = "/admin/archive/schools"
        private const val ROUNDS = 10
        private val TERM =
            mapOf(
                "year" to 2027,
                "season" to "spring",
                "startsAt" to "2027-03-02",
                "endsAt" to "2027-05-20",
            )
    }
}
