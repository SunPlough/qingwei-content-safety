package com.example.contentsafety.domain.model;

import java.util.List;

public record RuleCoreHit(
        String matchedText,
        String sourceVariant,
        boolean normalized,
        String evidence,
        List<String> tags
) {
}
