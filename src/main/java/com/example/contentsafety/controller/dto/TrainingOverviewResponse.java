package com.example.contentsafety.controller.dto;

import com.example.contentsafety.domain.model.SkillModelStatus;

import java.util.List;
import java.util.Map;

public record TrainingOverviewResponse(
        String uiMode,
        boolean trainerEnabled,
        Map<String, Object> trainerConfig,
        List<SkillModelStatus> models,
        Map<String, Object> jobStatus
) {}
