package com.example.contentsafety.controller.dto.reflection;

import jakarta.validation.constraints.NotBlank;

public record HumanReviewSubmitRequest(
        @NotBlank String assetId,
        @NotBlank String caseId,
        @NotBlank String finalLabel,
        String note
) {
}
