package com.sleekydz86.idolglow.wish.infrastructure

import com.sleekydz86.idolglow.wish.domain.EventInfoWish
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param

interface EventInfoWishJpaRepository : JpaRepository<EventInfoWish, Long> {
    fun findByUserIdAndEventKey(
        userId: Long,
        eventKey: String,
    ): EventInfoWish?

    @Query("select w.eventKey from EventInfoWish w where w.userId = :userId and w.eventKey in :eventKeys")
    fun findWishedEventKeys(
        @Param("userId") userId: Long,
        @Param("eventKeys") eventKeys: Collection<String>,
    ): List<String>

    fun findAllByIdIn(ids: Collection<Long>): List<EventInfoWish>
}
