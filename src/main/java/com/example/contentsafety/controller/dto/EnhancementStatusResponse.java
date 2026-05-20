package com.example.contentsafety.controller.dto;

import java.util.List;
import java.util.Map;

public record EnhancementStatusResponse(
        Map<String, Object> taskStatus,
        List<Map<String, Object>> datasets,
        Map<String, Object> config
) {
}
