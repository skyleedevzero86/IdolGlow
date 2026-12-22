package com.sleekydz86.idolglow.storage.domain

data class StorageObject(
    val key: String,
    val size: Long,
) {
    val prefix: String
        get() {
            val parts = key.split('/')
            val depth = if (parts.first() == NESTED_ROOT && parts.size > 2) 2 else 1
            return parts.take(depth).joinToString("/")
        }

    companion object {
        private const val NESTED_ROOT = "idolglow"
    }
}
