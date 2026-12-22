package com.sleekydz86.idolglow.storage.application.port.out

interface StorageReferencePort {
    fun referencedKeys(bucket: String): Set<String>
}
