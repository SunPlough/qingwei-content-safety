package com.example.contentsafety.application;

import com.example.contentsafety.controller.dto.*;
import com.example.contentsafety.domain.model.ModerationDecision;
import com.example.contentsafety.domain.model.RuleHit;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class RuleTestFacadeService {

    private final RuleRecallService ruleRecallService;
    private final ContentModerationService contentModerationService;

    public RuleTestFacadeService(RuleRecallService ruleRecallService,
                                 ContentModerationService contentModerationService) {
        this.ruleRecallService = ruleRecallService;
        this.contentModerationService = contentModerationService;
    }

    public RuleTestResponse testRuleOnly(String text) {
        RuleRecallService.RecallResult recallResult = ruleRecallService.recall(text);
        List<RuleHit> hits = recallResult.hits();
        return new RuleTestResponse(
                "isolated-sensitive-word-core+structured-heuristics",
                text,
                recallResult.normalizedText(),
                !recallResult.coreHits().isEmpty(),
                recallResult.coreHits().size(),
                recallResult.coreHits().stream().map(hit -> hit.matchedText()).distinct().toList(),
                groupByCategory(hits),
                recallResult.variants(),
                recallResult.coreHits(),
                hits
        );
    }

    public TestWordResponse testFullPipeline(TestWordRequest request) {
        ModerationDecision decision = contentModerationService.moderate(new ModerationRequest(request.text(), request.skill(), request.context()));
        List<RuleHit> hits = decision.hits();
        return new TestWordResponse(
                request.text(),
                decision.normalizedText(),
                !hits.isEmpty(),
                hits.size(),
                hits.stream().map(RuleHit::matchedText).distinct().toList(),
                groupByCategory(hits),
                hits,
                decision.action(),
                decision.riskScore(),
                decision.reason(),
                decision.semanticAssessment().score(),
                decision.semanticAssessment().rationale(),
                decision.semanticAssessment().primaryEnvironment(),
                decision.semanticAssessment().environmentConfidence(),
                decision.semanticAssessment().matchedSkills(),
                decision.semanticAssessment().environmentEvidence(),
                decision.semanticAssessment().memoryHints(),
                decision.semanticAssessment().environmentScores(),
                decision.semanticAssessment().modelStatus(),
                decision.semanticAssessment().modelLabel(),
                decision.semanticAssessment().modelConfidence(),
                decision.semanticAssessment().modelEvidence(),
                decision.agentSuggestions()
        );
    }

    private Map<String, List<String>> groupByCategory(List<RuleHit> hits) {
        Map<String, List<String>> grouped = new LinkedHashMap<>();
        hits.stream()
                .collect(java.util.stream.Collectors.groupingBy(
                        hit -> hit.category().name(),
                        LinkedHashMap::new,
                        java.util.stream.Collectors.mapping(RuleHit::matchedText,
                                java.util.stream.Collectors.collectingAndThen(
                                        java.util.stream.Collectors.toList(),
                                        list -> list.stream().distinct().toList()))))
                .forEach(grouped::put);
        return grouped;
    }
}
