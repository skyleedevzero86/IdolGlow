package com.sleekydz86.idolglow.storage.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

@DisplayName("파일 저장소와 DB 참조의 차이")
class StorageDriftTest {
    @DisplayName("파일 없는 참조와 참조 없는 객체를 정렬해 나누고 대소문자가 다르면 다른 키로 본다")
    @Test
    fun splitsMissingAndUnreferenced() {
        // given
        val objects =
            listOf(
                StorageObject("profiles/1/b.jpg", 10),
                StorageObject("catalog/A.jpg", 20),
                StorageObject("uploads/x.pdf", 5),
            )
        val references = setOf("profiles/1/b.jpg", "catalog/a.jpg", "idolglow/site-content/z.jpg")

        // when
        val drift = StorageDrift.between(objects, references)

        // then
        assertEquals(3, drift.objectCount)
        assertEquals(3, drift.referenceCount)
        assertEquals(listOf("catalog/a.jpg", "idolglow/site-content/z.jpg"), drift.missing)
        assertEquals(listOf("catalog/A.jpg", "uploads/x.pdf"), drift.unreferenced)
    }

    @DisplayName("모든 객체가 참조되고 모든 참조에 파일이 있으면 차이가 없다")
    @Test
    fun noDriftWhenMatched() {
        // given
        val objects = listOf(StorageObject("profiles/1/b.jpg", 10))

        // when
        val drift = StorageDrift.between(objects, setOf("profiles/1/b.jpg"))

        // then
        assertEquals(emptyList<String>(), drift.missing)
        assertEquals(emptyList<String>(), drift.unreferenced)
    }

    @DisplayName("접두사는 첫 마디이고 idolglow 아래는 두 마디까지 본다")
    @Test
    fun prefixUsesNestedRoot() {
        // given
        val keys =
            listOf("idolglow/site-content/banners/a.jpg", "mbrd-editor-images/2026/a.jpg", "idolglow/a.jpg", "top.jpg")

        // when
        val prefixes = keys.map { StorageObject(it, 1).prefix }

        // then
        assertEquals(listOf("idolglow/site-content", "mbrd-editor-images", "idolglow", "top.jpg"), prefixes)
    }
}
