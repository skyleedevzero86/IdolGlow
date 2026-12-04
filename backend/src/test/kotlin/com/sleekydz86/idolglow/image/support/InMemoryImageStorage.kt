package com.sleekydz86.idolglow.image.support

import com.sleekydz86.idolglow.image.domain.domainservice.ImageStorage
import com.sleekydz86.idolglow.image.domain.domainservice.ImageStorageUnavailableException
import com.sleekydz86.idolglow.image.domain.domainservice.StoredImage
import org.springframework.context.annotation.Primary
import org.springframework.stereotype.Component
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

@Primary
@Component
class InMemoryImageStorage : ImageStorage {
    private val objects = ConcurrentHashMap<String, ByteArray>()
    private val storesUntilFailure = AtomicInteger(NO_FAILURE)

    override fun store(
        key: String,
        content: ByteArray,
        contentType: String,
    ): StoredImage {
        if (storesUntilFailure.getAndDecrement() == 0) {
            throw ImageStorageUnavailableException("시험용 저장소 실패 key=$key")
        }
        objects[key] = content
        return StoredImage(url = "$PUBLIC_BASE/$key", fileSize = content.size.toLong())
    }

    override fun delete(key: String) {
        objects.remove(key)
    }

    fun contains(key: String): Boolean = objects.containsKey(key)

    fun keysStartingWith(prefix: String): Set<String> = objects.keys.filter { it.startsWith(prefix) }.toSet()

    fun failAfter(successfulStores: Int) {
        storesUntilFailure.set(successfulStores)
    }

    fun reset() {
        storesUntilFailure.set(NO_FAILURE)
    }

    companion object {
        const val PUBLIC_BASE = "https://images.test"
        private const val NO_FAILURE = Int.MAX_VALUE
    }
}
