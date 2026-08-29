package com.example.knowledge.repository;

import com.example.knowledge.entity.Document;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface DocumentRepository extends JpaRepository<Document, Long> {
    List<Document> findByUserIdOrderByUpdatedAtDesc(Long userId);
    List<Document> findByUserIdAndSourceTypeAndCreatedAtAfterOrderByCreatedAtDesc(Long userId, String sourceType, Instant createdAt);
    Optional<Document> findByIdAndUserId(Long id, Long userId);
    List<Document> findByIdInAndUserId(Collection<Long> ids, Long userId);
    boolean existsByUserIdAndTitle(Long userId, String title);
}
