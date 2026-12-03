package com.sleekydz86.idolglow.ops.infrastructure

import com.sleekydz86.idolglow.ops.application.port.OpsChangeRequestPort
import com.sleekydz86.idolglow.ops.domain.OpsChangeKey
import com.sleekydz86.idolglow.ops.domain.OpsChangeRequest
import com.sleekydz86.idolglow.ops.domain.OpsChangeStatus
import org.springframework.stereotype.Repository

@Repository
class OpsChangeRequestRepositoryImpl(
    private val opsChangeRequestJpaRepository: OpsChangeRequestJpaRepository,
) : OpsChangeRequestPort {
    override fun save(request: OpsChangeRequest): OpsChangeRequest = opsChangeRequestJpaRepository.saveAndFlush(request)

    override fun findByIdForUpdate(id: Long): OpsChangeRequest? = opsChangeRequestJpaRepository.findByIdForUpdate(id)

    override fun findKeyById(id: Long): OpsChangeKey? = opsChangeRequestJpaRepository.findKeyById(id)

    override fun findRecent(): List<OpsChangeRequest> = opsChangeRequestJpaRepository.findTop50ByOrderByIdDesc()

    override fun findOpenForUpdate(
        type: String,
        target: String,
    ): List<OpsChangeRequest> =
        opsChangeRequestJpaRepository.findByTypeAndTargetAndStatusInForUpdate(
            type,
            target,
            OpsChangeStatus.OPEN,
        )

    override fun findOpen(
        type: String,
        targets: Collection<String>,
    ): List<OpsChangeRequest> =
        if (targets.isEmpty()) {
            emptyList()
        } else {
            opsChangeRequestJpaRepository.findByTypeAndTargetInAndStatusIn(type, targets, OpsChangeStatus.OPEN)
        }
}
