package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.application.dto.ArchivePlaceProductResponse
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlace
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlaceRepository
import com.sleekydz86.idolglow.archive.domain.ArchivePlaceProductRepository
import com.sleekydz86.idolglow.archive.domain.ArchivePlaceProductRules
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.archive.ArchiveExceptionType
import com.sleekydz86.idolglow.global.support.IdolGlowDateTimes
import com.sleekydz86.idolglow.productpackage.admin.application.AdminAuditService
import com.sleekydz86.idolglow.productpackage.product.domain.ProductRepository
import com.sleekydz86.idolglow.productpackage.product.domain.saleStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.LocalDateTime

@Service
@Transactional(readOnly = true)
class ArchivePlaceProductService(
    private val archiveGuidePlaceRepository: ArchiveGuidePlaceRepository,
    private val archivePlaceProductRepository: ArchivePlaceProductRepository,
    private val productRepository: ProductRepository,
    private val adminAuditService: AdminAuditService,
) {
    internal var clock: Clock = Clock.system(IdolGlowDateTimes.ZONE)

    fun findLinks(placeId: Long): List<ArchivePlaceProductResponse> {
        val place = archiveGuidePlaceRepository.findById(placeId) ?: throw notFound()
        return responsesOf(place.id)
    }

    @Transactional
    fun replaceLinks(
        placeId: Long,
        productIds: List<Long>?,
    ): List<ArchivePlaceProductResponse> {
        val requested = validRequest(productIds)
        val place = archiveGuidePlaceRepository.findByIdForUpdate(placeId) ?: throw notFound()
        checkLinkable(place, requested)
        archivePlaceProductRepository.replace(place.id, requested, LocalDateTime.now(clock))
        place.version += 1
        audit(place, requested)
        return responsesOf(place.id)
    }

    private fun validRequest(productIds: List<Long>?): List<Long> {
        val requested = productIds?.takeIf { ArchivePlaceProductRules.validCount(it) }
        return requested ?: throw CustomException(ArchiveExceptionType.GUIDE_PLACE_INVALID)
    }

    private fun checkLinkable(
        place: ArchiveGuidePlace,
        requested: List<Long>,
    ) {
        if (!ArchivePlaceProductRules.linkable(place.kind)) {
            throw CustomException(ArchiveExceptionType.PLACE_LINK_KIND_NOT_ALLOWED)
        }
        if (archivePlaceProductRepository.existingProductIds(requested).size != requested.size) {
            throw CustomException(ArchiveExceptionType.PLACE_PRODUCT_NOT_FOUND)
        }
    }

    private fun responsesOf(placeId: Long): List<ArchivePlaceProductResponse> {
        val links = archivePlaceProductRepository.findByPlaceIds(listOf(placeId))
        val products = productRepository.findAllByIds(links.map { it.productId }).associateBy { it.id }
        val now = LocalDateTime.now(clock)
        return links.mapNotNull { link ->
            products[link.productId]?.let { ArchivePlaceProductResponse(it.id, it.name, it.saleStatus(now).name) }
        }
    }

    private fun audit(
        place: ArchiveGuidePlace,
        productIds: List<Long>,
    ) {
        adminAuditService.log(
            actionCode = "ARCHIVE_GUIDE_PLACE_PRODUCTS",
            targetType = "ARCHIVE_GUIDE_PLACE",
            targetId = place.id,
            detail =
                "kind=${place.kind} code=${place.code} version=${place.version} " +
                    "products=${productIds.joinToString(",")}",
        )
    }

    private fun notFound(): CustomException = CustomException(ArchiveExceptionType.GUIDE_PLACE_NOT_FOUND)
}
