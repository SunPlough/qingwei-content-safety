package com.example.contentsafety.application.semantic;

import com.example.contentsafety.domain.model.EnvironmentMemoryEntry;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;

@Component
public class InMemoryEnvironmentMemoryStore implements EnvironmentMemoryStore {

    private final Map<String, LinkedList<EnvironmentMemoryEntry>> storage = new LinkedHashMap<>();

    @Override
    public synchronized void remember(EnvironmentMemoryEntry entry) {
        LinkedList<EnvironmentMemoryEntry> bucket = storage.computeIfAbsent(entry.memoryKey(), key -> new LinkedList<>());
        bucket.addFirst(entry);
        if (bucket.size() > 30) {
            bucket.removeLast();
        }
    }

    @Override
    public synchronized List<EnvironmentMemoryEntry> latest(String memoryKey, int limit) {
        LinkedList<EnvironmentMemoryEntry> bucket = storage.get(memoryKey);
        if (bucket == null || bucket.isEmpty()) {
            return Collections.emptyList();
        }
        return new ArrayList<>(bucket.subList(0, Math.min(limit, bucket.size())));
    }
}
