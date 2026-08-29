package com.example.knowledge.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(
        name = "qa_session_summaries",
        uniqueConstraints = @UniqueConstraint(name = "uk_qa_summary_session_user", columnNames = {"sessionId", "userId"}),
        indexes = @Index(name = "idx_qa_summary_user", columnList = "userId")
)
public class QaSessionSummary {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @Column(nullable = false)
    public Long userId;
    @Column(nullable = false)
    public Long sessionId;
    @Lob @Column(nullable = false, columnDefinition = "LONGTEXT")
    public String summary;
    public Long lastMessageId;
    @Column(nullable = false)
    public Instant updatedAt = Instant.now();
}
