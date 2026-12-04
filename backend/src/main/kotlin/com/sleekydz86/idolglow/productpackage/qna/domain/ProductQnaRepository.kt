package com.sleekydz86.idolglow.productpackage.qna.domain

interface ProductQnaRepository {
    fun saveAndFlush(qna: ProductQna): ProductQna

    fun findByIdForUpdate(id: Long): ProductQna?

    fun findRow(id: Long): ProductQnaRow?

    fun findProductRows(
        productId: Long,
        page: Int,
        size: Int,
    ): List<ProductQnaRow>

    fun countProduct(productId: Long): Long

    fun findPendingRows(
        keyword: String?,
        page: Int,
        size: Int,
    ): List<ProductQnaPendingRow>

    fun countPending(keyword: String?): Long

    fun existsProduct(productId: Long): Boolean
}
