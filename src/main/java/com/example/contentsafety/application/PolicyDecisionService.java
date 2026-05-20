package com.example.contentsafety.application;

import com.example.contentsafety.config.ContentSafetyProperties;
import com.example.contentsafety.controller.dto.ModerationRequest;
import com.example.contentsafety.domain.enums.DecisionAction;
import com.example.contentsafety.domain.model.ModerationDecision;
import com.example.contentsafety.domain.model.RuleHit;
import com.example.contentsafety.domain.model.SemanticAssessment;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
public class PolicyDecisionService {

    private final ContentSafetyProperties properties;

    public PolicyDecisionService(ContentSafetyProperties properties) {
        this.properties = properties;
    }

    public ModerationDecision decide(ModerationRequest request,
                                     List<RuleHit> hits,
                                     SemanticAssessment semanticAssessment,
                                     List<String> suggestions,
                                     String normalizedText) {
        double risk = semanticAssessment.score();
        DecisionAction action;
        String reason;

        if (risk >= properties.getDecision().getRejectThreshold()) {
            action = DecisionAction.REJECT;
            reason = "命中高风险规则或语义风险过高";
        } else if (!hits.isEmpty() || risk >= properties.getDecision().getReviewThreshold()) {
            action = DecisionAction.REVIEW;
            reason = "规则层命中或语义存在歧义，进入人审";
        } else {
            action = DecisionAction.PASS;
            reason = "未发现明显违规证据";
        }

        return new ModerationDecision(
                UUID.randomUUID().toString(),
                action,
                risk,
                reason,
                hits,
                semanticAssessment,
                suggestions,
                normalizedText
        );
    }
}
