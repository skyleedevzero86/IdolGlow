package com.sleekydz86.idolglow.comment.infrastructure

import com.sleekydz86.idolglow.comment.domain.CommentDislike
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param

interface CommentDislikeJpaRepository : JpaRepository<CommentDislike, Long> {
    fun existsByUserIdAndCommentId(
        userId: Long,
        commentId: Long,
    ): Boolean

    @Modifying(flushAutomatically = true, clearAutomatically = false)
    @Query("delete from CommentDislike d where d.userId = :userId and d.commentId = :commentId")
    fun deleteByUserIdAndCommentId(
        @Param("userId") userId: Long,
        @Param("commentId") commentId: Long,
    ): Int

    @Query(
        "select d.commentId, count(d) from CommentDislike d where d.commentId in :commentIds group by d.commentId",
    )
    fun countByCommentIds(
        @Param("commentIds") commentIds: Collection<Long>,
    ): List<Array<Any>>

    @Query("select d.commentId from CommentDislike d where d.userId = :userId and d.commentId in :commentIds")
    fun findDislikedCommentIds(
        @Param("userId") userId: Long,
        @Param("commentIds") commentIds: Collection<Long>,
    ): List<Long>
}
