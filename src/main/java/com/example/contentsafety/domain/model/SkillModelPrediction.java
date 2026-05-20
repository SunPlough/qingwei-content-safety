package com.example.contentsafety.domain.model;

import java.util.List;

public record SkillModelPrediction(
        boolean available,
        String skill,
        String predictedLabel,
        double confidence,
        double riskScore,
        List<String> evidence,
        String status
) {
    public static SkillModelPrediction unavailable(String skill, String status) {
        return new SkillModelPrediction(false, skill, "unavailable", 0.0, 0.0, List.of(), status);
    }
}
