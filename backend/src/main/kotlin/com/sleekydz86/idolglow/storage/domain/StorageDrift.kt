package com.sleekydz86.idolglow.storage.domain

data class StorageDrift(
    val objectCount: Int,
    val referenceCount: Int,
    val missing: List<String>,
    val unreferenced: List<String>,
) {
    companion object {
        fun between(
            objects: List<StorageObject>,
            references: Set<String>,
        ): StorageDrift {
            val keys = objects.mapTo(HashSet()) { it.key }
            return StorageDrift(
                objectCount = keys.size,
                referenceCount = references.size,
                missing = references.filterNot(keys::contains).sorted(),
                unreferenced = keys.filterNot(references::contains).sorted(),
            )
        }
    }
}
