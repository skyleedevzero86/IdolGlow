package com.sleekydz86.idolglow.wish.adapter.web

import com.sleekydz86.idolglow.global.adapter.resolver.LoginUser
import com.sleekydz86.idolglow.global.support.OffsetPageResult
import com.sleekydz86.idolglow.wish.application.WishGalleryService
import com.sleekydz86.idolglow.wish.application.WishQueryService
import com.sleekydz86.idolglow.wish.application.WishToggleService
import com.sleekydz86.idolglow.wish.application.dto.WishGalleryItem
import com.sleekydz86.idolglow.wish.application.dto.WishStatusResponse
import com.sleekydz86.idolglow.wish.application.dto.WishToggleResponse
import com.sleekydz86.idolglow.wish.application.dto.WishedProductPagingResponse
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@RequestMapping("/wishes")
@RestController
class WishController(
    private val wishToggleService: WishToggleService,
    private val wishQueryService: WishQueryService,
    private val wishGalleryService: WishGalleryService,
) : WishApi {
    @PostMapping("/{productId}")
    override fun toggleWish(
        @LoginUser userId: Long,
        @PathVariable productId: Long,
    ): ResponseEntity<WishToggleResponse> = ResponseEntity.ok(wishToggleService.toggleProduct(userId, productId))

    @PostMapping("/slots/{slotId}")
    override fun toggleSlotWish(
        @LoginUser userId: Long,
        @PathVariable slotId: Long,
    ): ResponseEntity<WishToggleResponse> = ResponseEntity.ok(wishToggleService.toggleSlot(userId, slotId))

    @GetMapping("/page")
    override fun findWishGallery(
        @LoginUser userId: Long,
        @RequestParam(required = false, defaultValue = "0") page: Int,
        @RequestParam(required = false, defaultValue = "12") size: Int,
    ): ResponseEntity<OffsetPageResult<WishGalleryItem>> =
        ResponseEntity.ok(wishGalleryService.page(userId, page, size))

    @GetMapping("/{productId}/status")
    override fun findWishStatus(
        @LoginUser userId: Long,
        @PathVariable productId: Long,
    ): ResponseEntity<WishStatusResponse> = ResponseEntity.ok(wishGalleryService.status(userId, productId))

    @GetMapping
    override fun findWishes(
        @LoginUser userId: Long,
        @RequestParam(required = false) lastWishId: Long?,
        @RequestParam(required = false, defaultValue = "20") size: Int?,
    ): ResponseEntity<List<WishedProductPagingResponse>> {
        val resolvedSize = (size ?: 20).coerceIn(1, 50)

        return ResponseEntity.ok(
            wishQueryService.findWishedProductByNoOffset(
                userId,
                lastWishId,
                resolvedSize,
            ),
        )
    }
}
