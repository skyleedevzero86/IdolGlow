package com.sleekydz86.idolglow.image.application

import com.sleekydz86.idolglow.image.domain.Image
import com.sleekydz86.idolglow.image.domain.ImageRepository
import com.sleekydz86.idolglow.image.domain.vo.ImageAggregateType
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
@Transactional
class ImageEventTxService(
    private val imageRepository: ImageRepository,
) {
    fun save(image: Image): Image = imageRepository.save(image)

    fun deleteAll(
        aggregateType: ImageAggregateType,
        aggregateId: Long,
    ): List<String> {
        val keys = imageRepository.findByAggregate(aggregateType, aggregateId).map { it.uniqueFilename }
        imageRepository.deleteAllByAggregate(aggregateType, aggregateId)
        return keys
    }
}
