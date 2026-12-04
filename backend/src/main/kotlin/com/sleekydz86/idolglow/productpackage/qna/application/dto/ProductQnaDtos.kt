package com.sleekydz86.idolglow.productpackage.qna.application.dto

import com.sleekydz86.idolglow.productpackage.qna.domain.ProductQna
import com.sleekydz86.idolglow.productpackage.qna.domain.ProductQnaPendingRow
import com.sleekydz86.idolglow.productpackage.qna.domain.ProductQnaRow
import com.sleekydz86.idolglow.user.user.domain.UserAccountStatus
import java.time.LocalDateTime

data class ProductQnaRequest(
    val question: String? = null,
    val secret: Boolean? = null,
)

data class ProductQnaAnswerRequest(
    val answer: String? = null,
)

data class ProductQnaViewer(
    val userId: Long?,
    val staff: Boolean,
) {
    companion object {
        val ANONYMOUS = ProductQnaViewer(userId = null, staff = false)
    }
}

data class ProductQnaResponse(
    val id: Long,
    val productId: Long,
    val question: String?,
    val answer: String?,
    val secret: Boolean,
    val answered: Boolean,
    val authorName: String?,
    val authorWithdrawn: Boolean,
    val mine: Boolean,
    val canEdit: Boolean,
    val canDelete: Boolean,
    val createdAt: LocalDateTime?,
    val answeredAt: LocalDateTime?,
) {
    companion object {
        fun of(
            row: ProductQnaRow,
            viewer: ProductQnaViewer,
        ): ProductQnaResponse {
            val qna = row.qna
            val readable = qna.canBeReadBy(viewer.userId, viewer.staff)
            val mine = qna.isOwnedBy(viewer.userId)
            return ProductQnaResponse(
                id = qna.id,
                productId = qna.productId,
                question = if (readable) qna.question else null,
                answer = if (readable) qna.answer else null,
                secret = qna.secret,
                answered = qna.isAnswered(),
                authorName = authorNameOf(row.authorNickname, row.authorStatus, readable),
                authorWithdrawn = row.authorStatus == UserAccountStatus.WITHDRAWN,
                mine = mine,
                canEdit = mine && !qna.isAnswered(),
                canDelete = viewer.staff || (mine && !qna.isAnswered()),
                createdAt = qna.createdAt,
                answeredAt = if (readable) qna.answeredAt else null,
            )
        }

        private fun authorNameOf(
            nickname: String,
            status: UserAccountStatus,
            readable: Boolean,
        ): String? =
            when {
                status == UserAccountStatus.WITHDRAWN -> null
                readable -> nickname
                else -> ProductQna.maskName(nickname)
            }
    }
}

data class ProductQnaPageResponse(
    val items: List<ProductQnaResponse>,
    val totalCount: Long,
    val page: Int,
    val size: Int,
    val hasNext: Boolean,
)

data class AdminProductQnaResponse(
    val id: Long,
    val productId: Long,
    val productName: String,
    val question: String,
    val secret: Boolean,
    val authorName: String?,
    val authorWithdrawn: Boolean,
    val createdAt: LocalDateTime?,
) {
    companion object {
        fun from(row: ProductQnaPendingRow): AdminProductQnaResponse {
            val withdrawn = row.authorStatus == UserAccountStatus.WITHDRAWN
            return AdminProductQnaResponse(
                id = row.qna.id,
                productId = row.qna.productId,
                productName = row.productName,
                question = row.qna.question,
                secret = row.qna.secret,
                authorName = if (withdrawn) null else row.authorNickname,
                authorWithdrawn = withdrawn,
                createdAt = row.qna.createdAt,
            )
        }
    }
}

data class AdminProductQnaPageResponse(
    val items: List<AdminProductQnaResponse>,
    val totalCount: Long,
    val page: Int,
    val size: Int,
    val hasNext: Boolean,
)
