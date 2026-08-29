package com.example.knowledge.dto;

import com.example.knowledge.entity.DocumentChunk;

public record RetrievedChunk(DocumentChunk metadata, String text, int score, String documentTitle) {}
