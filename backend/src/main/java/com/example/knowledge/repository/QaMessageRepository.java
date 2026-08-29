package com.example.knowledge.repository;

import com.example.knowledge.entity.QaMessage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface QaMessageRepository extends JpaRepository<QaMessage, Long> {
    List<QaMessage> findBySessionIdAndUserIdOrderByCreatedAt(Long sessionId, Long userId);
    void deleteBySessionIdAndUserId(Long sessionId, Long userId);
}
