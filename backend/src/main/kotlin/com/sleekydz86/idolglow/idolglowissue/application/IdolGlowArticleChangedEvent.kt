package com.sleekydz86.idolglow.idolglowissue.application

import com.sleekydz86.idolglow.idolglowissue.domain.ArchiveArticleSnapshot

data class IdolGlowArticleChangedEvent(
    val articleId: Long,
    val wasArchived: Boolean,
    val version: Long,
    val snapshot: ArchiveArticleSnapshot,
)
