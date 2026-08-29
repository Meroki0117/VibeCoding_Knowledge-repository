package com.example.knowledge.dto;

public record AiAnswer(String content, int tokenUsage, String modelName, boolean knowledgeBased) {}
