package com.sleekydz86.idolglow.storage.adapter.web

import com.sleekydz86.idolglow.storage.application.StorageReconcileService
import com.sleekydz86.idolglow.storage.application.dto.StorageReconcileResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@Tag(name = "관리자 파일 저장소", description = "파일 저장소와 DB 참조 대조 API")
@PreAuthorize("hasRole('ADMIN')")
@RestController
@RequestMapping("/admin/storage")
class AdminStorageController(
    private val storageReconcileService: StorageReconcileService,
) {
    @Operation(
        summary = "파일 저장소와 DB 참조 대조",
        description =
            "DB 가 가리키는데 파일이 없는 것과 파일은 있는데 DB 가 가리키지 않는 것을 셉니다. 지우지 않습니다. " +
                "저장소가 꺼져 있으면 503 STORAGE_DISABLED, 목록을 읽지 못하면 503 STORAGE_RECONCILE_FAILED 입니다.",
    )
    @GetMapping("/reconcile")
    fun reconcile(): ResponseEntity<StorageReconcileResponse> = ResponseEntity.ok(storageReconcileService.reconcile())
}
