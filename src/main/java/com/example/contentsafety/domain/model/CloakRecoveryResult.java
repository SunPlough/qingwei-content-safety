package com.example.contentsafety.domain.model;

import java.util.List;

public record CloakRecoveryResult(
        boolean recovered,
        String recoveredText,
        List<String> evidence,
        List<String> recoveredCandidates
) {
}
