package com.example.knowledge.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "notes", indexes = @Index(name = "idx_notes_user", columnList = "userId"))
public class Note {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @Column(nullable = false)
    public Long userId;
    @Column(nullable = false)
    public String title;
    @Lob @Column(nullable = false, columnDefinition = "LONGTEXT")
    public String content;
    @Column(nullable = false)
    public Integer fontSize = 16;
    @Column(nullable = false, length = 32)
    public String color = "#18212f";
    @Column(nullable = false)
    public Instant createdAt = Instant.now();
    @Column(nullable = false)
    public Instant updatedAt = Instant.now();
}
