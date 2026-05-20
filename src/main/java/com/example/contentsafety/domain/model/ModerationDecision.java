package com.example.contentsafety.domain.model;

import com.example.contentsafety.domain.enums.DecisionAction;

import java.util.List;

public record ModerationDecision(
        String requestId,
        DecisionAction action,
        double riskScore,
        String reason,
        List<RuleHit> hits,
        SemanticAssessment semanticAssessment,
        List<String> agentSuggestions,
        String normalizedText
) {
}
