package com.sleekydz86.idolglow.productpackage.qna.domain

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.time.LocalDateTime

@DisplayName("상품 Q&A 규칙")
class ProductQnaTest {
    private val now = LocalDateTime.of(2026, 12, 4, 15, 0)

    @DisplayName("Q-4 질문은 한글·이모지·일본어·중국어 모두 코드 포인트 500자까지 받는다")
    @ParameterizedTest
    @ValueSource(strings = ["가", "😀", "カ", "色"])
    fun questionAcceptsFiveHundredCodePoints(unit: String) {
        // given
        val text = unit.repeat(ProductQna.QUESTION_MAX_LENGTH)

        // when
        val qna = ProductQna.ask(PRODUCT_ID, AUTHOR_ID, text, secret = false)

        // then
        assertEquals(text, qna.question)
    }

    @DisplayName("Q-4 질문이 코드 포인트 501자면 거절한다")
    @ParameterizedTest
    @ValueSource(strings = ["가", "😀", "カ", "色"])
    fun questionRejectsFiveHundredOne(unit: String) {
        // given
        val text = unit.repeat(ProductQna.QUESTION_MAX_LENGTH + 1)

        // when
        val error = assertThrows(IllegalArgumentException::class.java) { askWith(text) }

        // then
        assertEquals("질문은 500자 이하여야 합니다. length=501", error.message)
    }

    @DisplayName("Q-3 질문 앞뒤 공백·줄 바꿈·U+00A0 은 빼고 안쪽 줄 바꿈은 남긴다")
    @Test
    fun questionTrimsOuterSpacesOnly() {
        // given
        val raw = "\u00A0\n  첫 줄\n둘째 줄 \u00A0\n"

        // when
        val qna = ProductQna.ask(PRODUCT_ID, AUTHOR_ID, raw, false)

        // then
        assertEquals("첫 줄\n둘째 줄", qna.question)
    }

    @DisplayName("Q-4 공백·줄 바꿈·U+00A0 만 있는 질문은 0자라 거절한다")
    @ParameterizedTest
    @ValueSource(strings = ["", "   ", "\u00A0\u00A0", "\n\t "])
    fun blankQuestionRejected(raw: String) {
        // when
        val error = assertThrows(IllegalArgumentException::class.java) { askWith(raw) }

        // then
        assertEquals("질문을 적어 주세요.", error.message)
    }

    @DisplayName("Q-8 답변은 코드 포인트 1000자까지 받고 1001자는 거절한다")
    @Test
    fun answerBoundary() {
        // given
        val accepted = ask()
        val rejected = ask()

        // when
        accepted.answer(STAFF_ID, "😀".repeat(ProductQna.ANSWER_MAX_LENGTH), now)
        val error =
            assertThrows(IllegalArgumentException::class.java) {
                rejected.answer(STAFF_ID, "가".repeat(ProductQna.ANSWER_MAX_LENGTH + 1), now)
            }

        // then
        assertEquals(ProductQna.ANSWER_MAX_LENGTH * 2, accepted.answer?.length)
        assertEquals("답변은 1000자 이하여야 합니다. length=1001", error.message)
        assertNull(rejected.answer)
    }

    @DisplayName("Q-13-1 가린 이름은 첫 코드 포인트 뒤에 ** 를 붙인다")
    @Test
    fun maskName() {
        // when
        val names = listOf("홍길동", "a1", "😀ab", "").map(ProductQna::maskName)

        // then
        assertEquals(listOf("홍**", "a**", "😀**", "**"), names)
    }

    @DisplayName("Q-13 비공개 질문은 작성자와 직원만 읽고 공개 질문은 누구나 읽는다")
    @Test
    fun readableBy() {
        // given
        val secret = ProductQna.ask(PRODUCT_ID, AUTHOR_ID, "비공개", secret = true)
        val open = ProductQna.ask(PRODUCT_ID, AUTHOR_ID, "공개", secret = false)

        // when
        val results =
            listOf(
                secret.canBeReadBy(AUTHOR_ID, staff = false),
                secret.canBeReadBy(STAFF_ID, staff = true),
                secret.canBeReadBy(OTHER_ID, staff = false),
                secret.canBeReadBy(null, staff = false),
                open.canBeReadBy(null, staff = false),
            )

        // then
        assertEquals(listOf(true, true, false, false, true), results)
    }

    @DisplayName("Q-16 작성자는 답변 전에 본문과 비공개 여부를 고친다")
    @Test
    fun authorEditsBeforeAnswer() {
        // given
        val qna = ask()

        // when
        qna.edit(AUTHOR_ID, " 고친 질문 ", secret = true)

        // then
        assertEquals("고친 질문", qna.question)
        assertTrue(qna.secret)
    }

