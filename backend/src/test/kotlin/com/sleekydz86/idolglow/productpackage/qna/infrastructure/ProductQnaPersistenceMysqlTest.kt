package com.sleekydz86.idolglow.productpackage.qna.infrastructure

import com.sleekydz86.idolglow.productpackage.product.domain.Product
import com.sleekydz86.idolglow.productpackage.product.infrastructure.ProductJpaRepository
import com.sleekydz86.idolglow.productpackage.qna.domain.ProductQna
import com.sleekydz86.idolglow.productpackage.qna.domain.ProductQnaRepository
import com.sleekydz86.idolglow.support.MysqlIntegrationTest
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.vo.Nickname
import com.sleekydz86.idolglow.user.user.infrastructure.UserJpaRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.beans.factory.annotation.Autowired
import java.time.LocalDateTime
import java.util.UUID

@DisplayName("상품 Q&A 저장 (MySQL)")
class ProductQnaPersistenceMysqlTest : MysqlIntegrationTest() {
    @Autowired private lateinit var productQnaRepository: ProductQnaRepository

    @Autowired private lateinit var productJpaRepository: ProductJpaRepository

    @Autowired private lateinit var userJpaRepository: UserJpaRepository

    @DisplayName("Q-4·Q-8 코드 포인트 500자 질문과 1000자 답변을 MySQL 에 저장하고 다시 읽으면 같다")
    @ParameterizedTest
    @ValueSource(strings = ["가", "😀", "カ", "色"])
    fun storesLongTextAsIs(unit: String) {
        // given
        val productId = productJpaRepository.saveAndFlush(Product(name = "MySQL Q&A", description = "저장")).id
        val authorId = member().id
        val question = unit.repeat(ProductQna.QUESTION_MAX_LENGTH)
        val answer = unit.repeat(ProductQna.ANSWER_MAX_LENGTH)
        val qna = ProductQna.ask(productId, authorId, question, secret = true)
        qna.answer(member().id, answer, LocalDateTime.now())

        // when
        val saved = productQnaRepository.saveAndFlush(qna)
        val row = productQnaRepository.findRow(saved.id)

        // then
        assertEquals(question, row?.qna?.question)
        assertEquals(answer, row?.qna?.answer)
        assertEquals(true, row?.qna?.secret)
    }

    @DisplayName("Q11·Q13 MySQL 에서도 대기 질문 검색은 영문 대소문자를 무시하고 %와 _ 를 글자 그대로 찾으며 일본어·중국어도 찾는다")
    @Test
    fun searchesPendingOnMysql() {
        // given
        val suffix =
            UUID
                .randomUUID()
                .toString()
                .replace("-", "")
                .take(6)
        val token = "qz$suffix"
        val productId = productJpaRepository.saveAndFlush(Product(name = "MySQL 검색", description = "검색")).id
        val hit = ask(productId, "${token.uppercase()} 50%_할인")
        ask(productId, "${token.uppercase()} 50xx할인")
        val asian = ask(productId, "$token 予約 预约")
        val keyword = token.first().uppercase() + token.drop(1)

        // when
        val literal = productQnaRepository.findPendingRows("$keyword 50%_", 0, PAGE)
        val literalCount = productQnaRepository.countPending("$keyword 50%_")
        val japanese = productQnaRepository.findPendingRows("$keyword 予約", 0, PAGE)
        val chinese = productQnaRepository.findPendingRows("$keyword 予約 预约", 0, PAGE)

        // then
        assertEquals(listOf(hit), literal.map { it.qna.id })
        assertEquals(1L, literalCount)
        assertEquals(listOf(asian), japanese.map { it.qna.id })
        assertEquals(listOf(asian), chinese.map { it.qna.id })
    }

    private fun ask(
        productId: Long,
        question: String,
    ): Long = productQnaRepository.saveAndFlush(ProductQna.ask(productId, member().id, question, false)).id

    private fun member(): User {
        val suffix = UUID.randomUUID().toString().take(8)
        return userJpaRepository.save(User(email = "mq$suffix@test.com", nickname = Nickname.of("m$suffix")))
    }

    companion object {
        private const val PAGE = 20
    }
}
