package com.example.contentsafety.domain.model;

public record SkillModelStatus(
        String skill,
        boolean trained,
        String version,
        String trainedAt,
        int sampleCount,
        String manifestPath,
        String note
) {}
