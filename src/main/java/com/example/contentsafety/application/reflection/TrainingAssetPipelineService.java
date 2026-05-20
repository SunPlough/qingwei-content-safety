package com.example.contentsafety.application.reflection;

import com.example.contentsafety.config.ContentSafetyProperties;
import com.example.contentsafety.domain.model.reflection.HumanReviewRecord;
import com.example.contentsafety.domain.model.reflection.ReflectionAsset;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

@Service
public class TrainingAssetPipelineService {

    private final ContentSafetyProperties properties;
    private final ObjectMapper objectMapper;
    private final CopyOnWriteArrayList<ReflectionAsset> assets = new CopyOnWriteArrayList<>();
    private final CopyOnWriteArrayList<HumanReviewRecord> reviews = new CopyOnWriteArrayList<>();

    public TrainingAssetPipelineService(ContentSafetyProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        ensureDirs();
    }

    public List<ReflectionAsset> latestAssets(int limit) {
        return assets.stream().sorted((a, b) -> b.createdAt().compareTo(a.createdAt())).limit(Math.max(1, limit)).toList();
    }

    public List<HumanReviewRecord> latestReviews(int limit) {
        return reviews.stream().sorted((a, b) -> b.createdAt().compareTo(a.createdAt())).limit(Math.max(1, limit)).toList();
    }

    public ReflectionAsset saveReflectionAsset(ReflectionAsset asset) {
        assets.add(asset);
        writeAssetLine(asset);
        return asset;
    }

    public HumanReviewRecord review(String assetId, String caseId, String finalLabel, String note) {
        HumanReviewRecord record = new HumanReviewRecord(UUID.randomUUID().toString(), caseId, assetId, finalLabel, note, Instant.now());
        reviews.add(record);
        writeReviewLine(record);
        appendReviewedAssetToTrainingAssets(assetId, finalLabel, note);
        return record;
    }

    public ReflectionAsset createAsset(String caseId,
                                       String skill,
                                       String originalDecision,
                                       String reflectionJudgment,
                                       String correctedLabel,
                                       String rootCause,
                                       String speechAct,
                                       String targetType,
                                       double confidence,
                                       boolean shouldTrain,
                                       boolean requiresHumanCheck,
                                       List<String> variants) {
        return saveReflectionAsset(new ReflectionAsset(
                UUID.randomUUID().toString(),
                caseId,
                skill,
                originalDecision,
                reflectionJudgment,
                correctedLabel,
                rootCause,
                speechAct,
                targetType,
                confidence,
                shouldTrain,
                requiresHumanCheck,
                variants == null ? List.of() : variants,
                Instant.now()
        ));
    }

    private void appendReviewedAssetToTrainingAssets(String assetId, String finalLabel, String note) {
        ReflectionAsset asset = assets.stream().filter(item -> item.assetId().equals(assetId)).findFirst().orElse(null);
        if (asset == null) return;
        try {
            Path dir = Path.of(properties.getTrainer().getAssetDir());
            Files.createDirectories(dir);
            Path file = dir.resolve(asset.skill().toLowerCase() + "_reflection_assets.jsonl");
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("skill", asset.skill().toLowerCase());
            row.put("text", "[REFLECTION_CASE] " + asset.caseId());
            row.put("context", String.join("\n", List.of(
                    "reflection_judgment=" + asset.reflectionJudgment(),
                    "root_cause=" + asset.rootCause(),
                    "speech_act=" + asset.speechAct(),
                    "target_type=" + asset.targetType(),
                    "review_note=" + (note == null ? "" : note)
            )));
            row.put("label", finalLabel);
            row.put("reason", "来自离线反思+少量人工校验训练资产");
            row.put("source", "reflection_reviewed");
            Files.writeString(file, objectMapper.writeValueAsString(row) + System.lineSeparator(), StandardCharsets.UTF_8,
                    Files.exists(file) ? java.nio.file.StandardOpenOption.APPEND : java.nio.file.StandardOpenOption.CREATE);
        } catch (IOException ignored) {
        }
    }

    private void writeAssetLine(ReflectionAsset asset) {
        try {
            Path dir = Path.of(properties.getReflection().getOutputDir());
            Files.createDirectories(dir);
            Path file = dir.resolve("reflection_assets.jsonl");
            Files.writeString(file, objectMapper.writeValueAsString(asset) + System.lineSeparator(), StandardCharsets.UTF_8,
                    Files.exists(file) ? java.nio.file.StandardOpenOption.APPEND : java.nio.file.StandardOpenOption.CREATE);
        } catch (IOException ignored) {
        }
    }

    private void writeReviewLine(HumanReviewRecord record) {
        try {
            Path dir = Path.of(properties.getReflection().getOutputDir());
            Files.createDirectories(dir);
            Path file = dir.resolve("human_reviews.jsonl");
            Files.writeString(file, objectMapper.writeValueAsString(record) + System.lineSeparator(), StandardCharsets.UTF_8,
                    Files.exists(file) ? java.nio.file.StandardOpenOption.APPEND : java.nio.file.StandardOpenOption.CREATE);
        } catch (IOException ignored) {
        }
    }

    private void ensureDirs() {
        try {
            Files.createDirectories(Path.of(properties.getReflection().getOutputDir()));
        } catch (IOException ignored) {
        }
    }
}
