package com.example.contentsafety.application.reflection;

import com.example.contentsafety.domain.model.reflection.HumanReviewRecord;
import org.springframework.stereotype.Service;

@Service
public class HumanReviewService {

    private final TrainingAssetPipelineService trainingAssetPipelineService;

    public HumanReviewService(TrainingAssetPipelineService trainingAssetPipelineService) {
        this.trainingAssetPipelineService = trainingAssetPipelineService;
    }

    public HumanReviewRecord review(String assetId, String caseId, String finalLabel, String note) {
        return trainingAssetPipelineService.review(assetId, caseId, finalLabel, note);
    }
}
