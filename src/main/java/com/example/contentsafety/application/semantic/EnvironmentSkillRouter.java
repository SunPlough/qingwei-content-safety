package com.example.contentsafety.application.semantic;

import com.example.contentsafety.controller.dto.ModerationRequest;
import com.example.contentsafety.domain.enums.DecisionAction;
import com.example.contentsafety.domain.enums.DetectionEnvironment;
import com.example.contentsafety.domain.model.EnvironmentMemoryEntry;
import com.example.contentsafety.domain.model.EnvironmentSelection;
import com.example.contentsafety.domain.model.EnvironmentSignal;
import com.example.contentsafety.domain.model.RuleHit;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.*;

@Service
public class EnvironmentSkillRouter {

    private final List<DetectionEnvironmentSkill> skills;
    private final EnvironmentMemoryStore memoryStore;

    public EnvironmentSkillRouter(List<DetectionEnvironmentSkill> skills, EnvironmentMemoryStore memoryStore) {
        this.skills = skills;
        this.memoryStore = memoryStore;
    }

    public EnvironmentSelection select(ModerationRequest request, List<RuleHit> hits) {
        Map<DetectionEnvironment, Double> scores = new EnumMap<>(DetectionEnvironment.class);
        Map<DetectionEnvironment, Set<String>> skillNames = new EnumMap<>(DetectionEnvironment.class);
        Map<DetectionEnvironment, List<String>> evidence = new EnumMap<>(DetectionEnvironment.class);

        for (DetectionEnvironment environment : DetectionEnvironment.values()) {
            scores.put(environment, environment == DetectionEnvironment.GENERAL ? 0.10 : 0.0);
            skillNames.put(environment, new LinkedHashSet<>());
            evidence.put(environment, new ArrayList<>());
        }

        for (DetectionEnvironmentSkill skill : skills) {
            for (EnvironmentSignal signal : skill.detect(request, hits)) {
                scores.compute(signal.environment(), (key, old) -> (old == null ? 0.0 : old) + signal.score());
                skillNames.get(signal.environment()).add(signal.skillName());
                evidence.get(signal.environment()).addAll(signal.evidence());
            }
        }

        List<String> memoryHints = applyMemoryBias(memoryKey(request), scores, evidence, skillNames);
        DetectionEnvironment best = scores.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(DetectionEnvironment.GENERAL);
        double total = scores.values().stream().mapToDouble(Double::doubleValue).sum();
        double confidence = total <= 0.0 ? 0.30 : Math.min(0.98, scores.get(best) / total + 0.15);

        Map<String, Double> environmentScores = new LinkedHashMap<>();
        scores.entrySet().stream()
                .sorted(Map.Entry.<DetectionEnvironment, Double>comparingByValue(Comparator.reverseOrder()))
                .forEach(entry -> environmentScores.put(entry.getKey().name(), round(entry.getValue())));

        return new EnvironmentSelection(best, round(confidence), environmentScores, new ArrayList<>(skillNames.get(best)), deduplicate(evidence.get(best)), memoryHints);
    }

    public void remember(ModerationRequest request, EnvironmentSelection selection, DecisionAction finalAction) {
        memoryStore.remember(new EnvironmentMemoryEntry(memoryKey(request), selection.primaryEnvironment(), selection.confidence(), finalAction, snippetOf(request.text()), Instant.now()));
    }

    private List<String> applyMemoryBias(String memoryKey, Map<DetectionEnvironment, Double> scores,
                                         Map<DetectionEnvironment, List<String>> evidence,
                                         Map<DetectionEnvironment, Set<String>> skillNames) {
        List<EnvironmentMemoryEntry> entries = memoryStore.latest(memoryKey, 5);
        if (entries.isEmpty()) return List.of();
        Map<DetectionEnvironment, Long> counts = entries.stream().collect(java.util.stream.Collectors.groupingBy(EnvironmentMemoryEntry::environment, () -> new EnumMap<>(DetectionEnvironment.class), java.util.stream.Collectors.counting()));
        List<String> hints = new ArrayList<>();
        counts.forEach((env, count) -> {
            if (count >= 2) {
                double bonus = Math.min(0.18, count * 0.04);
                scores.compute(env, (k, old) -> (old == null ? 0.0 : old) + bonus);
                evidence.get(env).add("Memory提示：最近类似输入多次落在 " + env.name() + " 语境");
                skillNames.get(env).add("EnvironmentMemory");
                hints.add("历史记忆将 " + env.name() + " 语境上调 +" + round(bonus));
            }
        });
        return hints;
    }

    private String memoryKey(ModerationRequest request) {
        return normalizeKey(request.safeSkill());
    }

    private String normalizeKey(String input) {
        if (input == null || input.isBlank()) return "_";
        return input.trim().toLowerCase(Locale.ROOT);
    }

    private String snippetOf(String text) { return text == null ? "" : (text.length() <= 24 ? text : text.substring(0, 24)); }
    private List<String> deduplicate(List<String> source) { return source.stream().filter(item -> item != null && !item.isBlank()).distinct().limit(8).toList(); }
    private double round(double value) { return Math.round(value * 100.0) / 100.0; }
}
