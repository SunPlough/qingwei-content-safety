package com.example.contentsafety.controller.dto;

import jakarta.validation.constraints.NotBlank;

public record TrainingAssetRequest(
        @NotBlank String skill,
        @NotBlank String text,
        String context,
        @NotBlank String label,
        String reason
) {}
