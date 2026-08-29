package com.example.knowledge.repository;

import com.example.knowledge.entity.DocumentChunk;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface DocumentChunkRepository extends JpaRepository<DocumentChunk, Long> {
    List<DocumentChunk> findByDocumentIdAndUserIdOrderByChunkIndex(Long documentId, Long userId);
    List<DocumentChunk> findByUserIdOrderByIdDesc(Long userId);
    List<DocumentChunk> findByUserId(Long userId);
    List<DocumentChunk> findByIdInAndUserId(Collection<Long> ids, Long userId);
    void deleteByDocumentIdAndUserId(Long documentId, Long userId);
}
