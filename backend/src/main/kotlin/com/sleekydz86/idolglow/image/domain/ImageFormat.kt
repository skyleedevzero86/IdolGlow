package com.sleekydz86.idolglow.image.domain

class ImageFormat private constructor(
    val name: String,
    val extension: String,
    val contentTypes: List<String>,
    private val signatures: Map<Int, IntArray>,
) {
    val contentType: String
        get() = contentTypes.first()

    fun matches(bytes: ByteArray): Boolean = signatures.all { (offset, expected) -> bytes.hasAt(offset, expected) }

    override fun toString(): String = name

    companion object {
        private const val WEBP_MARK_OFFSET = 8

        val PNG = ImageFormat("PNG", ".png", listOf("image/png"), mapOf(0 to intArrayOf(0x89, 0x50, 0x4E, 0x47)))
        val JPG =
            ImageFormat("JPG", ".jpg", listOf("image/jpeg", "image/jpg"), mapOf(0 to intArrayOf(0xFF, 0xD8, 0xFF)))
        val GIF = ImageFormat("GIF", ".gif", listOf("image/gif"), mapOf(0 to intArrayOf(0x47, 0x49, 0x46, 0x38)))
        val WEBP =
            ImageFormat(
                "WEBP",
                ".webp",
                listOf("image/webp"),
                mapOf(0 to intArrayOf(0x52, 0x49, 0x46, 0x46), WEBP_MARK_OFFSET to intArrayOf(0x57, 0x45, 0x42, 0x50)),
            )

        val ALL: List<ImageFormat> = listOf(PNG, JPG, GIF, WEBP)

        fun detect(bytes: ByteArray): ImageFormat? = ALL.firstOrNull { it.matches(bytes) }
    }
}

private const val BYTE_MASK = 0xFF

private fun ByteArray.hasAt(
    offset: Int,
    expected: IntArray,
): Boolean =
    size >= offset + expected.size &&
        expected.indices.all { (this[offset + it].toInt() and BYTE_MASK) == expected[it] }
