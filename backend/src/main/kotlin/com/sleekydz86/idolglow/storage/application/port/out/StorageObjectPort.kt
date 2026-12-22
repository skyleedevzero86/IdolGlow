package com.sleekydz86.idolglow.storage.application.port.out

import com.sleekydz86.idolglow.storage.domain.StorageObject

interface StorageObjectPort {
    fun list(bucket: String): List<StorageObject>
}
