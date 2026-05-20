package com.example.contentsafety.controller;

import com.example.contentsafety.application.reflection.TrainingAssetPipelineService;
import com.example.contentsafety.application.semantic.SkillModelRegistryService;
import com.example.contentsafety.application.training.SkillTrainingService;
import com.example.contentsafety.config.ContentSafetyProperties;
import com.example.contentsafety.controller.dto.*;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping(value = "/api/v1/training", produces = MediaType.APPLICATION_JSON_VALUE + ";charset=UTF-8")
public class TrainingController {

    private final SkillTrainingService trainingService;
    private final SkillModelRegistryService registryService;
    private final ContentSafetyProperties properties;
    private final TrainingAssetPipelineService trainingAssetPipelineService;

    public TrainingController(SkillTrainingService trainingService,
                              SkillModelRegistryService registryService,
                              ContentSafetyProperties properties,
                              TrainingAssetPipelineService trainingAssetPipelineService) {
        this.trainingService = trainingService;
        this.registryService = registryService;
        this.properties = properties;
        this.trainingAssetPipelineService = trainingAssetPipelineService;
    }

    @GetMapping("/overview")
    public TrainingOverviewResponse overview() {
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("datasetDir", properties.getTrainer().getDatasetDir());
        config.put("assetDir", properties.getTrainer().getAssetDir());
        config.put("modelDir", properties.getTrainer().getModelDir());
        config.put("epochs", properties.getTrainer().getEpochs());
        config.put("batchSize", properties.getTrainer().getBatchSize());
        config.put("learningRate", properties.getTrainer().getLearningRate());
        config.put("baseModel", properties.getTrainer().getBaseModel());
        config.put("usePeft", properties.getTrainer().isUsePeft());
        config.put("inferenceProvider", properties.getTrainer().getInferenceProvider());
        config.put("reflectionOutputDir", properties.getReflection().getOutputDir());
        config.put("recentReflectionAssets", trainingAssetPipelineService.latestAssets(5).size());
        return new TrainingOverviewResponse(
                properties.getUi().getMode(),
                properties.getTrainer().isEnabled(),
                config,
                registryService.statuses(),
                trainingService.status()
        );
    }

    @GetMapping("/status")
    public Map<String, Object> status() {
        return trainingService.status();
    }

    @PostMapping("/start")
    public Map<String, Object> start(@RequestBody(required = false) TrainingRequest request) {
        String skill = request == null ? "all" : request.skill();
        boolean resetBeforeTrain = request != null && request.resetBeforeTrain();
        trainingService.startTraining(skill, resetBeforeTrain);
        return Map.of("accepted", true, "skill", skill == null ? "all" : skill, "resetBeforeTrain", resetBeforeTrain);
    }

    @PostMapping("/reinforce")
    public Map<String, Object> reinforce(@RequestBody(required = false) TrainingRequest request) {
        String skill = request == null ? "all" : request.skill();
        trainingService.startTraining(skill, false);
        return Map.of("accepted", true, "mode", "reinforce", "skill", skill == null ? "all" : skill);
    }

    @PostMapping("/reset")
    public Map<String, Object> reset(@RequestBody(required = false) TrainingResetRequest request) {
        String skill = request == null ? "all" : request.skill();
        boolean clearAssets = request != null && request.clearAssets();
        trainingService.reset(skill, clearAssets);
        return Map.of("reset", true, "skill", skill == null ? "all" : skill, "clearAssets", clearAssets);
    }

    @GetMapping("/dataset/sample")
    public Map<String, Object> sample(@RequestParam(defaultValue = "gaming") String skill) {
        return Map.of("skill", skill, "lines", trainingService.datasetPreview(skill));
    }

    @GetMapping("/items")
    public TrainingItemsResponse items(@RequestParam(defaultValue = "gaming") String skill) {
        var items = trainingService.listItems(skill);
        return new TrainingItemsResponse(skill, items.size(), items);
    }

    @GetMapping("/items/{id}")
    public TrainingItemDetailResponse itemDetail(@PathVariable String id,
                                                 @RequestParam(defaultValue = "gaming") String skill) {
        return trainingService.findItem(skill, id);
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, Object> importDataset(@RequestParam(defaultValue = "gaming") String skill,
                                             @RequestPart("file") MultipartFile file) {
        return trainingService.importDataset(skill, file);
    }

    @PostMapping("/assets")
    public Map<String, Object> appendAsset(@Valid @RequestBody TrainingAssetRequest request) {
        trainingService.appendAsset(request);
        return Map.of("saved", true, "skill", request.skill(), "label", request.label());
    }
}
