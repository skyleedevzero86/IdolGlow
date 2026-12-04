package com.sleekydz86.idolglow.productpackage.product.domain

import jakarta.persistence.Column
import jakarta.persistence.Embeddable

@Embeddable
class ProductPrecautions(
    @Column(name = "precautions", columnDefinition = "TEXT")
    val text: String,
) {
    companion object {
        const val MAX_LENGTH = 2000

        fun of(raw: String?): ProductPrecautions? {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.isEmpty()) {
                return null
            }
            val length = trimmed.codePointCount(0, trimmed.length)
            require(length <= MAX_LENGTH) { "주의사항은 ${MAX_LENGTH}자 이하여야 합니다. length=$length" }
            return ProductPrecautions(trimmed)
        }
    }
}

fun Product.changePrecautions(raw: String?) {
    precautions = ProductPrecautions.of(raw)
}
