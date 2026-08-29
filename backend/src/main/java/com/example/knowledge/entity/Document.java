package com.example.knowledge.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "documents", indexes = @Index(name = "idx_documents_user", columnList = "userId"))
public class Document {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @Column(nullable = false)
    public Long userId;
    @Column(nullable = false)
    public String title;
    @Column(nullable = false)
    public String sourceType;
    public String contentType;
    public String storagePath;
    @Lob
    public String content;
    @Column(nullable = false)
    public String status = "uploaded";
    public String failureReason;
    @Column(nullable = false)
    public Instant createdAt = Instant.now();
    @Column(nullable = false)
    public Instant updatedAt = Instant.now();
}
