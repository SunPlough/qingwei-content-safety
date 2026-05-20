package com.example.contentsafety.controller.dto;

import jakarta.validation.constraints.NotBlank;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public record ModerationRequest(
        @NotBlank String text,
        String skill,
        String context
) {
    public String safeSkill() {
        return skill == null ? "" : skill.trim().toLowerCase(Locale.ROOT);
    }

    public List<String> contextLines() {
        if (context == null || context.isBlank()) {
            return List.of();
        }
        return Arrays.stream(context.split("\r?\n"))
                .map(String::trim)
                .filter(item -> !item.isBlank())
                .toList();
    }
}
