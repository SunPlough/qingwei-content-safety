package com.example.contentsafety.controller;

import com.example.contentsafety.application.reflection.HumanReviewService;
import com.example.contentsafety.application.reflection.TrainingAssetPipelineService;
import com.example.contentsafety.controller.dto.reflection.HumanReviewSubmitRequest;
import com.example.contentsafety.domain.model.reflection.HumanReviewRecord;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping(value = "/api/v1/human-review", produces = MediaType.APPLICATION_JSON_VALUE + ";charset=UTF-8")
public class HumanReviewController {

    private final HumanReviewService humanReviewService;
    private final TrainingAssetPipelineService trainingAssetPipelineService;

    public HumanReviewController(HumanReviewService humanReviewService,
                                 TrainingAssetPipelineService trainingAssetPipelineService) {
        this.humanReviewService = humanReviewService;
        this.trainingAssetPipelineService = trainingAssetPipelineService;
    }

    @PostMapping("/submit")
    public HumanReviewRecord submit(@Valid @RequestBody HumanReviewSubmitRequest request) {
        return humanReviewService.review(request.assetId(), request.caseId(), request.finalLabel(), request.note());
    }

    @GetMapping("/latest")
    public List<HumanReviewRecord> latest(@RequestParam(defaultValue = "20") int limit) {
        return trainingAssetPipelineService.latestReviews(limit);
    }
}
