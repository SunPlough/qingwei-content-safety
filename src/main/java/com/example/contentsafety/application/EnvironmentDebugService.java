package com.example.contentsafety.application;

import com.example.contentsafety.application.semantic.EnvironmentSkillRouter;
import com.example.contentsafety.controller.dto.EnvironmentDebugResponse;
import com.example.contentsafety.controller.dto.ModerationRequest;
import com.example.contentsafety.domain.model.EnvironmentSelection;
import org.springframework.stereotype.Service;

@Service
public class EnvironmentDebugService {

    private final RuleRecallService ruleRecallService;
    private final EnvironmentSkillRouter environmentSkillRouter;

    public EnvironmentDebugService(RuleRecallService ruleRecallService, EnvironmentSkillRouter environmentSkillRouter) {
        this.ruleRecallService = ruleRecallService;
        this.environmentSkillRouter = environmentSkillRouter;
    }

    public EnvironmentDebugResponse selectEnvironment(ModerationRequest request) {
        RuleRecallService.RecallResult recallResult = ruleRecallService.recall(request.text());
        EnvironmentSelection selection = environmentSkillRouter.select(request, recallResult.hits());
        return new EnvironmentDebugResponse(
                selection.primaryEnvironment(),
                selection.confidence(),
                selection.environmentScores(),
                selection.matchedSkills(),
                selection.evidence(),
                selection.memoryHints()
        );
    }
}
