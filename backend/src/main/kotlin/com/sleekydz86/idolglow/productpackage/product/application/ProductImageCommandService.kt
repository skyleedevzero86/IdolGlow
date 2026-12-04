package com.sleekydz86.idolglow.productpackage.product.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.product.ProductImageExceptionType
import com.sleekydz86.idolglow.image.domain.ImageStorageKey
import com.sleekydz86.idolglow.image.domain.ImageUploadFile
import com.sleekydz86.idolglow.image.domain.ImageUploadRejectedException
import com.sleekydz86.idolglow.image.domain.ImageUploadRejection
import com.sleekydz86.idolglow.image.domain.domainservice.ImageStorage
import com.sleekydz86.idolglow.image.domain.domainservice.ImageStorageUnavailableException
import com.sleekydz86.idolglow.image.domain.vo.ImageAggregateType
import com.sleekydz86.idolglow.productpackage.product.application.dto.ProductImageResult
import com.sleekydz86.idolglow.productpackage.product.application.dto.ProductImageUpload
import com.sleekydz86.idolglow.productpackage.product.application.dto.StagedProductImage
import com.sleekydz86.idolglow.productpackage.product.domain.ProductRepository
import jakarta.persistence.EntityNotFoundException
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service

@Service
class ProductImageCommandService(
    private val productRepository: ProductRepository,
    private val imageStorage: ImageStorage,
    private val txService: ProductImageTxService,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    fun upload(
        productId: Long,
        uploads: List<ProductImageUpload>,
    ): List<ProductImageResult> {
        val files = validate(uploads)
        if (!productRepository.existsById(productId)) {
            throw EntityNotFoundException("ID가 $productId 인 상품을 찾을 수 없습니다.")
        }
        val staged = mutableListOf<StagedProductImage>()
        var attached = false
        try {
            files.forEach { file -> staged += stage(productId, file) }
            val result = txService.attach(productId, staged).map(ProductImageResult::from)
            attached = true
            return result
        } catch (error: ImageStorageUnavailableException) {
            log.warn("상품 이미지 저장 실패 productId={} staged={}", productId, staged.size, error)
            throw CustomException(ProductImageExceptionType.STORAGE_UNAVAILABLE)
        } finally {
            if (!attached) cleanUp(productId, staged)
        }
    }

    fun delete(
        productId: Long,
        imageId: Long,
    ): List<ProductImageResult> {
        val detached = txService.detach(productId, imageId)
        removeQuietly(productId, detached.storageKey, imageId)
        return detached.remaining.map(ProductImageResult::from)
    }

    private fun validate(uploads: List<ProductImageUpload>): List<ImageUploadFile> {
        val problem =
            when {
                uploads.isEmpty() -> ProductImageExceptionType.EMPTY
                uploads.size > ProductImageTxService.MAX_IMAGES -> ProductImageExceptionType.LIMIT_EXCEEDED
                else -> null
            }
        if (problem != null) throw CustomException(problem)
        return uploads.map(::toFile)
    }

    private fun toFile(upload: ProductImageUpload): ImageUploadFile =
        try {
            ImageUploadFile.of(upload.bytes, upload.originalFilename)
        } catch (rejected: ImageUploadRejectedException) {
            throw CustomException(rejected.reason.toExceptionType()).apply { initCause(rejected) }
        }

    private fun stage(
        productId: Long,
        file: ImageUploadFile,
    ): StagedProductImage {
        val key = ImageStorageKey.of(ImageAggregateType.PRODUCT, productId, file.format.extension)
        val stored = imageStorage.store(key, file.bytes, file.format.contentType)
        return StagedProductImage(key, stored.url, stored.fileSize, file.originalFilename)
    }

    private fun cleanUp(
        productId: Long,
        staged: List<StagedProductImage>,
    ) {
        staged.forEach { removeQuietly(productId, it.key, null) }
    }

    private fun removeQuietly(
        productId: Long,
        key: String,
        imageId: Long?,
    ) {
        try {
            imageStorage.delete(key)
        } catch (error: ImageStorageUnavailableException) {
            log.warn("상품 이미지 파일 지우기 실패 productId={} imageId={} key={}", productId, imageId, key, error)
        }
    }

    private fun ImageUploadRejection.toExceptionType(): ProductImageExceptionType =
        when (this) {
            ImageUploadRejection.EMPTY -> ProductImageExceptionType.EMPTY
            ImageUploadRejection.TOO_LARGE -> ProductImageExceptionType.TOO_LARGE
            ImageUploadRejection.INVALID_FORMAT -> ProductImageExceptionType.INVALID_FORMAT
        }
}
