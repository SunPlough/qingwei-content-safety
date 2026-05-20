package com.example.contentsafety.domain.model;

import com.example.contentsafety.domain.enums.DetectionEnvironment;

import java.util.List;

public record EnvironmentSignal(
        String skillName,
        DetectionEnvironment environment,
        double score,
        List<String> evidence
) {
}
