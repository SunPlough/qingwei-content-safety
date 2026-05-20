package com.example.contentsafety.application.reflection;

import com.example.contentsafety.domain.model.reflection.ReflectionMemoryCase;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

@Service
public class ReflectionMemoryService {

    private final CopyOnWriteArrayList<ReflectionMemoryCase> cases = new CopyOnWriteArrayList<>();

    public ReflectionMemoryCase append(String text,
                                       String context,
                                       String selectedSkill,
                                       List<String> ruleEvidence,
                                       String originalDecision,
                                       String originalReason,
                                       String source,
                                       String humanLabel) {
        ReflectionMemoryCase value = new ReflectionMemoryCase(
                UUID.randomUUID().toString(),
                text,
                context,
                selectedSkill,
                ruleEvidence == null ? List.of() : ruleEvidence,
                originalDecision,
                originalReason,
                source,
                humanLabel,
                Instant.now()
        );
        cases.add(value);
        return value;
    }

    public List<ReflectionMemoryCase> latest(int limit) {
        return cases.stream()
                .sorted(Comparator.comparing(ReflectionMemoryCase::createdAt).reversed())
                .limit(Math.max(1, limit))
                .toList();
    }

    public ReflectionMemoryCase find(String caseId) {
        return cases.stream().filter(item -> item.caseId().equals(caseId)).findFirst().orElse(null);
    }

    public List<ReflectionMemoryCase> all() {
        return new ArrayList<>(cases);
    }
}
