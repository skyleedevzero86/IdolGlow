package com.sleekydz86.idolglow.wish.infrastructure

import com.sleekydz86.idolglow.wish.domain.LuckyDrawWish
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param

interface LuckyDrawWishJpaRepository : JpaRepository<LuckyDrawWish, Long> {
    fun findByUserIdAndLuckyDrawId(
        userId: Long,
        luckyDrawId: Long,
    ): LuckyDrawWish?

    @Query("select w.luckyDraw.id from LuckyDrawWish w where w.userId = :userId and w.luckyDraw.id in :drawIds")
    fun findWishedDrawIds(
        @Param("userId") userId: Long,
        @Param("drawIds") drawIds: Collection<Long>,
    ): List<Long>
}
