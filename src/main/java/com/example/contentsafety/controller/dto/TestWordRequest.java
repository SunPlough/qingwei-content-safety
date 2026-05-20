package com.example.contentsafety.controller.dto;

import jakarta.validation.constraints.NotBlank;

public record TestWordRequest(
        @NotBlank String text,
        String skill,
        String context
) {}
