package com.sleekydz86.idolglow.image.domain.domainservice

interface ImageStorage {
    fun store(
        key: String,
        content: ByteArray,
        contentType: String,
    ): StoredImage

    fun delete(key: String)
}

class ImageStorageUnavailableException(
    message: String,
    cause: Throwable? = null,
) : RuntimeException(message, cause)
