package com.sleekydz86.idolglow.productpackage.qna.domain

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.qna.ProductQnaExceptionType
import com.sleekydz86.idolglow.global.infrastructure.persistence.BaseEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.LocalDateTime

@Entity
@Table(name = "product_qnas")
class ProductQna(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0L,
    @Column(name = "product_id", nullable = false)
    val productId: Long,
    @Column(name = "author_user_id", nullable = false)
    val authorUserId: Long,
    question: String,
    secret: Boolean,
) : BaseEntity() {
    @Column(nullable = false, length = QUESTION_COLUMN_LENGTH)
    var question: String = question
        private set

    @Column(nullable = false)
    var secret: Boolean = secret
        private set

    @Column(length = ANSWER_COLUMN_LENGTH)
    var answer: String? = null
        private set

    @Column(name = "answered_by")
    var answeredBy: Long? = null
        private set

    @Column(name = "answered_at")
    var answeredAt: LocalDateTime? = null
        private set

    @Column(name = "answer_updated_by")
    var answerUpdatedBy: Long? = null
        private set

    @Column(name = "answer_updated_at")
    var answerUpdatedAt: LocalDateTime? = null
        private set

    @Column(name = "deleted_at")
    var deletedAt: LocalDateTime? = null
        private set

    @Column(name = "deleted_by")
    var deletedBy: Long? = null
        private set

    fun isDeleted(): Boolean = deletedAt != null

    fun isAnswered(): Boolean = answer != null

    fun isOwnedBy(userId: Long?): Boolean = userId != null && authorUserId == userId

    fun canBeReadBy(
        userId: Long?,
        staff: Boolean,
    ): Boolean = !secret || staff || isOwnedBy(userId)

    fun edit(
        userId: Long,
        question: String,
        secret: Boolean,
    ) {
        ensureAuthorBeforeAnswer(userId)
        this.question = normalizeQuestion(question)
        this.secret = secret
    }

    fun deleteByAuthor(
        userId: Long,
        now: LocalDateTime,
    ) {
        ensureAuthorBeforeAnswer(userId)
        deletedAt = now
        deletedBy = userId
    }

    fun deleteByStaff(
        staffId: Long,
        now: LocalDateTime,
    ) {
        ensureNotDeleted()
        deletedAt = now
        deletedBy = staffId
    }

    fun answer(
        staffId: Long,
        text: String,
        now: LocalDateTime,
    ) {
        ensureNotDeleted()
        if (isAnswered()) throw CustomException(ProductQnaExceptionType.ALREADY_ANSWERED)
        answer = normalizeAnswer(text)
        answeredBy = staffId
        answeredAt = now
    }

    fun editAnswer(
        staffId: Long,
        text: String,
        now: LocalDateTime,
    ) {
        ensureNotDeleted()
        if (!isAnswered()) throw CustomException(ProductQnaExceptionType.ANSWER_NOT_FOUND)
        answer = normalizeAnswer(text)
        answerUpdatedBy = staffId
        answerUpdatedAt = now
    }

    private fun ensureAuthorBeforeAnswer(userId: Long) {
        ensureNotDeleted()
        if (!isOwnedBy(userId)) throw CustomException(ProductQnaExceptionType.FORBIDDEN)
        if (isAnswered()) throw CustomException(ProductQnaExceptionType.ALREADY_ANSWERED)
    }

    private fun ensureNotDeleted() {
        if (isDeleted()) throw CustomException(ProductQnaExceptionType.NOT_FOUND)
    }

    companion object {
        const val QUESTION_MAX_LENGTH = 500
        const val ANSWER_MAX_LENGTH = 1000
        private const val QUESTION_COLUMN_LENGTH = 2000
        private const val ANSWER_COLUMN_LENGTH = 4000
        private const val MASK = "**"

        fun ask(
            productId: Long,
            authorUserId: Long,
            question: String,
            secret: Boolean,
        ): ProductQna =
            ProductQna(
                productId = productId,
                authorUserId = authorUserId,
                question = normalizeQuestion(question),
                secret = secret,
            )

        fun normalizeQuestion(raw: String?): String = normalize(raw, QUESTION_MAX_LENGTH, "질문")

        fun normalizeAnswer(raw: String?): String = normalize(raw, ANSWER_MAX_LENGTH, "답변")

        fun maskName(nickname: String): String {
            if (nickname.isEmpty()) return MASK
            val firstEnd = nickname.offsetByCodePoints(0, 1)
            return nickname.substring(0, firstEnd) + MASK
        }

        private fun normalize(
            raw: String?,
            max: Int,
            label: String,
        ): String {
            val text = raw?.trim().orEmpty()
            val length = text.codePointCount(0, text.length)
            require(length >= 1) { "${label}을 적어 주세요." }
            require(length <= max) { "${label}은 ${max}자 이하여야 합니다. length=$length" }
            return text
        }
    }
}
