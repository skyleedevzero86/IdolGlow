package com.sleekydz86.idolglow.productpackage.qna.infrastructure

import com.sleekydz86.idolglow.productpackage.product.infrastructure.ProductJpaRepository
import com.sleekydz86.idolglow.productpackage.qna.domain.ProductQna
import com.sleekydz86.idolglow.productpackage.qna.domain.ProductQnaPendingRow
import com.sleekydz86.idolglow.productpackage.qna.domain.ProductQnaRepository
import com.sleekydz86.idolglow.productpackage.qna.domain.ProductQnaRow
import org.springframework.data.domain.PageRequest
import org.springframework.stereotype.Repository
import java.util.Locale

@Repository
class ProductQnaRepositoryImpl(
    private val jpaRepository: ProductQnaJpaRepository,
    private val productJpaRepository: ProductJpaRepository,
) : ProductQnaRepository {
    override fun saveAndFlush(qna: ProductQna): ProductQna = jpaRepository.saveAndFlush(qna)

    override fun findByIdForUpdate(id: Long): ProductQna? = jpaRepository.findByIdForUpdate(id)

    override fun findRow(id: Long): ProductQnaRow? = jpaRepository.findRow(id)

    override fun findProductRows(
        productId: Long,
        page: Int,
        size: Int,
    ): List<ProductQnaRow> = jpaRepository.findProductRows(productId, PageRequest.of(page, size))

    override fun countProduct(productId: Long): Long = jpaRepository.countByProductIdAndDeletedAtIsNull(productId)

    override fun findPendingRows(
        keyword: String?,
        page: Int,
        size: Int,
    ): List<ProductQnaPendingRow> {
        val pageable = PageRequest.of(page, size)
        if (keyword == null) return jpaRepository.findPendingRows(pageable)
        return jpaRepository.findPendingRowsMatching(likePattern(keyword), pageable)
    }

    override fun countPending(keyword: String?): Long {
        if (keyword == null) return jpaRepository.countByAnsweredAtIsNullAndDeletedAtIsNull()
        return jpaRepository.countPendingMatching(likePattern(keyword))
    }

    private fun likePattern(keyword: String): String {
        val escaped =
            keyword
                .lowercase(Locale.ROOT)
                .replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_")
        return "%$escaped%"
    }

    override fun existsProduct(productId: Long): Boolean = productJpaRepository.existsById(productId)
}
