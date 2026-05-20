package com.example.contentsafety.domain.model;

import java.util.List;

public record ConversationStructureFeatures(
        int replySignals,
        int mentionSignals,
        int disputeSignals,
        int turnCount,
        List<String> featureTokens,
        List<String> evidence
) {
}
