package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.application.dto.ArchivePlaceBackfillResponse
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlaceKind
import org.slf4j.LoggerFactory
import org.springframework.dao.ConcurrencyFailureException
import org.springframework.dao.DataAccessException
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.stereotype.Service
import org.springframework.transaction.TransactionException
import kotlin.random.Random

@Service
class ArchivePlaceBackfillService(
    private val archivePlaceBackfillTargets: ArchivePlaceBackfillTargets,
    private val archivePlaceProjectionWriter: ArchivePlaceProjectionWriter,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    fun backfill(rawKind: String?): ArchivePlaceBackfillResponse {
        val kind = ArchiveGuidePlaceKind.parse(rawKind)
        val startedAt = System.nanoTime()
        val targets = archivePlaceBackfillTargets.idsOf(kind)
        val results = targets.associateWith(::syncOrNull)
        val response =
            ArchivePlaceBackfillResponse(
                kind = kind.name,
                targets = targets.size,
                changed = results.values.count { it == true },
                unchanged = results.values.count { it == false },
                failedPlaceIds = results.filterValues { it == null }.keys.toList(),
                elapsedMillis = (System.nanoTime() - startedAt) / NANOS_PER_MILLI,
            )
        log.info(
            "안내 장소 조회용 데이터를 채웠습니다. kind={} targets={} changed={} failed={}",
            response.kind,
            response.targets,
            response.changed,
            response.failedPlaceIds.size,
        )
        return response
    }

    fun syncAll(placeIds: List<Long>): Boolean = placeIds.map(::syncOrNull).none { it == null }

    private fun syncOrNull(placeId: Long): Boolean? =
        try {
            syncWithRetry(placeId)
        } catch (e: DataAccessException) {
            failed(placeId, e)
        } catch (e: TransactionException) {
            failed(placeId, e)
        }

    private fun failed(
        placeId: Long,
        cause: RuntimeException,
    ): Boolean? {
        log.warn("안내 장소 조회용 데이터를 채우지 못했습니다. placeId={}", placeId, cause)
        return null
    }

    private fun syncWithRetry(placeId: Long): Boolean {
        for (retry in 1..MAX_RETRIES) {
            try {
                return archivePlaceProjectionWriter.syncFromOriginal(placeId)
            } catch (e: DataIntegrityViolationException) {
                waitBeforeRetry(placeId, retry, e)
            } catch (e: ConcurrencyFailureException) {
                waitBeforeRetry(placeId, retry, e)
            }
        }
        return archivePlaceProjectionWriter.syncFromOriginal(placeId)
    }

    private fun waitBeforeRetry(
        placeId: Long,
        retry: Int,
        cause: DataAccessException,
    ) {
        val longest = FIRST_WAIT_MILLIS shl (retry - 1)
        val waitMillis = Random.nextLong(longest / 2, longest + 1)
        log.info(
            "같은 장소를 동시에 바꿔 다시 채웁니다. placeId={} retry={} waitMillis={} error={}",
            placeId,
            retry,
            waitMillis,
            cause.javaClass.simpleName,
        )
        try {
            Thread.sleep(waitMillis)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            cause.addSuppressed(e)
            throw cause
        }
    }

    companion object {
        const val MAX_RETRIES: Int = 3
        private const val FIRST_WAIT_MILLIS = 20L
        private const val NANOS_PER_MILLI = 1_000_000L
    }
}
