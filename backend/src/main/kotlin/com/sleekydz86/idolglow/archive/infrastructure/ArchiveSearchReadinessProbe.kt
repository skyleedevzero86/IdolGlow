package com.sleekydz86.idolglow.archive.infrastructure

import com.sleekydz86.idolglow.archive.application.port.out.ArchiveSearchIndexPort
import com.sleekydz86.idolglow.ops.application.port.OpsDependencyProbe
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.ObjectProvider
import org.springframework.stereotype.Component

@Component
class ArchiveSearchReadinessProbe(
    private val searchIndexPort: ObjectProvider<ArchiveSearchIndexPort>,
) : OpsDependencyProbe {
    private val log = LoggerFactory.getLogger(javaClass)

    @Suppress("TooGenericExceptionCaught")
    override fun searchEngineReady(): Boolean {
        val port = searchIndexPort.ifAvailable ?: return false
        return try {
            port.search(PROBE_QUERY, 1)
            true
        } catch (e: RuntimeException) {
            log.warn("검색 엔진 연결 실패 error={}", e.javaClass.simpleName)
            false
        }
    }

    companion object {
        private const val PROBE_QUERY = "readiness"
    }
}
