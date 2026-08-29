package com.example.knowledge.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "document_chunks", indexes = {
        @Index(name = "idx_chunks_user", columnList = "userId"),
        @Index(name = "idx_chunks_document", columnList = "documentId")
})
public class DocumentChunk {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @Column(nullable = false)
    public Long userId;
    @Column(nullable = false)
    public Long documentId;
    @Column(nullable = false)
    public Integer chunkIndex;
    @Column(nullable = false)
    public String redisKey;
    @Column(nullable = false)
    public Integer charCount = 0;
    @Column(nullable = false)
    public Integer byteCount = 0;
    @Column(length = 300)
    public String preview;
    @Lob
    public String embeddingJson;
}
