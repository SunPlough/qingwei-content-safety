package com.example.contentsafety.controller.dto;

import java.util.List;

public record TrainingItemsResponse(
        String skill,
        int total,
        List<TrainingItemSummaryResponse> items
) {}
