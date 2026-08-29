package com.example.knowledge.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "qa_sessions", indexes = @Index(name = "idx_qa_sessions_user", columnList = "userId"))
public class QaSession {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @Column(nullable = false)
    public Long userId;
    @Column(nullable = false)
    public String title;
    @Column(nullable = false)
    public Instant createdAt = Instant.now();
}
