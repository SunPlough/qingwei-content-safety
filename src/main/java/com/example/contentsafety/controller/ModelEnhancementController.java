package com.example.contentsafety.controller;

import com.example.contentsafety.application.enhancement.ModelEnhancementService;
import com.example.contentsafety.config.ContentSafetyProperties;
import com.example.contentsafety.controller.dto.EnhancementStatusResponse;
import com.example.contentsafety.controller.dto.EnhancementTaskRequest;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping(value = "/api/v1/model-enhancement", produces = MediaType.APPLICATION_JSON_VALUE + ";charset=UTF-8")
public class ModelEnhancementController {

    private final ModelEnhancementService service;
    private final ContentSafetyProperties properties;

    public ModelEnhancementController(ModelEnhancementService service, ContentSafetyProperties properties) {
        this.service = service;
        this.properties = properties;
    }

    @GetMapping("/overview")
    public EnhancementStatusResponse overview() {
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("privateDir", properties.getEnhancement().getDatasets().getPrivateDir());
        config.put("toxicnDir", properties.getEnhancement().getDatasets().getToxicnDir());
        config.put("toxicloakcnDir", properties.getEnhancement().getDatasets().getToxicloakcnDir());
        config.put("pcrToxicnDir", properties.getEnhancement().getDatasets().getPcrToxicnDir());
        config.put("fusedDir", properties.getEnhancement().getDatasets().getFusedDir());
        config.put("teacherModel", properties.getEnhancement().getTeacher().getModel());
        config.put("teacherApiBase", properties.getEnhancement().getTeacher().getApiBase());
        config.put("c2tuEnabled", properties.getEnhancement().getC2tu().isEnabled());
        return new EnhancementStatusResponse(service.status(), service.datasetInventory(), config);
    }

    @GetMapping("/status")
    public Map<String, Object> status() {
        return service.status();
    }

    @PostMapping("/build-dataset")
    public Map<String, Object> buildDataset(@RequestBody(required = false) EnhancementTaskRequest request) {
        String skill = request == null ? "all" : request.skill();
        service.buildTrainingSet(skill, request == null || request.includePrivate(), request == null || request.includeToxiCN(), request != null && request.forceRebuild());
        return Map.of("accepted", true, "task", "build_dataset", "skill", skill == null ? "all" : skill);
    }

    @PostMapping("/evaluate")
    public Map<String, Object> evaluate(@RequestBody(required = false) EnhancementTaskRequest request) {
        String skill = request == null ? "all" : request.skill();
        service.runAdversarialEvaluation(skill);
        return Map.of("accepted", true, "task", "evaluate", "skill", skill == null ? "all" : skill);
    }

    @PostMapping("/teacher-review")
    public Map<String, Object> teacherReview(@RequestBody(required = false) EnhancementTaskRequest request) {
        String skill = request == null ? "all" : request.skill();
        service.runTeacherReview(skill);
        return Map.of("accepted", true, "task", "teacher_review", "skill", skill == null ? "all" : skill);
    }
}
