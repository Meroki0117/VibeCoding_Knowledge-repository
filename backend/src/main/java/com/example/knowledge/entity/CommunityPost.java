package com.example.knowledge.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "community_posts", indexes = @Index(name = "idx_posts_visibility", columnList = "visibility"))
public class CommunityPost {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @Column(nullable = false)
    public Long userId;
    @Column(nullable = false)
    public String title;
    @Lob @Column(nullable = false)
    public String content;
    @Column(nullable = false)
    public String visibility = "PUBLIC";
    @Column(nullable = false)
    public Instant createdAt = Instant.now();
    @Column(nullable = false)
    public Instant updatedAt = Instant.now();
}
