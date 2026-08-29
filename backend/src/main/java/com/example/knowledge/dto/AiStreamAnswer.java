package com.example.knowledge.dto;

public record AiStreamAnswer(String content, int tokenUsage, String modelName, boolean knowledgeBased) {}
