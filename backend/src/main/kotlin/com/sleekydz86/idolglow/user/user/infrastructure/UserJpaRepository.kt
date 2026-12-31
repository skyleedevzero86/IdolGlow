package com.sleekydz86.idolglow.user.user.infrastructure

import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.UserAccountStatus
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import jakarta.persistence.LockModeType
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.time.LocalDateTime

interface UserJpaRepository : JpaRepository<User, Long> {
    fun findByEmail(email: String): User?

    @Query("SELECT u.accountStatus FROM User u WHERE u.id = :id")
    fun findAccountStatusById(
        @Param("id") id: Long,
    ): UserAccountStatus?

    @Query("SELECT u FROM User u WHERE u.nickname.value = :nickname")
    fun findByNicknameValue(
        @Param("nickname") nickname: String,
    ): User?

    fun findByEmailAndPlatformUsername(
        email: String,
        platformUsername: String,
    ): User?

    @Query("SELECT u FROM User u WHERE u.email = :email AND u.nickname.value = :username")
    fun findByEmailAndNicknameValue(
        @Param("email") email: String,
        @Param("username") username: String,
    ): User?

    @Query(
        """
        SELECT u
        FROM User u
        WHERE (:keyword IS NULL OR :keyword = '' OR
          lower(u.email) LIKE lower(concat('%', :keyword, '%')) OR
          lower(u.nickname.value) LIKE lower(concat('%', :keyword, '%')))
          AND (:role IS NULL OR u.role = :role)
          AND (:accountStatus IS NULL OR u.accountStatus = :accountStatus)
        """,
    )
    fun searchAdminUsers(
        @Param("keyword") keyword: String?,
        @Param("role") role: UserRole?,
        @Param("accountStatus") accountStatus: UserAccountStatus?,
        pageable: Pageable,
    ): Page<User>

    fun countByRole(role: UserRole): Long

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u.id FROM User u WHERE u.role = :role AND u.accountStatus = :accountStatus ORDER BY u.id ASC")
    fun lockIdsByRoleAndAccountStatus(
        @Param("role") role: UserRole,
        @Param("accountStatus") accountStatus: UserAccountStatus,
    ): List<Long>

    fun countByAccountStatus(accountStatus: UserAccountStatus): Long

    @Query("SELECT count(u) FROM User u WHERE u.joinedAt >= :from AND u.joinedAt < :toExclusive")
    fun countJoinedBetween(
        @Param("from") from: LocalDateTime,
        @Param("toExclusive") toExclusive: LocalDateTime,
    ): Long

    @Query("SELECT u FROM User u WHERE u.joinedAt IS NOT NULL ORDER BY u.joinedAt DESC, u.id DESC")
    fun findRecentJoined(pageable: Pageable): List<User>
}
