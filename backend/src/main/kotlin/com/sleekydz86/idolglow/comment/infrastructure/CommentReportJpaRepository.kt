package com.sleekydz86.idolglow.comment.infrastructure

import com.sleekydz86.idolglow.comment.domain.CommentReport
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param

interface CommentReportJpaRepository : JpaRepository<CommentReport, Long> {
    fun existsByCommentIdAndUserId(
        commentId: Long,
        userId: Long,
    ): Boolean

    @Query("select r from CommentReport r where r.commentId in :commentIds order by r.createdAt desc, r.id desc")
    fun findAllByCommentIds(
        @Param("commentIds") commentIds: Collection<Long>,
    ): List<CommentReport>
}
