package com.example.contentsafety.controller;

import com.example.contentsafety.application.reflection.OfflineReflectionService;
import com.example.contentsafety.application.reflection.ReflectionMemoryService;
import com.example.contentsafety.application.reflection.TrainingAssetPipelineService;
import com.example.contentsafety.controller.dto.reflection.ReflectionAssetResponse;
import com.example.contentsafety.domain.model.reflection.ReflectionMemoryCase;
import com.example.contentsafety.domain.model.reflection.ReflectionRuntimeConfig;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping(value = "/api/v1/reflection", produces = MediaType.APPLICATION_JSON_VALUE + ";charset=UTF-8")
public class ReflectionController {

    private final OfflineReflectionService offlineReflectionService;
    private final ReflectionMemoryService reflectionMemoryService;
    private final TrainingAssetPipelineService trainingAssetPipelineService;

    public ReflectionController(OfflineReflectionService offlineReflectionService,
                                ReflectionMemoryService reflectionMemoryService,
                                TrainingAssetPipelineService trainingAssetPipelineService) {
        this.offlineReflectionService = offlineReflectionService;
        this.reflectionMemoryService = reflectionMemoryService;
        this.trainingAssetPipelineService = trainingAssetPipelineService;
    }

    @GetMapping("/memory")
    public List<ReflectionMemoryCase> memory(@RequestParam(defaultValue = "20") int limit) {
        return reflectionMemoryService.latest(limit);
    }

    @PostMapping("/run")
    public Map<String, Object> run() {
        return offlineReflectionService.startReflectLatest();
    }

    @GetMapping("/status")
    public Map<String, Object> status() {
        return offlineReflectionService.status();
    }

    @GetMapping("/config")
    public ReflectionRuntimeConfig config() {
        return offlineReflectionService.config();
    }

    @PostMapping("/config")
    public ReflectionRuntimeConfig saveConfig(@RequestBody ReflectionRuntimeConfig update) {
        return offlineReflectionService.updateConfig(update);
    }

    @GetMapping("/assets")
    public List<ReflectionAssetResponse> assets(@RequestParam(defaultValue = "20") int limit) {
        return trainingAssetPipelineService.latestAssets(limit).stream()
                .map(asset -> new ReflectionAssetResponse(
                        asset.assetId(), asset.caseId(), asset.skill(), asset.originalDecision(),
                        asset.reflectionJudgment(), asset.correctedLabel(), asset.rootCause(),
                        asset.speechAct(), asset.targetType(), asset.confidence(), asset.shouldTrain(),
                        asset.requiresHumanCheck(), asset.variants(), asset.createdAt()))
                .toList();
    }
}
