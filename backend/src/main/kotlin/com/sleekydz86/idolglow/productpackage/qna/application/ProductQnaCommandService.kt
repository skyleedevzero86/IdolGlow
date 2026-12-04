package com.sleekydz86.idolglow.productpackage.qna.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.qna.ProductQnaExceptionType
import com.sleekydz86.idolglow.productpackage.admin.application.AdminAuditService
import com.sleekydz86.idolglow.productpackage.qna.application.dto.ProductQnaAnswerRequest
import com.sleekydz86.idolglow.productpackage.qna.application.dto.ProductQnaRequest
import com.sleekydz86.idolglow.productpackage.qna.application.dto.ProductQnaResponse
import com.sleekydz86.idolglow.productpackage.qna.application.dto.ProductQnaViewer
import com.sleekydz86.idolglow.productpackage.qna.domain.ProductQna
import com.sleekydz86.idolglow.productpackage.qna.domain.ProductQnaRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime

@Service
@Transactional
class ProductQnaCommandService(
    private val productQnaRepository: ProductQnaRepository,
    private val adminAuditService: AdminAuditService,
) {
    fun ask(
        productId: Long,
        viewer: ProductQnaViewer,
        request: ProductQnaRequest,
    ): ProductQnaResponse {
        val userId = requireUser(viewer)
        if (!productQnaRepository.existsProduct(productId)) {
            throw CustomException(ProductQnaExceptionType.PRODUCT_NOT_FOUND)
        }
        val saved =
            productQnaRepository.saveAndFlush(
                ProductQna.ask(productId, userId, request.question.orEmpty(), request.secret ?: false),
            )
        return responseOf(saved.id, viewer)
    }

    fun edit(
        productId: Long,
        qnaId: Long,
        viewer: ProductQnaViewer,
        request: ProductQnaRequest,
    ): ProductQnaResponse {
        val userId = requireUser(viewer)
        val qna = lockInProduct(productId, qnaId)
        qna.edit(userId, request.question.orEmpty(), request.secret ?: qna.secret)
        productQnaRepository.saveAndFlush(qna)
        return responseOf(qna.id, viewer)
    }

    fun delete(
        productId: Long,
        qnaId: Long,
        viewer: ProductQnaViewer,
    ) {
        val userId = requireUser(viewer)
        val qna = lockInProduct(productId, qnaId)
        val now = LocalDateTime.now()
        if (!viewer.staff) {
            qna.deleteByAuthor(userId, now)
            productQnaRepository.saveAndFlush(qna)
            return
        }
        qna.deleteByStaff(userId, now)
        productQnaRepository.saveAndFlush(qna)
        if (!qna.isOwnedBy(userId)) {
            adminAuditService.log(AUDIT_DELETE, AUDIT_TARGET, qna.id, "productId=${qna.productId}")
        }
    }

    fun answer(
        qnaId: Long,
        viewer: ProductQnaViewer,
        request: ProductQnaAnswerRequest,
    ): ProductQnaResponse {
        val staffId = requireStaff(viewer)
        val qna = lock(qnaId)
        qna.answer(staffId, request.answer.orEmpty(), LocalDateTime.now())
        productQnaRepository.saveAndFlush(qna)
        return responseOf(qna.id, viewer)
    }

    fun editAnswer(
        qnaId: Long,
        viewer: ProductQnaViewer,
        request: ProductQnaAnswerRequest,
    ): ProductQnaResponse {
        val staffId = requireStaff(viewer)
        val qna = lock(qnaId)
        qna.editAnswer(staffId, request.answer.orEmpty(), LocalDateTime.now())
        productQnaRepository.saveAndFlush(qna)
        return responseOf(qna.id, viewer)
    }

    private fun lockInProduct(
        productId: Long,
        qnaId: Long,
    ): ProductQna {
        val qna = lock(qnaId)
        if (qna.productId != productId) throw CustomException(ProductQnaExceptionType.NOT_FOUND)
        return qna
    }

    private fun lock(qnaId: Long): ProductQna =
        productQnaRepository.findByIdForUpdate(qnaId)
            ?: throw CustomException(ProductQnaExceptionType.NOT_FOUND)

    private fun responseOf(
        qnaId: Long,
        viewer: ProductQnaViewer,
    ): ProductQnaResponse {
        val row = productQnaRepository.findRow(qnaId) ?: throw CustomException(ProductQnaExceptionType.NOT_FOUND)
        return ProductQnaResponse.of(row, viewer)
    }

    private fun requireUser(viewer: ProductQnaViewer): Long =
        viewer.userId ?: throw CustomException(ProductQnaExceptionType.FORBIDDEN)

    private fun requireStaff(viewer: ProductQnaViewer): Long {
        val userId = requireUser(viewer)
        if (!viewer.staff) throw CustomException(ProductQnaExceptionType.FORBIDDEN)
        return userId
    }

    companion object {
        private const val AUDIT_DELETE = "PRODUCT_QNA_DELETE"
        private const val AUDIT_TARGET = "PRODUCT_QNA"
    }
}
