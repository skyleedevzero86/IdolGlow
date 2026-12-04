package com.sleekydz86.idolglow.wish.domain

import com.sleekydz86.idolglow.global.infrastructure.persistence.BaseEntity
import com.sleekydz86.idolglow.luckydraw.domain.LuckyDraw
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import org.hibernate.annotations.OnDelete
import org.hibernate.annotations.OnDeleteAction

@Entity
@Table(
    name = "lucky_draw_wishes",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_lucky_draw_wishes_user_draw", columnNames = ["user_id", "lucky_draw_id"]),
    ],
)
class LuckyDrawWish(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0L,
    @Column(name = "user_id", nullable = false)
    val userId: Long,
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "lucky_draw_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    val luckyDraw: LuckyDraw,
) : BaseEntity()
