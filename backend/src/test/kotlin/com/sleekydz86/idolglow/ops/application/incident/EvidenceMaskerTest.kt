package com.sleekydz86.idolglow.ops.application.incident

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

@DisplayName("LLM 으로 보내는 근거의 개인정보·비밀값 가림")
class EvidenceMaskerTest {
    private val masker = EvidenceMasker()

    @DisplayName("이메일·Bearer·키 값·URL 쿼리·전화번호·긴 키는 원문이 남지 않는다")
    @ParameterizedTest(name = "{0}")
    @ValueSource(
        strings = [
            "연결 실패 user.name+tag@example.co.kr 에서",
            "Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.payload",
            "token=abc123 다음",
            "PASSWORD: hunter2",
            "secret=s3cr3t&x=1",
            "호출 http://es:9200/_search?api_key=zzz 실패",
            "연락처 010-1234-5678 로",
            "키 AKIAIOSFODNN7EXAMPLEAKIAIOSFODNN7EX 노출",
        ],
    )
    fun masksSensitiveValues(raw: String) {
        // given
        val sensitive =
            listOf("user.name", "eyJhbGci", "abc123", "hunter2", "s3cr3t", "api_key", "1234-5678", "AKIAIOSFODNN7")

        // when
        val masked = masker.mask(raw)!!

        // then
        assertTrue(masked.contains(EvidenceMasker.MASK))
        assertTrue(sensitive.none { masked.contains(it) }, masked)
        assertTrue(masker.isClean(masked))
    }

    @DisplayName("한글·일본어·중국어·이모지와 예외 이름은 그대로 둔다")
    @Test
    fun keepsOrdinaryText() {
        // given
        val raw = "java.lang.IllegalStateException 검색 色인 失敗 失败 🔍"

        // when
        val masked = masker.mask(raw)

        // then
        assertEquals(raw, masked)
    }

    @DisplayName("첫 줄만 쓰고 코드 포인트 200자에서 자른다(200 포함)")
    @Test
    fun truncatesFirstLineByCodePoints() {
        // given
        val exactly = "🔍".repeat(200)
        val over = "🔍".repeat(201)
        val multiLine = "첫 줄\n둘째 줄 token=zzz"

        // when
        val keptExactly = masker.mask(exactly)!!
        val cut = masker.mask(over)!!
        val firstLine = masker.mask(multiLine)

        // then
        assertEquals(200, keptExactly.codePointCount(0, keptExactly.length))
        assertEquals(200, cut.codePointCount(0, cut.length))
        assertEquals("첫 줄", firstLine)
    }

    @DisplayName("빈 값은 null, 가림 표시만 있는 글은 깨끗하다고 본다")
    @Test
    fun emptyAndCleanCheck() {
        // given
        val blank = "   "

        // when
        val masked = masker.mask(blank)

        // then
        assertNull(masked)
        assertTrue(masker.isClean("${EvidenceMasker.MASK} 오류"))
        assertFalse(masker.isClean("token=abc"))
    }
}
