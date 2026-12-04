package com.sleekydz86.idolglow.productpackage.qna.domain

import com.sleekydz86.idolglow.user.user.domain.UserAccountStatus

data class ProductQnaRow(
    val qna: ProductQna,
    val authorNickname: String,
    val authorStatus: UserAccountStatus,
)

data class ProductQnaPendingRow(
    val qna: ProductQna,
    val authorNickname: String,
    val authorStatus: UserAccountStatus,
    val productName: String,
)
