package com.example.contentsafety.domain.model;

public record RecallTextVariant(
        String name,
        String text,
        boolean normalized,
        String description
) {
}
