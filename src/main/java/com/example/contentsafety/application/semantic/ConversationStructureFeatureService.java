package com.example.contentsafety.application.semantic;

import com.example.contentsafety.domain.enums.DetectionEnvironment;
import com.example.contentsafety.domain.model.ConversationStructureFeatures;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class ConversationStructureFeatureService {

    public ConversationStructureFeatures extract(DetectionEnvironment environment, List<String> contextLines) {
        if (environment != DetectionEnvironment.SOCIAL_PLATFORM || contextLines == null || contextLines.isEmpty()) {
            return new ConversationStructureFeatures(0, 0, 0, contextLines == null ? 0 : contextLines.size(), List.of(), List.of());
        }
        int replySignals = 0;
        int mentionSignals = 0;
        int disputeSignals = 0;
        List<String> evidence = new ArrayList<>();
        for (String line : contextLines) {
            if (line == null) {
                continue;
            }
            String item = line.trim();
            if (item.startsWith("回复") || item.startsWith("回") || item.contains("//@")) {
                replySignals++;
            }
            if (item.contains("@") || item.contains("艾特")) {
                mentionSignals++;
            }
            if (item.contains("别洗") || item.contains("挂人") || item.contains("网暴") || item.contains("开盒") || item.contains("冲他") || item.contains("互喷")) {
                disputeSignals++;
            }
        }
        if (replySignals > 0) {
            evidence.add("社交Skill检测到回复链条");
        }
        if (mentionSignals > 0) {
            evidence.add("社交Skill检测到@或点名目标");
        }
        if (disputeSignals > 0) {
            evidence.add("社交Skill检测到争执/挂人/群体施压线索");
        }
        List<String> tokens = new ArrayList<>();
        if (replySignals > 0) {
            tokens.add("[SOCIAL_REPLY_CHAIN]");
        }
        if (mentionSignals > 0) {
            tokens.add("[SOCIAL_TARGET_MENTION]");
        }
        if (disputeSignals > 0) {
            tokens.add("[SOCIAL_DISPUTE_SIGNAL]");
        }
        return new ConversationStructureFeatures(replySignals, mentionSignals, disputeSignals, contextLines.size(), tokens, evidence);
    }
}
