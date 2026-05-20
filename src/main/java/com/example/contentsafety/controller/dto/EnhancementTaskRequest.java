package com.example.contentsafety.controller.dto;

public record EnhancementTaskRequest(
        String skill,
        boolean includePrivate,
        boolean includeToxiCN,
        boolean forceRebuild
) {
}
