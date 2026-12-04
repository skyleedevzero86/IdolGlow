package com.sleekydz86.idolglow.productpackage.wishcategory.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.wishcategory.WishCategoryExceptionType
import com.sleekydz86.idolglow.productpackage.wishcategory.application.dto.WishCategoryRequest
import com.sleekydz86.idolglow.productpackage.wishcategory.application.dto.WishCategoryResponse
import com.sleekydz86.idolglow.productpackage.wishcategory.domain.WishCategory
import com.sleekydz86.idolglow.productpackage.wishcategory.domain.WishCategoryDraft
import com.sleekydz86.idolglow.productpackage.wishcategory.domain.WishCategoryFilterType
import com.sleekydz86.idolglow.productpackage.wishcategory.domain.WishCategoryGroup
import com.sleekydz86.idolglow.productpackage.wishcategory.domain.WishCategoryRepository
import org.slf4j.LoggerFactory
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
@Transactional
class WishCategoryCommandService(
    private val wishCategoryRepository: WishCategoryRepository,
) {
    fun create(request: WishCategoryRequest): WishCategoryResponse {
        val draft = draftOf(request)
        ensureNameFree(draft, excludeId = null)
        return WishCategoryResponse.from(saveUnique(WishCategory(draft), draft))
    }

    fun update(
        categoryId: Long,
        request: WishCategoryRequest,
    ): WishCategoryResponse {
        val category = findCategory(categoryId)
        val draft = draftOf(request)
        ensureNameFree(draft, excludeId = categoryId)
        category.update(draft)
        return WishCategoryResponse.from(saveUnique(category, draft))
    }

    fun changeVisibility(
        categoryId: Long,
        visible: Boolean?,
    ): WishCategoryResponse {
        requireNotNull(visible) { "공개 여부를 보내야 합니다. categoryId=$categoryId" }
        val category = findCategory(categoryId)
        category.changeVisibility(visible)
        return WishCategoryResponse.from(wishCategoryRepository.saveAndFlush(category))
    }

    private fun findCategory(categoryId: Long): WishCategory =
        wishCategoryRepository.findById(categoryId)
            ?: throw CustomException(WishCategoryExceptionType.NOT_FOUND)

    private fun draftOf(request: WishCategoryRequest): WishCategoryDraft =
        WishCategoryDraft.of(
            group = WishCategoryGroup.parse(request.group),
            filterType = WishCategoryFilterType.parse(request.filterType),
            nameKo = request.nameKo,
            nameEn = request.nameEn,
            nameJa = request.nameJa,
            nameZh = request.nameZh,
            tags = request.tags,
            sortOrder = request.sortOrder,
            iconUrl = request.iconUrl,
        )

    private fun ensureNameFree(
        draft: WishCategoryDraft,
        excludeId: Long?,
    ) {
        if (wishCategoryRepository.existsNameInGroup(draft.group, draft.nameKey, excludeId)) {
            throw CustomException(WishCategoryExceptionType.NAME_DUPLICATED)
        }
    }

    private fun saveUnique(
        category: WishCategory,
        draft: WishCategoryDraft,
    ): WishCategory =
        try {
            wishCategoryRepository.saveAndFlush(category)
        } catch (ex: DataIntegrityViolationException) {
            log.warn("WISH 분류 이름 겹침으로 저장 거절 group={} nameKey={}", draft.group, draft.nameKey, ex)
            throw CustomException(WishCategoryExceptionType.NAME_DUPLICATED)
        }

    companion object {
        private val log = LoggerFactory.getLogger(WishCategoryCommandService::class.java)
    }
}
