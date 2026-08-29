package com.example.knowledge.security;

public record CurrentUser(Long id, String email, String displayName, String role, String avatarUrl) {}
