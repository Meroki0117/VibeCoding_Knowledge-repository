package com.example.knowledge.repository;

import com.example.knowledge.entity.QaSession;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface QaSessionRepository extends JpaRepository<QaSession, Long> {
    List<QaSession> findByUserIdOrderByCreatedAtDesc(Long userId);
    Optional<QaSession> findByIdAndUserId(Long id, Long userId);
}
