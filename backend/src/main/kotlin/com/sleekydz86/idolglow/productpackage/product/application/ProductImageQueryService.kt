package com.sleekydz86.idolglow.productpackage.product.application

import com.sleekydz86.idolglow.image.domain.ImageRepository
import com.sleekydz86.idolglow.image.domain.vo.ImageAggregateType
import com.sleekydz86.idolglow.productpackage.product.application.dto.ProductImageResult
import com.sleekydz86.idolglow.productpackage.product.domain.ProductRepository
import jakarta.persistence.EntityNotFoundException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
@Transactional(readOnly = true)
class ProductImageQueryService(
    private val productRepository: ProductRepository,
    private val imageRepository: ImageRepository,
) {
    fun list(productId: Long): List<ProductImageResult> {
        if (!productRepository.existsById(productId)) {
            throw EntityNotFoundException("ID가 $productId 인 상품을 찾을 수 없습니다.")
        }
        return imageRepository.findByAggregate(ImageAggregateType.PRODUCT, productId).map(ProductImageResult::from)
    }
}
