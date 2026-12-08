package com.sleekydz86.idolglow.archive.infrastructure

import com.sleekydz86.idolglow.archive.application.port.out.ArchiveDeadLetterPort
import com.sleekydz86.idolglow.archive.application.port.out.ArchiveMetaProjectionPort
import com.sleekydz86.idolglow.archive.application.port.out.ArchiveOutboxPort
import com.sleekydz86.idolglow.archive.domain.ArchiveDeadLetter
import com.sleekydz86.idolglow.archive.domain.ArchiveDeadLetterChange
import com.sleekydz86.idolglow.archive.domain.ArchiveMetaProjection
import com.sleekydz86.idolglow.archive.domain.ArchiveOutbox
import com.sleekydz86.idolglow.archive.domain.ArchiveTargetType
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Pageable
import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.findByIdOrNull
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime

interface ArchiveOutboxJpaRepository : JpaRepository<ArchiveOutbox, Long> {
    @Query("select o from ArchiveOutbox o where o.sentAt is null order by o.id asc")
    fun findUnsent(pageable: Pageable): List<ArchiveOutbox>

    @Modifying
    @Query("delete from ArchiveOutbox o where o.sentAt is not null and o.sentAt < :threshold")
    fun deleteSentBefore(
        @Param("threshold") threshold: LocalDateTime,
    ): Int
}

interface ArchiveMetaProjectionJpaRepository : JpaRepository<ArchiveMetaProjection, Long> {
    fun findByTargetTypeAndTargetId(
        targetType: ArchiveTargetType,
        targetId: Long,
    ): ArchiveMetaProjection?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from ArchiveMetaProjection p where p.targetType = :targetType and p.targetId = :targetId")
    fun findLockedByTarget(
        @Param("targetType") targetType: ArchiveTargetType,
        @Param("targetId") targetId: Long,
    ): ArchiveMetaProjection?

    @Modifying
    @Query("delete from ArchiveMetaProjection p where p.deleted = true and p.updatedAt < :threshold")
    fun deleteDeletedBefore(
        @Param("threshold") threshold: LocalDateTime,
    ): Int
}

interface ArchiveDeadLetterJpaRepository : JpaRepository<ArchiveDeadLetter, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from ArchiveDeadLetter d where d.id = :id")
    fun findLockedById(
        @Param("id") id: Long,
    ): ArchiveDeadLetter?

    @Query(
        "select new com.sleekydz86.idolglow.archive.domain.ArchiveDeadLetterChange(" +
            "d.id, d.consumerName, d.eventId, d.payload, d.reprocessedAt) " +
            "from ArchiveDeadLetter d where d.id = :id",
    )
    fun findChangeById(
        @Param("id") id: Long,
    ): ArchiveDeadLetterChange?

    fun existsByConsumerNameAndEventId(
        consumerName: String,
        eventId: String,
    ): Boolean

    fun findTop100ByOrderByIdDesc(): List<ArchiveDeadLetter>

    fun findTop100ByReprocessedAtIsNullOrderByIdDesc(): List<ArchiveDeadLetter>
}

@Repository
class ArchiveOutboxAdapter(
    private val repository: ArchiveOutboxJpaRepository,
) : ArchiveOutboxPort {
    override fun save(outbox: ArchiveOutbox): ArchiveOutbox = repository.save(outbox)

    override fun findUnsent(limit: Int): List<ArchiveOutbox> = repository.findUnsent(PageRequest.of(0, limit))

    override fun findById(id: Long): ArchiveOutbox? = repository.findByIdOrNull(id)

    @Transactional
    override fun deleteSentBefore(threshold: LocalDateTime): Int = repository.deleteSentBefore(threshold)
}

@Repository
class ArchiveMetaProjectionAdapter(
    private val repository: ArchiveMetaProjectionJpaRepository,
) : ArchiveMetaProjectionPort {
    override fun find(
        targetType: ArchiveTargetType,
        targetId: Long,
    ): ArchiveMetaProjection? = repository.findByTargetTypeAndTargetId(targetType, targetId)

    override fun findForUpdate(
        targetType: ArchiveTargetType,
        targetId: Long,
    ): ArchiveMetaProjection? = repository.findLockedByTarget(targetType, targetId)

    override fun save(projection: ArchiveMetaProjection): ArchiveMetaProjection = repository.save(projection)

    override fun deleteDeletedBefore(threshold: LocalDateTime): Int = repository.deleteDeletedBefore(threshold)
}

@Repository
class ArchiveDeadLetterAdapter(
    private val repository: ArchiveDeadLetterJpaRepository,
) : ArchiveDeadLetterPort {
    override fun save(deadLetter: ArchiveDeadLetter): ArchiveDeadLetter = repository.save(deadLetter)

    override fun findById(id: Long): ArchiveDeadLetter? = repository.findByIdOrNull(id)

    override fun findByIdForUpdate(id: Long): ArchiveDeadLetter? = repository.findLockedById(id)

    override fun findChange(id: Long): ArchiveDeadLetterChange? = repository.findChangeById(id)

    override fun exists(
        consumerName: String,
        eventId: String,
    ): Boolean = repository.existsByConsumerNameAndEventId(consumerName, eventId)

    override fun findRecent(pendingOnly: Boolean): List<ArchiveDeadLetter> =
        if (pendingOnly) {
            repository.findTop100ByReprocessedAtIsNullOrderByIdDesc()
        } else {
            repository.findTop100ByOrderByIdDesc()
        }
}
