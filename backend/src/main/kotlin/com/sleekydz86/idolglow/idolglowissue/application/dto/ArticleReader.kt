package com.sleekydz86.idolglow.idolglowissue.application.dto

data class ArticleReader(
    val userId: Long?,
    val staff: Boolean,
) {
    companion object {
        val VISITOR = ArticleReader(userId = null, staff = false)
    }
}
