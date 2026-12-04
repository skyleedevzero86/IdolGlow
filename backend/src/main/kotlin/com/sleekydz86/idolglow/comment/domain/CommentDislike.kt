package com.sleekydz86.idolglow.comment.domain

import com.sleekydz86.idolglow.global.infrastructure.persistence.BaseEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint

@Entity
@Table(
    name = "comment_dislikes",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_comment_dislikes_user_comment", columnNames = ["user_id", "comment_id"]),
    ],
)
class CommentDislike(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0L,
    @Column(name = "user_id", nullable = false)
    val userId: Long,
    @Column(name = "comment_id", nullable = false)
    val commentId: Long,
) : BaseEntity()
