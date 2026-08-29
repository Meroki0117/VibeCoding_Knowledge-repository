package com.example.knowledge.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "post_comments", indexes = @Index(name = "idx_comments_post", columnList = "postId"))
public class PostComment {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @Column(nullable = false)
    public Long postId;
    @Column(nullable = false)
    public Long userId;
    @Lob @Column(nullable = false)
    public String content;
    @Column(nullable = false)
    public Instant createdAt = Instant.now();
}
