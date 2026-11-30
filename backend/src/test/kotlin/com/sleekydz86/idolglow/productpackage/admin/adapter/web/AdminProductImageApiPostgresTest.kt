package com.sleekydz86.idolglow.productpackage.admin.adapter.web

import com.sleekydz86.idolglow.global.adapter.security.JwtProvider
import com.sleekydz86.idolglow.image.application.AggregateImageQueryService
import com.sleekydz86.idolglow.image.support.InMemoryImageStorage
import com.sleekydz86.idolglow.productpackage.product.domain.Product
import com.sleekydz86.idolglow.productpackage.product.infrastructure.ProductCommandRepository
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.vo.Nickname
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import com.sleekydz86.idolglow.user.user.infrastructure.UserJpaRepository
import org.hamcrest.Matchers.startsWith
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpHeaders
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.mock.web.MockMultipartFile
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

@DisplayName("관리자 상품 이미지 API PostgreSQL")
class AdminProductImageApiPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var jwtProvider: JwtProvider

    @Autowired private lateinit var userJpaRepository: UserJpaRepository

    @Autowired private lateinit var productCommandRepository: ProductCommandRepository

    @Autowired private lateinit var storage: InMemoryImageStorage

    @Autowired private lateinit var aggregateImageQueryService: AggregateImageQueryService

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply<DefaultMockMvcBuilder>(springSecurity()).build()
        storage.reset()
    }

    @AfterEach
    fun tearDown() {
        storage.reset()
    }

    @DisplayName("R24 비로그인 401, 회원 403 이고 이미지가 생기지 않는다")
    @Test
    fun requiresAdmin() {
        // given
        val productId = product()

        // when
        val anonymous = mockMvc.perform(upload(productId, null, png("a.png")))
        val member = mockMvc.perform(upload(productId, user(UserRole.USER), png("a.png")))

        // then
        anonymous.andExpect(status().isUnauthorized)
        member.andExpect(status().isForbidden)
        assertEquals(0, rows(productId))
    }

    @DisplayName("R24 목록·지우기도 비로그인 401, 회원 403 이고 이미지가 그대로다")
    @Test
    fun listAndDeleteRequireAdmin() {
        // given
        val productId = product()
        mockMvc.perform(upload(productId, admin(), png("a.png"))).andExpect(status().isOk)
        val imageId = imageId(productId, 0)
        val member = user(UserRole.USER)

        // when
        val anonymousList = mockMvc.perform(get("/admin/products/$productId/images"))
        val memberList =
            mockMvc.perform(get("/admin/products/$productId/images").header(HttpHeaders.AUTHORIZATION, bearer(member)))
        val anonymousDelete = mockMvc.perform(delete("/admin/products/$productId/images/$imageId"))
        val memberDelete =
            mockMvc.perform(
                delete("/admin/products/$productId/images/$imageId").header(HttpHeaders.AUTHORIZATION, bearer(member)),
            )

        // then
        anonymousList.andExpect(status().isUnauthorized)
        memberList.andExpect(status().isForbidden)
        anonymousDelete.andExpect(status().isUnauthorized)
        memberDelete.andExpect(status().isForbidden)
        assertEquals(1, rows(productId))
    }

    @DisplayName("R25 없는 상품에 올리기·지우기는 404 이고 파일을 남기지 않는다")
    @Test
    fun missingProductNotFound() {
        // given
        val missing = Long.MAX_VALUE - 7

        // when
        val uploaded = mockMvc.perform(upload(missing, admin(), png("a.png")))
        val deleted =
            mockMvc.perform(
                delete("/admin/products/$missing/images/1").header(HttpHeaders.AUTHORIZATION, bearer(admin())),
            )

        // then
        uploaded.andExpect(status().isNotFound)
        deleted.andExpect(status().isNotFound)
        assertEquals(0, storage.keysStartingWith("catalog/products/$missing/").size)
    }

    @DisplayName("R10·R13 여러 장을 올리면 요청 순서대로 0부터 번호를 매기고 공개 주소를 준다")
    @Test
    fun uploadsInOrder() {
        // given
        val productId = product()

        // when
        val result = mockMvc.perform(upload(productId, admin(), png("first.png"), webp("second.webp")))

        // then
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.length()").value(2))
            .andExpect(jsonPath("$[0].sortOrder").value(0))
            .andExpect(jsonPath("$[0].originalFilename").value("first.png"))
            .andExpect(jsonPath("$[1].sortOrder").value(1))
            .andExpect(jsonPath("$[1].url").value(startsWith(publicPrefix(productId))))
        assertEquals(2, storage.keysStartingWith("catalog/products/$productId/").size)
        assertEquals(2, rows(productId))
    }

    @DisplayName("R3·R10 한 장이라도 이미지가 아니면 400 PRODUCT_IMAGE_INVALID_FORMAT 이고 아무것도 저장하지 않는다")
    @Test
    fun invalidFormatRejectsAll() {
        // given
        val productId = product()
        val fake = MockMultipartFile("files", "fake.png", "image/png", "not image".toByteArray())

        // when
        val result = mockMvc.perform(upload(productId, admin(), png("ok.png"), fake))

        // then
        result.andExpect(status().isBadRequest).andExpect(jsonPath("$.errorCode").value("PRODUCT_IMAGE_INVALID_FORMAT"))
        assertEquals(0, rows(productId))
        assertEquals(0, storage.keysStartingWith("catalog/products/$productId/").size)
    }

    @DisplayName("R5 10MB 를 1바이트 넘으면 400 PRODUCT_IMAGE_TOO_LARGE, 빈 파일은 400 PRODUCT_IMAGE_EMPTY 다")
    @Test
    fun sizeRules() {
        // given
        val productId = product()
        val big = MockMultipartFile("files", "big.png", "image/png", pngBytes(MAX + 1))
        val empty = MockMultipartFile("files", "empty.png", "image/png", ByteArray(0))

        // when
        val tooLarge = mockMvc.perform(upload(productId, admin(), big))
        val blank = mockMvc.perform(upload(productId, admin(), empty))

        // then
        tooLarge.andExpect(status().isBadRequest).andExpect(jsonPath("$.errorCode").value("PRODUCT_IMAGE_TOO_LARGE"))
        blank.andExpect(status().isBadRequest).andExpect(jsonPath("$.errorCode").value("PRODUCT_IMAGE_EMPTY"))
        assertEquals(0, rows(productId))
    }

    @DisplayName("R5 정확히 10MB 인 파일은 받는다")
    @Test
    fun exactlyTenMegabytesAccepted() {
        // given
        val productId = product()
        val exact = MockMultipartFile("files", "exact.png", "image/png", pngBytes(MAX))

        // when
        val result = mockMvc.perform(upload(productId, admin(), exact))

        // then
        result.andExpect(status().isOk).andExpect(jsonPath("$[0].fileSize").value(MAX))
    }

    @DisplayName("R8 파일 칸이 비면 400 PRODUCT_IMAGE_EMPTY 다")
    @Test
    fun noFilesRejected() {
        // given
        val productId = product()

        // when
        val result = mockMvc.perform(upload(productId, admin()))

        // then
        result.andExpect(status().isBadRequest).andExpect(jsonPath("$.errorCode").value("PRODUCT_IMAGE_EMPTY"))
    }

    @DisplayName("R7 9장인 상품에 1장은 받고, 2장은 400 PRODUCT_IMAGE_LIMIT_EXCEEDED 이며 올린 파일을 지운다")
    @Test
    fun tenImageLimit() {
        // given
        val productId = product()
        val nine = (1..9).map { png("n$it.png") }.toTypedArray()
        mockMvc.perform(upload(productId, admin(), *nine)).andExpect(status().isOk)

        // when
        val overflow = mockMvc.perform(upload(productId, admin(), png("x.png"), png("y.png")))
        val tenth = mockMvc.perform(upload(productId, admin(), png("tenth.png")))

        // then
        overflow
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.errorCode").value("PRODUCT_IMAGE_LIMIT_EXCEEDED"))
        tenth.andExpect(status().isOk).andExpect(jsonPath("$.length()").value(10))
        assertEquals(10, rows(productId))
        assertEquals(10, storage.keysStartingWith("catalog/products/$productId/").size)
    }

    @DisplayName("R11 저장소가 중간에 실패하면 503 이고 줄은 없으며 먼저 올린 파일도 지운다")
    @Test
    fun storageFailureCleansUp() {
        // given
        val productId = product()
        storage.failAfter(1)

        // when
        val result = mockMvc.perform(upload(productId, admin(), png("a.png"), png("b.png")))

        // then
        result
            .andExpect(status().isServiceUnavailable)
            .andExpect(jsonPath("$.errorCode").value("PRODUCT_IMAGE_STORAGE_UNAVAILABLE"))
        assertEquals(0, rows(productId))
        assertEquals(0, storage.keysStartingWith("catalog/products/$productId/").size)
    }

    @DisplayName("R14·R16 가운데 이미지를 지우면 파일도 지우고 남은 순서를 0부터 다시 매긴다")
    @Test
    fun deleteRenumbers() {
        // given
        val productId = product()
        mockMvc.perform(upload(productId, admin(), png("a.png"), png("b.png"), png("c.png"))).andExpect(status().isOk)
        val middle = imageId(productId, 1)
        val middleKey = key(middle)

        // when
        val request =
            delete("/admin/products/$productId/images/$middle").header(HttpHeaders.AUTHORIZATION, bearer(admin()))
        val result = mockMvc.perform(request)

        // then
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$[0].originalFilename").value("a.png"))
            .andExpect(jsonPath("$[1].originalFilename").value("c.png"))
            .andExpect(jsonPath("$[1].sortOrder").value(1))
        assertFalse(storage.contains(middleKey))
    }

    @DisplayName("R2·R25 다른 상품의 이미지 번호는 404 PRODUCT_IMAGE_NOT_FOUND, 없는 상품은 404 다")
    @Test
    fun foreignImageNotFound() {
        // given
        val owner = product()
        val other = product()
        mockMvc.perform(upload(owner, admin(), png("a.png"))).andExpect(status().isOk)
        val imageId = imageId(owner, 0)

        // when
        val foreignRequest =
            delete("/admin/products/$other/images/$imageId").header(HttpHeaders.AUTHORIZATION, bearer(admin()))
        val missingRequest =
            get("/admin/products/${Long.MAX_VALUE}/images").header(HttpHeaders.AUTHORIZATION, bearer(admin()))
        val foreign = mockMvc.perform(foreignRequest)
        val missing = mockMvc.perform(missingRequest)

        // then
        foreign.andExpect(status().isNotFound).andExpect(jsonPath("$.errorCode").value("PRODUCT_IMAGE_NOT_FOUND"))
        missing.andExpect(status().isNotFound)
        assertEquals(1, rows(owner))
    }

    @DisplayName("R15 상품 썸네일은 순서가 가장 앞선 이미지다")
    @Test
    fun thumbnailIsFirst() {
        // given
        val productId = product()
        mockMvc.perform(upload(productId, admin(), png("a.png"), png("b.png"))).andExpect(status().isOk)
        val firstUrl = url(imageId(productId, 0))

        // when
        val thumbnail = aggregateImageQueryService.firstProductImageUrlByProductIds(listOf(productId))[productId]

        // then
        assertEquals(firstUrl, thumbnail)
    }

    private fun upload(
        productId: Long,
        user: User?,
        vararg files: MockMultipartFile,
    ) = multipart("/admin/products/$productId/images").apply {
        files.forEach { file(it) }
        user?.let { header(HttpHeaders.AUTHORIZATION, bearer(it)) }
    }

    private fun publicPrefix(productId: Long): String {
        val base = InMemoryImageStorage.PUBLIC_BASE
        return "$base/catalog/products/$productId/"
    }

    private fun png(name: String): MockMultipartFile = MockMultipartFile("files", name, "image/png", pngBytes(PNG_SIZE))

    private fun webp(name: String): MockMultipartFile {
        val bytes = ByteArray(PNG_SIZE)
        intArrayOf(0x52, 0x49, 0x46, 0x46, 0, 0, 0, 0, 0x57, 0x45, 0x42, 0x50).forEachIndexed { index, value ->
            bytes[index] = value.toByte()
        }
        return MockMultipartFile("files", name, "image/webp", bytes)
    }

    private fun pngBytes(size: Int): ByteArray =
        ByteArray(size).also { bytes ->
            intArrayOf(0x89, 0x50, 0x4E, 0x47).forEachIndexed { index, value -> bytes[index] = value.toByte() }
        }

    private fun rows(productId: Long): Int =
        jdbcTemplate.queryForObject(
            "select count(*) from images where aggregate_type = 'PRODUCT' and aggregate_id = ?",
            Int::class.java,
            productId,
        )!!

    private fun imageId(
        productId: Long,
        sortOrder: Int,
    ): Long =
        jdbcTemplate.queryForObject(
            "select id from images where aggregate_type = 'PRODUCT' and aggregate_id = ? and sort_order = ?",
            Long::class.java,
            productId,
            sortOrder,
        )!!

    private fun key(imageId: Long): String =
        jdbcTemplate.queryForObject("select unique_filename from images where id = ?", String::class.java, imageId)!!

    private fun url(imageId: Long): String =
        jdbcTemplate.queryForObject("select url from images where id = ?", String::class.java, imageId)!!

    private fun product(): Long =
        productCommandRepository
            .save(
                Product.createWithTimeSlots(
                    name = "이미지${UUID.randomUUID().toString().take(6)}",
                    description = "설명",
                    basePrice = BigDecimal("10000"),
                    options = emptyList(),
                    tagNames = emptyList(),
                    slotStartDate = LocalDate.now().plusDays(3),
                    slotEndDate = LocalDate.now().plusDays(3),
                    slotEndTime = LocalTime.of(11, 0),
                ),
            ).id

    private fun admin(): User = user(UserRole.ADMIN)

    private fun user(role: UserRole): User {
        val raw = UUID.randomUUID().toString()
        val suffix = raw.replace("-", "").take(8)
        val user = User(email = "pi$suffix@test.com", nickname = Nickname.of("p$suffix"), role = role)
        return userJpaRepository.save(user)
    }

    private fun bearer(user: User): String {
        val token = jwtProvider.generateToken(user.id, user.role)
        return "Bearer ${token.accessToken}"
    }

    private companion object {
        const val MAX = 10 * 1024 * 1024
        const val PNG_SIZE = 64
    }
}
