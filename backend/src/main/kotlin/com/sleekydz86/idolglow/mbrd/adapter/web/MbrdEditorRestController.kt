package com.sleekydz86.idolglow.mbrd.adapter.web

import com.sleekydz86.idolglow.mbrd.adapter.web.dto.MbrdSaveDraftRequest
import com.sleekydz86.idolglow.mbrd.application.MbrdEditorBootstrapService
import com.sleekydz86.idolglow.mbrd.application.MbrdEditorDocumentPagePayload
import com.sleekydz86.idolglow.mbrd.application.MbrdEditorDocumentViewCountPayload
import com.sleekydz86.idolglow.mbrd.application.MbrdEditorDraftPayload
import com.sleekydz86.idolglow.mbrd.domain.MbrdDocumentPublicationStatus
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.validation.annotation.Validated
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException

@Tag(name = "마크다운 에디터", description = "마크다운 에디터 게시판 REST API")
@Validated
@RestController
@RequestMapping("/api/mbrd/editor")
class MbrdEditorRestController(
    private val editorBootstrapService: MbrdEditorBootstrapService,
) {
    @Operation(summary = "에디터 초기 데이터 조회")
    @GetMapping("/bootstrap")
    fun loadBootstrap() = editorBootstrapService.loadBootstrap()

    @Operation(summary = "문서 목록 조회")
    @GetMapping("/documents")
    fun listDocuments(
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "25") size: Int,
        @RequestParam(defaultValue = "") query: String,
        @RequestParam(defaultValue = "published") status: String,
    ): MbrdEditorDocumentPagePayload {
        if (MbrdDocumentPublicationStatus.fromApiValue(status) == MbrdDocumentPublicationStatus.DRAFT && !isAdmin()) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "임시 저장 글은 관리자만 볼 수 있습니다.")
        }
        return editorBootstrapService.list(page, size, query, status)
    }

    @Operation(summary = "문서 상세 조회")
    @GetMapping("/documents/{documentId}")
    fun loadDocument(
        @PathVariable documentId: String,
    ): MbrdEditorDraftPayload = visibleToViewer(editorBootstrapService.loadDocument(documentId))

    @Operation(summary = "URL slug 로 출간 문서 상세 조회")
    @GetMapping("/documents/slug/{urlSlug}")
    fun loadPublishedDocumentByUrlSlug(
        @PathVariable urlSlug: String,
    ) = editorBootstrapService.loadPublishedDocumentByUrlSlug(urlSlug)

    @Operation(summary = "문서 저장")
    @PostMapping("/draft")
    @ResponseStatus(HttpStatus.CREATED)
    fun saveDraft(
        @Valid @RequestBody request: MbrdSaveDraftRequest,
    ) = editorBootstrapService.save(request.toCommand())

    @Operation(summary = "문서 삭제")
    @DeleteMapping("/documents/{documentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun deleteDocument(
        @PathVariable documentId: String,
    ) {
        editorBootstrapService.deleteDocument(documentId)
    }

    @Operation(summary = "게시 문서 조회수 1 증가 (공개 상세 등에서 호출)")
    @PostMapping("/documents/{documentId}/view")
    fun recordDocumentView(
        @PathVariable documentId: String,
    ): MbrdEditorDocumentViewCountPayload = editorBootstrapService.recordDocumentView(documentId)

    private fun visibleToViewer(document: MbrdEditorDraftPayload): MbrdEditorDraftPayload {
        if (document.status == MbrdDocumentPublicationStatus.DRAFT.toApiValue() && !isAdmin()) {
            throw IllegalArgumentException("존재하지 않는 문서입니다.")
        }
        return document
    }

    private fun isAdmin(): Boolean =
        SecurityContextHolder
            .getContext()
            .authentication
            ?.authorities
            ?.any { it.authority == "ROLE_${UserRole.ADMIN.name}" }
            ?: false
}
