package com.sleekydz86.idolglow.idolglowissue.domain

import java.time.LocalDate

data class ArchivedArticleLink(
    val articleId: Long,
    val articleSlug: String,
    val issueSlug: String,
    val issueDate: LocalDate,
) {
    fun isPublishedOn(today: LocalDate): Boolean = !issueDate.isAfter(today)
}
