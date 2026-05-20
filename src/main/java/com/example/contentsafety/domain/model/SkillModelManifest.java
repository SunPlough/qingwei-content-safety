package com.example.contentsafety.domain.model;

import java.util.List;
import java.util.Map;

public record SkillModelManifest(
        String skill,
        List<String> labels,
        int maxSeqLen,
        int embeddingDim,
        Map<String, Integer> vocab,
        List<List<Double>> embedding,
        List<List<Double>> linearWeight,
        List<Double> linearBias,
        String version,
        String trainedAt,
        int sampleCount
) {}
