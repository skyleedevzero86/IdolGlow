package com.sleekydz86.idolglow.storage.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

@DisplayName("파일 참조 값에서 저장소 키 꺼내기")
class StorageReferenceKeyTest {
    @DisplayName("우리 버킷 공개 주소와 버킷 경로만 키로 바꾸고 질의·조각은 떼며 외부 주소·다른 버킷·빈 값은 버린다")
    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(
        "http://localhost:9000/idolglow/profiles/7/a.jpg, profiles/7/a.jpg",
        "https://cdn.example.com/idolglow/idolglow/site-content/b.jpg?v=2#top, idolglow/site-content/b.jpg",
        "/idolglow/catalog/products/1/c.jpg, catalog/products/1/c.jpg",
        "http://localhost:9000/idolglow/profiles/7/한글 사진 🍖.jpg, profiles/7/한글 사진 🍖.jpg",
        "https://encrypted-tbn0.gstatic.com/images?q=tbn, ''",
        "http://localhost:9000/other/profiles/7/a.jpg, ''",
        "http://localhost:9000/idolglowx/a.jpg, ''",
        "/uploads/idolglow/site-content/x.jpg, ''",
        "http://localhost:9000/idolglow/, ''",
        "'   ', ''",
    )
    fun keyFromUrl(
        raw: String,
        expected: String,
    ) {
        // given
        val bucket = "idolglow"

        // when
        val key = StorageReferenceKey.fromUrl(raw, bucket)

        // then
        assertEquals(expected.ifEmpty { null }, key)
    }

    @DisplayName("키 칸의 값은 앞뒤 공백만 떼고 그대로 키로 쓰며 빈 값은 버린다")
    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(
        "' mbrd-editor-images/2026/10/28/a.jpg ', mbrd-editor-images/2026/10/28/a.jpg",
        "'\u00A0', ''",
        "'', ''",
    )
    fun keyFromKey(
        raw: String,
        expected: String,
    ) {
        // given
        val value = raw

        // when
        val key = StorageReferenceKey.fromKey(value)

        // then
        assertEquals(expected.ifEmpty { null }, key)
    }
}
