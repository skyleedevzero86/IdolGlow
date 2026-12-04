package com.sleekydz86.idolglow.productpackage.qna.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.productpackage.product.domain.Product
import com.sleekydz86.idolglow.productpackage.product.infrastructure.ProductJpaRepository
import com.sleekydz86.idolglow.productpackage.qna.application.dto.ProductQnaAnswerRequest
import com.sleekydz86.idolglow.productpackage.qna.application.dto.ProductQnaViewer
import com.sleekydz86.idolglow.productpackage.qna.domain.ProductQna
import com.sleekydz86.idolglow.productpackage.qna.domain.ProductQnaRepository
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.vo.Nickname
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import com.sleekydz86.idolglow.user.user.infrastructure.UserJpaRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.support.TransactionTemplate
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit

@DisplayName("상품 Q&A 동시 답변 (PostgreSQL)")
class ProductQnaConcurrencyPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var productQnaCommandService: ProductQnaCommandService

    @Autowired private lateinit var productQnaRepository: ProductQnaRepository

    @Autowired private lateinit var productJpaRepository: ProductJpaRepository

    @Autowired private lateinit var userJpaRepository: UserJpaRepository

    @Autowired private lateinit var transactionTemplate: TransactionTemplate

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @DisplayName("Q-9 직원 둘이 같은 질문에 동시에 답변하면 하나만 저장되고 다른 하나는 PRODUCT_QNA_ALREADY_ANSWERED 이다")
    @Test
    fun concurrentAnswersOnlyOneWins() {
        // given
        val productId = productJpaRepository.saveAndFlush(Product(name = "동시 답변 상품", description = "동시성")).id
        val question = ProductQna.ask(productId, member(UserRole.USER).id, "질문", false)
        val qnaId = productQnaRepository.saveAndFlush(question).id
        val staff = listOf(member(UserRole.ADMIN), member(UserRole.OPERATOR))
        val executor = Executors.newFixedThreadPool(staff.size)

        // when
        val outcomes =
            try {
                val futures = holdRowLockWhile(qnaId) { submitAnswers(executor, qnaId, staff) }
                futures.map { future -> outcomeOf(future) }
            } finally {
                executor.shutdownNow()
            }

        // then
        assertEquals(listOf("OK", "PRODUCT_QNA_ALREADY_ANSWERED"), outcomes.sorted())
        val stored = column(qnaId, "answer", String::class.java)
        assertTrue(stored == "답변 ${staff[0].id}" || stored == "답변 ${staff[1].id}")
        val winner = column(qnaId, "answered_by", Long::class.javaObjectType)
        assertEquals("답변 $winner", stored)
    }

    private fun submitAnswers(
        executor: java.util.concurrent.ExecutorService,
        qnaId: Long,
        staff: List<User>,
    ): List<Future<String>> {
        val futures =
            staff.map { member ->
                executor.submit(
                    Callable {
                        val viewer = ProductQnaViewer(userId = member.id, staff = true)
                        productQnaCommandService.answer(qnaId, viewer, ProductQnaAnswerRequest("답변 ${member.id}"))
                        "OK"
                    },
                )
            }
        Thread.sleep(WAIT_FOR_BLOCK_MILLIS)
        return futures
    }

    private fun <T> holdRowLockWhile(
        qnaId: Long,
        action: () -> T,
    ): T =
        transactionTemplate.execute {
            jdbcTemplate.queryForObject("select id from product_qnas where id = ? for update", Long::class.java, qnaId)
            action()
        }!!

    private fun outcomeOf(future: Future<String>): String =
        try {
            future.get(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        } catch (ex: java.util.concurrent.ExecutionException) {
            val cause = ex.cause
            if (cause is CustomException) cause.getExceptionType().errorCode else throw ex
        }

    private fun member(role: UserRole): User {
        val suffix = UUID.randomUUID().toString().take(8)
        val user = User(email = "cc$suffix@test.com", nickname = Nickname.of("c$suffix"), role = role)
        return userJpaRepository.save(user)
    }

    private fun <T : Any> column(
        qnaId: Long,
        name: String,
        type: Class<T>,
    ): T? = jdbcTemplate.queryForObject("select $name from product_qnas where id = ?", type, qnaId)

    companion object {
        private const val WAIT_FOR_BLOCK_MILLIS = 700L
        private const val TIMEOUT_SECONDS = 20L
    }
}
