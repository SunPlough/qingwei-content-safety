package com.example.contentsafety.domain.model;

import com.example.contentsafety.domain.enums.DetectionEnvironment;

import java.util.List;
import java.util.Map;

public record SemanticAssessment(
        double score,
        String rationale,
        DetectionEnvironment primaryEnvironment,
        double environmentConfidence,
        List<String> matchedSkills,
        List<String> environmentEvidence,
        List<String> memoryHints,
        Map<String, Double> environmentScores,
        String modelStatus,
        String modelLabel,
        double modelConfidence,
        List<String> modelEvidence
) {}
