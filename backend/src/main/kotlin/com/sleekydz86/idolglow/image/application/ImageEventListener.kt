package com.sleekydz86.idolglow.image.application

import com.sleekydz86.idolglow.image.application.event.ImageCreateEvent
import com.sleekydz86.idolglow.image.application.event.ImageDeleteEvent
import com.sleekydz86.idolglow.image.domain.Image
import com.sleekydz86.idolglow.image.domain.ImageStorageKey
import com.sleekydz86.idolglow.image.domain.ImageUploadFile
import com.sleekydz86.idolglow.image.domain.ImageUploadRejectedException
import com.sleekydz86.idolglow.image.domain.domainservice.ImageStorage
import com.sleekydz86.idolglow.image.domain.domainservice.ImageStorageUnavailableException
import com.sleekydz86.idolglow.image.domain.vo.ImageAggregateType
import org.slf4j.LoggerFactory
import org.springframework.dao.DataAccessException
import org.springframework.scheduling.annotation.Async
import org.springframework.stereotype.Component
import org.springframework.transaction.event.TransactionPhase
import org.springframework.transaction.event.TransactionalEventListener

@Component
class ImageEventListener(
    private val imageStorage: ImageStorage,
    private val txService: ImageEventTxService,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @Async("imageStorageExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun handleImageCreate(event: ImageCreateEvent) {
        val file = acceptedFile(event) ?: return
        val key = ImageStorageKey.of(event.aggregateType, event.aggregateId, file.format.extension)
        val stored =
            try {
                imageStorage.store(key, file.bytes, file.format.contentType)
            } catch (error: ImageStorageUnavailableException) {
                log.warn(
                    "이미지 저장소를 쓸 수 없어 이미지를 만들지 않았습니다. aggregateType={} aggregateId={}",
                    event.aggregateType,
                    event.aggregateId,
                    error,
                )
                return
            }
        val image =
            Image.ofStored(
                event.aggregateType,
                event.aggregateId,
                file.originalFilename,
                key,
                stored.url,
                stored.fileSize,
                event.sortOrder,
            )
        try {
            txService.save(image)
        } catch (error: DataAccessException) {
            log.warn(
                "이미지 줄 저장 실패 aggregateType={} aggregateId={} key={}",
                event.aggregateType,
                event.aggregateId,
                key,
                error,
            )
            removeQuietly(event.aggregateType, event.aggregateId, key)
        }
    }

    @Async("imageStorageExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun handleImageDelete(event: ImageDeleteEvent) {
        val keys = txService.deleteAll(event.aggregateType, event.aggregateId)
        keys
            .filter { it.startsWith(ImageStorageKey.ROOT + "/") }
            .forEach { key -> removeQuietly(event.aggregateType, event.aggregateId, key) }
    }

    private fun acceptedFile(event: ImageCreateEvent): ImageUploadFile? =
        try {
            ImageUploadFile.of(event.content, event.originalFilename)
        } catch (rejected: ImageUploadRejectedException) {
            log.warn(
                "이미지가 아니거나 너무 커서 저장하지 않았습니다. aggregateType={} aggregateId={} reason={}",
                event.aggregateType,
                event.aggregateId,
                rejected.reason,
                rejected,
            )
            null
        }

    private fun removeQuietly(
        aggregateType: ImageAggregateType,
        aggregateId: Long,
        key: String,
    ) {
        try {
            imageStorage.delete(key)
        } catch (error: ImageStorageUnavailableException) {
            log.warn(
                "이미지 파일 지우기 실패 aggregateType={} aggregateId={} key={}",
                aggregateType,
                aggregateId,
                key,
                error,
            )
        }
    }
}
