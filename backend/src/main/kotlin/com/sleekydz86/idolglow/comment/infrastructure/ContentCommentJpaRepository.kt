package com.sleekydz86.idolglow.comment.infrastructure

import com.sleekydz86.idolglow.comment.domain.ContentComment
import com.sleekydz86.idolglow.global.support.ContentTargetType
import jakarta.persistence.LockModeType
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param

interface ContentCommentJpaRepository : JpaRepository<ContentComment, Long> {
    @Query(
        """
            select c from ContentComment c
            where c.id = :id
              and not exists (
                select u.id from User u
                where u.id = c.userId
                  and u.accountStatus = com.sleekydz86.idolglow.user.user.domain.UserAccountStatus.WITHDRAWN
              )
        """,
    )
    fun findPublicById(
        @Param("id") id: Long,
    ): ContentComment?

    @Query(
        """
            select c from ContentComment c
            where c.id in :ids
              and not exists (
                select u.id from User u
                where u.id = c.userId
                  and u.accountStatus = com.sleekydz86.idolglow.user.user.domain.UserAccountStatus.WITHDRAWN
              )
        """,
    )
    fun findPublicByIdIn(
        @Param("ids") ids: Collection<Long>,
    ): List<ContentComment>

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from ContentComment c where c.id = :id")
    fun findByIdForUpdate(
        @Param("id") id: Long,
    ): ContentComment?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(
        """
            select c from ContentComment c
            where c.id = :id
              and not exists (
                select u.id from User u
                where u.id = c.userId
                  and u.accountStatus = com.sleekydz86.idolglow.user.user.domain.UserAccountStatus.WITHDRAWN
              )
        """,
    )
    fun findPublicByIdForUpdate(
        @Param("id") id: Long,
    ): ContentComment?

    @Query(
        value = """
            select c from ContentComment c
            where c.targetType = :targetType
              and c.targetKey = :targetKey
              and c.parentId is null
              and not exists (select u.id from User u where u.id = c.userId and u.accountStatus = com.sleekydz86.idolglow.user.user.domain.UserAccountStatus.WITHDRAWN)
              and (c.deletedAt is null
                or exists (
                  select r.id from ContentComment r
                  where r.rootId = c.id
                    and r.deletedAt is null
                    and not exists (select ru.id from User ru where ru.id = r.userId and ru.accountStatus = com.sleekydz86.idolglow.user.user.domain.UserAccountStatus.WITHDRAWN)
                ))
        """,
        countQuery = """
            select count(c) from ContentComment c
            where c.targetType = :targetType
              and c.targetKey = :targetKey
              and c.parentId is null
              and not exists (select u.id from User u where u.id = c.userId and u.accountStatus = com.sleekydz86.idolglow.user.user.domain.UserAccountStatus.WITHDRAWN)
              and (c.deletedAt is null
                or exists (
                  select r.id from ContentComment r
                  where r.rootId = c.id
                    and r.deletedAt is null
                    and not exists (select ru.id from User ru where ru.id = r.userId and ru.accountStatus = com.sleekydz86.idolglow.user.user.domain.UserAccountStatus.WITHDRAWN)
                ))
        """,
    )
    fun findThreadRoots(
        @Param("targetType") targetType: ContentTargetType,
        @Param("targetKey") targetKey: String,
        pageable: Pageable,
    ): Page<ContentComment>

    @Query(
        """
            select c from ContentComment c
            where c.rootId in :rootIds
              and not exists (
                select u.id from User u
                where u.id = c.userId
                  and u.accountStatus = com.sleekydz86.idolglow.user.user.domain.UserAccountStatus.WITHDRAWN
              )
        """,
    )
    fun findAllByRootIdIn(
        @Param("rootIds") rootIds: Collection<Long>,
    ): List<ContentComment>

    @Query(
        value = "select c from ContentComment c where c.userId = :userId and c.deletedAt is null",
        countQuery = "select count(c) from ContentComment c where c.userId = :userId and c.deletedAt is null",
    )
    fun findActiveByUserId(
        @Param("userId") userId: Long,
        pageable: Pageable,
    ): Page<ContentComment>
}
