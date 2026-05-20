package com.example.contentsafety.controller.dto;

import com.example.contentsafety.domain.enums.DetectionEnvironment;

import java.util.List;
import java.util.Map;

public record EnvironmentDebugResponse(
        DetectionEnvironment selectedEnvironment,
        double environmentConfidence,
        Map<String, Double> environmentScores,
        List<String> matchedSkills,
        List<String> environmentEvidence,
        List<String> memoryHints
) {
}
