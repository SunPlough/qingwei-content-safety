package com.example.contentsafety.domain.model.reflection;

import java.time.Instant;
import java.util.List;

public record ReflectionMemoryCase(
        String caseId,
        String text,
        String context,
        String selectedSkill,
        List<String> ruleEvidence,
        String originalDecision,
        String originalReason,
        String source,
        String humanLabel,
        Instant createdAt
) {
}
