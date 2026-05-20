package com.example.contentsafety.controller.dto;

import com.example.contentsafety.domain.model.RecallTextVariant;
import com.example.contentsafety.domain.model.RuleCoreHit;
import com.example.contentsafety.domain.model.RuleHit;

import java.util.List;
import java.util.Map;

public record RuleTestResponse(
        String engineMode,
        String originalText,
        String normalizedText,
        boolean hit,
        int hitCount,
        List<String> matchedWords,
        Map<String, List<String>> hitsByCategory,
        List<RecallTextVariant> recallVariants,
        List<RuleCoreHit> coreHits,
        List<RuleHit> hits
) {
}
