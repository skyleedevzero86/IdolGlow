package com.sleekydz86.idolglow.storage.adapter.graphql

import com.sleekydz86.idolglow.storage.application.StorageReconcileService
import com.sleekydz86.idolglow.storage.application.dto.StorageReconcileResponse
import org.springframework.graphql.data.method.annotation.QueryMapping
import org.springframework.graphql.data.method.annotation.SchemaMapping
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.stereotype.Controller

@Controller
class StorageGraphQlController(
    private val storageReconcileService: StorageReconcileService,
) {
    @PreAuthorize("hasRole('ADMIN')")
    @QueryMapping
    fun adminStorageReconcile(): StorageReconcileResponse = storageReconcileService.reconcile()

    @SchemaMapping(typeName = "StorageReconcileResult", field = "samples")
    fun samples(result: StorageReconcileResponse): List<StorageDriftSample> =
        result.samples.map { (kind, keys) -> StorageDriftSample(kind, keys) }
}

data class StorageDriftSample(
    val kind: String,
    val keys: List<String>,
)
