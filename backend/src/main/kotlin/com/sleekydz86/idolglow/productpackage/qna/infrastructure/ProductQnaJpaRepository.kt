package com.sleekydz86.idolglow.productpackage.qna.infrastructure

import com.sleekydz86.idolglow.productpackage.qna.domain.ProductQna
import com.sleekydz86.idolglow.productpackage.qna.domain.ProductQnaPendingRow
import com.sleekydz86.idolglow.productpackage.qna.domain.ProductQnaRow
import jakarta.persistence.LockModeType
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param

interface ProductQnaJpaRepository : JpaRepository<ProductQna, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select q from ProductQna q where q.id = :id")
    fun findByIdForUpdate(
        @Param("id") id: Long,
    ): ProductQna?

    @Query(
        """
        select new com.sleekydz86.idolglow.productpackage.qna.domain.ProductQnaRow(q, u.nickname.value, u.accountStatus)
        from ProductQna q, User u
        where u.id = q.authorUserId
          and q.id = :id
        """,
    )
    fun findRow(
        @Param("id") id: Long,
    ): ProductQnaRow?

    @Query(
        """
        select new com.sleekydz86.idolglow.productpackage.qna.domain.ProductQnaRow(q, u.nickname.value, u.accountStatus)
        from ProductQna q, User u
        where u.id = q.authorUserId
          and q.productId = :productId
          and q.deletedAt is null
          and u.accountStatus <> com.sleekydz86.idolglow.user.user.domain.UserAccountStatus.WITHDRAWN
        order by q.createdAt desc, q.id desc
        """,
    )
    fun findProductRows(
        @Param("productId") productId: Long,
        pageable: Pageable,
    ): List<ProductQnaRow>

    @Query(
        """
        select count(q)
        from ProductQna q, User u
        where u.id = q.authorUserId
          and q.productId = :productId
          and q.deletedAt is null
          and u.accountStatus <> com.sleekydz86.idolglow.user.user.domain.UserAccountStatus.WITHDRAWN
        """,
    )
    fun countProductRows(
        @Param("productId") productId: Long,
    ): Long

    @Query(
        """
        select new com.sleekydz86.idolglow.productpackage.qna.domain.ProductQnaPendingRow(
            q, u.nickname.value, u.accountStatus, p.name
        )
        from ProductQna q, User u, Product p
        where u.id = q.authorUserId
          and p.id = q.productId
          and q.answeredAt is null
          and q.deletedAt is null
        order by q.createdAt asc, q.id asc
        """,
    )
    fun findPendingRows(pageable: Pageable): List<ProductQnaPendingRow>

    fun countByAnsweredAtIsNullAndDeletedAtIsNull(): Long

    @Query(
        """
        select new com.sleekydz86.idolglow.productpackage.qna.domain.ProductQnaPendingRow(
            q, u.nickname.value, u.accountStatus, p.name
        )
        from ProductQna q, User u, Product p
        where u.id = q.authorUserId
          and p.id = q.productId
          and q.answeredAt is null
          and q.deletedAt is null
          and (lower(q.question) like :pattern escape '!'
            or lower(p.name) like :pattern escape '!'
            or lower(u.nickname.value) like :pattern escape '!')
        order by q.createdAt asc, q.id asc
        """,
    )
    fun findPendingRowsMatching(
        @Param("pattern") pattern: String,
        pageable: Pageable,
    ): List<ProductQnaPendingRow>

    @Query(
        """
        select count(q)
        from ProductQna q, User u, Product p
        where u.id = q.authorUserId
          and p.id = q.productId
          and q.answeredAt is null
          and q.deletedAt is null
          and (lower(q.question) like :pattern escape '!'
            or lower(p.name) like :pattern escape '!'
            or lower(u.nickname.value) like :pattern escape '!')
        """,
    )
    fun countPendingMatching(
        @Param("pattern") pattern: String,
    ): Long
}
