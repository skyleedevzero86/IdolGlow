package com.sleekydz86.idolglow.ops.infrastructure

import com.sleekydz86.idolglow.ops.domain.OpsChangeKey
import com.sleekydz86.idolglow.ops.domain.OpsChangeRequest
import com.sleekydz86.idolglow.ops.domain.OpsChangeStatus
import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query

interface OpsChangeRequestJpaRepository : JpaRepository<OpsChangeRequest, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select request from OpsChangeRequest request where request.id = :id")
    fun findByIdForUpdate(id: Long): OpsChangeRequest?

    @Query(
        "select new com.sleekydz86.idolglow.ops.domain.OpsChangeKey(request.type, request.target) " +
            "from OpsChangeRequest request where request.id = :id",
    )
    fun findKeyById(id: Long): OpsChangeKey?

    fun findTop50ByOrderByIdDesc(): List<OpsChangeRequest>

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(
        "select request from OpsChangeRequest request " +
            "where request.type = :type and request.target = :target and request.status in :statuses",
    )
    fun findByTypeAndTargetAndStatusInForUpdate(
        type: String,
        target: String,
        statuses: Collection<OpsChangeStatus>,
    ): List<OpsChangeRequest>

    fun findByTypeAndTargetInAndStatusIn(
        type: String,
        targets: Collection<String>,
        statuses: Collection<OpsChangeStatus>,
    ): List<OpsChangeRequest>
}
