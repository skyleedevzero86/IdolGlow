package com.sleekydz86.idolglow.productpackage.qna.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.qna.ProductQnaExceptionType
import com.sleekydz86.idolglow.productpackage.qna.application.dto.AdminProductQnaPageResponse
import com.sleekydz86.idolglow.productpackage.qna.application.dto.AdminProductQnaResponse
import com.sleekydz86.idolglow.productpackage.qna.application.dto.ProductQnaPageResponse
import com.sleekydz86.idolglow.productpackage.qna.application.dto.ProductQnaResponse
import com.sleekydz86.idolglow.productpackage.qna.application.dto.ProductQnaViewer
import com.sleekydz86.idolglow.productpackage.qna.domain.ProductQnaRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
@Transactional(readOnly = true)
class ProductQnaQueryService(
    private val productQnaRepository: ProductQnaRepository,
) {
    fun findProductQnas(
        productId: Long,
        page: Int?,
        viewer: ProductQnaViewer,
    ): ProductQnaPageResponse {
        if (!productQnaRepository.existsProduct(productId)) {
            throw CustomException(ProductQnaExceptionType.PRODUCT_NOT_FOUND)
        }
        val pageIndex = pageOf(page)
        val items =
            productQnaRepository
                .findProductRows(productId, pageIndex, PRODUCT_PAGE_SIZE)
                .map { ProductQnaResponse.of(it, viewer) }
        val total = productQnaRepository.countProduct(productId)
        return ProductQnaPageResponse(
            items = items,
            totalCount = total,
            page = pageIndex,
            size = PRODUCT_PAGE_SIZE,
            hasNext = hasNext(pageIndex, PRODUCT_PAGE_SIZE, total),
        )
    }

    fun findPending(page: Int?): AdminProductQnaPageResponse {
        val pageIndex = pageOf(page)
        val items =
            productQnaRepository
                .findPendingRows(pageIndex, PENDING_PAGE_SIZE)
                .map(AdminProductQnaResponse::from)
        val total = productQnaRepository.countPending()
        return AdminProductQnaPageResponse(
            items = items,
            totalCount = total,
            page = pageIndex,
            size = PENDING_PAGE_SIZE,
            hasNext = hasNext(pageIndex, PENDING_PAGE_SIZE, total),
        )
    }

    private fun pageOf(page: Int?): Int {
        val value = page ?: 0
        require(value >= 0) { "페이지는 0 이상이어야 합니다. page=$value" }
        return value
    }

    private fun hasNext(
        page: Int,
        size: Int,
        total: Long,
    ): Boolean = (page + 1).toLong() * size < total

    companion object {
        const val PRODUCT_PAGE_SIZE = 10
        const val PENDING_PAGE_SIZE = 20
    }
}
