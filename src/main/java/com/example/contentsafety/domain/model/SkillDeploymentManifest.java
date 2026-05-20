package com.example.contentsafety.domain.model;

public record SkillDeploymentManifest(
        String skill,
        String version,
        String trainedAt,
        int sampleCount,
        String baseModel,
        boolean usePeft,
        String runtimeType,
        boolean onnxReady,
        String onnxDir,
        boolean tritonReady,
        String tritonModelName,
        String note
) {}
