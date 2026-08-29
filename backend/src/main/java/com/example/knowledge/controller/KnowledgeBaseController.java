package com.example.knowledge.controller;

import com.example.knowledge.dto.ApiResponse;
import com.example.knowledge.dto.ChunkSyncResult;
import com.example.knowledge.dto.SaveDocumentRequest;
import com.example.knowledge.entity.Document;
import com.example.knowledge.repository.DocumentRepository;
import com.example.knowledge.security.CurrentUser;
import com.example.knowledge.service.KnowledgeBaseService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/kb")
class KnowledgeBaseController {
    private final DocumentRepository documents;
    private final KnowledgeBaseService service;

    KnowledgeBaseController(DocumentRepository documents, KnowledgeBaseService service) {
        this.documents = documents;
        this.service = service;
    }

    @PostMapping("/documents/upload")
    ApiResponse<Document> upload(@AuthenticationPrincipal CurrentUser user, @RequestParam MultipartFile file) {
        return ApiResponse.ok(service.upload(user.id(), file));
    }

    @PostMapping("/documents")
    ApiResponse<Document> create(@AuthenticationPrincipal CurrentUser user, @Valid @RequestBody SaveDocumentRequest request) {
        return ApiResponse.ok(service.createTextDocument(user.id(), request));
    }

    @GetMapping("/documents")
    ApiResponse<List<Document>> list(@AuthenticationPrincipal CurrentUser user) {
        return ApiResponse.ok(documents.findByUserIdOrderByUpdatedAtDesc(user.id()));
    }

    @GetMapping("/documents/{id}")
    ApiResponse<Document> get(@AuthenticationPrincipal CurrentUser user, @PathVariable Long id) {
        return ApiResponse.ok(service.getOwnedForDisplay(user.id(), id));
    }

    @PutMapping("/documents/{id}")
    ApiResponse<Document> update(@AuthenticationPrincipal CurrentUser user, @PathVariable Long id,
                                 @RequestBody SaveDocumentRequest request) {
        return ApiResponse.ok(service.updateTextDocument(user.id(), id, request));
    }

    @DeleteMapping("/documents/{id}")
    ApiResponse<Void> delete(@AuthenticationPrincipal CurrentUser user, @PathVariable Long id) {
        service.delete(user.id(), id);
        return ApiResponse.ok(null);
    }

    @PostMapping("/documents/{id}/reindex")
    ApiResponse<Void> reindex(@AuthenticationPrincipal CurrentUser user, @PathVariable Long id) {
        service.reindex(user.id(), id);
        return ApiResponse.ok(null);
    }

    @PostMapping("/documents/sync-chunks")
    ApiResponse<ChunkSyncResult> syncChunks(@AuthenticationPrincipal CurrentUser user) {
        return ApiResponse.ok(service.syncOldDocumentChunks(user.id()));
    }
}
