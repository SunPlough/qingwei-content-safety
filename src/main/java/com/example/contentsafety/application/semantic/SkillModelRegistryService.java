package com.example.contentsafety.application.semantic;

import com.example.contentsafety.config.ContentSafetyProperties;
import com.example.contentsafety.domain.enums.DetectionEnvironment;
import com.example.contentsafety.domain.model.SkillDeploymentManifest;
import com.example.contentsafety.domain.model.SkillModelManifest;
import com.example.contentsafety.domain.model.SkillModelStatus;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Service
public class SkillModelRegistryService {

    private final ContentSafetyProperties properties;
    private final ObjectMapper objectMapper;

    public SkillModelRegistryService(ContentSafetyProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    public Optional<SkillDeploymentManifest> loadDeployment(DetectionEnvironment environment) {
        if (environment == null || environment == DetectionEnvironment.GENERAL) {
            return Optional.empty();
        }
        Path path = deploymentManifestPath(environment);
        if (!Files.exists(path)) {
            return Optional.empty();
        }
        try {
            return Optional.of(objectMapper.readValue(path.toFile(), SkillDeploymentManifest.class));
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    public Optional<SkillModelManifest> loadLegacyManifest(DetectionEnvironment environment) {
        if (environment == null || environment == DetectionEnvironment.GENERAL) {
            return Optional.empty();
        }
        Path path = legacyManifestPath(environment);
        if (!Files.exists(path)) {
            return Optional.empty();
        }
        try {
            return Optional.of(objectMapper.readValue(path.toFile(), SkillModelManifest.class));
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    public List<SkillModelStatus> statuses() {
        List<SkillModelStatus> result = new ArrayList<>();
        for (DetectionEnvironment environment : List.of(DetectionEnvironment.GAMING, DetectionEnvironment.TRADING_PLATFORM, DetectionEnvironment.SOCIAL_PLATFORM)) {
            Optional<SkillDeploymentManifest> deployment = loadDeployment(environment);
            if (deployment.isPresent()) {
                SkillDeploymentManifest manifest = deployment.get();
                String note = manifest.note() == null ? "ONNX/Triton 训练产物已就绪" : manifest.note();
                if (manifest.tritonReady()) {
                    note = note + "；Triton 模型仓库可用";
                } else if (manifest.onnxReady()) {
                    note = note + "；本地 ONNX 推理可用";
                }
                result.add(new SkillModelStatus(
                        environment.name(),
                        true,
                        manifest.version() == null ? "transformers-peft-onnx" : manifest.version(),
                        manifest.trainedAt() == null ? Instant.EPOCH.toString() : manifest.trainedAt(),
                        manifest.sampleCount(),
                        deploymentManifestPath(environment).toString(),
                        note
                ));
                continue;
            }
            Optional<SkillModelManifest> legacy = loadLegacyManifest(environment);
            if (legacy.isPresent()) {
                SkillModelManifest manifest = legacy.get();
                result.add(new SkillModelStatus(
                        environment.name(),
                        true,
                        manifest.version() == null ? "legacy-manifest" : manifest.version(),
                        manifest.trainedAt() == null ? Instant.EPOCH.toString() : manifest.trainedAt(),
                        manifest.sampleCount(),
                        legacyManifestPath(environment).toString(),
                        "旧版轻量 manifest 模型，建议重新训练导出 ONNX/Triton"
                ));
                continue;
            }
            result.add(new SkillModelStatus(environment.name(), false, "-", "-", 0,
                    deploymentManifestPath(environment).toString(), "未训练，当前无 ONNX/Triton 产物"));
        }
        return result;
    }

    public Path deploymentManifestPath(DetectionEnvironment environment) {
        return Path.of(properties.getTrainer().getModelDir(), envFolder(environment), "deployment_manifest.json");
    }

    public Path legacyManifestPath(DetectionEnvironment environment) {
        return Path.of(properties.getTrainer().getModelDir(), envFolder(environment), "model_manifest.json");
    }

    private String envFolder(DetectionEnvironment environment) {
        return environment.name().toLowerCase(Locale.ROOT);
    }
}
