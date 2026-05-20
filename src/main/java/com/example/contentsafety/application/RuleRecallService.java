package com.example.contentsafety.application;

import com.example.contentsafety.domain.model.RecallTextVariant;
import com.example.contentsafety.domain.model.RuleCoreHit;
import com.example.contentsafety.domain.model.RuleHit;
import com.example.contentsafety.infrastructure.rule.RuleCategoryAnnotator;
import com.example.contentsafety.infrastructure.rule.SensitiveWordIsolatedRuleCore;
import com.example.contentsafety.infrastructure.rule.StructuredRuleHeuristics;
import com.example.contentsafety.infrastructure.rule.TextNormalizationService;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class RuleRecallService {

    private final SensitiveWordIsolatedRuleCore ruleCore;
    private final StructuredRuleHeuristics structuredRuleHeuristics;
    private final RuleCategoryAnnotator annotator;
    private final TextNormalizationService normalizationService;

    public RuleRecallService(SensitiveWordIsolatedRuleCore ruleCore,
                             StructuredRuleHeuristics structuredRuleHeuristics,
                             RuleCategoryAnnotator annotator,
                             TextNormalizationService normalizationService) {
        this.ruleCore = ruleCore;
        this.structuredRuleHeuristics = structuredRuleHeuristics;
        this.annotator = annotator;
        this.normalizationService = normalizationService;
    }

    public RecallResult recall(String rawText) {
        List<RecallTextVariant> variants = normalizationService.buildRecallVariants(rawText);
        SensitiveWordIsolatedRuleCore.DetectionResult detectionResult = ruleCore.detect(variants);
        List<RuleCoreHit> mergedHits = mergeCoreHits(detectionResult.hits(), structuredRuleHeuristics.detect(variants));
        List<RuleHit> annotatedHits = annotator.annotate(mergedHits);
        String normalizedText = variants.stream()
                .filter(RecallTextVariant::normalized)
                .map(RecallTextVariant::text)
                .max(java.util.Comparator.comparingInt(String::length))
                .orElse(rawText == null ? "" : rawText);
        return new RecallResult(annotatedHits, mergedHits, normalizedText, variants);
    }

    private List<RuleCoreHit> mergeCoreHits(List<RuleCoreHit> a, List<RuleCoreHit> b) {
        Map<String, RuleCoreHit> merged = new LinkedHashMap<>();
        for (RuleCoreHit hit : a) {
            merged.putIfAbsent(keyOf(hit), hit);
        }
        for (RuleCoreHit hit : b) {
            merged.putIfAbsent(keyOf(hit), hit);
        }
        return new ArrayList<>(merged.values());
    }

    private String keyOf(RuleCoreHit hit) {
        return hit.matchedText() + "|" + hit.sourceVariant() + "|" + hit.evidence() + "|" + String.join(",", hit.tags());
    }

    public record RecallResult(List<RuleHit> hits,
                               List<RuleCoreHit> coreHits,
                               String normalizedText,
                               List<RecallTextVariant> variants) {
    }
}
