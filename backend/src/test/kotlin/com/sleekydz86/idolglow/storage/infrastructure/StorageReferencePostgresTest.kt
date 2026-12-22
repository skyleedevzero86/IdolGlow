package com.sleekydz86.idolglow.storage.infrastructure

import com.sleekydz86.idolglow.glowfeed.GlowFeedFixture
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.ApplicationContext
import org.springframework.jdbc.core.JdbcTemplate

@DisplayName("PostgreSQL 에서 파일 참조 키 읽기")
class StorageReferencePostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var applicationContext: ApplicationContext

    @Autowired private lateinit var adapter: StorageReferenceJdbcAdapter

    private lateinit var seed: StorageReferenceSeed

    private lateinit var fixture: GlowFeedFixture

    @BeforeEach
    fun setUp() {
        seed = StorageReferenceSeed(jdbcTemplate, uuidAsText = false)
        fixture = GlowFeedFixture(applicationContext)
    }

    @AfterEach
    fun tearDown() {
        seed.clean()
        fixture.cleanup()
    }

    @DisplayName("다섯 칸의 주소와 편집기 키를 모으고 외부 주소·다른 버킷 키는 빼며 한글·일본어·중국어·이모지 키를 그대로 돌려준다")
    @Test
    fun collectsReferencedKeys() {
        // given
        val t = seed.token
        seed.profile(fixture.member().id, "http://localhost:9000/$BUCKET/profiles/$t/한글 사진 🍖.jpg")
        seed.image("http://localhost:9000/$BUCKET/catalog/products/$t/聖水.jpg")
        seed.siteContent("tb_banner", "banner_image", "http://localhost:9000/$BUCKET/idolglow/site-content/$t.jpg")
        seed.siteContent("tb_main_image", "image", "/$BUCKET/idolglow/site-content/main-slides/${t}圣水.jpg")
        seed.siteContent("tb_popup_manage", "popup_img_path", "https://encrypted-tbn0.gstatic.com/images?q=$t")
        seed.editorAsset(BUCKET, "mbrd-editor-images/2026/12/22/$t.jpg")
        seed.editorAsset("other", "mbrd-editor-images/2026/12/22/${t}x.jpg")

        // when
        val mine = adapter.referencedKeys(BUCKET).filter { t in it }.toSet()

        // then
        val expected =
            setOf(
                "profiles/$t/한글 사진 🍖.jpg",
                "catalog/products/$t/聖水.jpg",
                "idolglow/site-content/$t.jpg",
                "idolglow/site-content/main-slides/${t}圣水.jpg",
                "mbrd-editor-images/2026/12/22/$t.jpg",
            )
        assertEquals(expected, mine)
    }

    companion object {
        private const val BUCKET = "idolglow"
    }
}
