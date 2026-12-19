package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.application.dto.ArchiveImportReconciliationResponse
import com.sleekydz86.idolglow.archive.domain.ArchiveImportBundleFile
import com.sleekydz86.idolglow.archive.domain.ArchiveImportBundleSource
import com.sleekydz86.idolglow.archive.infrastructure.ClasspathArchiveImportBundleSource
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.ops.application.OpsChangeCommand
import com.sleekydz86.idolglow.ops.application.OpsChangeCommandService
import com.sleekydz86.idolglow.ops.domain.OpsActorKind
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import com.sleekydz86.idolglow.user.user.infrastructure.UserJpaRepository
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.context.annotation.Primary
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
import java.util.UUID

@DisplayName("화면 파일 아카이브 이관 PostgreSQL")
@Import(ArchiveLegacyImportPostgresTest.BundleConfig::class)
class ArchiveLegacyImportPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var importService: ArchiveLegacyImportService

    @Autowired private lateinit var opsChangeCommandService: OpsChangeCommandService

    @Autowired private lateinit var contentStatusService: ArchiveContentStatusService

    @Autowired private lateinit var bundleSource: SwitchableBundleSource

    @Autowired private lateinit var userJpaRepository: UserJpaRepository

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @BeforeEach
    fun setUp() {
        clean()
    }

    @AfterEach
    fun clean() {
        SecurityContextHolder.clearContext()
        bundleSource.override = null
        jdbcTemplate.update("delete from archive_import_ref")
        jdbcTemplate.update("delete from archive_outbox")
        jdbcTemplate.update("delete from archive_school_terms")
        jdbcTemplate.update("delete from archive_schools")
        jdbcTemplate.update("delete from archive_guide_places")
    }

    @DisplayName("대조는 학교 14건 NEW, 템플릿 글 109건 제외, 없는 장소는 MISSING 으로 보이고 DB 를 바꾸지 않는다")
    @Test
    fun reconciliationChangesNothing() {
        // given
        seedPlace("friedChicken", price = 29_000)

        // when
        val result = importService.reconcile()

        // then
        assertEquals(14, count(result, "SCHOOL", "NEW"))
        assertEquals(109, count(result, "TEMPLATE_ARTICLE", "EXCLUDED"))
        assertEquals(1, count(result, "GUIDE_PLACE", "SAME"))
        assertEquals(83, count(result, "GUIDE_PLACE", "MISSING"))
        assertTrue(result.rows.filter { it.targetType == "TEMPLATE_ARTICLE" }.all { it.reason == "BODY_MISSING" })
        assertEquals(64, result.bundleHash.length)
        assertEquals(0, rows("archive_schools"))
        assertEquals(0, rows("archive_import_ref"))
        assertEquals(0, rows("archive_outbox"))
    }

    @DisplayName("승인 뒤 적용하면 학교 14건과 매핑·CREATED 이벤트가 생기고 다시 실행하면 새로 생기는 것이 없다")
    @Test
    fun applyIsIdempotent() {
        // given
        val placeId = seedPlace("friedChicken", price = 1_000)

        // when
        val first = applyApprovedImport()
        val second = applyApprovedImport()

        // then
        assertEquals("APPLIED", requestStatus(first))
        assertEquals("APPLIED", requestStatus(second))
        assertEquals(14, rows("archive_schools"))
        assertEquals(14, refs("SCHOOL", created = true))
        assertEquals(14, events("CREATED"))
        assertEquals(1, refs("GUIDE_PLACE", created = false))
        assertEquals(1_000L, value("select price from archive_guide_places where id = ?", Long::class.java, placeId))
        val again = importService.reconcile()
        assertEquals(14, count(again, "SCHOOL", "SAME"))
        assertEquals(1, count(again, "GUIDE_PLACE", "DIFFERENT"))
        assertEquals("price", again.rows.first { it.sourceKey == "FOOD:friedChicken" }.reason)
    }

    @DisplayName("관리자가 고친 학교는 DIFFERENT 로 보이고 다시 실행해도 덮어쓰지 않는다")
    @Test
    fun adminEditIsNotOverwritten() {
        // given
        applyApprovedImport()
        val schoolId = mappedSchoolId("school-001")
        val editedName = "관리자가 고친 이름 😀"
        jdbcTemplate.update(
            "update archive_schools set name = ?, version = version + 1 where id = ?",
            editedName,
            schoolId,
        )

        // when
        applyApprovedImport()
        val result = importService.reconcile()

        // then
        assertEquals(editedName, value("select name from archive_schools where id = ?", String::class.java, schoolId))
        val row = result.rows.first { it.sourceKey == "school-001" }
        assertEquals("DIFFERENT", row.verdict)
        assertEquals("CONTENT_CHANGED", row.reason)
        assertEquals(14, rows("archive_schools"))
    }

    @DisplayName("세 번째 학교가 잘못되면 적용 전체가 취소되고 요청은 승인 상태로 남으며 원본 키를 알려 준다")
    @Test
    fun failedRowRollsBackEverything() {
        // given
        val real = bundleSource.real.load().bundle
        val broken =
            real.schools.mapIndexed { index, row ->
                if (index == 2) row.copy(school = row.school.copy(region = "mars")) else row
            }
        bundleSource.override = ArchiveImportBundleFile(real.copy(schools = broken), "b".repeat(64))
        val requestId = approvedRequest("b".repeat(64))

        // when
        authenticate(user(UserRole.ADMIN))
        val error = assertThrows(CustomException::class.java) { opsChangeCommandService.apply(requestId) }

        // then
        assertEquals("ARCHIVE_IMPORT_ROW_FAILED", error.getExceptionType().errorCode)
        assertTrue(error.detail.orEmpty().contains("sourceKey=${real.schools[2].sourceKey}"), error.detail)
        assertEquals("APPROVED", requestStatus(requestId))
        assertEquals(0, rows("archive_schools"))
        assertEquals(0, rows("archive_import_ref"))
        assertEquals(0, rows("archive_outbox"))
    }

    @DisplayName("요청 뒤 원본 묶음이 바뀌면 적용을 거절한다")
    @Test
    fun changedBundleRejected() {
        // given
        val requestId = approvedRequest(bundleSource.real.load().hash)
        bundleSource.override = ArchiveImportBundleFile(bundleSource.real.load().bundle, "c".repeat(64))

        // when
        authenticate(user(UserRole.ADMIN))
        val error = assertThrows(CustomException::class.java) { opsChangeCommandService.apply(requestId) }

        // then
        assertEquals("ARCHIVE_IMPORT_BUNDLE_CHANGED", error.getExceptionType().errorCode)
        assertEquals("APPROVED", requestStatus(requestId))
        assertEquals(0, rows("archive_schools"))
    }

    @DisplayName("같은 원본 키가 두 번 있는 묶음은 대조와 요청을 모두 거절한다")
    @Test
    fun duplicateSourceKeyRejected() {
        // given
        val real = bundleSource.real.load().bundle
        val duplicated = real.copy(schools = real.schools + real.schools.first())
        bundleSource.override = ArchiveImportBundleFile(duplicated, "d".repeat(64))
        authenticate(user(UserRole.ADMIN))
        val requestsBefore = importRequests()

        // when
        val preview = assertThrows(CustomException::class.java) { importService.reconcile() }
        val request =
            assertThrows(CustomException::class.java) { opsChangeCommandService.request(command("d".repeat(64))) }

        // then
        assertEquals("ARCHIVE_IMPORT_BUNDLE_INVALID", preview.getExceptionType().errorCode)
        assertEquals("ARCHIVE_IMPORT_BUNDLE_INVALID", request.getExceptionType().errorCode)
        assertEquals(requestsBefore, importRequests())
    }

    @DisplayName("요청자는 자기 이관 요청을 승인할 수 없다")
    @Test
    fun requesterCannotApprove() {
        // given
        val requester = user(UserRole.ADMIN)
        authenticate(requester)
        val requestId = opsChangeCommandService.request(command(bundleSource.real.load().hash)).id

        // when
        val error = runCatching { opsChangeCommandService.approve(requestId) }.exceptionOrNull()

        // then
        assertTrue(error is IllegalArgumentException || error is IllegalStateException, error.toString())
        assertEquals("REQUESTED", requestStatus(requestId))
    }

    @DisplayName("되돌리기는 이번 실행이 만든 학교와 매핑만 지우고 DELETED 이벤트를 남긴다")
    @Test
    fun revertRemovesOnlyCreatedRows() {
        // given
        seedPlace("friedChicken", price = 29_000)
        val requestId = applyApprovedImport()

        // when
        authenticate(user(UserRole.ADMIN))
        opsChangeCommandService.revert(requestId)

        // then
        assertEquals("REVERTED", requestStatus(requestId))
        assertEquals(0, rows("archive_schools"))
        assertEquals(0, rows("archive_import_ref"))
        assertEquals(1, rows("archive_guide_places"))
        assertEquals(14, events("DELETED"))
    }

    @DisplayName("이관 뒤 관리자가 고친 학교가 있으면 되돌리기를 멈추고 아무것도 지우지 않는다")
    @Test
    fun revertStopsOnEditedRow() {
        // given
        val requestId = applyApprovedImport()
        val schoolId = mappedSchoolId("school-005")
        authenticate(user(UserRole.ADMIN))
        contentStatusService.changeSchoolStatus(schoolId, "HIDDEN")

        // when
        val error = assertThrows(CustomException::class.java) { opsChangeCommandService.revert(requestId) }

        // then
        assertEquals("ARCHIVE_IMPORT_REVERT_CONFLICT", error.getExceptionType().errorCode)
        assertTrue(error.detail.orEmpty().contains("school-005"), error.detail)
        assertEquals("APPLIED", requestStatus(requestId))
        assertEquals(14, rows("archive_schools"))
        assertEquals(14, rows("archive_import_ref"))
    }

    private fun applyApprovedImport(): Long {
        val requestId = approvedRequest(bundleSource.real.load().hash)
        authenticate(user(UserRole.ADMIN))
        opsChangeCommandService.apply(requestId)
        SecurityContextHolder.clearContext()
        return requestId
    }

    private fun approvedRequest(hash: String): Long {
        authenticate(user(UserRole.ADMIN))
        val requestId = opsChangeCommandService.request(command(hash)).id
        authenticate(user(UserRole.APPROVER))
        opsChangeCommandService.approve(requestId)
        SecurityContextHolder.clearContext()
        return requestId
    }

    private fun command(hash: String): OpsChangeCommand =
        OpsChangeCommand(
            type = ArchiveLegacyImportChangeHandler.TYPE,
            target = "LEGACY_SCREEN_V1",
            payload = "{\"bundleHash\":\"$hash\"}",
            kind = OpsActorKind.USER,
            agentName = null,
        )

    private fun seedPlace(
        code: String,
        price: Long,
    ): Long =
        jdbcTemplate.queryForObject(
            "insert into archive_guide_places (kind, code, category, name, price, rating, review_count, " +
                "latitude, longitude, image_urls, tags, display_order, version, status, created_at, updated_at) " +
                "values ('FOOD', ?, 'delivery', '치킨', ?, 4.9, 139, " +
                "37.5665, 126.978, ?, '[]', 0, 1, 'PUBLISHED', now(), now()) returning id",
            Long::class.java,
            code,
            price,
            "[\"https://images.unsplash.com/photo-1562967916-eb82221dfb92?auto=format&fit=crop&w=900&q=80\"]",
        )!!

    private fun mappedSchoolId(sourceKey: String): Long =
        value("select target_id from archive_import_ref where source_key = ?", Long::class.java, sourceKey)

    private fun requestStatus(requestId: Long): String =
        value("select status from ops_change_request where id = ?", String::class.java, requestId)

    private fun importRequests(): Int =
        count("select count(*) from ops_change_request where type = 'ARCHIVE_LEGACY_IMPORT'")

    private fun refs(
        targetType: String,
        created: Boolean,
    ): Int =
        value(
            "select count(*) from archive_import_ref where target_type = ? and created_by_import = ?",
            Int::class.java,
            targetType,
            created,
        )

    private fun events(changeType: String): Int =
        value(
            "select count(*) from archive_outbox where target_type = 'SCHOOL' and change_type = ?",
            Int::class.java,
            changeType,
        )

    private fun <T : Any> value(
        sql: String,
        type: Class<T>,
        vararg args: Any,
    ): T = jdbcTemplate.queryForObject(sql, type, *args)!!

    private fun rows(table: String): Int = count("select count(*) from $table")

    private fun count(sql: String): Int = jdbcTemplate.queryForObject(sql, Int::class.java)!!

    private fun count(
        result: ArchiveImportReconciliationResponse,
        targetType: String,
        verdict: String,
    ): Int = result.rows.count { it.targetType == targetType && it.verdict == verdict }

    private fun user(role: UserRole): User {
        val token = UUID.randomUUID().toString().replace("-", "").take(8)
        return userJpaRepository.save(User.of("imp$token@test.com", "i$token", role))
    }

    private fun authenticate(actor: User) {
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken(
                actor.id.toString(),
                "",
                listOf(SimpleGrantedAuthority("ROLE_${actor.role.name}")),
            )
    }

    class SwitchableBundleSource(
        val real: ArchiveImportBundleSource,
    ) : ArchiveImportBundleSource {
        var override: ArchiveImportBundleFile? = null

        override fun load(): ArchiveImportBundleFile = override ?: real.load()
    }

    @TestConfiguration
    class BundleConfig {
        @Bean
        @Primary
        fun switchableBundleSource(real: ClasspathArchiveImportBundleSource): SwitchableBundleSource =
            SwitchableBundleSource(real)
    }
}
