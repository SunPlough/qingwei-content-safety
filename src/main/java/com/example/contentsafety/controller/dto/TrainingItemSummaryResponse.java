package com.example.contentsafety.controller.dto;

public record TrainingItemSummaryResponse(
        String id,
        String skill,
        String label,
        String source,
        String sourceFile,
        String textPreview,
        boolean hasContext
) {}
