package com.sleekydz86.idolglow.productpackage.product.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.product.ProductImageExceptionType
import com.sleekydz86.idolglow.image.domain.Image
import com.sleekydz86.idolglow.image.domain.ImageRepository
import com.sleekydz86.idolglow.image.domain.vo.ImageAggregateType
import com.sleekydz86.idolglow.productpackage.product.application.dto.StagedProductImage
import com.sleekydz86.idolglow.productpackage.product.domain.ProductRepository
import jakarta.persistence.EntityNotFoundException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
@Transactional
class ProductImageTxService(
    private val productRepository: ProductRepository,
    private val imageRepository: ImageRepository,
) {
    fun attach(
        productId: Long,
        staged: List<StagedProductImage>,
    ): List<Image> {
        lockProduct(productId)
        val existing = imageRepository.findByAggregate(ImageAggregateType.PRODUCT, productId)
        if (existing.size + staged.size > MAX_IMAGES) throw CustomException(ProductImageExceptionType.LIMIT_EXCEEDED)
        val start = (existing.maxOfOrNull { it.sortOrder } ?: -1) + 1
        val created =
            staged.mapIndexed { index, image ->
                Image.ofStored(
                    aggregateType = ImageAggregateType.PRODUCT,
                    aggregateId = productId,
                    originalFilename = image.originalFilename,
                    storageKey = image.key,
                    url = image.url,
                    fileSize = image.fileSize,
                    sortOrder = start + index,
                )
            }
        imageRepository.saveAll(created)
        return imageRepository.findByAggregate(ImageAggregateType.PRODUCT, productId)
    }

    fun detach(
        productId: Long,
        imageId: Long,
    ): DetachedProductImage {
        lockProduct(productId)
        val image =
            imageRepository
                .findById(imageId)
                ?.takeIf { it.aggregateType == ImageAggregateType.PRODUCT && it.aggregateId == productId }
                ?: throw CustomException(ProductImageExceptionType.NOT_FOUND)
        imageRepository.delete(image)
        val remaining = imageRepository.findByAggregate(ImageAggregateType.PRODUCT, productId)
        remaining.forEachIndexed { index, left -> left.changeSortOrder(index) }
        return DetachedProductImage(image.uniqueFilename, remaining)
    }

    private fun lockProduct(productId: Long) {
        productRepository.lockById(productId)
            ?: throw EntityNotFoundException("ID가 $productId 인 상품을 찾을 수 없습니다.")
    }

    companion object {
        const val MAX_IMAGES = 10
    }
}

data class DetachedProductImage(
    val storageKey: String,
    val remaining: List<Image>,
)
