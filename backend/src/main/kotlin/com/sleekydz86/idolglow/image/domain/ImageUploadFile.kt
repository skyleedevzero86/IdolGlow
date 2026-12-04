package com.sleekydz86.idolglow.image.domain

class ImageUploadFile private constructor(
    val bytes: ByteArray,
    val originalFilename: String,
    val format: ImageFormat,
) {
    val size: Long
        get() = bytes.size.toLong()

    companion object {
        const val MAX_BYTES: Int = 10 * 1024 * 1024
        const val NAME_MAX_CODE_POINTS: Int = 255
        private const val DEFAULT_NAME = "image"

        fun of(
            bytes: ByteArray,
            originalFilename: String?,
        ): ImageUploadFile {
            val format = ImageFormat.detect(bytes)
            val rejection =
                when {
                    bytes.isEmpty() -> ImageUploadRejection.EMPTY
                    bytes.size > MAX_BYTES -> ImageUploadRejection.TOO_LARGE
                    format == null -> ImageUploadRejection.INVALID_FORMAT
                    else -> null
                }
            if (rejection != null || format == null) {
                throw ImageUploadRejectedException(rejection ?: ImageUploadRejection.INVALID_FORMAT)
            }
            return ImageUploadFile(bytes, normalizeName(originalFilename), format)
        }

        fun normalizeName(raw: String?): String {
            val trimmed = raw?.trim().orEmpty()
            return when {
                trimmed.isEmpty() -> DEFAULT_NAME
                trimmed.codePointCount(0, trimmed.length) <= NAME_MAX_CODE_POINTS -> trimmed
                else -> trimmed.substring(0, trimmed.offsetByCodePoints(0, NAME_MAX_CODE_POINTS))
            }
        }
    }
}

enum class ImageUploadRejection {
    EMPTY,
    TOO_LARGE,
    INVALID_FORMAT,
}

class ImageUploadRejectedException(
    val reason: ImageUploadRejection,
) : RuntimeException("이미지 파일 검사에 실패했습니다. reason=$reason")
