package com.example.contentsafety.application;

import com.example.contentsafety.controller.dto.ModerationRequest;
import com.example.contentsafety.domain.enums.DecisionAction;
import com.example.contentsafety.domain.model.RuleHit;
import com.example.contentsafety.domain.model.SemanticAssessment;

import java.util.List;

public interface SemanticJudgeService {

    SemanticAssessment assess(ModerationRequest request, List<RuleHit> hits);

    default void remember(ModerationRequest request, SemanticAssessment assessment, DecisionAction finalAction) {
        // no-op for non-memory implementations
    }
}
