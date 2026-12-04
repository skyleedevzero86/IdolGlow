package com.sleekydz86.idolglow.ops.application.port

import com.sleekydz86.idolglow.ops.domain.OpsChangeKey
import com.sleekydz86.idolglow.ops.domain.OpsChangeRequest

interface OpsChangeRequestPort {
    fun save(request: OpsChangeRequest): OpsChangeRequest

    fun findByIdForUpdate(id: Long): OpsChangeRequest?

    fun findKeyById(id: Long): OpsChangeKey?

    fun findRecent(): List<OpsChangeRequest>

    fun findOpenForUpdate(
        type: String,
        target: String,
    ): List<OpsChangeRequest>

    fun findOpen(
        type: String,
        targets: Collection<String>,
    ): List<OpsChangeRequest>
}
