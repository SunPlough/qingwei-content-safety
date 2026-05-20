package com.example.contentsafety.controller;

import com.example.contentsafety.application.AgentReflectionService;
import com.example.contentsafety.application.ContentModerationService;
import com.example.contentsafety.application.EnvironmentDebugService;
import com.example.contentsafety.application.RuleTestFacadeService;
import com.example.contentsafety.controller.dto.*;
import com.example.contentsafety.domain.model.ModerationDecision;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping(value = "/api/v1/moderation", produces = MediaType.APPLICATION_JSON_VALUE + ";charset=UTF-8")
public class ModerationController {

    private final ContentModerationService contentModerationService;
    private final AgentReflectionService agentReflectionService;
    private final RuleTestFacadeService ruleTestFacadeService;
    private final EnvironmentDebugService environmentDebugService;

    public ModerationController(ContentModerationService contentModerationService,
                                AgentReflectionService agentReflectionService,
                                RuleTestFacadeService ruleTestFacadeService,
                                EnvironmentDebugService environmentDebugService) {
        this.contentModerationService = contentModerationService;
        this.agentReflectionService = agentReflectionService;
        this.ruleTestFacadeService = ruleTestFacadeService;
        this.environmentDebugService = environmentDebugService;
    }

    @PostMapping("/check")
    public ModerationResponse check(@Valid @RequestBody ModerationRequest request) {
        ModerationDecision decision = contentModerationService.moderate(request);
        return new ModerationResponse(
                decision.requestId(),
                decision.action(),
                decision.riskScore(),
                decision.reason(),
                decision.normalizedText(),
                decision.hits(),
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

    @PostMapping("/test-word")
    public TestWordResponse testWord(@Valid @RequestBody TestWordRequest request) {
        return ruleTestFacadeService.testFullPipeline(request);
    }

    @PostMapping("/test-word/rule-only")
    public RuleTestResponse testWordRuleOnly(@Valid @RequestBody TestWordRequest request) {
        return ruleTestFacadeService.testRuleOnly(request.text());
    }

    @PostMapping("/context-skill/select")
    public EnvironmentDebugResponse selectContextSkill(@Valid @RequestBody ModerationRequest request) {
        return environmentDebugService.selectEnvironment(request);
    }

    @PostMapping("/review-feedback")
    public Map<String, Object> reviewFeedback(@Valid @RequestBody ReviewFeedbackRequest request) {
        List<String> reflection = agentReflectionService.reflect(request);
        return Map.of("saved", true, "requestId", request.requestId(), "reflection", reflection);
    }
}
