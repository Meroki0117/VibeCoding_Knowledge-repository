package com.example.knowledge.dto;

public record Citation(Long chunkId, Long documentId, Integer chunkIndex, String documentTitle, String text) {}
