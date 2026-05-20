package com.example.contentsafety.domain.model.reflection;

import java.time.Instant;
import java.util.List;

public record ReflectionAsset(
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
