package com.example.contentsafety.domain.model;

import com.example.contentsafety.domain.enums.DetectionEnvironment;

import java.util.List;
import java.util.Map;

public record EnvironmentSelection(
        DetectionEnvironment primaryEnvironment,
        double confidence,
        Map<String, Double> environmentScores,
        List<String> matchedSkills,
        List<String> evidence,
        List<String> memoryHints
) {
}
