package com.example.knowledge.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "users", indexes = @Index(name = "idx_users_email", columnList = "email", unique = true))
public class User {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @Column(nullable = false, unique = true)
    public String email;
    @Column(nullable = false)
    public String passwordHash;
    @Column(nullable = false)
    public String displayName;
    public String avatarUrl;
    @Column(nullable = false)
    public String role = "USER";
    @Column(nullable = false)
    public Instant createdAt = Instant.now();
}
