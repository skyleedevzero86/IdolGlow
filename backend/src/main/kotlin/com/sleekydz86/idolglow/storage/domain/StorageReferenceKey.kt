package com.sleekydz86.idolglow.storage.domain

object StorageReferenceKey {
    fun fromUrl(
        raw: String?,
        bucket: String,
    ): String? {
        val value = raw?.trim().orEmpty()
        val path = if (hasScheme(value)) pathOf(value) else value
        val marker = "/$bucket/"
        return path
            .takeIf { it.startsWith(marker) }
            ?.removePrefix(marker)
            ?.ifEmpty { null }
    }

    fun fromKey(raw: String?): String? = raw?.trim()?.ifEmpty { null }

    private fun hasScheme(value: String): Boolean = value.startsWith("http://") || value.startsWith("https://")

    private fun pathOf(url: String): String {
        val afterHost = url.substringAfter("://").substringAfter('/', "")
        return "/" + afterHost.substringBefore('?').substringBefore('#')
    }
}
