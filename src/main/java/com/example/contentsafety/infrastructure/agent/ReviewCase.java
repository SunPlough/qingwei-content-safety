package com.example.contentsafety.infrastructure.agent;

import com.example.contentsafety.domain.enums.DecisionAction;

public record ReviewCase(
        String requestId,
        String originalText,
        DecisionAction finalAction,
        String reviewer,
        String reason,
        String suggestedCategory,
        String suggestedWord
) {
}
