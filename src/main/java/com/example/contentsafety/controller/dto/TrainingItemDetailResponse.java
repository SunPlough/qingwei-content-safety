package com.example.contentsafety.controller.dto;

public record TrainingItemDetailResponse(
        String id,
        String skill,
        String label,
        String source,
        String sourceFile,
        String text,
        String context,
        String reason
) {}
