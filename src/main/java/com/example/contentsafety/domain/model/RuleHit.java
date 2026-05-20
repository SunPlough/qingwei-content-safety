package com.example.contentsafety.domain.model;

import com.example.contentsafety.domain.enums.RuleCategory;

import java.util.List;

public record RuleHit(
        RuleCategory category,
        String matchedText,
        String sourceVariant,
        boolean normalized,
        String evidence,
        List<String> tags
) {
}
