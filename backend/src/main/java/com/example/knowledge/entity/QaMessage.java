package com.example.knowledge.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "qa_messages", indexes = @Index(name = "idx_qa_messages_session", columnList = "sessionId"))
public class QaMessage {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @Column(nullable = false)
    public Long userId;
    @Column(nullable = false)
    public Long sessionId;
    @Column(nullable = false)
    public String role;
    @Lob @Column(nullable = false, columnDefinition = "LONGTEXT")
    public String content;
    @Column(columnDefinition = "TEXT")
    public String citedChunkIds;
    public String modelName;
    public Integer tokenUsage;
    @Column(nullable = false)
    public Instant createdAt = Instant.now();
}
