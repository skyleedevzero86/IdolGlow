package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.domain.ArchiveChangeMessage
import com.sleekydz86.idolglow.eventinfo.domain.EventMetaApplyResult

interface ArchiveChangeHandler {
    val consumerName: String

    val callsExternalSystem: Boolean get() = false

    fun handle(message: ArchiveChangeMessage): EventMetaApplyResult
}
