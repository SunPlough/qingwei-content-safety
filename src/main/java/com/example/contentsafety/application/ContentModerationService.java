package com.example.contentsafety.application;

import com.example.contentsafety.application.reflection.ReflectionMemoryService;
import com.example.contentsafety.controller.dto.ModerationRequest;
import com.example.contentsafety.domain.model.ModerationDecision;
import com.example.contentsafety.domain.model.RuleHit;
import com.example.contentsafety.domain.model.SemanticAssessment;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class ContentModerationService {

    private final RuleRecallService ruleRecallService;
    private final SemanticJudgeService semanticJudgeService;
    private final PolicyDecisionService policyDecisionService;
    private final ReflectionMemoryService reflectionMemoryService;

    public ContentModerationService(RuleRecallService ruleRecallService,
                                    SemanticJudgeService semanticJudgeService,
                                    PolicyDecisionService policyDecisionService,
                                    ReflectionMemoryService reflectionMemoryService) {
        this.ruleRecallService = ruleRecallService;
        this.semanticJudgeService = semanticJudgeService;
        this.policyDecisionService = policyDecisionService;
        this.reflectionMemoryService = reflectionMemoryService;
    }

    public ModerationDecision moderate(ModerationRequest request) {
        RuleRecallService.RecallResult recallResult = ruleRecallService.recall(request.text());
        List<RuleHit> hits = recallResult.hits();
        SemanticAssessment semanticAssessment = semanticJudgeService.assess(request, hits);
        List<String> suggestions = new ArrayList<>();
        if (hits.stream().anyMatch(RuleHit::normalized)) {
            suggestions.add("建议将归一化命中的词写入规避检测样本集");
        }
        if (!hits.isEmpty()) {
            suggestions.add("建议记录该样本上下文，供后续训练资产生成");
        }
        if (semanticAssessment.primaryEnvironment() != null) {
            suggestions.add("当前 Skill = " + semanticAssessment.primaryEnvironment().name());
        }
        if (semanticAssessment.modelStatus() != null && !semanticAssessment.modelStatus().isBlank()) {
            suggestions.add("二层模型状态 = " + semanticAssessment.modelStatus());
        }
        ModerationDecision decision = policyDecisionService.decide(request, hits, semanticAssessment, suggestions, recallResult.normalizedText());
        semanticJudgeService.remember(request, semanticAssessment, decision.action());

        reflectionMemoryService.append(
                request.text(),
                request.context(),
                request.safeSkill().isBlank() ? semanticAssessment.primaryEnvironment().name().toLowerCase() : request.safeSkill(),
                hits.stream().map(hit -> hit.category().name() + ":" + hit.matchedText()).distinct().limit(8).toList(),
                decision.action().name().toLowerCase(),
                decision.reason(),
                "moderation_runtime",
                null
        );
        return decision;
    }
}
