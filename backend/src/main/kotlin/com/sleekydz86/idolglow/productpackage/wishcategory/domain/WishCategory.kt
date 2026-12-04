package com.sleekydz86.idolglow.productpackage.wishcategory.domain

import com.sleekydz86.idolglow.global.infrastructure.persistence.BaseEntity
import jakarta.persistence.CascadeType
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.OneToMany
import jakarta.persistence.OrderBy
import jakarta.persistence.Table

@Entity
@Table(name = "wish_categories")
class WishCategory(
    draft: WishCategoryDraft,
) : BaseEntity() {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0L

    @Enumerated(EnumType.STRING)
    @Column(name = "group_code", nullable = false, length = 20)
    var group: WishCategoryGroup = draft.group
        protected set

    @Enumerated(EnumType.STRING)
    @Column(name = "filter_type", nullable = false, length = 20)
    var filterType: WishCategoryFilterType = draft.filterType
        protected set

    @Column(name = "name_ko", nullable = false, length = 30)
    var nameKo: String = draft.nameKo
        protected set

    @Column(name = "name_en", length = 30)
    var nameEn: String? = draft.nameEn
        protected set

    @Column(name = "name_ja", length = 30)
    var nameJa: String? = draft.nameJa
        protected set

    @Column(name = "name_zh", length = 30)
    var nameZh: String? = draft.nameZh
        protected set

    @Column(name = "name_key", nullable = false, length = 60)
    var nameKey: String = draft.nameKey
        protected set

    @Column(name = "sort_order", nullable = false)
    var sortOrder: Int = draft.sortOrder
        protected set

    @Column(name = "visible", nullable = false)
    var visible: Boolean = true
        protected set

    @Column(name = "icon_url", length = 500)
    var iconUrl: String? = draft.iconUrl
        protected set

    @OneToMany(mappedBy = "category", cascade = [CascadeType.ALL], orphanRemoval = true, fetch = FetchType.LAZY)
    @OrderBy("id ASC")
    val tags: MutableList<WishCategoryTag> = draft.tags.map { WishCategoryTag(this, it) }.toMutableList()

    val tagNames: List<String>
        get() = tags.map { it.tagName }

    fun update(draft: WishCategoryDraft) {
        group = draft.group
        filterType = draft.filterType
        nameKo = draft.nameKo
        nameEn = draft.nameEn
        nameJa = draft.nameJa
        nameZh = draft.nameZh
        nameKey = draft.nameKey
        sortOrder = draft.sortOrder
        iconUrl = draft.iconUrl
        replaceTags(draft.tags)
    }

    fun changeVisibility(visible: Boolean) {
        this.visible = visible
    }

    private fun replaceTags(next: List<String>) {
        tags.removeIf { it.tagName !in next }
        val kept = tags.map { it.tagName }.toSet()
        next.filter { it !in kept }.forEach { tags.add(WishCategoryTag(this, it)) }
    }
}
