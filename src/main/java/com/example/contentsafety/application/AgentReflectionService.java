package com.example.contentsafety.application;

import com.example.contentsafety.controller.dto.ReviewFeedbackRequest;
import com.example.contentsafety.infrastructure.agent.MemoryStore;
import com.example.contentsafety.infrastructure.agent.ReviewCase;
import com.example.contentsafety.infrastructure.agent.SkillRegistry;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class AgentReflectionService {

    private final MemoryStore memoryStore;
    private final SkillRegistry skillRegistry;

    public AgentReflectionService(MemoryStore memoryStore, SkillRegistry skillRegistry) {
        this.memoryStore = memoryStore;
        this.skillRegistry = skillRegistry;
    }

    public List<String> reflect(ReviewFeedbackRequest request) {
        ReviewCase reviewCase = new ReviewCase(
                request.requestId(),
                request.originalText(),
                request.finalAction(),
                request.reviewer(),
                request.reason(),
                request.suggestedCategory(),
                request.suggestedWord()
        );
        memoryStore.save(reviewCase);
        return skillRegistry.runAll(reviewCase);
    }
}
