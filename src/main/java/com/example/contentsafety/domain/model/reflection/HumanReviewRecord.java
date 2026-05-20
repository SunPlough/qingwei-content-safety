package com.example.contentsafety.domain.model.reflection;

import java.time.Instant;

public record HumanReviewRecord(
        String reviewId,
        String caseId,
        String assetId,
        String finalLabel,
        String note,
        Instant createdAt
) {
}