    @DisplayName("Q-19 남의 질문을 고치거나 작성자 방식으로 지우면 PRODUCT_QNA_FORBIDDEN 이다")
    @Test
    fun otherUserForbidden() {
        // given
        val qna = ask()

        // when
        val edit = assertThrows(CustomException::class.java) { qna.edit(OTHER_ID, "남의 글", false) }
        val delete = assertThrows(CustomException::class.java) { qna.deleteByAuthor(OTHER_ID, now) }

        // then
        assertEquals("PRODUCT_QNA_FORBIDDEN", edit.getExceptionType().errorCode)
        assertEquals("PRODUCT_QNA_FORBIDDEN", delete.getExceptionType().errorCode)
        assertEquals("질문", qna.question)
        assertFalse(qna.isDeleted())
    }

    @DisplayName("Q-18 답변이 달린 뒤 작성자가 고치거나 지우면 PRODUCT_QNA_ALREADY_ANSWERED 이다")
    @Test
    fun authorBlockedAfterAnswer() {
        // given
        val qna = ask()
        qna.answer(STAFF_ID, "답변", now)

        // when
        val edit = assertThrows(CustomException::class.java) { qna.edit(AUTHOR_ID, "고침", false) }
        val delete = assertThrows(CustomException::class.java) { qna.deleteByAuthor(AUTHOR_ID, now) }

        // then
        assertEquals("PRODUCT_QNA_ALREADY_ANSWERED", edit.getExceptionType().errorCode)
        assertEquals("PRODUCT_QNA_ALREADY_ANSWERED", delete.getExceptionType().errorCode)
        assertEquals("질문", qna.question)
        assertFalse(qna.isDeleted())
    }

    @DisplayName("Q-19-1 직원은 답변이 달린 남의 질문도 지우고 지운 사람을 남긴다")
    @Test
    fun staffDeletesAnsweredQuestion() {
        // given
        val qna = ask()
        qna.answer(STAFF_ID, "답변", now)

        // when
        qna.deleteByStaff(STAFF_ID, now)

        // then
        assertTrue(qna.isDeleted())
        assertEquals(STAFF_ID, qna.deletedBy)
    }

    @DisplayName("Q-9 이미 답변한 질문에 다시 답변하면 PRODUCT_QNA_ALREADY_ANSWERED 이고 처음 답변이 남는다")
    @Test
    fun secondAnswerRejected() {
        // given
        val qna = ask()
        qna.answer(STAFF_ID, "처음", now)

        // when
        val error = assertThrows(CustomException::class.java) { qna.answer(OTHER_STAFF_ID, "두번째", now) }

        // then
        assertEquals("PRODUCT_QNA_ALREADY_ANSWERED", error.getExceptionType().errorCode)
        assertEquals("처음", qna.answer)
        assertEquals(STAFF_ID, qna.answeredBy)
    }

    @DisplayName("Q-9-1 답변 고치기는 고친 사람·시각을 남기고 답변이 없으면 PRODUCT_QNA_ANSWER_NOT_FOUND 이다")
    @Test
    fun editAnswer() {
        // given
        val answered = ask()
        answered.answer(STAFF_ID, "처음", now)
        val unanswered = ask()

        // when
        answered.editAnswer(OTHER_STAFF_ID, "고친 답변", now.plusHours(1))
        val error = assertThrows(CustomException::class.java) { unanswered.editAnswer(STAFF_ID, "답변", now) }

        // then
        assertEquals("고친 답변", answered.answer)
        assertEquals(STAFF_ID, answered.answeredBy)
        assertEquals(OTHER_STAFF_ID, answered.answerUpdatedBy)
        assertEquals(now.plusHours(1), answered.answerUpdatedAt)
        assertEquals("PRODUCT_QNA_ANSWER_NOT_FOUND", error.getExceptionType().errorCode)
        assertNull(unanswered.answer)
    }

    @DisplayName("Q-10·Q-20 지운 질문은 고치기·지우기·답변 모두 PRODUCT_QNA_NOT_FOUND 이다")
    @Test
    fun deletedQuestionNotFound() {
        // given
        val qna = ask()
        qna.deleteByAuthor(AUTHOR_ID, now)

        // when
        val codes =
            listOf(
                { qna.edit(AUTHOR_ID, "고침", false) },
                { qna.deleteByAuthor(AUTHOR_ID, now) },
                { qna.deleteByStaff(STAFF_ID, now) },
                { qna.answer(STAFF_ID, "답변", now) },
            ).map { action -> assertThrows(CustomException::class.java) { action() }.getExceptionType().errorCode }

        // then
        assertEquals(List(4) { "PRODUCT_QNA_NOT_FOUND" }, codes)
        assertNull(qna.answer)
    }

    private fun ask(): ProductQna = askWith("질문")

    private fun askWith(text: String): ProductQna = ProductQna.ask(PRODUCT_ID, AUTHOR_ID, text, secret = false)

    companion object {
        private const val PRODUCT_ID = 10L
        private const val AUTHOR_ID = 1L
        private const val OTHER_ID = 2L
        private const val STAFF_ID = 3L
        private const val OTHER_STAFF_ID = 4L
    }
}
