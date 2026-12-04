package com.sleekydz86.idolglow.productpackage.wishcategory.application

import com.sleekydz86.idolglow.productpackage.product.adapter.web.ProductBrowseRequestParser
import com.sleekydz86.idolglow.productpackage.product.application.dto.ProductBrowseParams
import com.sleekydz86.idolglow.productpackage.product.domain.Product
import com.sleekydz86.idolglow.productpackage.product.domain.ProductAggregateCounter
import com.sleekydz86.idolglow.productpackage.product.domain.ProductSort
import com.sleekydz86.idolglow.productpackage.product.domain.dto.ProductSearchCriteria
import com.sleekydz86.idolglow.productpackage.product.infrastructure.ProductJpaRepository
import com.sleekydz86.idolglow.productpackage.wishcategory.application.dto.WishCategoryRequest
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.vo.Nickname
import com.sleekydz86.idolglow.user.user.infrastructure.UserJpaRepository
import com.sleekydz86.idolglow.wish.domain.Wish
import com.sleekydz86.idolglow.wish.infrastructure.WishJpaRepository
import org.springframework.jdbc.core.JdbcTemplate
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

class WishCategoryProductScenario(
    private val productJpaRepository: ProductJpaRepository,
    private val userJpaRepository: UserJpaRepository,
    private val wishJpaRepository: WishJpaRepository,
    private val productAggregateCounter: ProductAggregateCounter,
    private val jdbcTemplate: JdbcTemplate,
) {
    private val token: String = UUID.randomUUID().toString().replace("-", "").take(8)
    val keyword: String = "wishcat$token"
    val firstTag: String = "첫태그$token"
    val secondTag: String = "둘째태그$token"
    val hiddenTag: String = "숨김태그$token"

    fun seedProducts(): Map<String, Long> {
        val users =
            (1..3).map {
                val nickname = Nickname.of("w${token.take(6)}$it")
                userJpaRepository.save(User(email = "wc$token$it@test.com", nickname = nickname))
            }
        val ids =
            listOf(
                "first" to listOf(firstTag),
                "second" to listOf(secondTag),
                "hiddenOnly" to listOf(hiddenTag),
                "untagged" to emptyList(),
            ).associate { (label, tags) ->
                val product = Product(name = "$keyword $label", description = "WISH 분류 시험")
                product.addTags(tags)
                label to productJpaRepository.saveAndFlush(product).id
            }
        wish(users[0], ids.getValue("first"), daysAgo = 1)
        wish(users[1], ids.getValue("first"), daysAgo = 2)
        wish(users[0], ids.getValue("second"), daysAgo = 3)
        wish(users[1], ids.getValue("second"), daysAgo = OLD_DAYS)
        wish(users[2], ids.getValue("second"), daysAgo = OLD_DAYS)
        wish(users[0], ids.getValue("untagged"), daysAgo = OLD_DAYS)
        productAggregateCounter.changeWishCount(ids.getValue("first"), 2L)
        productAggregateCounter.changeWishCount(ids.getValue("second"), 3L)
        productAggregateCounter.changeWishCount(ids.getValue("untagged"), 1L)
        return ids
    }

    fun tagRequest(
        group: String,
        name: String,
        tags: List<String>,
    ): WishCategoryRequest = WishCategoryRequest(group = group, filterType = "TAG", nameKo = name, tags = tags)

    fun hotRequest(name: String): WishCategoryRequest =
        WishCategoryRequest(group = "TRAVEL", filterType = "HOT", nameKo = name)

    fun params(
        wishCategoryId: Long? = null,
        wishGroup: String? = null,
        sort: String? = null,
    ): ProductBrowseParams =
        ProductBrowseRequestParser.parse(
            lastId = null,
            offset = null,
            size = 20,
            tag = null,
            tags = null,
            keyword = keyword,
            minPrice = null,
            maxPrice = null,
            visitDate = null,
            reservableOnly = null,
            sort = sort,
            nearLatitude = null,
            nearLongitude = null,
            radiusMeters = null,
            wishCategoryId = wishCategoryId,
            wishGroup = wishGroup,
        )

    fun name(prefix: String): String = "$prefix$token"

    fun seedHotBoundary(hotSince: LocalDateTime): Map<String, Long> {
        val user =
            userJpaRepository.save(User(email = "wcb$token@test.com", nickname = Nickname.of("b${token.take(6)}")))
        return mapOf("atBoundary" to hotSince, "justBefore" to hotSince.minusSeconds(1)).mapValues { (label, at) ->
            val product = productJpaRepository.saveAndFlush(Product(name = "$keyword $label", description = "경계 시험"))
            val saved = wishJpaRepository.saveAndFlush(Wish(user = user, product = product))
            jdbcTemplate.update("UPDATE wishes SET created_at = ? WHERE id = ?", at, saved.id)
            product.id
        }
    }

    fun criteria(
        hotSince: LocalDateTime? = null,
        anyTags: List<String>? = null,
    ): ProductSearchCriteria =
        ProductSearchCriteria(
            lastId = null,
            offset = 0,
            size = 20,
            tag = null,
            tags = emptyList(),
            keyword = keyword,
            minPrice = null,
            maxPrice = null,
            visitDate = null,
            reservableOnly = false,
            sort = ProductSort.POPULARITY,
            nearLatitude = null,
            nearLongitude = null,
            radiusMeters = null,
            now = LocalDateTime.now(),
            today = LocalDate.now(),
            anyTags = anyTags,
            hotSince = hotSince,
        )

    private fun wish(
        user: User,
        productId: Long,
        daysAgo: Long,
    ) {
        val product = productJpaRepository.getReferenceById(productId)
        val saved = wishJpaRepository.saveAndFlush(Wish(user = user, product = product))
        jdbcTemplate.update(
            "UPDATE wishes SET created_at = ? WHERE id = ?",
            LocalDateTime.now().minusDays(daysAgo),
            saved.id,
        )
    }

    companion object {
        const val OLD_DAYS = 31L
    }
}
