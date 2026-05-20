package com.example.contentsafety.controller.dto.reflection;

import java.time.Instant;
import java.util.List;

public record ReflectionAssetResponse(
        String assetId,
        String caseId,
        String skill,
        String originalDecision,
        String reflectionJudgment,
        String correctedLabel,
        String rootCause,
        String speechAct,
        String targetType,
        double confidence,
        boolean shouldTrain,
        boolean requiresHumanCheck,
        List<String> variants,
        Instant createdAt
) {
}
