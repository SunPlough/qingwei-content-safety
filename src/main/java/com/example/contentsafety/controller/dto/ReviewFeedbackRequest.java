package com.example.contentsafety.controller.dto;

import com.example.contentsafety.domain.enums.DecisionAction;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record ReviewFeedbackRequest(
        @NotBlank String requestId,
        @NotBlank String originalText,
        @NotNull DecisionAction finalAction,
        @NotBlank String reviewer,
        String reason,
        String suggestedCategory,
        String suggestedWord
) {
}
