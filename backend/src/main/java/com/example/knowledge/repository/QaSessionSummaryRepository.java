package com.example.knowledge.repository;

import com.example.knowledge.entity.QaSessionSummary;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface QaSessionSummaryRepository extends JpaRepository<QaSessionSummary, Long> {
    Optional<QaSessionSummary> findBySessionIdAndUserId(Long sessionId, Long userId);
    void deleteBySessionIdAndUserId(Long sessionId, Long userId);
}
