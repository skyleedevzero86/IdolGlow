package com.sleekydz86.idolglow.idolglowissue.application

import com.sleekydz86.idolglow.idolglowissue.domain.IdolGlowArticle
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component

@Component
class IdolGlowArticleChangeTracker(
    private val applicationEventPublisher: ApplicationEventPublisher,
) {
    fun <T> track(
        article: IdolGlowArticle,
        change: () -> T,
    ): T {
        val wasArchived = article.archiveGroup != null
        val previousVersion = article.archiveVersion
        val result = change()
        if (article.archiveVersion != previousVersion) publish(article, wasArchived)
        return result
    }

    private fun publish(
        article: IdolGlowArticle,
        wasArchived: Boolean,
    ) {
        applicationEventPublisher.publishEvent(
            IdolGlowArticleChangedEvent(
                articleId = article.id,
                wasArchived = wasArchived,
                version = article.archiveVersion,
                snapshot = article.archiveSnapshot(),
            ),
        )
    }
}
