package com.example.knowledge.controller;

import com.example.knowledge.dto.ApiResponse;
import com.example.knowledge.entity.Document;
import com.example.knowledge.entity.DocumentChunk;
import com.example.knowledge.repository.DocumentChunkRepository;
import com.example.knowledge.repository.DocumentRepository;
import com.example.knowledge.security.CurrentUser;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/dashboard")
class DashboardController {
    private final DocumentRepository documents;
    private final DocumentChunkRepository chunks;
    private final long capacityBytes;

    DashboardController(DocumentRepository documents, DocumentChunkRepository chunks,
                        @Value("${app.knowledge-base.capacity-bytes}") long capacityBytes) {
        this.documents = documents;
        this.chunks = chunks;
        this.capacityBytes = capacityBytes;
    }

    @GetMapping
    ApiResponse<DashboardResponse> dashboard(@AuthenticationPrincipal CurrentUser user) {
        ZoneId zone = ZoneId.systemDefault();
        LocalDate today = LocalDate.now(zone);
        LocalDate firstDay = today.minusDays(6);
        Instant since = firstDay.atStartOfDay(zone).toInstant();
        List<Document> recentUploads = documents.findByUserIdAndSourceTypeAndCreatedAtAfterOrderByCreatedAtDesc(user.id(), "UPLOAD", since);
        List<Document> allDocuments = documents.findByUserIdOrderByUpdatedAtDesc(user.id());
        List<DocumentChunk> allChunks = chunks.findByUserId(user.id());

        Map<LocalDate, Long> countByDate = new LinkedHashMap<>();
        for (int i = 0; i < 7; i++) countByDate.put(firstDay.plusDays(i), 0L);
        for (Document document : recentUploads) {
            LocalDate day = document.createdAt.atZone(zone).toLocalDate();
            if (countByDate.containsKey(day)) countByDate.put(day, countByDate.get(day) + 1);
        }

        List<DailyUploadCount> dailyCounts = countByDate.entrySet().stream()
                .map(entry -> new DailyUploadCount(entry.getKey().toString(), entry.getValue()))
                .toList();
        List<UploadTimelineItem> timeline = recentUploads.stream()
                .map(document -> new UploadTimelineItem(document.id, document.title, document.createdAt.toString()))
                .toList();

        return ApiResponse.ok(new DashboardResponse(dailyCounts, knowledgeBaseCapacity(allDocuments, allChunks), timeline));
    }

    private KnowledgeBaseCapacityInfo knowledgeBaseCapacity(List<Document> documents, List<DocumentChunk> chunks) {
        long fileBytes = 0;
        long textBytes = 0;
        for (Document document : documents) {
            fileBytes += fileSize(document.storagePath);
            textBytes += byteLength(document.content);
        }
        long chunkBytes = chunks.stream().mapToLong(chunk -> chunk.byteCount == null ? 0 : chunk.byteCount).sum();
        long usedBytes = fileBytes + textBytes + chunkBytes;
        long remainingBytes = Math.max(0, capacityBytes - usedBytes);
        return new KnowledgeBaseCapacityInfo(
                usedBytes,
                capacityBytes,
                remainingBytes,
                formatBytes(usedBytes),
                formatBytes(capacityBytes),
                formatBytes(remainingBytes),
                documents.size(),
                chunks.size(),
                fileBytes,
                textBytes,
                chunkBytes
        );
    }

    private long fileSize(String storagePath) {
        if (storagePath == null || storagePath.isBlank()) return 0;
        try {
            return Files.size(Path.of(storagePath));
        } catch (Exception ex) {
            return 0;
        }
    }

    private long byteLength(String value) {
        if (value == null || value.isEmpty()) return 0;
        return value.getBytes(StandardCharsets.UTF_8).length;
    }

    private String formatBytes(long bytes) {
        if (bytes < 1024) return bytes + " B";
        double kb = bytes / 1024.0;
        if (kb < 1024) return String.format("%.1f KB", kb);
        double mb = kb / 1024.0;
        if (mb < 1024) return String.format("%.1f MB", mb);
        double gb = mb / 1024.0;
        return String.format("%.1f GB", gb);
    }
}

record DashboardResponse(List<DailyUploadCount> dailyUploads, KnowledgeBaseCapacityInfo knowledgeBaseCapacity, List<UploadTimelineItem> uploadTimeline) {}
record DailyUploadCount(String date, Long count) {}
record KnowledgeBaseCapacityInfo(
        long usedBytes,
        long capacityBytes,
        long remainingBytes,
        String usedHuman,
        String capacityHuman,
        String remainingHuman,
        int documentCount,
        int chunkCount,
        long fileBytes,
        long textBytes,
        long chunkBytes
) {}
record UploadTimelineItem(Long documentId, String fileName, String uploadedAt) {}
