package com.sleekydz86.idolglow.image.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

@DisplayName("이미지 파일 검사")
class ImageUploadFileTest {
    @DisplayName("R3 앞부분 바이트로 PNG·JPG·GIF·WEBP 를 판별한다")
    @Test
    fun detectsFourFormats() {
        // when
        val png = ImageFormat.detect(bytes(0x89, 0x50, 0x4E, 0x47))
        val jpg = ImageFormat.detect(bytes(0xFF, 0xD8, 0xFF, 0xE0))
        val gif = ImageFormat.detect(bytes(0x47, 0x49, 0x46, 0x38))
        val webp = ImageFormat.detect(bytes(0x52, 0x49, 0x46, 0x46, 0, 0, 0, 0, 0x57, 0x45, 0x42, 0x50))

        // then
        assertEquals(ImageFormat.PNG, png)
        assertEquals(ImageFormat.JPG, jpg)
        assertEquals(ImageFormat.GIF, gif)
        assertEquals(ImageFormat.WEBP, webp)
    }

    @DisplayName("R3 RIFF 로 시작해도 WEBP 표시가 없거나 너무 짧으면 판별하지 않는다")
    @Test
    fun rejectsLookAlikes() {
        // when
        val riffOnly = ImageFormat.detect(bytes(0x52, 0x49, 0x46, 0x46, 0, 0, 0, 0, 0x41, 0x56, 0x49, 0x20))
        val shortPng = ImageFormat.detect(bytes(0x89, 0x50))
        val text = ImageFormat.detect("hello.png".toByteArray())

        // then
        assertNull(riffOnly)
        assertNull(shortPng)
        assertNull(text)
    }

    @DisplayName("R5 0바이트는 EMPTY, 10MB 는 받고 1바이트 넘으면 TOO_LARGE 다")
    @Test
    fun sizeBoundaries() {
        // given
        val exact = png(ImageUploadFile.MAX_BYTES)
        val over = png(ImageUploadFile.MAX_BYTES + 1)

        // when
        val empty = assertThrows(ImageUploadRejectedException::class.java) { ImageUploadFile.of(ByteArray(0), "a.png") }
        val accepted = ImageUploadFile.of(exact, "a.png")
        val tooLarge = assertThrows(ImageUploadRejectedException::class.java) { ImageUploadFile.of(over, "a.png") }

        // then
        assertEquals(ImageUploadRejection.EMPTY, empty.reason)
        assertEquals(10_485_760L, accepted.size)
        assertEquals(ImageUploadRejection.TOO_LARGE, tooLarge.reason)
    }

    @DisplayName("R4 파일 이름이 .png 여도 내용이 이미지가 아니면 INVALID_FORMAT 이다")
    @Test
    fun filenameDoesNotDecideFormat() {
        // when
        val error =
            assertThrows(ImageUploadRejectedException::class.java) {
                ImageUploadFile.of("not an image".toByteArray(), "photo.png")
            }

        // then
        assertEquals(ImageUploadRejection.INVALID_FORMAT, error.reason)
    }

    @DisplayName("R6 이름은 앞뒤 공백을 빼고, 비면 image, 255 코드 포인트를 넘으면 앞 255 코드 포인트만 남긴다")
    @Test
    fun normalizesNames() {
        // given
        val long = "가😀あ中".repeat(64)

        // when
        val trimmed = ImageUploadFile.normalizeName("  front.webp ")
        val blank = ImageUploadFile.normalizeName("   ")
        val cut = ImageUploadFile.normalizeName(long)

        // then
        assertEquals("front.webp", trimmed)
        assertEquals("image", blank)
        assertEquals(255, cut.codePointCount(0, cut.length))
        assertEquals(long.substring(0, long.offsetByCodePoints(0, 255)), cut)
    }

    private fun bytes(vararg values: Int): ByteArray = ByteArray(values.size) { values[it].toByte() }

    private fun png(size: Int): ByteArray = ByteArray(size).also { bytes(0x89, 0x50, 0x4E, 0x47).copyInto(it) }
}
