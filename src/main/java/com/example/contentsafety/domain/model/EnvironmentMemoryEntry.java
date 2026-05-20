package com.example.contentsafety.domain.model;

import com.example.contentsafety.domain.enums.DecisionAction;
import com.example.contentsafety.domain.enums.DetectionEnvironment;

import java.time.Instant;

public record EnvironmentMemoryEntry(
        String memoryKey,
        DetectionEnvironment environment,
        double confidence,
        DecisionAction finalAction,
        String snippet,
        Instant createdAt
) {
}
