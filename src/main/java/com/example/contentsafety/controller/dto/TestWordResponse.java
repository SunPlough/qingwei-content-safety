package com.example.contentsafety.controller.dto;

import com.example.contentsafety.domain.enums.DecisionAction;
import com.example.contentsafety.domain.enums.DetectionEnvironment;
import com.example.contentsafety.domain.model.RuleHit;

import java.util.List;
import java.util.Map;

public record TestWordResponse(
        String originalText,
        String normalizedText,
        boolean hit,
        int hitCount,
        List<String> matchedWords,
        Map<String, List<String>> hitsByCategory,
        List<RuleHit> hits,
        DecisionAction action,
        double riskScore,
        String reason,
        double semanticScore,
        String semanticRationale,
        DetectionEnvironment selectedEnvironment,
        double environmentConfidence,
        List<String> matchedSkills,
        List<String> environmentEvidence,
        List<String> memoryHints,
        Map<String, Double> environmentScores,
        String modelStatus,
        String modelLabel,
        double modelConfidence,
        List<String> modelEvidence,
        List<String> agentSuggestions
) {}
